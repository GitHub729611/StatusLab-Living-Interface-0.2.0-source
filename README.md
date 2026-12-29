# StatusLab · Living Interface + Liquid Glass System

版本：0.9.0-alpha-native-dual-panel

## 本阶段实现范围（实验中）
- 在 SystemUI 中观察 MIUI 控制中心插件加载，并尝试从插件 Context 获取插件 ClassLoader。
- 仅在竖屏时尝试重新启用 MIUI 原生左右主面板。
- 复用 MIUI 原生左右 RecyclerView、Adapter、ContentDistributor 和子控制器，不自行创建快捷开关。
- 原生容器完成测量后才计算左右栏宽，避免在 `onChildrenCreated()` 阶段用整屏宽度提前写入尺寸。
- 保留原生音量滑块左侧路由实验。
- 不修改现有 `ChargingCapsule.kt` 充电胶囊实现。

## 尚未完成 / 验收条件
- 当前是未验证的双栏实验版，不代表已在设备上实现左右双栏。
- 尚未完成 HyperOS 4.0.5.0 真机运行验证，也没有 Android 模拟器布局测试。
- 必须确认目标插件类加载器、MainPanelController Hook、分栏状态和最终左右面板几何均成功，才能标记为设备已验证。
- 音乐卡片、亮度布局、快捷开关自定义重排和模糊材质不属于本阶段交付范围。

## 安全边界
- 不 Hook 全局 `ClassLoader.loadClass`。
- 不替换控制中心根 View 或 RecyclerView。
- 不绕过 MIUI 原生 Adapter、面板路由、动画或生命周期。
- Hook 失败只记录日志，不阻止 SystemUI 启动。


## StatusLab Studio 0.9.2
- Four shortcut slots with a maximum of four selected actions.
- Local drag-and-drop ordering and saved preferences.
- Theme controls and behavior settings are available in the Studio preview activity.
- SystemUI geometry hooks remain outside this Studio UI change.
