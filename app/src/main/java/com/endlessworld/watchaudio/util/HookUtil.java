package com.endlessworld.watchaudio.util;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/**
 * 反射工具。全部失败都吞掉并记日志，绝不让一个 hook 点拖垮目标进程。
 */
public final class HookUtil {

    private HookUtil() {
    }

    public static Class<?> findClass(String name, ClassLoader cl) {
        try {
            return Class.forName(name, false, cl);
        } catch (Throwable t) {
            L.e("findClass " + name, t);
            return null;
        }
    }

    /** 精确签名查找（含 private）。 */
    public static Method method(Class<?> cls, String name, Class<?>... params) {
        if (cls == null) {
            return null;
        }
        try {
            Method m = cls.getDeclaredMethod(name, params);
            m.setAccessible(true);
            return m;
        } catch (Throwable t) {
            L.e("method " + cls.getName() + "#" + name, t);
            return null;
        }
    }

    /**
     * 按名字 + 参数个数 + 末位参数类型扫描，用于签名里带 Kotlin 内部类型、不方便直接写死的情况。
     */
    public static Method scan(Class<?> cls, String name, int argCount, Class<?> lastParam) {
        if (cls == null) {
            return null;
        }
        for (Method m : cls.getDeclaredMethods()) {
            if (!m.getName().equals(name)) {
                continue;
            }
            Class<?>[] ps = m.getParameterTypes();
            if (ps.length != argCount) {
                continue;
            }
            if (lastParam != null && !lastParam.isAssignableFrom(ps[argCount - 1])) {
                continue;
            }
            m.setAccessible(true);
            return m;
        }
        L.e("scan miss " + cls.getName() + "#" + name + "/" + argCount);
        return null;
    }

    public static Object staticField(Class<?> cls, String name) {
        if (cls == null) {
            return null;
        }
        try {
            Field f = cls.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(null);
        } catch (Throwable t) {
            L.e("staticField " + cls.getName() + "." + name, t);
            return null;
        }
    }

    public static Object getField(Object target, String name) {
        if (target == null) {
            return null;
        }
        try {
            Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(target);
        } catch (Throwable t) {
            L.e("getField " + target.getClass().getName() + "." + name, t);
            return null;
        }
    }

    public static Object call(Object target, Method m, Object... args) {
        if (m == null) {
            return null;
        }
        try {
            return m.invoke(target, args);
        } catch (Throwable t) {
            L.e("call " + m.getName(), t);
            return null;
        }
    }

    public static boolean isStatic(Method m) {
        return m != null && Modifier.isStatic(m.getModifiers());
    }
}
