# StatusLab 设计与适配规范

## 双引擎
- Living Interface：状态栏事件层，包含 Dynamic Flow、Living Capsule、Audio Reactor、Adaptive Morph、Touch Space、Context Mind。
- Liquid Glass System：统一玻璃材质与面板表现，首批研究控制中心、亮度、音量；后续研究通知、电源菜单、锁屏快捷方式、最近任务。
- StatusLab Studio：集中设置入口与参数管理。

## 材质参数
`GlassTokens` 当前只保存参数模型。真正的背景模糊、透明合成、边缘高光和触摸反馈尚未实现。

## 适配流程
1. 从目标设备确认 Android / HyperOS 构建号。
2. 采集 SystemUI 与相关插件 APK 的类、资源和布局信息。
3. 确认每个面板的真实进程与生命周期。
4. 为每个目标建立独立版本门控与 Hook。
5. 增加开关、异常保护和回滚路径。
6. 逐项在目标固件实测后，才能标记 DEVICE_VERIFIED。

## 安全边界
- 不在未知类名或方法签名上盲目 Hook。
- Hook 失败不得阻止 SystemUI 启动。
- 默认关闭实验性功能，逐项启用。
- 不收集通知正文、验证码或个人数据；如未来加入相关能力，必须采用用户主动触发和本地处理。
