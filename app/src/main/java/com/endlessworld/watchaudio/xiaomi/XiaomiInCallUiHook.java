package com.endlessworld.watchaudio.xiaomi;

import android.bluetooth.BluetoothDevice;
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
 * 小米（com.android.incallui）侧。
 *
 * 职责：
 *  1) 每当系统把 CallAudioState 交给 incallui（CallAdapterUtils.onAudioStateChanged），
 *     就把这份状态原样广播给 OPPO 健康；
 *  2) 收到 OPPO 健康发来的开关请求后，调用 TelecomAdapter 执行真正的切换。
 *
 * 为什么 hook 静态方法而不是 AudioModeProvider：
 *  CallAdapterUtils.onAudioStateChanged(CallAudioState) 是这条链路唯一收口点，
 *  参数里已经带齐 route / supportedRouteMask / muted / 蓝牙设备集合 / 当前活动设备。
 */
public final class XiaomiInCallUiHook {

    private static volatile ClassLoader sCl;
    private static volatile BroadcastReceiver sReceiver;

    private XiaomiInCallUiHook() {
    }

    public static void install(XposedModule module, ClassLoader cl) {
        sCl = cl;
        hookAudioStateCallback(module, cl);
        registerSwitchReceiver();
    }

    private static void hookAudioStateCallback(XposedModule module, ClassLoader cl) {
        Class<?> cls = HookUtil.findClass("com.android.incallui.CallAdapterUtils", cl);
        Method m = HookUtil.method(cls, "onAudioStateChanged", CallAudioState.class);
        if (m == null) {
            L.e("CallAdapterUtils.onAudioStateChanged not found");
            return;
        }
        module.hook(m).intercept(chain -> {
            Object arg = chain.getArg(0);
            Object r = chain.proceed();
            if (arg instanceof CallAudioState) {
                RelayClient.sendSnapshot((CallAudioState) arg);
            }
            return r;
        });
        L.d("hooked CallAdapterUtils.onAudioStateChanged");
    }

    private static void registerSwitchReceiver() {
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
                        String action = intent.getAction();
                        if (RelayProtocol.ACTION_SWITCH.equals(action)) {
                            int type = intent.getIntExtra(RelayProtocol.EXTRA_TYPE, 0);
                            String mac = intent.getStringExtra(RelayProtocol.EXTRA_MAC);
                            applySwitch(type, mac);
                        }
                    } catch (Throwable t) {
                        L.e("switch receiver failed", t);
                    }
                }
            };
            RelayClient.register(sReceiver, RelayProtocol.ACTION_SWITCH);
        });
    }

    /**
     * 把手表侧的 type 还原成 Telecom 的 route，再交给 TelecomAdapter。
     *
     *   type 1 听筒        -> route 1 EARPIECE
     *   type 2 扬声器      -> route 8 SPEAKER
     *   type 3 本机手表    -> 手表在手机侧就是一个蓝牙音频设备，等价于 type 4
     *   type 4 其他蓝牙    -> route 2 BLUETOOTH（Meta 设备已知时按设备指定）
     *   type 5 有线耳机    -> route 4 WIRED_HEADSET
     *   type 6 AI 静音     -> route 2 + 静音（这里只做路由，静音由系统通话控制）
     *
     * 蓝牙一律优先用 setAudioRoute(BluetoothDevice)：只给 route 2 时系统可能挑中
     * 当前活动的那台设备，而不是用户真正点的那台。
     */
    private static void applySwitch(int type, String mac) {
        ClassLoader cl = sCl;
        Class<?> adapterCls = HookUtil.findClass("com.android.incallui.TelecomAdapter", cl);
        Object adapter = HookUtil.call(null, HookUtil.method(adapterCls, "getInstance"));
        if (adapter == null) {
            L.e("TelecomAdapter instance null");
            return;
        }

        if (type == 3 || type == 4) {
            BluetoothDevice dev = findBondedDevice(mac);
            if (dev != null) {
                HookUtil.call(adapter, HookUtil.method(adapterCls, "setAudioRoute", BluetoothDevice.class), dev);
                L.d("switch to BT device " + mac + " (type " + type + ")");
                return;
            }
            if (type == 4) {
                HookUtil.call(adapter, HookUtil.method(adapterCls, "setAudioRoute", int.class), 2);
                L.d("switch to BLUETOOTH route (mac " + mac + " not bonded)");
                return;
            }
            L.e("watch route requested but no bonded device for " + mac);
            return;
        }

        int route;
        switch (type) {
            case 1:
                route = 1;
                break;
            case 2:
                route = 8;
                break;
            case 5:
                route = 4;
                break;
            case 6:
                route = 2;
                break;
            default:
                L.e("unsupported switch type " + type);
                return;
        }
        HookUtil.call(adapter, HookUtil.method(adapterCls, "setAudioRoute", int.class), route);
        L.d("switch to route " + route);
    }

    private static BluetoothDevice findBondedDevice(String mac) {
        if (mac == null || mac.isEmpty()) {
            return null;
        }
        try {
            Context ctx = AppContext.get();
            if (ctx == null) {
                return null;
            }
            android.bluetooth.BluetoothManager bm =
                    (android.bluetooth.BluetoothManager) ctx.getSystemService(Context.BLUETOOTH_SERVICE);
            if (bm == null || bm.getAdapter() == null) {
                return null;
            }
            for (BluetoothDevice d : bm.getAdapter().getBondedDevices()) {
                if (d.getAddress() != null && d.getAddress().equalsIgnoreCase(mac)) {
                    return d;
                }
            }
        } catch (Throwable t) {
            L.e("findBondedDevice failed", t);
        }
        return null;
    }
}
