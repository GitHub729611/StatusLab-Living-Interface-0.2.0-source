# StatusLab · Living Interface + Liquid Glass System

版本：0.8.0-alpha-native-volume-left

## 本阶段实现范围
- 在 MIUI 原生控制中心插件加载后，通过已验证的插件 ClassLoader 安装精确 Hook。
- 仅在竖屏时，将原生 `VolumeSliderController.getRightOrLeft()` 的分栏结果改为左侧。
- 音量滑块仍由 MIUI 原生控制器、ViewHolder、SeekBar、触摸回调和 Adapter 生命周期管理。
- 横屏不改变原生分栏结果。
- 保留现有只读插件加载诊断，增加插件与 Context ClassLoader 一致性检查。

## 明确未完成
- 本版本不是完整液态玻璃控制中心。
- 音乐卡片、亮度布局、快捷开关重排、模糊材质仍未接入原生控制中心。
- 需要在目标 Xiaomi 15 Pro / HyperOS 4.0.5.0 实机验证后，才能标记为设备已验证。

## 安全边界
- 不 Hook 全局 ClassLoader.loadClass。
- 不替换控制中心根 View 或 RecyclerView。
- 不绕过 MIUI 原生 Adapter、面板路由、动画或生命周期。
- 不修改 ChargingCapsule.kt；其既有充电与断开提示逻辑保持原样。
- Hook 失败只记录日志，不阻止 SystemUI 启动。
