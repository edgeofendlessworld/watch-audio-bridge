package com.endlessworld.watchaudio.util;

import android.app.Application;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;

import io.github.libxposed.api.XposedModule;

/**
 * 拿到当前 hook 进程的 Application Context，并在拿到之后回调注册者。
 *
 * 时机很重要：onPackageLoaded 比 Application#onCreate 早，那时还没有 Context。
 * 所以广播接收器一律走 {@link #whenReady(Runnable)} 延迟注册。
 *
 * 取 Context 走三条路，任意一条成功即可：
 *  1) hook android.app.Instrumentation#callApplicationOnCreate(Application)
 *     —— 每个应用进程必然经过这里，且参数就是 Application 实例，最可靠；
 *  2) hook android.app.Application#onCreate() —— 兜底，子类一般会调 super；
 *  3) 主线程轮询 ActivityThread.currentApplication() —— 前两条都没命中时的最后手段。
 */
public final class AppContext {

    private static volatile Context sCtx;
    private static volatile boolean sInstalled;
    private static final List<Runnable> PENDING = new ArrayList<>();

    private AppContext() {
    }

    public static Context get() {
        Context c = sCtx;
        if (c != null) {
            return c;
        }
        return resolve();
    }

    /** 拿到 Context 后执行；若已经有了则立刻执行。 */
    public static void whenReady(Runnable r) {
        if (get() != null) {
            r.run();
            return;
        }
        synchronized (PENDING) {
            PENDING.add(r);
        }
        // 已经 install 过的情况下，可能不会再有 hook 回调，靠轮询兜底。
        if (sInstalled) {
            poll();
        }
    }

    public static void install(XposedModule module, ClassLoader cl) {
        if (sInstalled) {
            return;
        }
        sInstalled = true;
        if (resolve() != null) {
            flush();
            return;
        }
        hookInstrumentation(module, cl);
        hookApplicationOnCreate(module, cl);
        poll();
    }

    /**
     * 首选：Instrumentation#callApplicationOnCreate 一定会在应用进程里被调用一次。
     */
    private static void hookInstrumentation(XposedModule module, ClassLoader cl) {
        try {
            Class<?> cls = Class.forName("android.app.Instrumentation", false, cl);
            java.lang.reflect.Method m = cls.getDeclaredMethod("callApplicationOnCreate", Application.class);
            m.setAccessible(true);
            module.hook(m).intercept(chain -> {
                Object r = chain.proceed();
                Object app = chain.getArg(0);
                if (app instanceof Context) {
                    capture((Context) app, "Instrumentation");
                }
                return r;
            });
            L.d("hooked Instrumentation#callApplicationOnCreate");
        } catch (Throwable t) {
            L.e("hook Instrumentation failed", t);
        }
    }

    private static void hookApplicationOnCreate(XposedModule module, ClassLoader cl) {
        try {
            Class<?> appCls = Class.forName("android.app.Application", false, cl);
            java.lang.reflect.Method onCreate = appCls.getDeclaredMethod("onCreate");
            onCreate.setAccessible(true);
            module.hook(onCreate).intercept(chain -> {
                Object r = chain.proceed();
                Object self = chain.getThisObject();
                if (self instanceof Context) {
                    capture((Context) self, "Application#onCreate");
                }
                return r;
            });
        } catch (Throwable t) {
            L.e("hook Application#onCreate failed", t);
        }
    }

    private static void capture(Context ctx, String from) {
        if (ctx == null || sCtx != null) {
            return;
        }
        sCtx = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        L.d("context captured via " + from);
        flush();
    }

    private static void poll() {
        final Handler[] holder = new Handler[1];
        try {
            holder[0] = new Handler(Looper.getMainLooper());
        } catch (Throwable t) {
            return;
        }
        final int[] left = {200}; // 200 * 50ms = 10s
        Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (sCtx != null || left[0]-- <= 0) {
                    if (sCtx != null) {
                        flush();
                    }
                    return;
                }
                Context c = resolve();
                if (c != null) {
                    capture(c, "poll");
                    return;
                }
                holder[0].postDelayed(this, 50);
            }
        };
        holder[0].post(tick);
    }

    private static void flush() {
        List<Runnable> copy;
        synchronized (PENDING) {
            if (PENDING.isEmpty()) {
                return;
            }
            copy = new ArrayList<>(PENDING);
            PENDING.clear();
        }
        for (Runnable r : copy) {
            try {
                r.run();
            } catch (Throwable t) {
                L.e("whenReady task failed", t);
            }
        }
    }

    private static Context resolve() {
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            java.lang.reflect.Method m = at.getDeclaredMethod("currentApplication");
            m.setAccessible(true);
            Object app = m.invoke(null);
            if (app instanceof Context) {
                sCtx = (Context) app;
                return sCtx;
            }
        } catch (Throwable ignored) {
        }
        return sCtx;
    }
}
