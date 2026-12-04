package com.endlessworld.watchaudio.util;

import io.github.libxposed.api.XposedModule;

/**
 * 统一日志出口。libxposed 的 log 在 target 进程里会带上模块名，
 * 这里再加一层 tag 前缀，方便 logcat 过滤。
 */
public final class L {

    public static final String TAG = "WABridge";
    private static volatile XposedModule MODULE;

    private L() {
    }

    public static void init(XposedModule module) {
        MODULE = module;
    }

    public static void d(String msg) {
        XposedModule m = MODULE;
        if (m != null) {
            try {
                m.log(4, TAG, msg); // Log.INFO
                return;
            } catch (Throwable ignored) {
            }
        }
        try {
            android.util.Log.i(TAG, msg);
        } catch (Throwable ignored) {
        }
    }

    public static void e(String msg) {
        XposedModule m = MODULE;
        if (m != null) {
            try {
                m.log(6, TAG, msg); // Log.ERROR
                return;
            } catch (Throwable ignored) {
            }
        }
        try {
            android.util.Log.e(TAG, msg);
        } catch (Throwable ignored) {
        }
    }

    public static void e(String msg, Throwable t) {
        XposedModule m = MODULE;
        if (m != null) {
            try {
                m.log(6, TAG, msg, t);
                return;
            } catch (Throwable ignored) {
            }
        }
        try {
            android.util.Log.e(TAG, msg, t);
        } catch (Throwable ignored) {
        }
    }
}
