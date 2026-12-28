# SAO 风格眼镜 UI（刀剑神域 / Aincrad HUD 主题）

本 fork 在保留 Pocket XR 全部交互与布局的前提下，把眼镜里的空间 UI 换成了《刀剑神域》风格的 Aincrad 琥珀色 HUD。
所有 HUD 图形（切角玻璃、六边形网格、四角括号、准星、分段条）都是本仓库用 Android Canvas / OpenGL 着色器现画的，
没有拷贝任何第三方图片素材。

## 改了哪些画面

| 画面 | 文件 | 改动 |
| --- | --- | --- |
| 全局配色 | `core/.../Look.kt` | 冷蓝玻璃换成暖黑玻璃 + 琥珀 / 橙色高亮（`ACCENT=#FF8A1E`、`ACCENT_INK=#FFD08A`、`RIM=#33FFC266`），眼镜和手机端共用色板同步变暖 |
| 字体 | `app/.../ui/LookType.kt`、`res/font/sao_ui*.otf` | 新增 SAO UI 字体 `sao` / `saoBold`，用于时钟、数字、键盘字母和 HUD 标签；中文仍回落到系统字体 |
| HUD 工具 | `app/.../spatial/SaoLook.kt` | 调色板、切角路径 `cutPath`、`glassFill` / `glassRim`、`brackets`、`hexGrid`、`tag`、`hpBar`、`tickPair`、`ink` |
| 启动器 | `LauncherArt.kt`、`LauncherGl.kt` | 背景六边形网格 + 刻度环 + `SAO // SYSTEM` / `LINK START` 标签；切角玻璃状态条与 Dock；八边形切角按钮；SAO 字体时钟；橙色选中态 |
| 控制中心 | `ControlCenterPainter.kt` | 切角 SAO 玻璃主卡片、琥珀描边、角括号、六边形网格、`SYSTEM // SAO` 标签；顶部时间用 SAO 粗体；所有控制项切角玻璃与橙色高亮 |
| 空间键盘 | `SpaceKeyboardPainter.kt` | 切角玻璃卡片和键帽、琥珀描边、SAO 粗体字母键、F / J 定位橙条、切角强调条 |
| 窗口 HUD | `SpaceRenderer.kt` | 每个应用窗口内侧画四角琥珀括号、顶部橙色中心标记与刻度、底部青色双条、左侧细橙线 |
| 准星 | `SpaceRenderer.kt`、`GlKit.kt` | `CIRCLE_SAO` 着色器分支：四段对角弧 + 四向刻度 + 菱形中心，配黑色底衬；按压 / 进度 / 握持填充逻辑保留 |
| 空间通知 HUD | `NotificationHudPainter.kt`、`NotificationHud.kt` | 视野上方 32° × 9° 切角暖黑玻璃横幅：六边形网格、琥珀描边与外角括号、橙色应用图标环、`新通知接入 // 应用名` 标签、粗体标题 + 两行正文、排队计数与右侧「× 关闭」区；淡入上浮、4.2 秒后淡出 |

## 预览图

预览图由 Robolectric 直接调用 `LauncherArt` / `ControlCenterPainter` / `SpaceKeyboardPainter` 渲染（1920 级宽度，和眼镜纹理一致）：

![SAO 启动器](media/starv-view/sao-launcher.png)
![SAO 控制中心](media/starv-view/sao-control-center.png)
![SAO 空间键盘](media/starv-view/sao-keyboard.png)
![SAO 空间通知 HUD](media/starv-view/note-hud.png)

真机效果：眼镜里还会叠加 GL 层的六边形背景与 3D 窗口 HUD 括号；本次改动的 `:app:testDebugUnitTest` 渲染测试见
`LauncherShotsTest`、`ControlCenterShotsTest`、`SpatialKeyboardShotsTest`、`NotificationHudShotsTest`。

## 字体与素材来源 / 版权说明

- **SAO UI 字体**：`SAOUI-Regular.otf`、`SAOUI-Bold.otf` 来自 [SAO-UI/sao-assets](https://github.com/SAO-UI/sao-assets) 的
  `fonts/SAO_Fonts_v4.000/`，仓库内未附独立 LICENSE 文件；据 [lurenjia-l/dsh-sao-ui](https://github.com/lurenjia-l/dsh-sao-ui)
  的 `assets/NOTICE.md`，字体来自 The SAO Font Project，贴图 / 字体版权属于 GPBeta 的 SAO Utils 2 主题包，仅作非商业粉丝皮肤使用。
  本 fork 仅随主题打包这两个字体文件用于显示，未声明拥有其版权；若权利人要求会移除。
- **UI 风格参考**：[lurenjia-l/dsh-sao-ui](https://github.com/lurenjia-l/dsh-sao-ui)（代码 MIT；其 `assets/NOTICE.md`
  说明了 SAO Utils 2 素材的非商业粉丝用途）以及 [qwqcode/SAO-UI](https://github.com/qwqcode/SAO-UI)、
  [grzhan/SAOUtilsHTML5](https://github.com/grzhan/SAOUtilsHTML5)、[NERvGear/SAO-Vision](https://github.com/NERvGear/SAO-Vision)。
  本仓库没有拷贝这些仓库的位图或代码，仅借鉴「暗色切角玻璃 + 琥珀 HUD + 六边形 + 准星」的视觉语言。
- **非官方声明**：本主题是粉丝向 UI，与《刀剑神域》（Sword Art Online）原作者、出版社、动画制作方及 SAO Utils 作者均无关联。

## 关闭 / 回滚

SAO 主题只改动显示层，不影响 3DoF、120Hz、USB 控制等功能。要回到原版蓝色 UI，可在本 fork 中 revert 对应主题提交
（涉及上表文件），字体文件可一并删除；`LookType.init` 加载失败时会自动回落到 Inter / 系统字体。