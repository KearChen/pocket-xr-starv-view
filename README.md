# Pocket XR · 星纪魅族 StarV View 适配版（本 fork）

本仓库是 [pocket-xr/pocket-xr](https://github.com/pocket-xr/pocket-xr) 的 fork，在 **Pocket XR 1.9.13** 的基础上移植了
[fuyuhuan/meizu-starv-view](https://github.com/fuyuhuan/meizu-starv-view) 对 **星纪魅族 StarV View** AR 眼镜
（型号 XGG010C，USB `2A45:2050`）的 3DoF 头部追踪支持，并补充了实机验证与小米 MIUI / 索尼 Xperia 下的 120 Hz 解法。

Pocket XR 把手机和 AR 眼镜变成多窗口工作空间：App 以浮窗形式悬停在你周围，可移动、缩放、弯曲、推远；
头部追踪让窗口在空间中保持不动，手机可当作触控板或飞鼠使用。

## 适配内容

- **SAO「LINK START」开机动画**：手机主屏冷启动时叠加 2.6 秒的刀剑神域 / Aincrad 风格标题卡——琥珀色指向环、旋转刻度、收拢十字准星、`LINK START` 标题和扫描线；轻触任意位置跳过。同样的标题卡也会在眼镜 Space 启动时全屏播放一次 2.6 秒（1920×1080，眼镜端不显示「轻触跳过」；手机触控板仍可轻触跳过）。Space 从第一帧起就在卡片后方同时渲染，卡片结束后无缝切回空间启动器，不会黑屏。动画只在冷启动主界面 / Space 新启动时播放一次，从空间自动拉起的触控板与 Activity 重建不会重播；设置入口在手机菜单 → 触控板 → 「SAO 开机动画」，默认开启。
- **3DoF 头部追踪**：通过 USB HID 接口 3（控制 / ACK）与接口 4（六轴 IMU，实测约 508 Hz）读取数据，
  窗口在空间中稳定悬停；支持「身体锚定 3DoF」「空间锁定 / 跟随」等模式。
- **3DoF 稳定性修复**：修复旧 head-tracker 线程在 stop / restart 时因中断被吞而残留、与新手线程争抢 StarV View HID 接口，
  导致约每 21 秒断流一次、周期性回退到 HEAD_LOCKED 的「头转了画面不动」问题；现在单线程稳定读取。
- **自动识别眼镜**：按 USB `vendor-id=10821`、`product-id=8272`（`0x2A45:0x2050`）识别 StarV View，
  默认轴向 `XRIGHT_ZUP_YFRONT`，FOV 50°；3840×1080 按左右分屏 3D 处理，1920×1080 为 2D。
- **零偏自学习**：首次连接时自动学习静态陀螺仪零偏并永久保存，之后每次连接无需重新标定。
- **空间交互**：手机触控板 / 飞鼠操控、多窗口悬浮、控制中心（头部追踪模式、窗口吸附、窗口排列：左右并排 /
  主窗口+侧边 / 上下堆叠 / 扇形 / 整体调整）。
- **240 → 120 Hz**：2D 模式下自动请求 1920×1080 @ 120 Hz（小米 MIUI / 索尼 Xperia 系统锁 60 Hz 的解法见下文）。
- **眼镜显示设置**：连接 StarV View 后，**眼镜里的控制中心**和**手机触控板菜单**保留「眼镜显示」一栏，直接调亮度（− / 进度条 / ＋）
  与色彩模式（循环切换）；2D / 3D 合并到**启动器的 3D 按钮**：按一下同时切换 Pocket XR 的 Space 视图（2D / 左右分屏 3D）
  与 StarV View 固件的 2D / 3D 状态。全部通过 USB HID 控制接口 3 直接读写眼镜固件（自动读取当前状态，写入后回读确认），
  无需原厂 MYVU App。
- **手机通知内置**：本 fork 把上游仅 Google Play 版内置的 add-on 服务全部打进主 APK（通知监听 `NotesListener`、指针服务
  `PointerAccess` 与授权引导 `SetupActivity`），**不需要再安装单独的 Pocket XR Add-on**。控制中心里的「Notifications / 通知」
  页面可以直接查看手机通知、点开应用、清除单条或全部清除；通知实时刷新（通知监听随系统在锁屏解锁后绑定）。
- **空间通知 HUD**：手机收到新通知时，眼镜视野上方会弹出 SAO 风格的切角玻璃横幅（32° × 9°，悬停 1.4 m 处），
  显示应用图标 / 名称、标题与最多两行正文；点击横幅打开对应应用窗口，点右侧「× 关闭」只收起这一条；
  多条通知自动排队（最多 4 条），约 4.2 秒后自动淡出；控制中心里清除通知时 HUD 也会同步撤下。
  通知监听器断开重连时不会把手机里已有的旧通知全部当成新通知弹出来。
- **空间键盘中文输入**：空间键盘加入「中/拼音 ↔ 英/EN」切换键和离线拼音候选引擎；中文模式下字母拼出拼音，
  键盘上方浮出 SAO 玻璃候选条，候选条按 9 个一页显示、右上角 `‹ 1/4 ›` 翻页，数字键 1–9 快捷选词；`phrases.bin`
  的 rime-ice 词频权重参与整句组词排序，支持词前缀补全、拼音简拼（`nh` → 你好、`zg` → 中国）与常用模糊音
  （zh/z、ch/c、sh/s、in/ing、en/eng、an/ang、n/l，可在手机菜单开关）；选过的词会记入用户词频并提前候选，
  空格 / 回车提交首候选，点候选格直接上屏，退格删拼音、Esc 取消组合、标点自动全角。输入法通过 `setComposingText`
  把正在拼写的拼音以组合文本显示在输入框里，上屏时用 `commitText` 替换组合串；通过内置隐形输入法服务
  `SpaceImeService` 桥接任意应用输入框，空间键盘关闭后自动恢复手机原来的默认输入法。
- **SAO 风格眼镜 UI（刀剑神域 / Aincrad HUD）**：全局换成暖黑玻璃 + 琥珀 / 橙色主题；启动器加入六边形网格、
  `SAO // SYSTEM` / `LINK START` HUD 标签、SAO 字体时钟、切角玻璃 Dock 与八边形按钮；控制中心和空间键盘改为切角
  SAO 玻璃、琥珀描边、角括号与六边形底纹；每个应用窗口带四角琥珀 HUD 括号；空间准星换成 SAO 四向刻度菱形准星。
  预览图与字体来源见下文和 [`docs/SAO-THEME.md`](docs/SAO-THEME.md)（粉丝向非商业主题，SAO 字体版权归原作者）。
- **IMU 200 Hz 省电**：启动 StarV View 追踪时向眼镜固件发送 `sv_hid_set_imu_frequency`（`42 crc crc 06 03 05 07 FF`），
  把 IMU 从默认 500 Hz 降到 200 Hz，减少 `head-reader` 线程的读取与融合开销；如觉得 3DoF 跟手性不足，可把
  `StarVViewLink.kt` 的 `IMU_RATE_HZ` 改回 `500f` 或 `100f`。
- **熄屏播放（P0 省电）**：在眼镜里打开控制中心，点标题栏的「熄屏播放 / Screen off」。手机内置屏改为「屏幕电源保持 ON + 全屏纯黑遮罩 + 窗口亮度 0 + 隐藏触控板绘制」：`PhoneScreenOff` 通知 `TrackpadActivity` 盖黑幕、停画 trackpad，同时持有 `SCREEN_DIM_WAKE_LOCK` 保持系统唤醒，眼镜里的窗口、视频和应用继续渲染。之所以不再用 `SurfaceControl.setDisplayPowerMode(0)` 关闭内置屏电源，是因为在索尼 SO-53B 上关面板会连同触摸输入一起断掉，触摸事件到不了 `TrackpadActivity.dispatchTouchEvent`，手机就再也唤不醒。现在触摸手机屏幕仍会被 Activity 收到，临时亮屏 8 秒（本次触摸只用于唤醒、不传给触控板），8 秒后再次盖黑；关闭开关、退出空间、拔掉眼镜或触控板关闭时自动恢复（移除黑幕、恢复默认亮度、恢复绘制）并释放唤醒锁。注意这是「全黑幕 + 最低亮度 + 保持系统唤醒」，不是真正锁屏也不是物理断电，显示驱动仍在刷新，省电幅度弱于真关屏；控制中心的按钮只在 Space 运行于眼镜（非手机主屏）时出现。
- **截图**：在眼镜里打开控制中心，点标题栏的取景框按钮（键盘图标右侧），控制中心会先自动收起，再把眼镜当前画面存为 PNG 到手机相册 `Pictures/Pocket XR`，眼镜底部提示「截图已保存到相册」。3D 左右分屏时只保存左眼画面，避免相册里出现左右重影；不会包含控制中心卡片和录屏红点。
- **固定屏幕（不读追踪，省电）**：控制中心 / 触控板菜单的跟踪模式里新增第 4 个选项「固定屏幕 / Fixed（无追踪 / No tracking）」。选中后 Pocket XR 立即停掉 `HeadTracker` 读取线程并关闭眼镜 HID / IMU 链路（不再向 StarV View 请求 IMU 数据，也不做姿态融合），即使还有残留姿态也会被忽略，所有窗口锁死在正前方；适合看电影等单一姿势场景。它不等同于「平滑跟随（0DoF）」——0DoF 仍会读取头部状态并缓动跟随窗口。切回平滑跟随 / 身体锚定 / 空间锁定会恢复追踪；退出 Space 时也会恢复追踪链路，不改动设置里的「头部追踪」总开关。
- **上游 1.9.4–1.9.6 更新已合入**：保留上述全部 StarV View / SAO / 通知 HUD / 空间键盘中文输入改动，同时带来
  - 窗口卡片与「返回可能关闭应用」弹窗文字自适应（`CardText`），第三个按钮不再被截断；
  - 切换 Wide view 后字号异常时，窗口上方会提示按刷新键，刷新会先关闭任务再重启应用（`StaleDensity`）；
  - 针对「调整窗口大小就锁屏」的机型（已知 vivo V2562）增加 `ResizeLockGuard`：改用新显示屏移动应用；其他机型若连续两次在改尺寸后立刻锁屏也会自动切换，避免误锁；
  - 日志新增「保存到下载文件夹」（`Downloads.kt`），以及字体 / 显示尺寸信息，适合无法用邮件发日志时排查；
  - 手机菜单顶部、圆按钮、窗口布局标签等随字号自适应，大字号 / 俄语 / 德语下不再切字；
  - XREAL XBX A01 / A01+ 2D/3D 支持与菜单真实 2D/3D 状态显示（`XbxDisplayMode` / `XbxStereo`），与 StarV View 的启动器 3D 联动逻辑并存。
- **上游 1.9.7–1.9.8 更新已合入**：XREAL One 在 USB 网络尚未打开时自动开启网络、等待 USB 授权期间每秒复查并在授权后继续头追，状态提示会说明是“USB 网络未打开”；另有 XREAL 设置检测修正（开发者选项从未打开时算关闭）和头追提示打磨。StarV View 走自己的 HID / IMU 路径，不受 One 网络开关影响。

> 其余眼镜（XREAL、VITURE、RayNeo 等）的支持沿用上游 1.9.13，未做改动。

## 下载与安装

前往 **[Releases](https://github.com/KearChen/pocket-xr-starv-view/releases/latest)** 下载：

- **`PocketXR-StarvView-1.9.13.apk`**（82.42 MiB；上游 1.9.4–1.9.13 更新：壁纸首帧预览与场景保存、Netflix/Cinema/Steady 模式、帧完成信号改用 Android 查询避免部分骁龙机型闪退、DeX 切回 3D 后自动拉回 Space、PC 屏幕改尺寸保活、拔插眼镜头追读取器彻底退出、Luma Ultra 侧摄像头、手部滚动防跳；壁纸首帧预览与缓存、DeX 黑屏引导、PC 屏幕改尺寸保活、拔插眼镜头追读取器彻底退出、Luma Ultra 侧摄像头、手部滚动防跳；SAO「LINK START」开机动画；内置手机通知监听 / 指针服务，免装 addon；3DoF 稳定性修复；启动器 3D 按钮联动固件 2D/3D；SAO 风格眼镜 UI；空间通知 HUD；空间键盘中文拼音 P0：rime-ice 词频组词、候选翻页 / 1–9 选词、简拼 / 模糊音开关、用户调频、`setComposingText` 组合输入；IMU 200 Hz 省电；控制中心「熄屏播放」：手机全黑幕（保持触摸可唤醒，触摸亮 8 秒）、眼镜继续运行；固定屏幕（无追踪）：停掉 IMU 读取、窗口锁死；熄屏播放成功后自动收起控制中心；控制中心「截图」：保存眼镜画面到相册；PC 屏幕新增带鱼屏预设（2560×1080 / 3440×1440 / 3840×1600 / 3840×1080）并让固定分辨率在“电脑自己的屏幕”下也生效；Space 面板 Surface 失效/过期时自动回退到窗口解码，修复带鱼屏等大尺寸串流连接失败）
- 包名 `com.hayeco.flipspaces`，versionName `1.9.13`，versionCode `426`，minSdk 30 / targetSdk 36
- **debug 签名**，与官方发布版签名不同，无法覆盖安装官方版，请先卸载官方版
- SHA-256：`036BEF7485535F61E92E5E88C79F4527D9CA2351CEFC399A2807AAA348035FCC`

安装：

```bash
adb install -r PocketXR-StarvView-1.9.8.apk
```

## 使用步骤

1. 按「[首次准备](#首次准备)」完成 Pocket XR 的一次性设置（无线调试配对 / 面板权限，用于创建虚拟显示屏）。
2. 用全功能 Type-C 线连接 StarV View；手机弹出 USB 设备访问提示时勾选「默认」并点 **允许**（3DoF 必需，
   否则会停在「无头部追踪：正在等待 USB 访问权限」）。
3. 在手机 Pocket XR 主界面点 **「打开空间」**，空间与窗口会显示在眼镜上。
4. **首次静态零偏校准（只需一次）**：进入空间后把 StarV View 平放在稳固桌面上静置 5–10 秒，
   等它自动学完静态陀螺仪零偏并保存，之后戴上即可。

> 提示：重新插拔眼镜或手机重启后，如果再次弹出 USB 权限提示，重新点「允许」即可；
> 3DoF 状态可在手机界面（「无头部追踪 / 身体锚定 3DoF」）或
> `adb logcat -s PocketXR-Tracking` 里确认（`imu=508 Hz`、`pose=yaw/pitch/roll`、`ok: 身体锚定 (3DoF)`）。

## 眼镜显示设置

连接 StarV View 后，亮度 / 色彩模式在控制中心和手机触控板菜单里调，2D / 3D 用启动器的 3D 按钮联动切换：

**1. 启动器 3D 按钮（2D / 3D 联动）**：在眼镜里的空间启动器顶栏点「3D」按钮，Pocket XR 会同时：

- 切换 Space 的显示视图：2D ↔ 左右分屏 3D（每眼 1920×1080）；
- 通过 USB HID 控制接口 3 把 StarV View 固件的 2D / 3D 一起切过去（`twoDThreeD` 1 ↔ 2）。

切换后眼镜会重新枚举显示模式：固件 2D 时是 1920×1080 @ 120 Hz 单画面，固件 3D 时是 3840×1080 @ 60 Hz 左右分屏。
新版已去掉控制中心 / 手机触控板菜单里单独的「2D / 3D 显示」项，避免两个入口状态不一致；启动器按钮是唯一的 2D / 3D 入口。

**2. 眼镜里的控制中心**：三指下滑（或在触控板菜单点「打开控制中心」）呼出控制中心，
在底部「眼镜显示」一栏操作：

- **亮度**：点 `−` / `＋` 按 1–10 级步进，或直接点进度条选级别。
- **色彩模式**：点按在模式 1 / 2 / 3 之间循环切换。

该栏只在检测到 StarV View 时出现；拔掉眼镜后控制中心恢复原布局。

**3. 手机触控板菜单**：在「眼镜」分组里同样保留「眼镜亮度」「色彩模式」两项，方便在手机上调。

所有写入都直接走 StarV View 的 USB HID 控制通道，不依赖原厂 App；打开控制中心 / 菜单时自动读取当前值，
写入后在后台线程发送并回读确认。已在小米 17 Pro（Android 17）+ StarV View XGG010C 上实机验证：
启动器 3D 按钮双向切换（2D → 3D、3D → 2D）时 Space 视图与固件状态同步，日志确认固件 `1 → 2` / `2 → 1`、
显示模式在 1920×1080@120 与 3840×1080@60 间切换；新版控制中心只保留亮度与色彩模式（见下方实机截图）。

## 手机通知

主 APK 已内置通知监听，不再需要 Pocket XR Add-on：

1. 在空间控制中心点「Notifications / 通知」。
2. 首次使用点 **「允许通知访问 / Allow notification access」**，按页面提示在手机的通知使用权页面打开 Pocket XR；
   如果系统提示「受限设置」，按引导在应用信息里允许受限设置后再开启。
3. 开启后手机上的通知会实时出现在通知页，可点开对应应用、清除单条或全部清除。
4. 如果之前装过独立的 Pocket XR Add-on，应用会提示可以卸载它；内置版本与它不冲突。

### 空间通知 HUD

开启通知使用权后，手机来新通知时不再只出现在控制中心列表里，而是直接弹在眼镜空间视野上方：

- **顶部横幅**：32° × 9° 的 SAO 风格切角玻璃卡片，位于视野中心上方 11.5°、距离 1.4 m；显示应用图标（没有图标时回落应用名首字）、
  `新通知接入 // 应用名` 标签、粗体标题与最多两行正文。
- **点击打开**：用眼镜准星 / 手机触控点横幅主体，直接打开通知对应的应用窗口。
- **右侧关闭**：点卡片右侧的「× 关闭」区只收起当前这一条，不打开应用、也不影响手机通知栏。
- **自动排队**：横幅停留约 4.2 秒后淡出（进入 240 ms / 退出 360 ms）；同时来多条时按顺序排队，最多显示 4 条（`+N 条排队`）。
- **同步撤下**：通知被清除或从手机通知栏消失时，HUD 会立刻撤回。
- **旧通知不弹**：首次连接、通知监听器重连或从控制中心清除时只做基线同步，不会把手机里已有的旧通知全部弹成 HUD；
  已展示过的同一通知原地更新（例如通知栏进度刷新）也不会重复弹。

离线渲染预览（`NotificationHudPainter`，1280×360，中文 + 微信图标示例）：

![空间通知 HUD 预览](docs/media/starv-view/note-hud.png)

> 本次打包时 StarV View 眼镜未连接手机，眼镜内实际 HUD 画面尚未实拍验证；但已在小米 17 Pro 上实测通知监听链路：
> 应用启动后完成基线同步（7 条旧通知不弹），随后发一条新通知日志只出现 `1 new` 并记录了新通知 HUD 事件（`new notification for the HUD`）。

## 空间键盘中文输入

空间键盘支持离线拼音中文输入（系统语言为中文时默认打开中文模式）：

- **中 / 英切换**：底行空格键右侧的「中 / 拼音」键切换到中文拼音模式，再点「英 / EN」回到字母输入。
- **拼音组词**：中文模式下字母键只拼写拼音（如 `nihao`、`shijian`、`weixin`），键盘上方浮出 SAO 玻璃候选条；
  点候选格直接上屏，空格 / 回车提交首候选（没有候选时提交原始拼音），数字键 `1`–`9` 直接选择当前页候选；
  候选条右上角 `‹ 1/4 ›` 翻页（每页 9 个、最多 36 个候选），翻页后空格仍提交总排序第一的候选；
  退格先删拼音，Esc 清空组合，标点自动切换为全角（`，。？！：；（）【】《》`），Ctrl 等组合快捷键仍然作为按键发给应用。
- **简拼 / 模糊音 / 用户词频**：手机触控板菜单新增「拼音简拼」与「模糊音」两个开关（默认开启）；简拼索引
  `abbr.bin` 由 rime-ice 词条按音节首字母生成（如 `nh` → 你好、`zg` → 中国、`wsm` → 为什么），支持 2–12 个声母；
  模糊音覆盖 `zh/z`、`ch/c`、`sh/s`、`in/ing`、`en/eng`、`an/ang`、`n/l`，模糊候选插在精确候选靠前位置；
  选过的中文词记入本地 `pinyin_user_lexicon`（SharedPreferences），再次输入时按次数加权提前（最高 +180）。
- **离线词典**：内置 `app/src/main/assets/pinyin/{chars.tsv,phrases.bin,prefix.bin,abbr.bin}`，数据来自 GPL-3.0 的
  [rime-ice](https://github.com/iDvel/rime-ice)（`8105` / `base` / `ext` / `others` 词库）：**775,494 个拼音键 /
  870,453 个候选词条**、414 个拼音音节，其中 `phrases.bin` 约 22.3 MB 紧凑二进制索引（每个词条保留
  `8 * log2(weight)` 的词频分数），另有 12,867 条 1–4 字母前缀的预排序候选表（`prefix.bin`，约 0.9 MB）和
  277,884 个声母键 / 541,105 个候选的简拼表（`abbr.bin`，约 10.6 MB）。短语键按拼音排序分块存放，打开时一次性
  读入字节数组后二分查找，不构建几十万个 `HashMap` 对象；`SimplePinyinLexicon.compose()` 的整句动态规划使用
  词库真实词频分数挑词组（如 `nagedongxi` → 那个/东西），而不是只按字数计分。脚本
  `tools/pinyin/build_pinyin_lexicon.py` 还补充了 343 个常用应用名与「好的 / 辛苦了 / 在吗」等口语词；运行时不联网。
- **怎么送进应用**：Pocket XR 注册了一个无窗口的 `InputMethodService`（`SpaceImeService`，系统输入法列表里显示为
  「Pocket XR 空间输入法」）。空间键盘在某个窗口上打开时，面板服务先把这个窗口所在虚拟屏的 IME 策略设为
  `DISPLAY_IME_POLICY_LOCAL`，再把系统默认输入法切换到该隐形输入法（`ime enable` / `ime set`，走面板服务已有的
  Shizuku / root shell 权限）；应用输入框的 `InputConnection` 交给它，空间键盘每帧用 `setComposingText` 把正在
  拼写的拼音作为带下划线的组合串显示在输入框里（取消组合时 `setComposingText("")` 清掉，不提交拼音），
  选词上屏时用 `commitText` 直接替换组合串（避免先 `finishComposingText` 把原始拼音留在输入框里）。
  关闭空间键盘、切到启动器搜索或切回手机键盘时，按相反顺序恢复原来的默认输入法并把虚拟屏策略恢复为
  `HIDE / FALLBACK_DISPLAY`。进程被杀后下次启动 Pocket XR 会在 `FlipSpacesApp.onCreate` 自动恢复原输入法；
  若 IME 连接没建立则退回剪贴板 + `KEYCODE_PASTE` 粘贴。
- **限制**：
  - 需要面板服务具备 Shizuku / root 权限（与创建应用虚拟窗口的前置条件相同）；没有 shell 权限时无法切换默认输入法。
  - 隐形输入法占用默认输入法期间，手机本机的文本框也看不到它的软键盘（只持续到空间键盘关闭或切回手机键盘）。
  - 如果期间用户手动换了默认输入法，关闭时会尊重用户选择，不再改回去。
  - 仍是离线词频模型：没有云端长句语言模型 / 联想 / 双拼 / 笔画 / 手写 / 语音，也还没有「添加自造词」的交互入口；
    简拼和模糊音是开关式候选扩展，不是完整 Rime 拼写方案。
  - 启动器搜索框可以输入中文，但应用匹配仍按应用名 / 包名包含关系过滤，未做中文别名或拼音首字母搜索。

离线渲染预览（`SpaceKeyboardPainter`，候选条 + 中文模式键盘）：

![空间键盘中文输入预览](docs/media/starv-view/kb-zh-full.png)

> 真机验证情况：已在小米 17 Pro（Android 17）上确认 `ime list -a` 能识别 `com.hayeco.flipspaces/.spatial.SpaceImeService`，
> `ime enable / ime set` 可切换并可恢复原输入法；临时切到该隐形输入法后系统绑定服务并收到 `input started`
> （`com.android.settings` / `com.miui.home`）。rime-ice 离线词库也已在同一台手机的真实 APK 资源上加载验证：
> 首次读取 `phrases.bin + prefix.bin` 约 84 ms（414 个音节 / 775,494 个拼音键），`nihao` / `shijian` / `weixin` /
> `weix` / `zhongg` / `kongjianjianpan` / `abalaqiya` 等查询结果全部符合预期，平均单次候选查询约 0.7 ms。
> 本次验证时 StarV View 眼镜未连接，**眼镜内候选条显示、点选上屏和跨窗口 IME 切换流程尚未在眼镜上实拍验证**；
> 离线预览与单测覆盖了拼音组词、补全、候选条点击、标点、退格 / 回车 / Esc 与语言切换。

## 首次准备

Pocket XR 需要启用系统设置里的「无线调试」并完成配对（用于通过 Shizuku 创建应用虚拟显示屏）：

1. 手机「设置 → 更多设置 → 开发者选项 → 无线调试」打开，进入「使用配对码配对设备」，输入配对码完成配对。
2. 按 App 内「设置」页提示启动 Shizuku（或在「打开空间」前确认 Shizuku 已就绪，
   App 主界面会提示「眼镜已连接」/「请启动 Shizuku 以使用应用窗口」）。
3. 未启动 Shizuku 时空间仍可打开，但不会创建 App 虚拟窗口（只显示占位）。

## SAO 风格眼镜 UI

眼镜内的 UI 现在是《刀剑神域》Aincrad HUD 风格（琥珀 / 橙色高亮、切角玻璃、六边形网格、角括号）：

<table>
  <tr>
    <td><img src="docs/media/starv-view/sao-launcher.png" width="420" alt="SAO 风格启动器"></td>
    <td><img src="docs/media/starv-view/sao-control-center.png" width="420" alt="SAO 风格控制中心"></td>
  </tr>
  <tr>
    <td align="center">SAO 启动器：SAO 字体时钟、切角玻璃 Dock、八边形 3D / 控制面板按钮</td>
    <td align="center">SAO 控制中心：切角玻璃、琥珀描边、六边形底纹、角括号</td>
  </tr>
  <tr>
    <td colspan="2" align="center"><img src="docs/media/starv-view/sao-keyboard.png" width="760" alt="SAO 风格空间键盘"></td>
  </tr>
  <tr>
    <td colspan="2" align="center">空间键盘：切角键帽、琥珀描边、SAO 字母键与强调条</td>
  </tr>
  <tr>
    <td colspan="2" align="center"><img src="docs/media/starv-view/kb-zh-full.png" width="760" alt="空间键盘中文拼音候选条"></td>
  </tr>
  <tr>
    <td colspan="2" align="center">中文输入模式：拼音候选条浮在键盘上方，中 / 英切换键位于空格右侧</td>
  </tr>
</table>

以上三张为 `LauncherArt` / `ControlCenterPainter` / `SpaceKeyboardPainter` 的离线渲染预览图（见
[`docs/SAO-THEME.md`](docs/SAO-THEME.md)），并非眼镜实拍；真机上还会叠加 GL 层的六边形网格与窗口四角 HUD 括号。
空间通知横幅的 SAO 风格预览见上文「空间通知 HUD」的 [`note-hud.png`](docs/media/starv-view/note-hud.png)。
SAO 字体来自 [`SAO-UI/sao-assets`](https://github.com/SAO-UI/sao-assets)，仅作非商业粉丝皮肤使用，来源与回滚方式见
[`docs/SAO-THEME.md`](docs/SAO-THEME.md)。

## 实机截图

以下截图通过 `adb screencap -d <眼镜物理屏 id>` 直接抓取 StarV View（XGG010C）眼镜显示屏画面，
测试机：小米 25098PN5AC（Android 17）。这些是没有换 SAO 皮肤前拍的旧版蓝色 UI 实拍，仅用于展示
StarV View 的 3DoF / 120 Hz / 固件显示设置功能。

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
  <tr>
    <td colspan="2" align="center"><img src="docs/media/starv-view/06-control-center-starv-display.png" width="720" alt="控制中心底部眼镜显示：亮度进度条、色彩模式，已去掉单独的 2D / 3D 按钮"></td>
  </tr>
  <tr>
    <td colspan="2" align="center">控制中心底部「眼镜显示」：只保留亮度 7 / 10 进度条（− / ＋）与色彩模式 1；2D / 3D 已合并到启动器 3D 按钮</td>
  </tr>
  <tr>
    <td><img src="docs/media/starv-view/07-launcher-3d-off.png" width="420" alt="启动器 3D 按钮：3D · 关（固件 2D，1920×1080）"></td>
    <td><img src="docs/media/starv-view/08-launcher-3d-on.png" width="420" alt="启动器 3D 按钮：3D · 开（固件 3D 左右分屏，3840×1080）"></td>
  </tr>
  <tr>
    <td align="center">启动器 3D 按钮「3D · 关」：Space 2D + 固件 2D（1920×1080 @ 120 Hz）</td>
    <td align="center">启动器 3D 按钮「3D · 开」：Space 左右分屏 3D + 固件 3D（3840×1080 @ 60 Hz）</td>
  </tr>
</table>

<table>
  <tr>
    <td align="center"><img src="docs/media/starv-view/sao-boot-xr.png" width="720" alt="StarV View 眼镜 Space 里的 SAO LINK START 开机动画（真机截图）"></td>
  </tr>
  <tr>
    <td align="center">StarV View 眼镜 Space 启动时的 SAO「LINK START」标题卡（1920×1080，眼镜端隐藏「轻触跳过」）</td>
  </tr>
</table>

## 外接屏 120 Hz（小米 MIUI / 索尼 Xperia 被锁 60 Hz 的解法）

StarV View 支持 1920×1080 @ 60 / 90 / 120 Hz。不同手机厂商会用自己的外接输出策略把外接 HDMI / DP 屏
压在 60 Hz；下面分别列出已验证的小米与索尼处理方式。

### 索尼 Xperia（SO-53B，Android 13，已在真机验证）

索尼通过 **游戏增强器 → USB 外部输出 → 视频** 控制 USB-C 外接视频输出，参数保存在 `Settings.Secure` 的
`somc.displayport_mode`：

- `0`：自动匹配输出设备（Sony 默认，外接 StarV View 时仍会停在 60 Hz）
- `1`：优先分辨率（最高 4K，刷新率限制 60 Hz）
- `2`：**优先刷新率**（Full HD 及以下输出 120 fps，适合高刷新率外接屏 / 眼镜）
- `3`：省电优先（Full HD / 60 Hz 上限）

开启步骤：

1. 通过系统 UI 设置：**游戏增强器 → USB 外部输出 → 视频 → 优先刷新率**；或者用 adb 写入：

   ```bash
   adb shell settings put secure somc.displayport_mode 2
   ```

2. **拔掉并重新插上 USB-C / 眼镜线**。索尼在修改这个设置后会提示 “Changes are applied after you reconnect
   the cable after changing these settings”，不重插不会应用新的 DP 输出模式。
3. 如果外接输出仍不是 120 Hz，在游戏增强器里把游戏模式设为 **性能优先（Performance preferred）** 或自定义刷新率
   120 Hz 以上。该设置与小米的 `vendor.display.support_builtin_high_fps_when_pluggable_connected` 无关，
   也不要给索尼手机安装小米的 `starv_high_refresh` 模块。

客户端侧本 fork 同步修复了 `SpaceActivity.voteFrameRate()`：请求切换显示模式时记录目标模式的
`wantedRefreshHz`，并让 `Surface.setFrameRate()` 直接按目标刷新率（120 Hz）投票，而不是等系统先把眼镜切成
120 Hz 后才投 120 Hz。Sony Android 13 上仅设置 `preferredDisplayModeId` 时 SurfaceFlinger 可能仍按旧 surface
投票把外接屏留在 60 Hz；补丁后 `SpaceActivity` 会在 `askForStereoMode()` 里立即按目标模式投票。

**验证**：重新插上眼镜后，`FlipSpaces/Mode` 日志应显示眼镜只有 `1920x1080@120 (current)` 模式，
`FlipSpaces/Space` 应看到 `head timing: 120 Hz`、`glasses frame clock: locked period 8.33–8.41 ms`、
`perf: 116–120 fps`。在本 fork 的 SO-53B 实测中，重插眼镜后 Space 自动进入 `1920x1080@120`。

### 小米 MIUI / HyperOS

在小米 MIUI / HyperOS 上 Pocket XR 请求 120 Hz 会被系统拒绝，眼镜屏固定跑 60 Hz：

- `dumpsys display` 中 Display 2 的投票是 `PRIORITY_MIUI_REFRESH_RATE -> mMinRefreshRate=0.0, mMaxRefreshRate=60.0`，App 的 `preferredDisplayModeId=120` 请求进不去（`DisplayModeDirectorImpl: Invalid displayId: 2, only 0 and 1 are supported`）；
- 原因在 `miui-services.jar` 的 `com.android.server.display.mode.DisplayModeDirectorImpl#getMiuiRefreshRateRange()`：
  `if (!mBspSupportExtraDisplayHigRefreshRate && mExternalDisplayActuallyEnabled) return (0, 60)`；
  其中 `mBspSupportExtraDisplayHigRefreshRate` 取自系统属性 `vendor.display.support_builtin_high_fps_when_pluggable_connected`（小米默认 `0`）；
- 该属性为 `1` 时改走 `shouldConvertRefreshForDpHigh()`，上限取 `Settings.Secure` 的 `miui_refresh_rate`（小米默认 120），外接屏即可跑满 120 Hz。

**前提**：手机已 root（本 fork 在小米 25098PN5AC + KernelSU Next 上验证通过）。`miui_refresh_rate` 保持 120（默认即是），
`external_display_connected=1` 由系统在插上眼镜后自动写入。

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

## 多窗口画面冻结修复（HyperOS 4 SurfaceFlinger bug，需 root）

开了 120 Hz 后同时开 ≥2 个虚拟屏窗口时，会出现「一个窗口激活、其它窗口画面不刷新，但声音 / 触控正常」，触摸松手回 60 Hz 后恢复。这是 HyperOS 4（实测 `OS4.0.10.0.XBLCNXM`，Android 17）系统的问题：小米改写的 `libsurfaceflinger.so` 在 `SurfaceFlinger::addOutputsToRefreshArgs()` 里用一个全 SF 共享的计数器对虚拟屏做跳帧门控，120 Hz pacesetter + 两个 60 Hz 虚拟屏时，遍历顺序里第一个虚拟屏永远被跳过、第二个每帧都合成。

修复：用 KernelSU 模块 `starv_vds_gate_fix` 把设备自己的 `libsurfaceflinger.so` 打 1 条指令补丁（`0x511cd8: cbz w8, …` → `b …`，让门控永远放行），开机由 `post-fs-data.sh` bind mount 覆盖。补丁脚本与模块模板见 [`tools/ksu-module/starv_vds_gate_fix/`](tools/ksu-module/starv_vds_gate_fix)，完整证据链 / 反汇编 / 安装 / 回滚见 [`docs/virtual-display-freeze-fix.md`](docs/virtual-display-freeze-fix.md)。

注意：补丁按当前系统构建的 `libsurfaceflinger.so`（sha256 `14dfd52d…0f4ea6`）做 4 字节替换，系统 OTA 更新后需重新用设备新库生成补丁库。
## 从源码构建

环境：JDK 17+、Android SDK Platform 37、NDK 27.0.12077973、CMake 3.22.1（Gradle 9.8.2，仓库无 `gradlew`）。

```bash
# 单测（含 StarVViewProtocolTest / GlassesModel0110Test / Tour150Test）
gradle :core:test

# 编译 APK
gradle :app:assembleRelease     # 产物 app/build/outputs/apk/release/app-release.apk
```

## 相对上游的改动

- 新增 `core/.../spatial/StarVViewProtocol.kt`、`app/.../spatial/StarVViewLink.kt`、`core/src/test/.../StarVViewProtocolTest.kt`
- 修改 `GlassesProfile.kt`、`HeadTracker.kt`、`SpaceStore.kt`、`WideCanvas.kt`、`Tour.kt`、`app/src/main/res/xml/usb_glasses.xml`
- 新增枚举 `GlassesModel.STARV_VIEW`（默认轴向 `AxisMap.XRIGHT_ZUP_YFRONT`，FOV 50°），`Tour` 标为未列出 / 未测试
- 眼镜显示控制：新增 StarV View 固件 HID 控制（亮度 / 色彩模式 / 2D-3D）；2D/3D 联动到启动器 3D 按钮（`SpaceActivity.switchView` 同时写 `SpaceStore.view` 和 `StarVViewControl.set2D3D`），控制中心和手机触控板菜单只保留亮度 / 色彩模式；StarV 不再由 `followGlasses` 反向覆盖视图，避免切换固件时短暂回退 2D
- 通知内置：`settings.gradle.kts` / `app/build.gradle.kts` 始终打包 `:addon-play`，`AddonLink.BUILT_IN = true`，并统一采用 Play 版内置组件的文案；主 APK 自带 `NotesListener`、`PointerAccess`、`SetupActivity`、`LinkService`，无需单独 Add-on；`PhoneNotifications.update` 增加行数日志便于排查
- 3DoF 稳定性：`StarVViewLink.close()` 保留线程中断标记并只在仍持有当前 link 时发送停流命令，`HeadTracker.stop()` 同步关闭 USB HID link，`stream()` 增加 generation 检查，避免旧追踪线程残留并与新线程抢 USB HID 接口；实测单线程稳定约 508 Hz，读取间隔 p95 约 2.4 ms
- IMU 省电：反编译 MyVU `libsv_hid.so` 得到 IMU 频率设置命令，新增 `StarVViewProtocol.setImuFrequency()` / `imuFrequencyCode()` 与单测 `StarVViewProtocolTest`；`StarVViewLink` 启动追踪后请求 `IMU_RATE_HZ = 200f` 并在日志打印 `imuRate=200Hz=...`
- SAO 风格眼镜 UI：新增 `SaoLook.kt` 与 `res/font/sao_ui*.otf`，修改 `Look.kt` / `LookType.kt` / `LauncherArt.kt` / `LauncherGl.kt` / `ControlCenterPainter.kt` / `SpaceKeyboardPainter.kt` / `SpaceRenderer.kt` / `GlKit.kt`；补充 `docs/SAO-THEME.md`、`docs/LICENSES.md` 与离线渲染预览图
- 空间通知 HUD：新增 `core/.../spatial/NotificationHud.kt`（`NotificationHud` 队列与 4.2 秒显示时序、`NotificationAlertTracker` 新通知检测、`NotificationHudLayout` 顶部 32° × 9° 面板与关闭区命中）与 `app/.../spatial/NotificationHudPainter.kt`（1280×360 SAO 玻璃卡片），修改 `PhoneNotifications.kt`、`AddonLink.kt`、`SpaceRenderer.kt` 与中英文 `strings.xml`；监听器重连 / 清除时只做基线同步，不弹旧通知；补充 `NotificationHudTest`、`NotificationHudShotsTest` 与预览图 `note-hud.png`
- 空间键盘中文输入：新增 `core/.../spatial/PinyinLexicon.kt`、`app/.../spatial/AssetPinyinLexicon.kt`、`PinyinUserStore.kt`、`SpaceImeService.kt`、`SpaceImeController.kt`、`res/xml/space_ime.xml` 与离线词典 `assets/pinyin/{chars.tsv,phrases.bin,prefix.bin,abbr.bin}`（`tools/pinyin/build_pinyin_lexicon.py` 生成）；修改 `SpaceKeyboard.kt`（中文模式、候选分页 / 数字选词 / 候选条、`Language`/`Commit` 动作）、`SpaceKeyboardPainter.kt`（中文键帽、候选条绘制与页码翻页）、`SpaceStore.kt`、`SpaceRenderer.kt`（IME 策略 `LOCAL/HIDE/FALLBACK`、IME 切换与恢复、候选条纹理、`setComposingText` 组合同步、提交文本与粘贴兜底）、`SpaceImeService.kt`（`setComposingText` / `clearComposing` / `onUpdateSelection`）、`TrackpadMenu.kt` / `TrackpadViews.kt` / `TrackpadActivity.kt`（简拼 / 模糊音开关）、`PanelHost.kt` / `PanelHostService.kt` / `IPanelHost.aidl`（新增 `displayImePolicy` 与 `setInputMethod`，面板服务版本 21）、`FlipSpacesApp.kt`（启动恢复原输入法）、`XrLauncher.kt` / `SpaceLauncher.kt`（整词提交）、AndroidManifest 与中英文字符串；补充 `SpaceKeyboardChineseTest`、`SpatialKeyboardShotsTest` 中文预览与 `kb-zh-full.png`
- rime-ice 离线词库升级：将原 `phrases.tsv`（5.1 万拼音键 / 8.1 万候选）替换为 rime-ice `base + ext + others + 8105`（775,494 拼音键 / 870,453 候选）；新增 `core/.../spatial/PinyinPhraseIndex.kt` 与 `BinaryPinyinPhraseIndex.kt`（分块二分 + 预排前缀表），`SimplePinyinLexicon` 改为查 `PinyinPhraseIndex`（旧 `Map` 构造器保留给单测），`AssetPinyinLexicon` 直接读取 `phrases.bin` / `prefix.bin`；`SpatialKeyboardShotsTest` 增加新词库与前缀补全断言，新增 `BinaryPinyinPhraseIndexTest`
- 中文本地化：补齐简体 / 繁体中文最后 25 条漏翻（XREAL Eye 手部追踪、重新校准眼镜、Steady 宽屏提示、触控板打开失败等；`zh-rCN` / `b+zh+Hans` / `zh-rTW` / `b+zh+Hant` 四套中文资源均为 1852/1852 条）；残留的 `Bluetooth` 统一为“蓝牙 / 藍牙”；开发者选项提示改为中文选项名（强制启用桌面模式 / 启用自由窗口 / 强制将活动设为可调整大小）；Shizuku 安装步骤不再写死 Google Play，适配无 GMS 的国内手机
- 上游 1.9.6 合并：基于上游 `20bfbeb1af`（v1.9.6）合并，手工解决 `app/build.gradle.kts`、`TrackpadViews.kt`、`SpaceActivity.kt`、`SpaceRenderer.kt`、`TrackpadMenu.kt`、`TrackpadMenu126Test.kt` 六处冲突：保留 StarV 2D/3D 联动、`starvOffered` 亮度 / 色彩菜单、SAO / 通知 HUD / 空间键盘中文输入，同时并入 XBX 2D/3D（`xbxShown`、`XbxStereo`）、`ResizeLockGuard`、`StaleDensity`、`CardText`、保存日志到下载目录等更新；`SpaceRenderer` 保留通知与中文词库所需的全部导入
- 上游 1.9.8 合并：基于上游 `43a536e3`（v1.9.8）合并，冲突只在 `app/build.gradle.kts` 与 `README.md`（README 保留 fork 版本）；自动合入的 `HeadTracker.kt` 中 StarV View 分支已确认在 `OneNetworkLink.check` 之前直接返回，不受 XREAL One 网络逻辑影响
- SAO 开机动画：新增 `SaoBootAnimationView.kt`（Canvas 矢量绘制，不增加图片资源、无音效），`TrackpadActivity` 冷启动时用 `addContentView` 叠在触控板之上，2.6 秒后自动移除，轻触即跳过；`SpaceStore.saoBootAnimation` 默认开启，手机菜单「SAO 开机动画」可关闭；`SaoBootAnimationShotsTest` 离线渲染 4 个时间点预览。XR 眼镜端同一动画也接入 `SpaceActivity` / `SpaceRenderer`（`enableSaoBoot` / `skipSaoBoot`，GL 纹理全屏绘制，3D 时逐眼绘制，眼镜端 `showSkipHint = false`）；Space 正常画面在卡片后方同步渲染，卡片结束后无缝衔接启动器；真机验证图见 `docs/media/starv-view/sao-boot-xr.png`
- PC 屏幕支持带鱼屏（v1.9.13-starv-view.2，versionCode 425）：`PcScreenShape.SIZES` 新增带鱼屏预设 `2560×1080`（21:9）、`3440×1440`（21:9）、`3840×1600`（24:10）、`3840×1080`（32:9），都在 3840 宽 / 3840×2160 面积上限内；设置页在原有“屏幕尺寸”下新增一行“带鱼屏 / Ultrawide”分段选择。`PcScreenShape.streamSize()` 让固定尺寸（含带鱼屏）在电脑不支持虚拟屏或选“电脑自己的屏幕”时也按所选分辨率向电脑请求画面（例如 Sunshine 串 3440×1440 主屏），不再强制压成 1920×1080；`window` 模式无虚拟屏时保持旧行为。画面适配、鼠标坐标映射、码率（按像素缩放、上限 150 Mbps）和帧率自动判断复用现有逻辑。新增 `PcScreenShapeTest` 带鱼屏预设与主屏固定分辨率用例，`:core:test`、`:app:assembleRelease` 及 `PcScreenShapeTest` / `PcScreenOwnScreenTest` / `PcScreenQualityTest` / `PcScreenFitTest` 通过；尚未真机/真实带鱼屏主机验证。
- 上游 1.9.13 合并（v1.9.13-starv-view.1，versionCode 424）：基于上游 `572a4fb4`（v1.9.13，含 1.9.12 全部更新）合并，手工解决六处冲突：`build.gradle.kts` 版本升到 424；`IPanelHost.aidl` 保留上游 50–53（`filmWindow` / `filmSlides` / `slideFilm` / `promptToPhone`），fork 的 `displayImePolicy` / `setInputMethod` 顺延为 54 / 55；`PanelHost.kt` 的 `SERVICE_VERSION` 升到 28（27 + fork 中文输入接口）；`HeadTracker.kt` 保留 XREAL 插入时的 `GlassesStart.seen` 与 StarV `isStarV` / `starV` 分支；`TrackpadActivity.kt` 同时保留熄屏黑幕字段与上游新增的 `filmBar`；`SpaceRenderer.kt` 两处冲突合并 `noteHudHit` 与 `onFilmClose`、`noteHudTexture` 释放与 `filmCloseIcon = null`。合入内容：1.9.12 Netflix/Cinema/Steady 模式、Google 登录弹窗转手机屏、壁纸场景缓存与持久化、启动器图标防抖、XREAL 拔插与 3D 稳定性；1.9.13 帧完成信号改用 Android 查询（修部分骁龙 Android 17 机型 Space 闪退）、DeX 切回 3D 后自动拉回 Space、16 KB 页面配对库升级。验证：`:core:test` 全部通过、`:app:assembleRelease` 通过，`SettingsShotsTest` / `WallpaperAssetsTest` / `FixedModeHeadTrackerTest` / `PhoneScreenOffTest` / `SaoBootAnimationShotsTest` / `ControlCenterShotsTest` / `NotificationHudShotsTest` 通过；本轮手机 ADB 端口已变化未重新连上，尚未真机安装验证。
- 上游 1.9.11 合并（v1.9.11-starv-view.1，versionCode 404）：基于上游 `093ea222`（v1.9.11，含 1.9.9 / 1.9.10 全部正式更新）合并，手工解决两处冲突：`app/build.gradle.kts`（保留 fork 版本号历史并升到 404）与 `HeadTracker.kt`（保留 StarV View 的 `starv` / `nonViture` 分支与 `streamViture` 末尾 `vitureInterfaceAfter` 条件，同时采用上游 `ended()` 生成器存活判断替代旧的 `isInterrupted` / 本地 generationCheck——上游把“停止的读取器遇到干扰异常后仍继续运行”的根因统一封装进 `TrackerGeneration.isLive`，覆盖 StarV / VITURE / RayNeo / XREAL 全部路径）；自动合入 `SpaceRenderer.kt`、`PanelDisplays.kt`、`strings.xml` 等无冲突。合入内容：1.9.9 壁纸首帧立显 / 配对码关闭提示 / DeX 黑屏引导；1.9.10 壁纸场景缓存与生成进度 / PC 屏幕改尺寸保活；1.9.11 拔插眼镜后旧头追读取器真正退出（修窗口抖动）、VITURE Luma Ultra 侧摄像头、手部滚动松手防跳；保持 SAO 开机动画 / 熄屏播放黑幕 / 截图 / 固定屏幕（无追踪）/ 通知 HUD / 中文拼音输入等全部 fork 功能。验证：`:core:test` 全部通过、`:app:assembleRelease` 通过、`SettingsShotsTest` / `WallpaperAssetsTest` / `FixedModeHeadTrackerTest` / `PhoneScreenOffTest` / `SaoBootAnimationShotsTest` 通过；SO-53B 真机覆盖安装后启动进入 What's New 页面、进程存活无崩溃。
- 启动闪退修复（v1.9.8-starv-view.11）：v10 在索尼 SO-53B（Android 13）上启动约 2.6 秒后崩溃（`ViewGroup.dispatchGetDisplayList` 空指针）。根因是 `SaoBootAnimationView.onDraw` 到时长后直接调用 `finish()` → `removeView(boot)`，在 `ViewGroup` 遍历子视图生成显示列表的途中移除自身；现改为 `post { finish() }` 到下一轮消息循环再移除（`finishPosted` 防止重复投递）。同时 `TrackpadActivity.setPhoneBlackout` 改为只有真正进入熄屏时才创建并 `addContentView` 黑色遮罩，启动时不再往视图树里多挂一个 GONE 视图。已在 SO-53B 真机用 debug 版验证：启动 9 秒不崩、`PHONE_SCREEN` 广播后黑幕生效、`input tap` 触摸亮屏 8 秒并自动复黑，整链日志正常。
- 熄屏播放触摸唤醒修复（v1.9.8-starv-view.10）：旧实现用 `SurfaceControl.setDisplayPowerMode(0)` 关内置屏电源，在索尼 SO-53B 上会同时断掉触摸输入，`TrackpadActivity.dispatchTouchEvent` 收不到触摸、`wakeTemporarily` 永不触发导致黑屏后无法唤醒。改为屏幕电源保持 ON：`PhoneScreenOff` 新增 `attach/detach` 监听，`set(true)` 通知已附加的 `TrackpadActivity` 显示全屏纯黑遮罩、隐藏 trackpad 绘制并把窗口 `screenBrightness` 设为 0；触摸仍会送达 `dispatchTouchEvent` 并唤醒 8 秒（隐藏黑幕、恢复默认亮度 `-1`、显示触控板），8 秒后重新盖黑；关闭模式 / 退出 Space / 拔眼镜 / Activity 销毁时恢复。无监听时（调试广播等）仍回退 `PanelHost.phonePanel` 旧路径；新增 Robolectric 单测 `PhoneScreenOffTest`（开黑幕、触摸亮 8 秒、亮屏期间触摸透传、8 秒后复黑、关模式恢复）
- 截图（v1.9.8-starv-view.9）：`ControlCenter` 新增 `ControlItem.Screenshot` / `ControlCenterAction.TakeScreenshot`，标题栏键盘图标右侧增加取景框按钮，点击时先 `close()` 把控制中心排除在画面外；`SpaceCapture` 扩展为支持 `request()` 按需截图，复用 `GLES30.glReadPixels` 读回成品帧，通过 MediaStore 写入 `Pictures/Pocket XR/PocketXR_yyyyMMdd_HHmmss.png`（Android 10+ 无需存储权限），3D 左右分屏时裁出左眼，完成后经 `SpaceSession.screenshotSaved` 在眼镜底部显示「截图已保存到相册 / 截图失败」；保留 adb flag 调试截图（仍保存双眼）；补充 `ScreenshotTest` 与控制中心离线预览
- 熄屏播放控制中心自动关闭（v1.9.8-starv-view.8）：`SpaceRenderer.controlPress` 处理 `TogglePhoneScreenOff` 时，若切换后 `PhoneScreenOff.isOn`（面板确实熄灭）则调用 `controls.close()` 收起控制中心，并记录 `Screen off mode on: Control Center closed`；关闭熄屏播放时保持控制中心打开
- 固定屏幕模式（v1.9.8-starv-view.7）：`FollowMode` 新增 `FIXED`（常显可用，名「固定屏幕 / Fixed」，副标题「无追踪 / No tracking」），`FollowView.update/relative` 在 Fixed 下强制单位姿态、忽略任何输入姿态；`HeadTracker` 新增 `setFixedMode(context, on)`：开启时立刻移除停止延迟回调并 `stop()` 关闭链路、清空姿态，同时在 `acquire()` / `setEnabled()` / `restart()` 中阻止重启，关闭时在用户仍持有且设置总开关开启时恢复读取（不改写设置里的 `headTracking`）；`SpaceRenderer` 在 `live` / `sceneHead` / `trackedNow` / 瞄准 yaw 中屏蔽 Fixed 姿态，`setFollow` 切换 Fixed 时调用 `setFixedMode` 并 `follow.recentre()`；`SpaceActivity.startSpace/stopSpace` 和 `TrackpadActivity.followChosen` 接入；`SpaceControlPanel` 四列重排并扩宽背板，`ControlCenter` 四段跟踪选择器使用短标签，`TrackpadViews` 模式超过 3 个时改为纵向堆叠；`GlassesCheck` 增加 `Fix.POCKET_FIXED` 提示，`TrackingBeat` 在 Fixed 下输出 ok；补充 `FixedModeTest`、`FixedModeHeadTrackerTest`、`ControlCenterShotsTest` `cc-fixed.png` 预览和多语言短标签
- 熄屏播放 P0（v1.9.8-starv-view.6）：新增 `app/.../spatial/PhoneScreenOff.kt`（`SCREEN_DIM_WAKE_LOCK` + `PanelHost.phonePanel(false)`，触摸临时亮屏 8 秒后再次熄屏，Space 停止 / 销毁时恢复面板）；`ControlCenterState` 增加 `phoneScreenOff` / `phoneScreenOffOffered` 与 `ControlItem.PhoneScreenOff` / `ControlCenterAction.TogglePhoneScreenOff`，`ControlCenterLayout` 在标题栏键盘左侧增加 `PHONE_OFF_W` 按钮，`ControlCenterPainter` 绘制手机 + 斜线图标；`SpaceRenderer` 接入开关与提示，`TrackpadActivity` 触摸唤醒并吞掉仅用于唤醒的触摸；补充 `PhoneScreenOffControlTest`、`ControlCenterShotsTest` 熄屏预览与中英文字符串；调试版新增 `PHONE_SCREEN` 广播用于无眼镜测试面板关闭 / 恢复
- 空间键盘中文 P0（v1.9.8-starv-view.5）：`PinyinPhraseIndex` 新增 `ScoredWord` / `exactScored` / `abbreviation`，`BinaryPinyinPhraseIndex` 读取 `abbr.bin`；`SimplePinyinLexicon` 的 `compose()` 改用词库真实词频分数、增加简拼 / 模糊音开关与用户词频回调；`build_pinyin_lexicon.py` 生成 `abbr.bin`（277,884 个声母键 / 541,105 个候选，约 10.6 MB，原 `phrases.bin` / `prefix.bin` 不变）；`SpaceKeyboard` 候选按 9 个一页分页（最多 36 个）、`‹ ›` 翻页热区、数字键 1–9 选词、选词写入用户词频，`SpaceKeyboardPainter` 绘制页码箭头；新增 `PinyinUserStore`（SharedPreferences 用户调频，最高 +180）并在 `SpaceStore` / 触控板菜单增加「拼音简拼」「模糊音」开关；`SpaceIme` 新增 `setComposing` / `clearComposing` / `onUpdateSelection`，`SpaceRenderer` 每帧把拼音同步为组合文本；补充 `BinaryPinyinPhraseIndexTest` 与 `SpaceKeyboardChineseTest` 的简拼、模糊音、用户调频、分页与数字选词用例
- 索尼 Xperia 120 Hz：`SpaceActivity.kt` 新增 `wantedRefreshHz`，`voteFrameRate()` 在目标模式尚未生效时按目标模式的刷新率给 surface 投票，并在 `askForStereoMode()` 检测到目标模式变化时立即重新投票；配合索尼游戏增强器的 `somc.displayport_mode=2`（优先刷新率）与重新插拔线缆，SO-53B 上实测 Space 进入 `1920x1080@120`（详见上文「外接屏 120 Hz」）
- 其余见 `git log`（本 fork 基于上游 `572a4fb4`，v1.9.13；上一基线 `093ea222`，v1.9.11；此前 `43a536e3`，v1.9.8；`20bfbeb1`，v1.9.6）

## 已知限制

- 仅 **3DoF** 头部追踪（无 6DoF、无手势 / 手部追踪），画面按 2D / 左右分屏 3D 处理。
- 3D 左右分屏固件为 3840×1080 @ 60 Hz，2D 固件为 1920×1080 @ 120 Hz；60 Hz 模式下头部追踪的 pose-to-photons 延迟会高于 120 Hz。
- 小米 MIUI / HyperOS 默认把外接屏刷新率锁在 60 Hz，需按上文小米章节开启 120 Hz；索尼 Xperia 默认外接输出策略也会停在 60 Hz，需按索尼章节设置「优先刷新率」并重新插拔线缆。
- 已在小米 25098PN5AC（Android 17）与索尼 SO-53B（Android 13）+ StarV View（XGG010C）上完成真机验证；其他机型 / 系统未测试。
- 空间键盘中文输入的隐形输入法服务已在小米 17 Pro 上验证注册与绑定，离线词库也已在 APK 内通过单测与加载验证；但眼镜内候选条显示 / 点选和跨窗口提交尚未在 StarV View 上实拍验证；中文输入依赖面板服务的 Shizuku / root shell 权限切换默认输入法。
- 熄屏播放是「手机全屏黑幕 + 窗口亮度 0 + 保持系统唤醒」，不是 Android 真正锁屏 / Doze，也不是物理关闭面板电源：显示驱动仍在刷新，省电幅度弱于真关屏（在索尼 SO-53B 上关面板电源会同时断掉触摸，所以必须保持电源 ON 才能触摸唤醒）。`PhoneScreenOffTest` 已覆盖黑幕 / 8 秒唤醒 / 复黑 / 透传 / 退出恢复；已在索尼 SO-53B 真机上用 debug 广播 `PHONE_SCREEN` 验证「黑幕 → 触摸亮 8 秒 → 8 秒后自动复黑」整链（未接眼镜，控制中心按钮在眼镜里的实际点击仍待接眼镜时确认）。
- 固定屏幕模式已通过 `FixedModeTest`、`FixedModeHeadTrackerTest`（验证线程停止 / acquire 不重启 / 退出恢复）与 `ControlCenterShotsTest` 离线预览；测试时 StarV View 未连接，尚未在眼镜上实拍「窗口锁死 + 不再读取 IMU」的整链效果。
- 截图功能已通过 `ScreenshotTest`（按钮布局 / 点击关闭控制中心）与 `ControlCenterShotsTest` 离线预览；测试时手机 ADB 未连接，尚未真机安装验证「按按钮 → 保存相册 → 底部提示」整链效果。

## 致谢与许可

- 上游：[pocket-xr/pocket-xr](https://github.com/pocket-xr/pocket-xr)（Pocket XR）
- StarV View 适配原作者：[fuyuhuan/meizu-starv-view](https://github.com/fuyuhuan/meizu-starv-view)
- SAO 字体素材：[SAO-UI/sao-assets](https://github.com/SAO-UI/sao-assets)；风格参考：[lurenjia-l/dsh-sao-ui](https://github.com/lurenjia-l/dsh-sao-ui)（详见 [`docs/SAO-THEME.md`](docs/SAO-THEME.md)）
- 许可：**GPL-3.0**（见 [LICENSE](LICENSE)）。本 fork 与 XREAL、VITURE、RayNeo、魅族均无关联；SAO 主题为非官方粉丝向 UI，与《刀剑神域》版权方及 SAO Utils 作者无关联。