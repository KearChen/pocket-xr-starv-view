<p align="center">
  <img src="docs/brand/pocket-xr-logo-512.png" width="128" alt="Pocket XR icon">
</p>

<h1 align="center">Pocket XR</h1>

<p align="center">
  <b>A spatial desktop for AR glasses, run from your Android phone.</b><br>
  Free, open source, no ads, no accounts.
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=com.hayeco.flipspaces"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" width="220" alt="Get it on Google Play"></a><br>
  or download the APK from <a href="https://github.com/pocket-xr/pocket-xr/releases/latest">GitHub Releases</a>
</p>

<p align="center">
  <a href="https://github.com/pocket-xr/pocket-xr/releases/latest"><img src="https://img.shields.io/github/v/release/pocket-xr/pocket-xr?label=download&color=5A93FF" alt="Latest release"></a>
  <a href="https://github.com/pocket-xr/pocket-xr/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/pocket-xr/pocket-xr/ci.yml?branch=main&label=build" alt="Build status"></a>
  <img src="https://img.shields.io/badge/Android-11%2B-3DDC84?logo=android&logoColor=white" alt="Android 11+">
  <a href="LICENSE"><img src="https://img.shields.io/badge/licence-GPL--3.0-blue" alt="GPL-3.0"></a>
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=com.hayeco.flipspaces"><b>Google Play</b></a> ·
  <a href="https://github.com/pocket-xr/pocket-xr/releases/latest"><b>Download the APK</b></a> ·
  <a href="https://youtu.be/H8dBKm-I6zw"><b>Watch the demo</b></a> ·
  <a href="#setup">Setup</a> ·
  <a href="#supported-glasses-and-phones">Glasses and phones</a> ·
  <a href="https://github.com/pocket-xr/pocket-xr/discussions">Discussions</a> ·
  <a href="https://github.com/pocket-xr/pocket-xr/issues/11">Roadmap</a>
</p>

<p align="center"><img src="docs/media/demo.gif" width="720" alt="Pocket XR on XREAL glasses: windows all around you, looking around, opening an app, moving and resizing a window, and the Control Center"></p>

<p align="center"><a href="https://youtu.be/H8dBKm-I6zw">▶ Watch the full demo video (46 s)</a></p>

