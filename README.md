# 手表通话音频桥 (watch-audio-bridge)

一个基于 **libxposed API 102** 的 Xposed 模块，用来打通 **OPPO 手表 ↔ 手机** 的通话音频路由。

## 它解决什么问题

OPPO 手表在通话时可以充当「听筒/麦克风」，但这条链路在非 OPPO 手机上会断。本模块补上缺失的中间层，让手表侧的音频设备切换请求能够真正作用到手机的通话音频输出上。

| 手机 | 手表 | 是否需要本模块 |
| --- | --- | --- |
| 小米手机 | OPPO 手表 | **需要** |
| OPPO 手机 | OPPO 手表 | 不需要，系统原生支持 |

## 工作原理

1. **手表侧**：OPPO 手表的 dialer 在通话中发出 `ModifyCallAudio` 协议消息（proto `msgId 13`），表达「把通话音频切到手表 / 切回手机」的意图。
2. **OPPO 健康侧**：手机上的 `com.heytap.health`（OPPO 健康）收到该消息，翻译成 Android Telecom 的 `CallAudioState` 变更。
3. **系统侧**：Telecom 依据 `CallAudioState` 执行真实的音频路由切换。

在 OPPO 手机上，第 2 步由系统自带的桥接层完成；小米手机没有这一层，消息到了就断了。本模块作用于 `com.heytap.health` 与 `com.android.incallui`，在小米手机上重建第 2 步的中间层，把 `ModifyCallAudio` 的语义正确落到 Telecom 的 `CallAudioState` 上。

作用域（scope）：

- `com.android.incallui` —— 通话界面 / Telecom 通话音频状态
- `com.heytap.health` —— OPPO 健康，手表协议消息的落点

## 安装

1. 手机需已 **root** 并安装 **LSPosed**（或其他支持 libxposed API 101/102 的框架）。
2. 安装 `watch-audio-bridge-*.apk`。
3. 在 LSPosed 管理器中启用「手表通话音频桥」。
4. 勾选作用域：**通话界面（com.android.incallui）** 与 **OPPO 健康（com.heytap.health）**。
5. 重启这两个目标应用（或直接重启手机），使 hook 生效。
6. 用 OPPO 手表发起/接听一通电话，在手表侧切换音频设备验证。

## 用 GitHub Actions 编译

仓库已带 `.github/workflows/build.yml`，无需本地 Android SDK：

- 推送到 `main` / `master`，或在 Actions 页面手动 `workflow_dispatch`：产出 APK artifact（`watch-audio-bridge-apk`）。
- 推 tag 时自动发布 Release，例如：

  ```bash
  git tag v1.0.0
  git push origin v1.0.0
  ```

  工作流会用 `softprops/action-gh-release` 把 `app/build/outputs/apk/release/*.apk` 挂到 Release 上，并自动生成 release notes。

CI 使用 `gradle :app:assembleRelease`（不依赖仓库内的 Gradle Wrapper），Gradle 8.9 + JDK 17，release 变体沿用 debug 签名，可直接侧载安装。

## 已知限制

- **必须 root + LSPosed**：这是 Xposed 模块，没有非 root 的用法。
- **小米侧未接入 `VELA_WEAR`**：因此模块不去伪造厂商私有通道，而是走真实的蓝牙通话音频路由，行为受手机与手表的蓝牙协议栈能力约束。
- 仅覆盖 `com.android.incallui` 与 `com.heytap.health` 两个作用域；其他拨号器 / 健康应用版本可能存在类名差异。
- 通话音频路由受系统 Telecom 与厂商 ROM 的策略限制，个别机型上切换可能有延迟或需要重新建立通话。

## 构建状态

`Build` 工作流已跑通（Gradle 8.9 + AGP 8.7.3 + JDK 17），产物：

- 直链下载：<https://github.com/edgeofendlessworld/watch-audio-bridge/releases/download/v1.0.0/app-release.apk>
- 每次 push 的 APK 在 Actions 的 `watch-audio-bridge-apk` artifact 里。

已核验：APK 约 17.8 KB，`META-INF/xposed/{java_init.list,module.prop,scope.list}` 三件套齐全，
`module.prop` 为 `minApiVersion=101 / targetApiVersion=102 / staticScope=false`，
signature 为 Android debug 证书（可直接侧载）。

> CI 注意：不再使用 `android-actions/setup-android`。该 action 内部会执行 `sdkmanager tools`，
> 而新版 cmdline-tools 已不再提供 `tools` 包，会导致 action 自身失败；
> 现在直接用 `ubuntu-latest` 预装的 SDK 调 `sdkmanager --install`。

## 首次上机排查顺序

1. `adb logcat -s WABridge` —— 看两个进程是否都出现 `packageLoaded: ...`。
2. 通话中走一次切换，应看到 `snapshot sent:` → `pushed to watch:` 成对出现。
3. 若只在 `com.android.incallui` 看到日志、`com.heytap.health` 没有，说明 LSPosed 作用域没勾全，或该应用被系统「强行停止」后未重启。
4. 若 OPPO 侧报 `sendCallAudioState not found`，说明 OPPO 健康版本与本次分析的 6.11.10 不一致，需要按新版类名调整 hook 点。
