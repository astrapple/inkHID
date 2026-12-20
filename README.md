# inkHID

inkHID 是一款 Android 应用：把手机变成蓝牙键盘和鼠标（HID Device）。应用在横屏下提供键盘、触控板、功能键，以及按键震动 / 声音反馈。蓝牙广播名和应用显示名都是 **inkHID**。

目标设备：海信 TOUCH（**Hisense TOUCH HITV205N**，Android 11）。电脑侧按普通蓝牙键盘鼠标配对即可，当前说明以 Mac 为主。

## 安装 APK

1. 从本仓库的 [Releases](https://github.com/astrapple/inkHID/releases) 下载 `inkHID-v1.0.0.apk`。
2. 把 APK 传到 HITV205N，允许从未知来源安装应用，然后安装。
3. 打开系统蓝牙。
4. 启动 **inkHID**，按提示允许蓝牙相关权限；如系统询问，允许应用变为可被发现。
5. 在电脑的蓝牙设置里添加设备，选择名为 **inkHID** 的设备并完成配对。
6. 配对成功后即可用手机上的键盘和触控板输入。若已配对但连不上，在电脑上取消连接后再连，不要选择“忽略此设备”。

当前 Release 里的 APK 使用 **调试签名（debug-signed）**，方便侧载安装。仓库里**没有**签名密钥，也没有 keystore。

## 从源码构建

需要 Android SDK（compile SDK 30）和本机 JDK。在项目根目录创建 `local.properties`，写入本机 SDK 路径，例如：

```properties
sdk.dir=/path/to/android-sdk
```

不要把 `local.properties`、keystore、`*.jks`、`*.keystore` 或签名密码提交进仓库。

```bash
./gradlew assembleDebug
```

生成的调试 APK 位于 `app/build/outputs/apk/`。

## 许可证

本仓库目前**尚未选定许可证**，因此没有 `LICENSE` 文件。

公开仓库可以被查看和下载。下载源码或 APK **并不**授予复制、修改、再分发、再利用或商业化这些代码的权利。在另行选定并声明许可证之前，保留所有权利。
