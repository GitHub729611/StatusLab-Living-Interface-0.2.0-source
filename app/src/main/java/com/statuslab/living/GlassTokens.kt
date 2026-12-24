package com.statuslab.living

/** Centralized design tokens. Values are configuration only; no system UI is hooked yet. */
data class GlassTokens(
    val cornerRadiusDp: Float = 24f,
    val surfaceAlpha: Float = 0.72f,
    val blurRadiusDp: Float = 22f,
    val highlightStrength: Float = 0.36f,
    val shadowElevationDp: Float = 12f,
    val animationScale: Float = 1.0f,
    val wallpaperColorEnabled: Boolean = true,
    val darkModeAware: Boolean = true
) {
    companion object { val Default = GlassTokens() }
}
