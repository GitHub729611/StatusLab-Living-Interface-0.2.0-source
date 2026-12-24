package com.statuslab.living

enum class PanelStatus { PLANNED, INVESTIGATING, PROTOTYPE, DEVICE_VERIFIED }

data class PanelTarget(val id: String, val label: String, val process: String, val status: PanelStatus)

object PanelRegistry {
    val targets = listOf(
        PanelTarget("quick_settings", "控制中心 / 快捷设置", "com.android.systemui", PanelStatus.PLANNED),
        PanelTarget("brightness", "亮度面板", "com.android.systemui", PanelStatus.PLANNED),
        PanelTarget("volume", "音量面板", "待实机确认", PanelStatus.PLANNED),
        PanelTarget("notifications", "通知面板", "com.android.systemui", PanelStatus.PLANNED),
        PanelTarget("power_menu", "电源菜单", "待实机确认", PanelStatus.PLANNED),
        PanelTarget("lockscreen_shortcuts", "锁屏快捷方式", "待实机确认", PanelStatus.PLANNED),
        PanelTarget("recents", "最近任务", "待实机确认", PanelStatus.PLANNED)
    )
}
