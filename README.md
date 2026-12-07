# NoFlagSecure · 解除应用截屏限制（一加 Ace 5 至尊版 / ColorOS 16 / KernelSU）

> 目标设备：一加 Ace 5 至尊版（Dimensity 9400+），ColorOS 16（Android 16），系统版本 16.0.10.500，已 root（KernelSU）。

## 0. 先说清楚一个技术事实

**KernelSU 本身只是「模块加载器」，它不具备 hook framework 的能力。**
应用禁止截屏靠的是窗口标志 `WindowManager.LayoutParams.FLAG_SECURE (0x2000)`：
窗口一旦带上这个标志，`system_server` 会给对应的 `SurfaceControl` 打上 secure 标记，
SurfaceFlinger 在截图/录屏合成时就会把该图层涂黑。要解除它，**必须往 `system_server`
或应用进程里注入 hook**——这是 Zygisk / Xposed 框架做的事，不是 KernelSU 做的事。

所以本工程按业界唯一可行的两条路组织，并优先给你能立刻跑通的那条：

| 方案 | 组成 | 是否需要 LSPosed | 状态 |
|---|---|---|---|
| **A（推荐）** | 本仓库 `xposed/` → APK，`ksu/` → KernelSU 刷入包 | 需要 | ✅ 已完整实现，可直接构建使用 |
| B | 纯 Zygisk 原生模块（自己实现 ART hook） | 不需要 | ⚠️ 需要真机调试，风险高，本仓库未包含 |

方案 A 里，**KernelSU 刷入包负责把模块自动装进手机**（开机由 root 执行 `pm install`），
hook 能力由 LSPosed 提供。这也是所有「解除截屏限制」模块的现实做法：
`KernelSU → Zygisk Next → LSPosed → 模块`。

如果你确实要「完全不装 LSPosed」的纯 Zygisk 版本，见文末第 8 节。

---

## 1. 它做了什么（原理）

模块里有 5 层 hook，任何一层生效就能截图：

**system_server 侧（作用域选「系统框架」，全局生效）**

1. `android.view.SurfaceControl$Builder#setSecure(boolean)` → 强制 `false`
2. `android.view.SurfaceControl$Transaction#setSecure(...)` → 强制 `false`
3. `com.android.server.wm.WindowState` 构造函数 + `setWindowAttributes` → 清掉 `mAttrs.flags` 的 `FLAG_SECURE`
4. `com.android.server.wm.WindowManagerService#addWindow / relayoutWindow` → 清掉传入的 `LayoutParams.flags`

**应用进程侧（作用域勾选目标应用时生效，用于兜底）**

5. `Window#setFlags / addFlags / getAttributes`、`WindowManagerGlobal#addView / updateViewLayout`、
   `ViewRootImpl#setView`、`SurfaceView#setSecure` → 清掉 `FLAG_SECURE`

所有 hook 都用 `try/catch` 包裹、按方法名匹配（不写死参数签名），所以 ColorOS 16
改了内部方法签名也不会崩，最坏情况是某个 hook 不生效。

---

## 2. 前置条件（缺一不可）