> [!IMPORTANT]
> **本仓库是 [KearChen/pocket-xr-starv-view](https://github.com/KearChen/pocket-xr-starv-view)（非官方 fork）**：在 Pocket XR 1.9.3 基础上，移植了星纪魅族 **StarV View** AR 眼镜的 3DoF 头部追踪支持（移植自 [fuyuhuan/meizu-starv-view](https://github.com/fuyuhuan/meizu-starv-view)）。其余功能与原版一致，上游项目见 [pocket-xr/pocket-xr](https://github.com/pocket-xr/pocket-xr)。详见下方 [星纪魅族 StarV View 适配](#星纪魅族-starv-view-适配本-fork-新增)。

Pocket XR turns a phone and a pair of AR glasses into a multi-window workspace. It started on XREAL glasses, and
thanks to community testers it now runs on more XREAL models, on VITURE glasses and, experimentally, on RayNeo
glasses. Your apps float around you as windows you can move, resize, curve and push back. Head tracking keeps them in
place as you look around, and the phone becomes a trackpad, a Spatial Mouse you point, or you use your hands. On the
XREAL Aura's puck (Android XR) it opens your computers' screens as windows and runs PC VR.

> [!NOTE]
> Pocket XR is a community project. It is not made by or affiliated with XREAL, VITURE, RayNeo or Meizu. Thanks to XREAL for
> approving its release.

## 星纪魅族 StarV View 适配（本 fork 新增）

本仓库在 Pocket XR 1.9.3 的基础上，移植了 [fuyuhuan/meizu-starv-view](https://github.com/fuyuhuan/meizu-starv-view) 对 **星纪魅族 StarV View** AR 眼镜（USB `2A45:2050`，型号 XGG010C）的 3DoF 头部追踪支持：

- 通过 USB HID 接口 3（控制 / ACK）与接口 4（六轴 IMU，本 fork 实测约 240 Hz）读取数据，支持多窗口空间悬停与手机触控板 / 飞鼠操控；
- 自动识别 `StarV View` 型号（默认轴向 `XRIGHT_ZUP_YFRONT`，FOV 50°），3840×1080 按左右分屏 3D 处理；
- 首次连接自动学习静态陀螺仪零偏，之后每次连接无需重新标定。

### 使用步骤

1. 按上方 [Setup](#setup) 完成 Pocket XR 的 helper 设置（首次需要无线调试配对）。
2. 安装本仓库 [Releases](https://github.com/KearChen/pocket-xr-starv-view/releases) 里的 APK，或自行编译：
   `gradle :app:assembleDebug`（需要 JDK 17+、Android SDK Platform 37、NDK 27.0.12077973、CMake 3.22.1）。
3. 用全功能 Type-C 线连接 StarV View；手机弹出 USB 设备访问提示时勾选默认并点 **允许**。
4. **首次静态零偏校准（只需一次）**：进入空间桌面后，把 StarV View 平放在稳固的桌面上静置 5–10 秒，待其自动学完静态陀螺仪零偏并永久保存后即可戴上使用；此后每次连接无需重复。

> 说明：该适配由原作者在一加 12 手机上实测通过；本 fork 完成了源码移植、编译与单元测试验证，并在 **小米 25098PN5AC（Android 17）+ StarV View（XGG010C）** 真机上实测通过：USB HID 接口 3/4 的 IMU 实测约 240 Hz，身体锚定 3DoF 下多窗口稳定悬停（见下方[实机截图](#实机截图)）。

### 实机截图

以下截图通过 `scrcpy --display-id=2` 直接抓取 StarV View（XGG010C，1920×1080）眼镜显示屏画面，测试机为小米 25098PN5AC（Android 17）：

<table>
  <tr>
    <td><img src="docs/media/starv-view/01-dual-windows.png" width="420" alt="左右并排的两个虚拟窗口：酷安与 36氪"></td>
    <td><img src="docs/media/starv-view/02-three-windows.png" width="420" alt="三个虚拟窗口：酷安、36氪与知乎"></td>
  </tr>
  <tr>
    <td align="center">左右并排的双窗口（酷安 + 36氪），3DoF 下窗口固定在空间中</td>
    <td align="center">三窗口同时悬停</td>
  </tr>
  <tr>
    <td><img src="docs/media/starv-view/03-app-drawer.png" width="420" alt="眼镜里的应用抽屉"></td>
    <td><img src="docs/media/starv-view/04-launcher.png" width="420" alt="空间启动器主屏"></td>
  </tr>
  <tr>
    <td align="center">眼镜里的安卓应用抽屉</td>
    <td align="center">空间启动器主屏（时间、快捷应用、控制面板入口）</td>
  </tr>
  <tr>
    <td colspan="2" align="center"><img src="docs/media/starv-view/05-control-center-3dof.png" width="640" alt="控制中心：头部追踪 身体锚定 3DoF 已选中"></td>
  </tr>
  <tr>
    <td colspan="2" align="center">控制中心：头部追踪已选中「身体锚定 3DoF」，支持窗口吸附与 2 个窗口的排列（左右并排 / 主窗口+侧边 / 上下堆叠 / 扇形 / 整体调整）</td>
  </tr>
</table>

### 外接屏 120 Hz（小米 / MIUI 被锁 60 Hz 的解法）

StarV View 支持 1920×1080 @ 60 / 90 / 120 Hz，但在小米 MIUI / HyperOS 上 Pocket XR 请求 120 Hz 被系统拒绝，眼镜屏固定跑 60 Hz：

- `dumpsys display` 中 Display 2 的投票是 `PRIORITY_MIUI_REFRESH_RATE -> mMinRefreshRate=0.0, mMaxRefreshRate=60.0`，App 的 `preferredDisplayModeId=120` 请求进不去（`DisplayModeDirectorImpl: Invalid displayId: 2, only 0 and 1 are supported`）；
- 原因在 `miui-services.jar` 的 `com.android.server.display.mode.DisplayModeDirectorImpl#getMiuiRefreshRateRange()`：
  `if (!mBspSupportExtraDisplayHigRefreshRate && mExternalDisplayActuallyEnabled) return (0, 60)`；
  其中 `mBspSupportExtraDisplayHigRefreshRate` 取自系统属性 `vendor.display.support_builtin_high_fps_when_pluggable_connected`（小米默认 `0`）；
- 该属性为 `1` 时改走 `shouldConvertRefreshForDpHigh()`，上限取 `Settings.Secure` 的 `miui_refresh_rate`（小米默认 120），外接屏即可跑满 120 Hz。

**前提**：手机已 root（本 fork 在小米 25098PN5AC + KernelSU Next 上验证通过）。`miui_refresh_rate` 保持 120（默认即是），`external_display_connected=1` 由系统在插上眼镜后自动写入。

1. 设置属性（临时，重启失效）：

   ```bash
   adb shell su -c 'resetprop -n vendor.display.support_builtin_high_fps_when_pluggable_connected 1'
   ```

2. 该属性在 `DisplayModeDirectorImpl` 构造时只读一次，需要重启一次 system_server 让策略重新读取：

   ```bash
   adb shell su -c 'setprop ctl.restart zygote'
   ```

   等 30–40 秒系统恢复后，重新打开 Pocket XR 的「打开空间」。

3. 开机持久化（KernelSU 模块）：把 [`tools/ksu-module/starv_high_refresh/`](tools/ksu-module/starv_high_refresh) 复制到
   `/data/adb/modules/starv_high_refresh/` 并重启即可（`post-fs-data.sh` 开机时自动 `resetprop -n ... 1`）：

   ```bash
   adb push tools/ksu-module/starv_high_refresh /data/local/tmp/
   adb shell su -c 'cp -r /data/local/tmp/starv_high_refresh /data/adb/modules/ && chown -R root:root /data/adb/modules/starv_high_refresh && chmod 755 /data/adb/modules/starv_high_refresh/post-fs-data.sh'
   ```

**验证**（眼镜 displayId 通常为 2，可用 `adb shell cmd display get-displays -i` 确认）：

```bash
adb shell cmd display get-active-mode 2                   # 期望 Refresh Rate: 120.00 Hz
adb shell dumpsys SurfaceFlinger --latency 4626964374213960981 | head -1   # 8333333 ns = 8.33 ms/帧
adb shell logcat -d -s FlipSpaces/Space | grep -E 'perf:|frame clock'      # perf: 120 fps，locked period 8.31 ms
```

**回滚**：

```bash
adb shell su -c 'rm -rf /data/adb/modules/starv_high_refresh; resetprop -n vendor.display.support_builtin_high_fps_when_pluggable_connected 0'
# 重启后恢复默认 60 Hz
```

## Supported glasses and phones

This list only says what someone has actually seen working. Thanks to everyone who tested and posted.

### Glasses

**Tested by Mike**

| Glasses | Head tracking | Hand tracking | Notes |
| --- | --- | --- | --- |
| XREAL Aura | Yes | Yes, through its camera, on firmware 16.1.03 and older (see below) | The glasses Pocket XR was built on. |
| XREAL Aura's puck (Android XR) | The puck's own | Yes, the puck's own | PC screens as windows (1.6.48) and PC VR with your hands as controllers (1.6.56). |
| XREAL One | Yes | With the XREAL Eye, since 1.6.72 (see below) | Use **Follow mode** with **Stabilizer off** ([Setup](#set-up-your-glasses)). |

**Confirmed by community testers**

| Glasses | Tested by | Head tracking | Notes |
| --- | --- | --- | --- |
| XREAL One Pro | @thejoeba (Retroid Pocket Nova, Galaxy S24+), @Tayohka (Galaxy Z Flip 7) | Yes | Follow mode, Stabilizer off. thejoeba: "this has become my primary xr app". |
| XREAL One Pro+ | @gegonut (Galaxy Z Fold 6) | Yes | Windows sat below the view after a recenter until recenter learned to follow head tilt. Retested: "this works great now" ([Discussion #81](https://github.com/pocket-xr/pocket-xr/discussions/81)). |
| XREAL One + XREAL Eye | @MrPopkorn (Galaxy S23 Ultra) | Yes | Hand tracking through the Eye's camera, in releases since 1.6.72 after it worked in the Eye test builds ([#221](https://github.com/pocket-xr/pocket-xr/pull/221)). 6DoF with the Eye is only in test builds so far. |
| XREAL 1S | @WhiteNoise (XREAL Beam Pro) | Yes | Works once the glasses are set up as in [Setup](#set-up-your-glasses). |
| XREAL Air 2 | @ctdf (OnePlus 15) | Yes, since 1.1.12 | Windows work. A level horizon fix (1.2.3) is waiting on a retest. An untested "Air display mode" switch (1.4.3) is there for switching the Air to 3D ([#54](https://github.com/pocket-xr/pocket-xr/issues/54)). |
| XREAL Air 2 Ultra | Sammy Santiago (Galaxy Z Fold) | Yes, 1000 readings a second | Hand tracking through its grey tracking cameras is experimental and not yet seen working. |
| XREAL Air | A Reddit user | Yes | Typed on a window in the glasses with head tracking on. Drift can be reset with recenter. |
| VITURE Beast | @Tayohka (Galaxy Z Flip 7) | Yes, on by default since 1.2.12 | 3D works once it's on in the glasses' menu. 32:9 ultrawide works as one wide screen. |
| VITURE Pro XR | @Vladislav-Kalinichenko (Galaxy S23 Ultra) | Yes | Used every day with 3D windows for YouTube and emulators ([Discussion #294](https://github.com/pocket-xr/pocket-xr/discussions/294), [#303](https://github.com/pocket-xr/pocket-xr/discussions/303)). |
| XREAL XBX A01+ | @gvuser (XREAL Beam Pro) | Yes, since 1.7.0 | The glasses need a start-up handshake and a heartbeat, which Pocket XR sends ([#414](https://github.com/pocket-xr/pocket-xr/issues/414)). Their own buttons do nothing while head tracking runs. |
| VITURE Luma XR | @Crr66 (Galaxy S20) | Yes, since 1.6.7 with Experimental VITURE head tracking on | No axis switches needed. The DeX title bar over the Space and over Netflix is gone. Taps on the glasses and 2D/3D switching work with the [Glasses Bridge](https://github.com/pocket-xr/pocket-xr/discussions/24) test builds. |

**Early or experimental support**

| Glasses | Where it stands |
| --- | --- |
| VITURE Pro 2 | A tester on a Pixel 10 Pro: windows showed but head lock did not. Head tracking is on by default since 1.6.63. A Reddit user then found up and down reversed (December 2026). **Flip up and down** (Advanced, Head tracking diagnostics) turns it round; logs from a Pro 2 would let Pocket XR do it by itself. |
| VITURE Luma Ultra | A tester on a Galaxy S23 Ultra: head tracking, and hand tracking through the glasses' camera, worked in the 6DoF test builds (December 2026). 6DoF on the Luma Ultra is not in a release yet. |
| VITURE Luma Pro | @Loosetooth (Honor Magic V2) ran Pocket XR with it while building Spatial Mouse over full screen apps (1.7.2). Head tracking not reported yet. |
| VITURE Beast 35CA:1201 | Recognised as a Beast since 1.5.2, thanks to Anton Kravchenko's logs from a vivo V2562. Head tracking on a 1201 is not yet confirmed. |
| Other VITURE glasses | Not tried yet. Experimental VITURE head tracking is on the head tracking screen, off by default ([Discussion #24](https://github.com/pocket-xr/pocket-xr/discussions/24)). |
| RayNeo Air 4 Pro | A tester on a Galaxy Z Fold 6: the picture showed and head tracking ran, turned about 90 degrees. 1.6.50 sets its layout; not yet tried on the glasses. |
| RayNeo Air 3S Pro | Gets the Air 4 Pro's layout (1.6.50). No tester yet. |
| RayNeo GT | Zen's Afterglow on a Beam Pro: head tracking ran but swung and tilted. 1.6.30 and 1.6.31 fix its axes; not yet tried on a GT. |
| Meizu StarV View (XGG010C) | Added in this fork, ported from [fuyuhuan/meizu-starv-view](https://github.com/fuyuhuan/meizu-starv-view). 3DoF over USB HID (500 Hz IMU), 3840×1080 side by side. First connection: lay the glasses still on a table for 5–10 s to learn the gyro bias. |
| XREAL XBX A01 | Gets the A01+'s handshake and heartbeat (1.7.0). No A01 tester yet. |
| XREAL Air 2 Pro | Same head tracking as the Air 2 since 1.1.12. No tester yet. |
| Other glasses | Help wanted. Windows are drawn with plain fallbacks; head tracking works only if they send it the way a known model does. |

Hand tracking reads a camera on the glasses. Where it has been seen working:

- **XREAL Aura**, through its own camera (Mike). **Aura firmware 16.1.04 turns the camera off for phones** (the puck
  still uses it), so on that firmware hand tracking can't see your hands, and no setting from the phone turns it back
  on. If you use hand tracking, hold off on updating your Aura until XREAL brings the camera back; Pocket XR will use
  it again by itself.
- **XREAL One with the XREAL Eye** camera add-on, since 1.6.72 (@MrPopkorn, Galaxy S23 Ultra). The One Pro, One Pro+
  and 1S take the Eye too, not yet tried.
- **VITURE glasses with a camera**, since 1.6.90: seen working on a Luma Ultra by a tester (16 December 2026). The
  Luma Pro, Luma Cyber and Beast have the same kind of camera, not yet tried. The plain Luma, Pro, Pro XR and Pro 2
  have no camera.
- **XREAL Aura's puck** uses its own hand tracking.

The XREAL Air 2 Ultra can try it through its grey tracking cameras (1.6.9); that is experimental and not yet seen
working. Details and settings for each
model: [docs/GLASSES.md](docs/GLASSES.md).

### Phones

Pocket XR needs a phone or handheld whose USB-C port carries video (DisplayPort alt mode), running Android 11 or
later. These are known to work:

| Phone | Tested by | Notes |
| --- | --- | --- |
| Samsung Galaxy Z Flip 7 | Mike, @Tayohka | The phone Pocket XR is developed on. The trackpad also works on the cover screen with the phone closed. Hand tracking runs on the Exynos 2500's NPU (GitHub builds; the Play build uses the GPU). |
| Samsung Galaxy S23 Ultra | @MrPopkorn, @Vladislav-Kalinichenko | Android 17, with the XREAL One and the XREAL Eye, and with the VITURE Pro XR. 3D Full SBS in DeX since 1.6.53. |
| Samsung Galaxy Z Fold 6 | @gegonut | With the XREAL One Pro+. |
| Samsung Galaxy Z Fold | Sammy Santiago | With the XREAL Air 2 Ultra. |
| Samsung Galaxy S24+ | @thejoeba | Android 16, with the XREAL One Pro. |
| Samsung Galaxy S20 | @Crr66 | Android 13, with the VITURE Luma XR. |
| Samsung Galaxy S20 FE | John Davis | Android 11, with the XREAL One. Runs since 1.1.1, and Teams meetings stay in their window since 1.6.62. Head tracking over its second USB link came in 1.1.9 and is waiting on a retest ([findings](docs/findings-john-s20fe-android11.md)). Chrome opens one window at a time on Android 11. |
| OnePlus 15 | @ctdf | With the XREAL Air 2. OnePlus keeps three-finger swipes for itself, so open the Control Center from the Menu. |
| Honor Magic V2 | @Loosetooth | With the VITURE Luma Pro. |
| Retroid Pocket Nova | @thejoeba | Android 13 handheld, with the XREAL One Pro. Starts on the Horizontal Trackpad. |
| XREAL Beam Pro | @WhiteNoise, @gvuser | With the XREAL 1S and the XREAL XBX A01+. Close XREAL's own spatial view before opening the Space. |

On a **Samsung Galaxy S23+** with the XREAL Aura, a tester's glasses stayed black because the glasses' 3D never came
up. Since 1.6.64 Pocket XR goes back to 2D by itself when that happens; not yet tried on that phone.

**Phones that only mirror.** Some phones send the glasses a copy of their own screen and let no app open on it: a
tester's Galaxy Z Flip 6 (no DeX) and a tester's vivo V2562. Pocket XR can't open a Space there, and since 1.6.81 it
says so plainly. A test build that draws the Space a different way opened it on the Flip 6; it is not in a release yet.

On a **Google Pixel 9 Pro** a tester's XREAL One never offered the phone its USB network, so head tracking didn't
start. Why is not known yet.

Other phones with video out should work. Own glasses or a phone not marked as confirmed? A Glasses report helps a lot
(Menu, then Pocket XR Settings, then Advanced, then Glasses report), or tap Send logs in the Menu. Post it in
[Discussions](https://github.com/pocket-xr/pocket-xr/discussions) or [the testers issue](https://github.com/pocket-xr/pocket-xr/issues/12).

## What it does

- **Windows in space.** Any Android app opens as a window around you, at its own size and distance. You can drag a
  window by its edge, snap it next to others, curve it, or push it further and pull it closer.
- **This phone, in a window.** The launcher's **This phone** tile opens your phone's own screen as a window, so what
  is on the phone can be read in the glasses without looking down at it. It only shows the screen (the phone is in
  your hand); an app that protects its content is black in it, and so is the inner screen of a closed Flip. Not yet
  tried on a phone with glasses.
- **Lock screens.** One tap on the Lock button by the window keys, or in the Menu, keeps every window where it is:
  nothing moves or resizes, while clicks, scrolls and typing still reach the apps. A small lock shows on a locked
  window, and the setting is kept after a restart. Unlocked, a window resizes only from a clear drag on the blue handle
  at its bottom right corner.
- **All windows at once.** Hold both hands up, or use Adjust all, to move, push, pull or resize every window together.
- **Head tracking.** Windows stay where you put them as you turn your head. It reads the glasses' own motion sensor
  (1000 times a second on XREAL's One family and the Aura), paced to the glasses' display. This is 3DoF (turning, not walking around); 6DoF is open for the
  community to build (see below).
- **3D side by side.** Each eye gets its own view, so windows sit at a real depth. Pocket XR switches the glasses
  into 3D by itself where they allow it.
- **Your phone as the controller.** A trackpad, with taps, two-finger scroll and pinch and three-finger swipes; a
  Spatial Mouse you point like a laser; and a scroll strip. On a Galaxy Z Flip it also works on the cover screen.
  A Bluetooth or USB mouse, on the phone or a Beam Pro, moves the same pointer: left click clicks, right click is a
  long press, the wheel scrolls the window under the pointer, and dragging a window's edge or handle moves or resizes
  it (unless Lock screens is on). A hardware keyboard types into the window you last clicked.
- **Hand tracking**, on glasses with a camera: point, pinch and drag, with each hand separately. It works on the
  XREAL Aura today, on the One series with the XREAL Eye in test builds, and is experimental on the XREAL Air 2 Ultra
  (not yet seen working).
- **Two ways to arrange your windows.** The Space is yours to arrange: put windows all around you, at the depth
  you like, and save layouts. **Steady mode** is for reading and working: the windows line up in a row in front of you
  and the picture stays completely still (XREAL Aura and One series).
- **PC VR.** Tap PC VR in the launcher and play SteamVR games from your Windows PC on your glasses, with
  Joy-Cons or your hands as controllers. You need the [Pocket XR PC helper](https://github.com/pocket-xr/pocket-xr/releases?q=pc-helper&expanded=true) on the PC once. On the XREAL Aura's
  puck it runs in 6DoF with your hands as controllers (1.6.56). Testers are very welcome (see the [changelog](CHANGELOG.md)).
- **An app launcher, a Control Center** (arrange layouts, presets, Wi-Fi, Bluetooth, quick settings) and **Wide
  view**, which gives phone-shaped apps a landscape screen.

## Where the community can take it

I wanted to get 1.0 into people's hands rather than wait until everything was done, so some big pieces are left open
on purpose. These are the ones I'm most excited to see the community build:

- **6DoF tracking.** Pocket XR follows your head turning (3DoF). On the XREAL Aura, **Steady mode in 6DoF** (on in
  Settings) holds the wide screen still in the room as you lean in and move (1.4.0). For 6DoF in the normal Space on the
  Aura, turn off Head tracking and 3D in Pocket XR's Settings, then turn on **Spatial Anchor** in the glasses' own menu.
  The glasses then hold the picture in front of you in 6DoF. 6DoF all around you, on more glasses, is open:
  docs/6DOF-PLAN.md says where a head position can come from on each pair, and the app already carries one through the
  Space.
- **Hand tracking on the One series**, through the XREAL Eye camera add-on: it works in test builds and is getting
  ready for a release.
- **More glasses and phones.** Testing and Glasses reports from anything under "Early or experimental support", and
  from glasses and phones not on the list yet.

The [Roadmap](https://github.com/pocket-xr/pocket-xr/issues/11) has the full list, and
[the testers issue](https://github.com/pocket-xr/pocket-xr/issues/12) is the easiest place to start.

## Setup

1. **Install Pocket XR** from [Google Play](https://play.google.com/store/apps/details?id=com.hayeco.flipspaces), or download the APK from the
   [Releases](https://github.com/pocket-xr/pocket-xr/releases/latest) page. You can check a GitHub build is official
   with the signing fingerprint under [Updates](#updates), and all the code is here to read.
2. **Set up the Pocket XR helper** in the tour's checklist. There is nothing else to install. Pocket XR starts its
   own helper over Android's Wireless debugging, and uses it to create a window for each app and to start the Space on
   the glasses. You set it up once with one button: Pocket XR opens each setting it needs (Developer options, then
   Wireless debugging, which needs Wi-Fi), you tap Pair and type the 6-digit code into Pocket XR's notification, and
   the helper starts by itself. After the phone restarts, open Pocket XR on Wi-Fi and tap Start again. Without the helper, apps open as ordinary desktop windows instead.
3. **From GitHub only, optional: install [the add-on](#the-add-on)** for your phone's notifications in the glasses
   and the cursor outside the Space. **From Google Play, skip this step**: the Play version has the add-on built in,
   and you only switch on its pointer and notification access when Pocket XR asks. On a GitHub copy, the trackpad's
   first tutorial and the glasses setup check have an **Install add-on** button: it downloads the newest add-on and
   opens Android's install prompt. The first time, Android asks you to allow Pocket XR to install apps; tap **Allow
   installs**, switch it on, and come back. Once it is installed, the same place has a button for the add-on's
   notification access. You can skip it and install it later.
4. **Plug in the glasses.** The Space opens on them, and the phone shows the trackpad.
5. **On Samsung phones**, if touches at the screen's edges go missing (the scroll strip), turn on Good Lock's Edge Touch
   for the trackpad.
6. **Run the glasses setup check.** It opens by itself the first time a new glasses model connects, and any time from
   Pocket XR Settings or the trackpad's Menu ("Glasses setup check"). It shows only the steps your glasses need, then
   asks you to turn your head for 10 seconds and say what the windows did. Once it passes it never comes up again.

The first time you open Pocket XR, a two-minute **tour** walks through this setup (with a live checklist for the
glasses, the Pocket XR helper and the add-on), the trackpad, moving windows, Recenter, 3D and Steady mode. Open it again any time
from the trackpad's Menu (Help and more, "Tour of Pocket XR") or from Pocket XR Settings.

### Set up your glasses

Pocket XR holds the windows in place as you turn your head. Glasses that can do this on their own must leave it to
Pocket XR, or the windows move twice.

- **XREAL One, One Pro and 1S:**
  1. Press the **X** button on the glasses once to switch display mode. Pick **Follow** mode, not Anchor.
  2. Press **X** twice to open the glasses' menu. Go to **Spatial Screen**, then **Stabilizer**, and turn it **off**
     (on older firmware Stabilizer is under **Display**). In the menu, **+** and **-** move, **X** picks, and **X**
     twice goes back.
- **XREAL Air, Air 2, Air 2 Pro and Air 2 Ultra:** nothing to set on the glasses.
- **XREAL Aura:** nothing to set; Pocket XR sets the Aura's display itself.
- **VITURE Beast:** nothing to set. For 3D, turn it on in the glasses' menu first, then use the Depth button.
- **On a Beam Pro:** XREAL's own spatial view can also turn the picture with your head. Close it, then open the Space
  from Pocket XR. The Beam Pro may switch One series glasses back to Anchor, so check Follow again if windows misbehave.
- **XREAL's app on a phone** (Nebula and the like) does no harm while closed. If it is open, close it from Recents
  before you open the Space.

### Windows drift or get cut off

If windows move faster than your head, slide back after you stop turning, or get cut off past a certain angle, the
glasses (or XREAL's software on the phone) are moving the picture as well as Pocket XR:

- Moving faster than your head, or cut off at the sides: the glasses are in **Anchor** mode. Press **X** once for
  **Follow** mode.
- Sliding back slowly after each turn: **Stabilizer** is on. Turn it off as in step 2 above.
- On a Beam Pro, or with XREAL's app open: close XREAL's spatial view or app as above.

The glasses setup check walks through this and points to the one setting to change.

### The add-on

**Installed Pocket XR from Google Play? You don't need the add-on.** The Play version has its pointer and notification
access built in. This section is for copies from GitHub.

Some features need an accessibility service or notification access. In some countries Google Play Protect blocks
installing any sideloaded app that asks for these ("This app can request access to sensitive data"). So they live in a
second small app, the **Pocket XR add-on**, and Pocket XR itself installs everywhere. The Space, the trackpad and hand
tracking in the Space all work without it.

The add-on gives you:

- **The Pocket XR pointer** (an accessibility service): the cursor on the glasses outside the Space, in flat DeX mode.
  It draws the cursor and taps where you point. It does nothing on the phone's own screen and sends nothing off the
  phone. Pocket XR's Hands screen has a button for it: the add-on says what the service reads and why, and once you
  agree it opens Android's page to switch it on.
- **Notification access**: your phone's notifications on the Space's Notifications page, and smooth video for windows
  playing media. Press Allow on that page, read what the add-on reads and why on the phone, agree, and switch it on in
  Android's page.

What both read and what never leaves the phone is in the [privacy policy](PRIVACY.md).

Tap **Install add-on** in the trackpad's tutorial or at the end of the glasses setup check, or get it yourself from the
[add-on releases](https://github.com/pocket-xr/pocket-xr/releases?q=addon&expanded=true)
(`pocketxr-addon-x.y.apk`). If the one-tap install does not work, it says why and offers that page. It is signed with the same key as Pocket XR, and Pocket XR only talks to an add-on signed
with that key. If Play Protect blocks the add-on, install it from a computer with `adb install pocketxr-addon-x.y.apk`,
which the block does not cover, or turn off "Scan apps with Play Protect" in the Play Store for the install.

**"App was denied access" when you switch a service on.** On Android 13 and later, an app installed from a file
(not from an app store) may not turn on an accessibility service or notification access until you allow it once:
open the add-on's **App info**, tap the **⋮** menu, then **Allow restricted settings**, and switch it on again. The
add-on's setup screen and Pocket XR's notification have an App info button for this. The Google Play version of
Pocket XR has the add-on's services built in and never asks ([Moving to the Google Play version](#moving-to-the-google-play-version)).

## Moving to the Google Play version

Pocket XR is on [Google Play](https://play.google.com/store/apps/details?id=com.hayeco.flipspaces). Thanks to everyone who joined the Play test to get it there!

To move a copy installed from GitHub to Play, uninstall it first, as the Play version is signed with a different key. To keep your settings (since 1.3.3):

1. In the trackpad's Menu, open **Help and more** and tap **Save settings to a file**. Save it in Downloads or Drive.
2. Uninstall Pocket XR and install it from Play.
3. In the new copy's Menu, tap **Restore settings from a file** and pick the file. Pocket XR closes; open it again.

Your layouts, presets, glasses, hands and trackpad settings come along. Pairing with the PC helper for PC VR is the
only thing to do again. The trackpad's Menu has a card with both links.

## Updates

Every update is free. There are four ways to get them:

- **Google Play** updates the Play version by itself.
- **In the app** (the GitHub version). Pocket XR checks GitHub Releases when it starts and every 12 hours in the background. When a newer
  version is out, "Update available" shows across the top of the trackpad and of Pocket XR Settings, with a line in the
  Menu and on the glasses' Control Center, and one notification says "Pocket XR x.y.z is ready". Tap Update to download
  it, or Later to hide it until the next version. On Android 13 and later, Pocket XR asks once to allow notifications
  when it first finds an update; if you say no, the banner still shows. "Check for updates", with the version you have,
  is at the top of Pocket XR Settings, where you can turn the check off or check now. The check sends nothing about you
  or your phone: it is a plain request to GitHub's public API. The Google Play version never checks GitHub; Play
  updates it.
- **[Obtainium](https://github.com/ImranR98/Obtainium)**, which updates apps straight from their GitHub releases. In
  Obtainium, tap Add App and paste `https://github.com/pocket-xr/pocket-xr`. It then shows each new release and
  installs it with a tap.
- **F-Droid**: a listing is planned.

Updates install over the version you have and keep your windows and settings, as long as they are signed with the same
key. Every official release is, and you can check it: the release key's SHA-256 certificate fingerprint is

```
33:EA:D4:CD:FA:C9:57:16:96:AB:CB:2A:EA:44:65:89:1C:30:ED:1D:82:57:12:78:A4:A5:4B:87:0B:A2:93:AD
```

(`apksigner verify --print-certs pocketxr-x.y.z.apk` shows it; Obtainium and AppVerifier can check it for you).

## Building from source

You need JDK 17, the Android SDK (compile SDK 37) with NDK and CMake 3.22.1, and Gradle 9.8.2.

```bash
gradle :core:test
gradle :app:assembleDebug
```

`core/` is plain Kotlin with no Android dependencies: the window maths, head tracking fusion, gestures and protocol
parsing, with over 1,600 unit tests. `app/` is the Android app. [CONTRIBUTING.md](CONTRIBUTING.md) has the details.

## Contributing

Bug reports, glasses reports and pull requests are welcome. Start with [CONTRIBUTING.md](CONTRIBUTING.md), and look for
issues labelled `good first issue`. Everyone taking part follows the [Code of Conduct](CODE_OF_CONDUCT.md). How the
project is run is in [GOVERNANCE.md](GOVERNANCE.md).

## About

Pocket XR is made by **Mike Haye**, an XREAL supporter since the original Nreal Air, as a free project for everyone who
loves these glasses. I built it for myself with my Aura glasses and the references I could find, then developed it
with Claude, an AI assistant, to the point where the community can run with it. It is written from scratch, and XREAL
has approved its release; it is not made by or affiliated with XREAL or VITURE. "XREAL", "VITURE" and the glasses'
names are their makers' trademarks, used here only to say what the app works with.

- **Need something built?** I'm available for XR and Android work: connect@mikehaye.com.

## Support

[![Buy me a beer on Ko-fi](https://img.shields.io/badge/Buy%20me%20a%20beer-Ko--fi-FF5E5B?style=for-the-badge&logo=ko-fi&logoColor=white)](https://ko-fi.com/mikehaye)

Enjoying Pocket XR? You can buy me a beer on [Ko-fi](https://ko-fi.com/mikehaye). It's never required; a star or a
glasses report helps just as much. In the app, it's the "Buy me a beer" row at the top of the trackpad's Menu (left
out of the Google Play version).

## Licence

Pocket XR is free software under the [GNU General Public License v3.0](LICENSE). Third-party credits are in
[docs/LICENSES.md](docs/LICENSES.md). The name "Pocket XR" and its icon are covered by [TRADEMARK.md](TRADEMARK.md):
forks are welcome under another name.
