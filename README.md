# 定时提醒

一个使用原生 Android SDK 编写的定时提醒 App，时间精确到分钟。

## 下载安装

在 [GitHub Releases](https://github.com/RacingK93/timed-reminder/releases/latest) 下载 Android APK，支持 Android 8.0 及以上。首次从之前的调试包换到正式签名包时，Android 会要求先卸载调试包。卸载会清除该应用在设备上的提醒记录。后续从 Releases 下载的新版本可以直接覆盖安装。

## 已实现

- 选择日期和时间，创建多条未来的提醒
- 选择小时和分钟，从点击“开始倒计时”起计时。已有倒计时可在提醒列表中查看、编辑或取消
- 使用 `AlarmManager.setAlarmClock` 登记定时提醒和倒计时提醒
- Android 13 及以上首次启动时申请通知权限
- 高重要性通知渠道，支持系统提供的横幅、锁屏、提示音、振动和应用角标
- 开机、应用更新和精确闹钟权限恢复后自动重新安排提醒
- 首页显示下一条提醒和全部提醒列表，未触发提醒可编辑或取消，已提醒记录可删除
- 应用启动时会重新检查并登记未完成的提醒，降低系统重启或厂商后台策略造成的漏提醒概率
- 首页倒计时每秒刷新，到点后立即显示状态变化
- 提醒触发时使用高优先级通知、明确的振动波形和闹钟用途的振动兜底
- 每条提醒可选择 5、15、30 或 60 秒振动，通知横幅内提供“停止振动”
- 可选常驻悬浮提醒。授予“显示在其他应用上层”权限后，提醒卡片会一直悬浮直到手动关闭
- 设置按钮直达本应用通知渠道设置

普通通知横幅由 Android 系统控制，可能自动收起。需要一直悬浮时，授予“显示在其他应用上层”权限即可使用应用自己的常驻悬浮卡片。普通横幅开关位于系统的“到点提醒”通知类别中，应用首页底部的设置入口可以直接打开。

## 构建

```powershell
.\gradlew.bat assembleDebug
```

生成的 APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。

Android 12 及以上需要在系统的“闹钟和提醒”页面允许本应用使用精确闹钟，否则系统不能保证精确到分钟的触发时间。应用在保存提醒时会自动打开该页面。

如果手机仍然没有提醒，需要检查本应用的通知权限、通知渠道是否被关闭，以及系统是否把应用设置为“强行停止”。强行停止应用后，Android 会暂停该应用的闹钟，重新打开应用即可恢复登记。

手机处于静音或勿扰模式时，系统可能继续显示通知，但会抑制声音或振动。截图中右上角的铃铛斜杠图标表示当前处于这类模式。

## 发布新版本

Android 发版时同时递增 app/build.gradle 中的 versionCode 和 versionName，然后推送到 main。GitHub Actions 会构建并签名 APK，并用 v 加版本号创建 Release。可在 Actions 中手动重试，已发布的版本会跳过。发布签名通过 ANDROID_KEYSTORE_BASE64 和 ANDROID_KEYSTORE_PASSWORD 两个仓库 Secrets 注入，后续版本须使用同一份签名。

## iOS

ios 目录包含 SwiftUI 项目，支持定点提醒、倒计时和 iOS 本地通知，要求 iOS 16 及以上。用 XcodeGen 在 ios 目录运行 xcodegen generate，再用 Xcode 打开生成的工程。GitHub Actions 会在 macOS 上验证模拟器构建。

iOS 使用系统通知横幅和提示音。Android 版的跨应用常驻悬浮层和自定义振动时长在 iOS 上没有对应的公开 API。公开分发需通过 TestFlight 或 App Store。Ad Hoc 安装包仅适用于已登记的设备。
