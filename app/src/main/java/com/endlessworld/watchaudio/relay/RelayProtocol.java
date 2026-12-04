package com.endlessworld.watchaudio.relay;

import android.content.Intent;

/**
 * 模块进程间通信协议（广播式，无需额外常驻服务）。
 *
 * 为什么用广播而不是 Messenger/Service：
 * 被 hook 的两个进程（com.android.incallui / com.heytap.health）在通话期间都必然存活，
 * 用 package 定向广播即可完成一次单向推送，不必让模块 APK 自己再起一个进程当中转站。
 * 接收端由本模块自己 registerReceiver(RECEIVER_EXPORTED)，因此不受 Android 13+
 * 动态注册接收器默认不导出的限制。
 */
public final class RelayProtocol {

    public static final String MODULE_PKG = "com.endlessworld.watchaudio";
    public static final String HEALTH_PKG = "com.heytap.health";
    public static final String INCALLUI_PKG = "com.android.incallui";

    /** incallui -> health：通话音频状态快照。 */
    public static final String ACTION_SNAPSHOT =
            "com.endlessworld.watchaudio.action.SNAPSHOT";
    /** health -> incallui：请求切换音频设备。 */
    public static final String ACTION_SWITCH =
            "com.endlessworld.watchaudio.action.SWITCH";
    /** health -> incallui：请求立刻补发一次快照。 */
    public static final String ACTION_QUERY =
            "com.endlessworld.watchaudio.action.QUERY";

    /** 防误触发标记，两侧都必须携带且相等。 */
    public static final String EXTRA_TOKEN = "token";
    public static final String TOKEN = "com.endlessworld.watchaudio.relay.v1";

    /** 直接携带 android.telecom.CallAudioState（框架类，两个进程都能反序列化）。 */
    public static final String EXTRA_STATE = "state";
    public static final String EXTRA_TYPE = "type";
    public static final String EXTRA_MAC = "mac";

    private RelayProtocol() {
    }

    public static Intent snapshotIntent() {
        return new Intent(ACTION_SNAPSHOT).setPackage(HEALTH_PKG).putExtra(EXTRA_TOKEN, TOKEN);
    }

    public static Intent switchIntent() {
        return new Intent(ACTION_SWITCH).setPackage(INCALLUI_PKG).putExtra(EXTRA_TOKEN, TOKEN);
    }

    public static Intent queryIntent() {
        return new Intent(ACTION_QUERY).setPackage(INCALLUI_PKG).putExtra(EXTRA_TOKEN, TOKEN);
    }
}