1. **KernelSU**（或 KernelSU Next）已正常工作，能刷模块。
2. **Zygisk 环境**：
   - KernelSU Next：管理器里打开「内置 Zygisk」；
   - 普通 KernelSU：刷入 [Zygisk Next](https://github.com/Dr-TSNG/ZygiskNext) 模块并重启。
3. **LSPosed**：必须用**仍在维护、支持 Android 15/16 的构建**
   （官方 1.9.3 只支持到 Android 14，Android 16 请用 JingMatrix/LSPosed 分支等
   仍在更新的 release）。装完在 LSPosed 管理器里确认状态为「已激活」。
4. 关闭对目标应用的「隐藏/拒绝列表」误伤（Zygisk Next 的 DenyList 若把目标应用加进去，
   LSPosed 就不会往该进程注入）。

---

## 3. 构建（不用装 Android SDK，用 GitHub Actions 云端编译）

本机不需要任何环境，全程网页操作：

1. 把本仓库 `no-flag-secure/` 整个目录上传到你自己的 GitHub 仓库（新建一个仓库即可）。
2. 打开仓库的 **Actions** 页 → 左侧 `build-noflagsecure` → 右侧 **Run workflow**。
3. 等约 3–5 分钟，两个 job 都变绿后，进入这次运行页面底部 **Artifacts** 下载：
   - `NoFlagSecure-APK` → 解压得到 `app-release.apk`（LSPosed 模块本体，**可以拿它直接安装，不刷 zip 也能用**）
   - `NoFlagSecure-KSU` → 解压后得到 `NoFlagSecure-ksu-v1.1.0.zip`（**这才是刷入包**）
4. 想最快见效：跳过刷 zip，直接用方式 2 装 `app-release.apk` 即可。

> 如果你有本地 Android 环境，也可以：
> `cd xposed && gradle :app:assembleRelease`，然后 `bash ksu/build.sh`（需要 bash + python3）。
> `build.sh` 打完包会自动校验 zip 结构，校验不过直接报错，不会产出刷不进去的包。

---

## 4. 安装（两种方式，任选其一）

### 方式 1：刷 KernelSU 模块（推荐，符合你的使用习惯）

> ⚠️ **刷入前必看**：请刷 `NoFlagSecure-ksu-v1.1.0.zip`（几十 KB，根目录能看到 `module.prop`）。
> **不要**刷 `NoFlagSecure-...-src.zip`（那是源码），也不要把 GitHub Actions 下载到的
> 外层 zip 直接刷 —— 外层只是打包壳，里面还套着一层。
> 刷错会报 `- Error: specified file not found in archive`。

1. 把 `NoFlagSecure-ksu-v1.1.0.zip` 传到手机。
2. 先自检包结构（可选，很省事）：用 MT 管理器 / ZArchiver 打开 zip，
   **根目录**应直接看到 `module.prop`、`customize.sh`、`service.sh`、`NoFlagSecure.apk` 四个文件。
   如果只看到一个文件夹，说明多套了一层，把它解出来再刷。
3. KernelSU 管理器 → 模块 → **从本地安装** → 选这个 zip → 重启。
3. 重启后等约 1 分钟，模块的 `service.sh` 会用 root 自动 `pm install` 装好 APK
   （不需要 overlayfs metamodule）。验证：桌面/应用列表里出现「NoFlagSecure 解除截屏限制」，
   或 `adb shell pm list packages | findstr noflagsecure`。
4. 打开 **LSPosed** → 模块 → 找到 **NoFlagSecure 解除截屏限制** → 启用。

> 如果第 3 步没自动装上（个别 ROM 限制 root 调用 pm），直接用方式 2 手动装 APK 即可，
> 模块的其它功能不受影响。

### 方式 2：直接装 APK

1. `adb install -r app-release.apk`，或把 APK 传到手机点击安装。
2. 打开 LSPosed → 模块 → 启用 NoFlagSecure。

### 启用作用域（关键一步）

LSPosed 里点进 NoFlagSecure → **作用域**：

- 勾选 **系统框架**（`android`）→ 全局解除，最省事，推荐；
- 如果只想对个别应用解除，改成只勾选这些应用（例如微信、某银行 App）。

勾完 **强制停止目标应用**（或重启手机），再试截图。

---

## 5. 验证

1. 桌面上应能看到 **NoFlagSecure 解除截屏限制** 图标，点开是一个状态说明页
   （能看到说明页 = APK 装好了）。
2. 打开一个原本禁止截屏的页面（比如某银行 App 的转账页），按音量下+电源截图：
   能看到画面 = 成功（之前是黑图或提示「无法截屏」）。
2. 看日志确认 hook 装上了：
   - LSPosed 管理器 → 日志，搜索 `NoFlagSecure`，应看到
     `framework hooks installed`（系统框架）或对应应用的报错信息。
   - 或 `adb logcat -s LSPosed-Bridge | findstr NoFlagSecure`。
3. 想确认某窗口的 secure 位已清：`adb shell dumpsys window windows | findstr /i "Window{"`
   对比 hook 前后的 `fl=` 值，`0x2000` 应消失。

---

## 6. 排错

| 现象 | 原因 / 处理 |
|---|---|
| 刷入报 `- Error: specified file not found in archive` | 刷错包了：刷的是源码包，或 GitHub Actions 下载的外层 zip，或压缩时多套了一层目录。必须刷**根目录直接有 `module.prop`** 的那个 `NoFlagSecure-ksu-v1.1.0.zip`。本仓库的 `ksu/build.sh` 打包后会自动校验这一点 |
| LSPosed 里看不到模块 | APK 没装成功。执行 `adb shell pm list packages \| findstr noflagsecure` 确认；没有就用方式 2 手动 `adb install -r app-release.apk` |
| 模块显示「已启用」但截图还是黑 | 作用域没勾「系统框架」，或勾了但没强制停止应用；也可能是 Zygisk Next 的 DenyList 排除了该应用 |
| 只有部分应用有效 | 该应用走了 SurfaceView/硬件 DRM 路径，或自身有截图检测（这类需要额外处理，见第 7 节） |
| 系统框架勾选后开机异常 | 立刻进 LSPosed 关掉模块，或 `adb shell su -c "touch /data/adb/modules/noflagsecure/disable"` 后重启 |
| 日志里 `hookAllMethods ... failed` | 该 ROM 改了内部方法名，属正常降级，其他 hook 仍生效 |

---

## 7. 已知边界（重要，避免误判「模块没用」）

以下情况**即使清掉 FLAG_SECURE 也可能无效或体验受限**，属于系统/硬件层限制，不是模块 bug：

- **DRM 视频**（Netflix、部分视频 App）：由 Widevine L1 硬件安全通路保护，截图必然是黑屏。
- **部分银行/支付 App**：除了 `FLAG_SECURE`，还会检测 root、Zygisk、LSPosed、
  截图行为本身，可能直接拒绝运行。解除截屏限制会放大这类风险，**请自行评估**。
- **投屏 / HDMI**：secure 图层在外部显示上受 HDCP 保护，与本模块无关。
- **一加/OPPO 的系统级「隐私保护」**：某些界面（如密码输入）截图黑屏是系统 UI 层行为，
  不在本模块覆盖范围内。

> 安全提醒：解除截屏限制意味着这些应用的画面可被任意截取/录屏，
> 在公共场合或录屏共享时注意隐私与账号安全。

---

## 8. 如果你坚持「不装 LSPosed」的纯 Zygisk 方案

技术上是可行的，但要自己写 ART hook（LSPlant + Dobby + 符号解析），并且：

- 需要在真机上反复调（不同 ART 版本入口点、内联优化、hidden API 策略都不同）；
- 一旦注入代码在 `postAppSpecialize` 崩溃，**所有应用进程都会崩**，
  只能靠 `adb shell su -c "touch /data/adb/modules/<id>/disable"` 抢救；
- 相比 LSPosed 方案没有任何功能收益，只是少装一个 App。

本仓库没有放这份未验证的原生代码——把可能让手机变砖的代码当成品交付是不负责任的。
需要的话可以再开一轮，我按 LSPlant（支持 Android 5.0–17）+ Zygisk API v5 给你一份
可编译的工程，代价是你得配合 `logcat` 一起调。

---

## 9. 目录结构

```
no-flag-secure/
├── .github/workflows/build.yml   # 云端一键构建（APK + KSU zip）
├── xposed/                       # LSPosed 模块工程（Gradle）
│   ├── settings.gradle.kts
│   ├── build.gradle.kts
│   ├── gradle.properties
│   └── app/
│       ├── build.gradle.kts
│       └── src/main/
│           ├── AndroidManifest.xml
│           ├── assets/xposed_init
│           ├── java/io/github/noflagsecure/MainHook.java   ← 全部 hook 逻辑
│           └── res/values/{strings,arrays}.xml
└── ksu/
    ├── build.sh                  # 把 APK 打成 KernelSU zip（调用 pack.py）
    ├── pack.py                   # 打包 + 结构校验（防"多套一层/./ 前缀"）
    └── module/                   # 刷入包内容
        ├── module.prop
        ├── customize.sh
        ├── service.sh            # 开机自动 pm install（带 .installed 标记）
        └── uninstall.sh
```

> 刷入后的完整包结构：`module.prop`、`customize.sh`、`service.sh`、`uninstall.sh`、
> `NoFlagSecure.apk`（APK 由 `ksu/build.sh` 在构建时放进去）。

## 10. 卸载 / 回滚

- 刷入包安装的：KernelSU 管理器里删除 `noflagsecure` 模块 → 重启；
  再在 LSPosed 里关掉模块（或系统设置里卸载 `NoFlagSecure`）。
- 直接装 APK 的：LSPosed 里停用模块 → 卸载 App。
- 应急（开不了机 / 系统框架出问题）：
  `adb shell su -c "touch /data/adb/modules/noflagsecure/disable"` 后重启；
  或进 Recovery 删除 `/data/adb/modules/noflagsecure`。
