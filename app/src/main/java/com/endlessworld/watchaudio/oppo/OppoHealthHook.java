package com.endlessworld.watchaudio.oppo;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.telecom.CallAudioState;

import com.endlessworld.watchaudio.relay.RelayClient;
import com.endlessworld.watchaudio.relay.RelayProtocol;
import com.endlessworld.watchaudio.util.AppContext;
import com.endlessworld.watchaudio.util.HookUtil;
import com.endlessworld.watchaudio.util.L;

import java.lang.reflect.Method;

import io.github.libxposed.api.XposedModule;

/**
 * OPPO 健康（com.heytap.health）侧。
 *
 * 三件事：
 *  1) 放行能力探测：OPPO 健康的 m.b(ctx, pkg, "watch_audio_support") 会去读
 *     com.android.incallui / com.android.server.telecom 的 metaData，小米上没有这个键，
 *     于是整条链路在第一步就被判死（手表侧拿到的 supportAudioSwitch=false，UI 直接不显示）。
 *     这里把它强制成 true。
 *  2) 收到手表下发的 ModifyCallAudio（commandId 9）时，不再丢给系统 Telecom，
 *     改为广播给 incallui 去执行。
 *  3) 收到 incallui 广播来的 CallAudioState 时，调用 OPPO 自己的 sendCallAudioState
 *     构造 CallAudio 列表下发给手表 —— 于是手表看到的列表就是真实的手机路由。
 */
public final class OppoHealthHook {

    /** 捕获到的 ITelecomSyncOnce.Stub 实例（TelecomOnceApiProvider$binder$2$1）。 */
    private static volatile Object sBinder;
    private static volatile Method sSendCallAudioState;
    private static volatile ClassLoader sCl;
    private static volatile BroadcastReceiver sReceiver;

    private OppoHealthHook() {
    }

    public static void install(XposedModule module, ClassLoader cl) {
        sCl = cl;
        hookSupportProbe(module, cl);
        hookGetService(module, cl);
        hookWatchCommand(module, cl);
        registerSnapshotReceiver();
    }

    // ---------------------------------------------------------------- 能力探测

    private static void hookSupportProbe(XposedModule module, ClassLoader cl) {
        Class<?> cls = HookUtil.findClass("com.heytap.health.telecom.m", cl);
        Method m = HookUtil.method(cls, "b", android.content.ContextWrapper.class, String.class, String.class);
        if (m == null) {
            L.e("m.b not found, audio switch will stay disabled");
            return;
        }
        module.hook(m).intercept(chain -> {
            Object key = chain.getArg(2);
            if ("watch_audio_support".equals(key)) {
                L.d("support probe forced true for " + chain.getArg(1));
                return Boolean.TRUE;
            }
            return chain.proceed();
        });
        L.d("hooked m.b");
    }

    // ---------------------------------------------------------------- 拿到 binder 实例

    private static void hookGetService(XposedModule module, ClassLoader cl) {
        Class<?> cls = HookUtil.findClass("com.heytap.health.telecom.TelecomOnceApiProvider", cl);
        Method getService = HookUtil.method(cls, "getService");
        if (getService == null) {
            L.e("getService not found");
            return;
        }
        sSendCallAudioState = HookUtil.method(
                HookUtil.findClass("com.heytap.health.telecom.TelecomOnceApiProvider$binder$2$1", cl),
                "sendCallAudioState", CallAudioState.class, int.class);
        if (sSendCallAudioState == null) {
            L.e("sendCallAudioState not found");
        }
        module.hook(getService).intercept(chain -> {
            Object r = chain.proceed();
            if (r != null) {
                sBinder = r;
                Class<?> c = r.getClass();
                if (sSendCallAudioState == null) {
                    sSendCallAudioState = HookUtil.method(c, "sendCallAudioState", CallAudioState.class, int.class);
                }
                L.d("binder captured: " + c.getName());
            }
            return r;
        });
        L.d("hooked getService");
    }

    // ---------------------------------------------------------------- 手表 -> 手机

    private static void hookWatchCommand(XposedModule module, ClassLoader cl) {
        Class<?> cls = HookUtil.findClass("com.heytap.health.telecom.TelecomOnceApiProvider$binder$2$1", cl);
        Method m = HookUtil.scan(cls, "onPhoneTelecomMessageReceived", 1, null);
        if (m == null) {
            L.e("onPhoneTelecomMessageReceived not found");
            return;
        }
        module.hook(m).intercept(chain -> {
            try {
                Object ev = chain.getArg(0);
                if (ev != null) {
                    Method getCommandId = HookUtil.method(ev.getClass(), "getCommandId",
                            new Class<?>[0]);
                    Object cmd = HookUtil.call(ev, getCommandId);
                    if (cmd instanceof Integer && ((Integer) cmd).intValue() == 9) {
                        byte[] data = (byte[]) HookUtil.call(ev,
                                HookUtil.method(ev.getClass(), "getData", new Class<?>[0]));
                        handleModifyCallAudio(data);
                        // 已经改道 incallui，不再转给系统 Telecom。
                        return null;
                    }
                }
            } catch (Throwable t) {
                L.e("watchCommand hook failed", t);
            }
            return chain.proceed();
        });
        L.d("hooked onPhoneTelecomMessageReceived");
    }

    private static void handleModifyCallAudio(byte[] data) {
        if (data == null) {
            return;
        }
        try {
            Class<?> proto = HookUtil.findClass(
                    "com.heytap.health.telecom.proto.TelecomProto$ModifyCallAudio", sCl);
            Method parseFrom = HookUtil.method(proto, "parseFrom", byte[].class);
            Object msg = HookUtil.call(null, parseFrom, (Object) data);
            if (msg == null) {
                return;
            }
            Object type = HookUtil.call(msg, HookUtil.method(proto, "getType", new Class<?>[0]));
            Object mac = HookUtil.call(msg, HookUtil.method(proto, "getMac", new Class<?>[0]));
            int t = type instanceof Integer ? (Integer) type : 0;
            String s = mac instanceof String ? (String) mac : "";
            L.d("watch wants type=" + t + " mac=" + s);
            RelayClient.requestSwitch(t, s);
        } catch (Throwable t) {
            L.e("handleModifyCallAudio failed", t);
        }
    }

    // ---------------------------------------------------------------- 手机 -> 手表

    private static void registerSnapshotReceiver() {
        AppContext.whenReady(() -> {
            if (sReceiver != null) {
                return;
            }
            sReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    try {
                        if (!RelayClient.isProtocolIntent(intent)) {
                            return;
                        }
                        if (!RelayProtocol.ACTION_SNAPSHOT.equals(intent.getAction())) {
                            return;
                        }
                        Object state = intent.getParcelableExtra(RelayProtocol.EXTRA_STATE);
                        if (!(state instanceof CallAudioState)) {
                            L.e("snapshot without state");
                            return;
                        }
                        pushToWatch((CallAudioState) state);
                    } catch (Throwable t) {
                        L.e("snapshot receiver failed", t);
                    }
                }
            };
            RelayClient.register(sReceiver, RelayProtocol.ACTION_SNAPSHOT);
        });
    }

    private static void pushToWatch(CallAudioState state) {
        Object binder = sBinder;
        Method m = sSendCallAudioState;
        if (binder == null || m == null) {
            L.e("pushToWatch: binder not ready");
            return;
        }
        // silentState 传 -1 表示「未知/不静音」，与 OPPO 自己的判断保持一致。
        int silent = state.isMuted() ? 1 : -1;
        HookUtil.call(binder, m, state, silent);
        L.d("pushed to watch: " + state + " silent=" + silent);
    }
}
