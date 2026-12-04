package com.endlessworld.watchaudio.relay;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;

import com.endlessworld.watchaudio.util.AppContext;
import com.endlessworld.watchaudio.util.L;

/**
 * 广播收发封装。两个被 hook 的进程都用它，避免各自写一遍 registerReceiver 的兼容代码。
 */
public final class RelayClient {

    private RelayClient() {
    }

    public static void sendSnapshot(android.telecom.CallAudioState state) {
        Context ctx = AppContext.get();
        if (ctx == null) {
            L.e("sendSnapshot: no context");
            return;
        }
        try {
            Intent i = RelayProtocol.snapshotIntent().putExtra(RelayProtocol.EXTRA_STATE, state);
            ctx.sendBroadcast(i);
            L.d("snapshot sent: " + state);
        } catch (Throwable t) {
            L.e("sendSnapshot failed", t);
        }
    }

    public static void requestSwitch(int type, String mac) {
        Context ctx = AppContext.get();
        if (ctx == null) {
            L.e("requestSwitch: no context");
            return;
        }
        try {
            Intent i = RelayProtocol.switchIntent()
                    .putExtra(RelayProtocol.EXTRA_TYPE, type)
                    .putExtra(RelayProtocol.EXTRA_MAC, mac);
            ctx.sendBroadcast(i);
            L.d("switch requested: type=" + type + " mac=" + mac);
        } catch (Throwable t) {
            L.e("requestSwitch failed", t);
        }
    }

    public static void requestQuery() {
        Context ctx = AppContext.get();
        if (ctx == null) {
            return;
        }
        try {
            ctx.sendBroadcast(RelayProtocol.queryIntent());
        } catch (Throwable t) {
            L.e("requestQuery failed", t);
        }
    }

    /** 注册只收本模块 action 的接收器；返回 false 表示没拿到 Context。 */
    public static boolean register(BroadcastReceiver receiver, String... actions) {
        Context ctx = AppContext.get();
        if (ctx == null) {
            L.e("register: no context");
            return false;
        }
        try {
            IntentFilter filter = new IntentFilter();
            for (String a : actions) {
                filter.addAction(a);
            }
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(receiver, filter);
            }
            L.d("receiver registered: " + filter.countActions());
            return true;
        } catch (Throwable t) {
            L.e("register failed", t);
            return false;
        }
    }

    public static boolean isProtocolIntent(Intent intent) {
        return intent != null && RelayProtocol.TOKEN.equals(intent.getStringExtra(RelayProtocol.EXTRA_TOKEN));
    }
}
