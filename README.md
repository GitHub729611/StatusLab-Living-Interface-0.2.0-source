# StatusLab · Living Interface + Liquid Glass System

版本：0.2.0（架构骨架）

这是一个独立的 Android / LSPosed 模块工程起点，面向 Xiaomi 15 Pro / HyperOS。
**当前版本仅包含工程骨架、架构配置和功能登记；不代表完整功能已实现，也未完成目标设备编译或实机验证。**

## 当前内容
- Android Kotlin 工程与 LSPosed 入口骨架
- SystemUI 进程加载日志（不修改系统 UI）
- Glass Surface Engine 材质参数模型
- 系统面板目标登记表
- 功能状态目录与开发说明
- GitHub Actions 构建工作流

## 目标方向
1. Living Interface：事件驱动状态栏、动态胶囊、手势与情境信息。
2. Liquid Glass System：控制中心、亮度、音量、通知、电源菜单、锁屏快捷方式、最近任务统一材质。
3. StatusLab Studio：统一参数、主题、动画和模块管理。

## 重要说明
HyperOS 不同系统面板可能分属不同进程或插件。开发时必须先采集目标 ROM 的类、布局和运行时信息，再逐项适配；不可假设所有面板都由 `com.android.systemui` 中同一组类实现。
