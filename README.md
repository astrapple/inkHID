# inkHID

inkHID 把 Android 设备变成蓝牙键盘和鼠标。应用在横屏下提供键盘、触控板和功能键；蓝牙广播名与应用显示名都是 **inkHID**。

目前**只在 macOS 上实测过**。Windows 和其他主机未测试，媒体键和 Fn 行为可能不同。

发送端在海信 TOUCH（**Hisense TOUCH HITV205N**，Android 11）上测试。其他 Android 设备需要系统支持 **Bluetooth HID Device**；很多手机没有这项能力，无法作为蓝牙键盘鼠标使用。

## 安装 APK

1. 从本仓库的 [Releases](https://github.com/astrapple/inkHID/releases) 下载 APK（若尚未发布新版本，可按下文从源码构建）。
2. 把 APK 传到设备，允许从**未知来源**安装应用，然后安装。
3. 打开系统**蓝牙**。
4. 启动 **inkHID**，按提示允许蓝牙相关权限；如系统询问，允许应用变为可被发现。
5. 在电脑的蓝牙设置里添加设备，选择名为 **inkHID** 的设备并完成配对。
6. 配对成功后即可用设备上的键盘和触控板输入。若已配对但连不上，在电脑上取消连接后再连，不要选择“忽略此设备”。

当前提供的 APK 使用 **调试签名（debug-signed）**，方便侧载安装。升级安装需要**同一把签名密钥**。仓库里没有签名密钥，也没有 keystore。若提示签名不一致，需先卸载旧版再安装。

## 触控板手势（面向 Mac）

手势在 Android 触控板上识别，再翻译成 Mac 能理解的 HID 动作。侧栏触控板和 Fn 长按全屏触控板使用同一套规则。

- 单指移动、轻点、双击、配合左右键拖移：保持原样。
- 双指上下滑动：滚动。
- **双指捏合：缩放。** 映射为按住 **Command** 并发送滚轮（张开为放大，捏合为缩小）。Safari、Chrome、预览等支持 Command + 滚轮缩放的应用可用；不支持该组合的应用可能没有反应。
- **三指拖移：按住鼠标左键并移动指针。** 这是 HID 能稳定发出的最接近“拖动窗口”的动作。指针在窗口标题栏上时可以拖动窗口；在内容区域则会按普通左键拖移处理。未加入四指或五指手势。

## 键盘

- 普通按键在按下时反色，松开后恢复，无动画，便于墨水屏阅读。
- Shift、Fn、Cmd 粘滞、触控开关等已有状态样式的键保持原样。
- 功能键为图标在上、F1–F12 文字在下。Fn 粘滞时该行显示纯 F 键。

## 从源码构建

需要 Android SDK（compile SDK 30）和 JDK。在项目根目录创建 `local.properties`，写入本机 SDK 路径，例如：

```properties
sdk.dir=/path/to/android-sdk
```

不要把 `local.properties`、keystore、`*.jks`、`*.keystore` 或签名密码提交进仓库。

```bash
./gradlew assembleDebug
```

生成的调试 APK 位于 `app/build/outputs/apk/`。约束：minSdk 28、targetSdk 30、compileSdk 30，单个 APK，v1+v2 签名，无第三方依赖，中文界面。

## 许可证

本仓库目前**尚未选定许可证**，因此没有 `LICENSE` 文件。

公开仓库可以被查看和下载。下载源码或 APK **并不**授予复制、修改、再分发、再利用或商业化这些代码的权利。在另行选定并声明许可证之前，保留所有权利。
