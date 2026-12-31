# 定时提醒

一个使用原生 Android SDK 编写的定时提醒 App，时间精确到分钟。

## 下载安装

在 [GitHub Releases](https://github.com/RacingK93/timed-reminder/releases/latest) 下载 Android APK，支持 Android 8.0 及以上。首次从之前的调试包换到正式签名包时，Android 会要求先卸载调试包。卸载会清除该应用在设备上的提醒记录。后续从 Releases 下载的新版本可以直接覆盖安装。

## 已实现

- 选择日期和时间，创建多条未来的提醒
- 选择小时和分钟，从点击“开始倒计时”起计时。已有倒计时可在提醒列表中查看、编辑或取消
- 使用 `AlarmManager.setAlarmClock` 登记定时提醒和倒计时提醒
- 使用应用自己的悬浮横幅显示到点提醒，不再依赖系统横幅
- 开机、应用更新和精确闹钟权限恢复后自动重新安排提醒
- 首页显示下一条提醒和全部提醒列表，未触发提醒可编辑或取消，已提醒记录可删除
- 应用启动时会重新检查并登记未完成的提醒，降低系统重启或厂商后台策略造成的漏提醒概率
- 首页倒计时每秒刷新，到点后立即显示状态变化
- 提醒触发时由应用服务执行循环振动，避免系统通知渠道只振动一次
- 每条提醒可选择 5、15、30 或 60 秒振动，悬浮横幅内提供“关闭悬浮提醒”
- 授予“显示在其他应用上层”权限后，应用横幅会一直悬浮直到手动关闭
- 设置按钮直达悬浮横幅权限设置

应用横幅需要“显示在其他应用上层”权限。应用首页底部的设置入口可以直接打开该权限页面。未授予权限时仍会执行应用服务中的振动，但无法跨应用显示横幅。

## 构建

```powershell
.\gradlew.bat assembleDebug
```

生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

Android 12 及以上需要在系统的“闹钟和提醒”页面允许本应用使用精确闹钟，否则系统不能保证精确到分钟的触发时间。应用在保存提醒时会自动打开该页面。

如果手机仍然没有提醒，需要检查悬浮窗权限，以及系统是否把应用设置为“强行停止”。强行停止应用后，Android 会暂停该应用的闹钟，重新打开应用即可恢复登记。

手机处于静音或勿扰模式时，系统可能抑制振动。

## 发布新版本

Android 发版时同时递增 `app/build.gradle` 中的 `versionCode` 和 `versionName`，然后推送到 `main`。GitHub Actions 会构建并签名 APK，并用 `v` 加版本号创建 Release。可在 Actions 中手动重试，已发布的版本会跳过。发布签名通过 `ANDROID_KEYSTORE_BASE64` 和 `ANDROID_KEYSTORE_PASSWORD` 两个仓库 Secrets 注入，后续版本须使用同一份签名。

## iOS

`ios` 目录包含 SwiftUI 项目，支持定点提醒、倒计时和 iOS 本地通知，要求 iOS 16 及以上。在该目录运行 `xcodegen generate`，再用 Xcode 打开生成的工程。GitHub Actions 会在 macOS 上验证模拟器构建。

iOS 使用系统通知横幅和提示音。Android 版的跨应用常驻悬浮层和自定义振动时长在 iOS 上没有对应的公开 API。公开分发需通过 TestFlight 或 App Store。Ad Hoc 安装包仅适用于已登记的设备。
