package com.endlessworld.watchaudio;

import com.endlessworld.watchaudio.oppo.OppoHealthHook;
import com.endlessworld.watchaudio.util.AppContext;
import com.endlessworld.watchaudio.util.HookUtil;
import com.endlessworld.watchaudio.util.L;
import com.endlessworld.watchaudio.xiaomi.XiaomiInCallUiHook;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

/**
 * 模块入口。
 *
 * scope.list 里声明了两个进程：
 *   com.android.incallui  —— 小米/类 AOSP 的电话 UI，音频设备列表的真实来源
 *   com.heytap.health     —— OPPO 健康，手表链路的一侧
 *
 * 两边各自 hook，用广播互相喂数据，见 relay/RelayProtocol。
 */
public final class MainHook extends XposedModule {

    @Override
    public void onPackageLoaded(XposedModuleInterface.PackageLoadedParam param) {
        try {
            String pkg = param.getPackageName();
            L.init(this);
            AppContext.install(this, param.getDefaultClassLoader());
            L.d("packageLoaded: " + pkg);
            if ("com.android.incallui".equals(pkg)) {
                XiaomiInCallUiHook.install(this, param.getDefaultClassLoader());
            } else if ("com.heytap.health".equals(pkg)) {
                OppoHealthHook.install(this, param.getDefaultClassLoader());
            }
        } catch (Throwable t) {
            L.e("onPackageLoaded failed", t);
        }
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        try {
            L.d("packageReady: " + param.getPackageName());
        } catch (Throwable t) {
            L.e("onPackageReady failed", t);
        }
    }
}
