# Adb Link

基于 LSPosed 的 ADB 无线调试管理 App（Android 17 / SDK 37 实测）。

- 不改 `/data/misc/adb/adb_keys` 文件，密钥操作走系统自己的 `AdbDebuggingManager` / `AdbKeyStore`
- 接管系统「无线调试」：开关、配对码、配对端口、密钥、端口都在 App 里管，不重启 adbd、不断当前连接
- 兼容 TCP 端口模式：不依赖 Wi-Fi，适合只有移动数据 / VPN 隧道时使用；切换时重启一次 adbd
- 开机自动打开开发者选项、USB 调试、无线调试（TCP 模式下自动打开 TCP 监听）
- 自动识别 Wi-Fi / 移动网络 / VPN / USB / 本机地址，按当前端口生成 `adb connect` 命令
- IPv6 精简：默认每个网卡只显示 IPv4；没有 IPv4 时显示一个缩写的 IPv6，复制仍是完整地址；可在设置里打开「显示 IPv6 地址」
- 公钥可从文件导入（系统文件选择器选 `adbkey.pub`）或手动粘贴
- 两套 UI：Miuix 与 Material 3 Expressive，可在设置里即时切换；主题、配色管线、启动页、卡片、偏好设置行、底栏与设置页样式取自 [SukiSU-Nova](https://github.com/SukiSU-Nova/SukiSU-Nova)
- Material 底栏有两种样式：胶囊底栏 / 液态玻璃底栏（移植自 SukiSU-Nova 的 FloatingBottomBar）；四个页面支持点击底栏或左右滑动切换

## 目录结构

```
AdbLink/
├── app/
│   ├── libs/api-82.jar                 # Xposed API（compileOnly）
│   └── src/main/
│       ├── assets/xposed_init          # LSPosed 入口类
│       └── java/
│           ├── dev/adbp/console/
│           │   ├── MainActivity.kt     # 外壳 + 两套底栏
│           │   ├── AdbViewModel.kt     # 界面状态与操作
│           │   ├── data/               # AppPrefs / KeyUtil / NetInfo / AdbBridge
│           │   ├── ui/
│           │   │   ├── NovaCommon.kt           # 共享状态、地址显示、文件选择
│           │   │   ├── NovaMiuixScreens.kt     # 四个 Miuix 页面
│           │   │   ├── NovaMaterialScreens.kt  # 四个 Material 页面
│           │   │   └── Screens.kt              # 按界面风格分发
│           │   └── xposed/AdbHook.kt   # 运行在 system_server 的 hook
│           └── com/sukisu/nova/ui/     # 来自 SukiSU-Nova 的主题/组件源码
├── NOTICE / LICENSE                    # GPL-3.0 与来源说明
└── settings.gradle.kts
```

## 构建

需要 JDK 21 和 Android SDK（`compileSdk = 37`），使用仓库自带的 Gradle wrapper 9.7.1。先把环境变量改成你电脑上的实际路径（Windows 示例）：

```powershell
$env:JAVA_HOME = 'C:\path\to\jdk21'
$env:ANDROID_HOME = 'C:\path\to\android-sdk'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
cd AdbLink
.\gradlew.bat :app:assembleDebug
```

Linux / macOS 把 `.\gradlew.bat` 换成 `./gradlew`。调试包产物：`app/build/outputs/apk/debug/app-debug.apk`。

发布版（R8 压缩 + 资源裁剪 + 正式签名）：

```powershell
.\gradlew.bat :app:assembleRelease
```

产物：`app/build/outputs/apk/release/app-release.apk`（约 3.5 MB）。发布签名需要工程根目录的 `keystore.properties` 指向自己的 keystore，文件里写 `storeFile` / `storePassword` / `keyAlias` / `keyPassword`；这两个签名文件和 keystore 不要提交到仓库。发布版和调试版签名不同，不能互相覆盖安装。图标是 `res/drawable/ic_*.xml` 本地矢量资源；`app/proguard-rules.pro` 保留 `AdbHook` 和 `AdbViewModel` 的反射入口。

## 安装与启用

1. `adb install -r app/build/outputs/apk/debug/app-debug.apk`
2. 打开 LSPosed 管理器（包名 `org.lsposed.manager`）→ 模块 → **Adb Link**，启用模块，作用域只勾 **系统框架（system）**；不要勾 “Android 系统（android）”。模块是旧式 Xposed 模块，LSPosed 会把 `xposedscope` 里的 `android` / `system` 互换，所以 `arrays.xml` 里声明的是 `android`，管理器中的推荐作用域才是「系统框架（system）」。启用时会默认勾上，装完仍建议看一眼
3. 重启手机
4. 打开 Adb Link，第一次会弹 KernelSU / SukiSU 的 root 授权，点允许
5. 状态页显示「无线调试运行中」且标签里有「LSPosed」即完成

## 使用

- **状态**：无线调试 / USB 调试 / 开发者选项开关；连接地址按 Wi-Fi、移动网络、VPN、USB、本机分类，IPv4 优先；点地址行或右侧图标复制完整 `adb connect ...`
- **激活检测**：Root（真跑 `id -u`）与 LSPosed 系统框架 Hook（命令回执）都正常才算已激活；缺任意一个时状态页显示「未激活（缺少 … 权限）」，底栏只剩「状态」「设置」，依赖权限的开关和设置项全部禁用。Wi-Fi 名称每次刷新直接读系统当前 Wi-Fi，前台每 1.5 秒心跳刷新
- **密钥**：顶部或卡片里选「从文件导入公钥」打开系统文件选择器选 `adbkey.pub`，或「粘贴公钥」手动粘贴整行；格式校验（2048 位 RSA、524 字节、ADB 头 0x40 00 00 00）与 MD5 指纹去重；写入后新电脑直接连接就是已授权。「备份密钥」会合并密钥页全部条目（信任名单 + 系统密钥库）并按指纹去重导出
- **配对**：点「开始配对」后按钮显示加载动画，等待配对码时显示扩散圆圈动画，配对码出现时淡入；App 显示 6 位码、配对端口和 `adb pair IP:端口`；配对成功系统自己保存公钥。TCP 兼容模式下配对入口关闭，提示切回无线调试
- **设置**：
  - 界面组件：Miuix / Material 3 立即切换
  - 底栏样式（仅 Material 3 时显示）：胶囊底栏 / 液态玻璃底栏，立即切换
  - 主题模式、调色板样式、颜色规格、种子颜色（SukiSU-Nova 同一套配色管线）
  - 连接模式：接管系统无线调试 / 兼容 TCP 端口；TCP 模式下可改端口（1024–65535）
  - 移动网络自动切换 TCP（默认开启，仅 App 在前台时生效）：没有 Wi-Fi 且在用移动网络时自动切到兼容 TCP 端口；连上 Wi-Fi 后自动切回接管系统无线调试。每次切换会重启 adbd，当前 adb 连接会断开
  - 显示 IPv6 地址开关
  - 开机自启开发者模式 / USB 调试 / 无线调试：开关打开则开机写 1，关闭则开机明确写 0；无线自启在 Wi-Fi 还没连上时，开着「自动信任当前 Wi-Fi」会最多重试约 60 秒
  - 自动信任当前 Wi-Fi
- **TCP 兼容模式**说明：切换时 App 用 root shell 写 `adb_enabled=1` / `adb_wifi_enabled=0`、清掉 `persist.adb.tls_server.enable`、写入 `service.adb.tcp.port` 与 `persist.adb.tcp.port` 并 `ctl.restart adbd`，再通知 hook 做端口监听检查和状态回写。之所以放在 App 的 root shell 里，是因为 system_server 域在 AOSP SELinux 下一般没有写 `service.adb.tcp.port`（`shell_prop`）的权限。切换瞬间当前 adb 连接会断，电脑（或手机上的 adb 客户端）用新端口 `adb connect IP:端口` 连接。TCP 模式下 App 会自动保持 USB 调试开启（adbd 需要「启用来源」），无线调试与 USB 调试开关在页面里禁用。5.5 秒内端口仍未监听会自动回退到系统无线调试并提示
- **TCP 模式开机恢复**：TCP 模式下 App 会在 `/data/adb/post-fs-data.d/adblink_mode.sh` 写一个开机脚本（KernelSU / Magisk 通用），开机时重新写 `service.adb.tcp.port` 等属性；切回无线模式时 App 会删掉这个脚本

## 实现原理

App 与 system_server 的 hook 通过 `Settings.Global` 下的四个自定义键通信（值统一 `base64(JSON)`）：

| 键 | 方向 | 内容 |
| --- | --- | --- |
| `adb_link_config` | App → hook | `autoBootDev` / `autoBootUsb` / `autoBootWifi` / `autoTrustWifi` / `autoSwitchTcp` / `mode` / `tcpPort` / 信任公钥指纹名单 |
| `adb_link_cmd` | App → hook | 带自增 id 的命令：`set_wifi` / `set_usb` / `set_dev` / `set_mode` / `add_key` / `remove_key` / `pair_start` / `pair_stop` / `refresh` |
| `adb_link_state` | hook → App | 开关、无线端口、模式 / TCP 端口 / TCP 是否监听、主机名、Wi-Fi 信息、已配对设备、配对码与配对端口 |
| `adb_link_result` | hook → App | 命令执行结果（用于提示） |

运行的 hook（`AdbHook.kt`）：

- `AdbService.systemReady()`：读取配置里的 `mode`；TCP 模式设置 `service.adb.tcp.port` / `persist.adb.tcp.port` 并关闭 TLS，无线模式清掉 TCP 属性；自启三项在 `systemReady` 之后和 `bootCompleted` 时按配置写入，开机后 120 秒内由守护任务每 1.5 秒检查一次，被系统改回 0 就补写
- `AdbService.bootCompleted()`：TCP 模式安排端口监听检查（2.5s 未监听重启 adbd 一次，5.5s 仍未监听回退无线模式）
- `AdbDebuggingManager$AdbDebuggingHandler.verifyWifiNetwork()`：`autoTrustWifi=true` 时把当前 Wi-Fi 的 BSSID/SSID 加进系统可信列表并返回 true
- 状态推送每次直接读系统当前 Wi-Fi 的 SSID/BSSID（读不到才退回 ADB 管理器缓存信息），所以 App 前台心跳刷新时 Wi-Fi 名称会实时更新
- App 侧激活检测：真跑 `id -u` 验证 Root，用命令 id 回执验证 LSPosed hook；二者缺一不可，未激活时底栏仅保留「状态」「设置」
- `AdbDebuggingManager$AdbDebuggingHandler.handleMessage()` / `updateUIPairCode()`：捕获配对码、配对端口、配对结果、连接状态；处理 “PK” 时若公钥指纹在信任名单里直接 `allowDebugging(true, key)` 跳过弹窗
- App 侧 `applyMode()`（root shell）+ hook 命令 `set_mode`：App 负责写 TCP/Wi-Fi 属性和重启 adbd（`rootApplied=true`），hook 负责设置开关、安排端口检查与回退；无线模式下 App 只清 TCP 属性、开 `persist.adb.tls_server.enable`、`adb_wifi_enabled=1`
- 移动网络自动切换 TCP（仅 App 在前台时生效）：没有 Wi-Fi 且在用移动网络时自动切到 TCP 模式，连上 Wi-Fi 后自动切回无线调试；切换复用 App 的 root shell `applyMode()`
- `post-fs-data.d/adblink_mode.sh`：TCP 模式开机脚本，root 权限重新写 `service.adb.tcp.port` / `persist.adb.tcp.port`，让重启后 TCP 监听能自动恢复

密钥操作：添加时先合并 `adb_keys` 里已有但内存密钥库不认识的公钥，再调原生 `AdbKeyStore.setLastConnectionTime` + `persistKeyStore`；删除时合并后调系统 `unpairDevice(指纹)`。属主与 SELinux 标签由 system_server 自己写。

## 旧模块三个痛点的对应修复

1. **密钥一直未授权**：旧模块直接往 `adb_keys` 文件追加、改成 `root:shell`，不更新 `adb_temp_keys.xml`，也不通知 adbd。新方案全部走系统的 `AdbKeyStore` / `AdbDebuggingManager`，由系统进程落盘并通知 adbd。
2. **配对总失败**：旧模块自己写属性并 `ctl.restart adbd` 抢 TLS 端口、退出配对时又立刻关无线调试重启 adbd。新方案调用系统 `enablePairingByPairingCode()`，配对码/端口来自系统的配对线程，配对结束不关无线调试、不重启 adbd。
3. **开关慢**：旧模块每次点击都起 `sh` 跑 `adbp`，内部几十个 fork、同步 iptables、前端再不断轮询 `quick`。新方案一次点击只是一次 `settings put` + 系统观察者内部消息；实测从写入命令到 `adb_enabled` 改变约 200ms（含 PC 侧 adb shell 往返）。

## 实测记录（Android 17 / LSPosed）

- 重启后 `adb_link_state` 显示 `hook=true`、`usbEnabled=true`、`wifiEnabled=true`、`devSettings=true`、`wifiActive=true`、`tlsPort` 非 0，三项 settings 均为 1
- 新电脑公钥通过 `add_key` 写入后，换用该密钥的 adb 客户端直接 `adb connect` 成功，无需配对、adbd 未重启
- `remove_key` 后已有授权不受影响
- `pair_start` 后状态里拿到 6 位码和配对端口，电脑执行 `adb pair` 返回 `Successfully paired`

## 卸载与清理

- 卸载 App 前先在 LSPosed 里停用模块并重启，即可停止所有 hook；TCP 模式下还要手动删掉 `/data/adb/post-fs-data.d/adblink_mode.sh`（无线模式下 App 会自动删）
- 自定义 Settings 键可用 `settings delete global adb_link_config` 等清掉（不影响系统功能）

## 已知限制

- hook 的类名/签名按 Android 17（SDK 37）的 `services.jar` 反编译结果编写，带包名判断与 try/catch；换其它 Android 版本前需要重新核对
- 无线调试本身要求手机连着 Wi-Fi 且该网络在系统可信列表里；没有 Wi-Fi 时请用兼容 TCP 模式
- 兼容 TCP 模式切换会重启 adbd 一次，当前连接会断；移动网络 / VPN 场景需要一条能到达手机的路径（例如 Tailscale 等隧道）
- 对从未授权的新电脑公钥，Android 17 的无线调试 TLS 端口在 PK 阶段之前就断开连接，所以通过「密钥」页添加公钥或走配对码；PK 自动授权 hook 作为兜底保留

## 许可

本项目 GPL-3.0。主题、启动页与界面组件改编自 SukiSU-Nova（GPL-3.0），见 `NOTICE`。
