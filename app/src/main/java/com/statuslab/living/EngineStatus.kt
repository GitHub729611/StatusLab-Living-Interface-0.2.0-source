package com.statuslab.living

enum class FeatureState { PLANNED, ARCHITECTURE_ONLY, PROTOTYPE, DEVICE_VERIFIED }

data class Feature(val id: String, val title: String, val state: FeatureState)

object FeatureCatalog {
    val features = listOf(
        Feature("dynamic_flow", "事件驱动动态流光", FeatureState.PLANNED),
        Feature("living_capsule", "动态信息胶囊", FeatureState.PLANNED),
        Feature("audio_reactor", "音乐交互状态栏", FeatureState.PLANNED),
        Feature("adaptive_morph", "场景自适应布局", FeatureState.PLANNED),
        Feature("touch_space", "状态栏触控空间", FeatureState.PLANNED),
        Feature("context_mind", "情境通知与快捷操作", FeatureState.PLANNED),
        Feature("glass_surface", "统一液态玻璃材质引擎", FeatureState.ARCHITECTURE_ONLY),
        Feature("unified_panels", "多系统面板统一视觉", FeatureState.PLANNED),
        Feature("living_glass", "触摸折射与动态高光", FeatureState.PLANNED)
    )
}
