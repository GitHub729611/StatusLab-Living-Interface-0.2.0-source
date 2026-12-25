package com.statuslab.living

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Re-enables MIUI's own two-column main panel in portrait.
 *
 * This deliberately reuses MIUI's left/right RecyclerViews, adapters,
 * distributor and child controllers. It does not create replacement tiles
 * or replace the native panel hierarchy.
 */
internal object NativeDualPanelHook {
    private const val MAIN_PANEL =
        "miui.systemui.controlcenter.panel.main.MainPanelController"
    private const val DISTRIBUTOR =
        "miui.systemui.controlcenter.panel.main.MainPanelContentDistributor"

    @Volatile private var installedLoader: ClassLoader? = null
    @Volatile private var panelController: Any? = null
    @Volatile private var pluginContext: Context? = null
    private val applying = AtomicBoolean(false)
    private val appliedOnce = AtomicBoolean(false)

    @Synchronized
    fun install(loader: ClassLoader, context: Context) {
        if (installedLoader === loader) return

        try {
            pluginContext = context

            XposedHelpers.findAndHookMethod(
                MAIN_PANEL,
                loader,
                "onChildrenCreated",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        panelController = param.thisObject
                        applyNativeColumns("onChildrenCreated")
                    }
                }
            )

            XposedHelpers.findAndHookMethod(
                MAIN_PANEL,
                loader,
                "updateResources",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        panelController = param.thisObject
                        applyNativeColumns("updateResources")
                    }
                }
            )

            // MIUI redistributes everything to the right side after some style
            // and configuration changes. Reapply only when its own request was
            // the single-column path; our true-distribution call is ignored.
            XposedHelpers.findAndHookMethod(
                DISTRIBUTOR,
                loader,
                "distributePanels",
                Boolean::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (applying.get()) return
                        val requestedSeparated = param.args?.firstOrNull() as? Boolean ?: false
                        if (!requestedSeparated && panelController != null) {
                            applyNativeColumns("MIUI distributePanels(false)")
                        }
                    }
                }
            )

            installedLoader = loader
            XposedBridge.log("StatusLab DualPanel: native controller hooks installed.")
        } catch (t: Throwable) {
            XposedBridge.log(
                "StatusLab DualPanel: hook installation failed safely: ${t.javaClass.name}: ${t.message}"
            )
        }
    }

    private fun applyNativeColumns(reason: String) {
        val controller = panelController ?: return
        val context = pluginContext ?: return
        if (!applying.compareAndSet(false, true)) return

        try {
            val orientation = context.resources.configuration.orientation
            if (orientation != Configuration.ORIENTATION_PORTRAIT) {
                XposedBridge.log("StatusLab DualPanel: skipped outside portrait ($reason).")
                return
            }

            val density = context.resources.displayMetrics.density
            val container = XposedHelpers.getObjectField(controller, "mainPanelContainer") as? ViewGroup
                ?: throw IllegalStateException("mainPanelContainer is unavailable")
            val leftPanel = XposedHelpers.getObjectField(controller, "leftMainPanel") as? View
                ?: throw IllegalStateException("leftMainPanel is unavailable")
            val rightPanel = XposedHelpers.getObjectField(controller, "rightMainPanel") as? View
                ?: throw IllegalStateException("rightMainPanel is unavailable")

            val availableWidthPx = container.width.takeIf { it > 0 }
                ?: context.resources.displayMetrics.widthPixels
            val availableWidthDp = availableWidthPx / density
            val sideInsetPx = (16f * density).toInt()
            val gapPx = (12f * density).toInt()
            val columnWidthPx = ((availableWidthPx - sideInsetPx * 2 - gapPx) / 2)
                .coerceAtLeast((120f * density).toInt())

            // MIUI stores these dimensions in pixels, just like its own
            // getDimensionPixelSize() resource values.
            XposedHelpers.setIntField(controller, "panelWidth", columnWidthPx)
            XposedHelpers.callMethod(controller, "setUseSeparatedPanels", true)
            XposedHelpers.setIntField(controller, "panelMargin", gapPx)
            XposedHelpers.callMethod(controller, "updatePanelSize")

            // updatePanelSize owns the native width sizing; preserve the
            // compact center gutter on the left RecyclerView as well.
            (leftPanel.layoutParams as? ViewGroup.MarginLayoutParams)?.let { params ->
                params.width = columnWidthPx
                params.marginEnd = gapPx
                leftPanel.layoutParams = params
            }
            (rightPanel.layoutParams as? ViewGroup.LayoutParams)?.let { params ->
                params.width = columnWidthPx
                rightPanel.layoutParams = params
            }

            val distributor = XposedHelpers.getObjectField(controller, "distributor")
                ?: throw IllegalStateException("native distributor is unavailable")
            XposedHelpers.callMethod(distributor, "distributePanels", true)
            XposedHelpers.callMethod(distributor, "handleNotifyChanged", false, false)

            leftPanel.requestLayout()
            rightPanel.requestLayout()
            container.requestLayout()
            appliedOnce.set(true)

            XposedBridge.log(
                "StatusLab DualPanel: applied native two-column layout; " +
                    "container=${availableWidthDp.toInt()}dp, " +
                    "column=${(columnWidthPx / density).toInt()}dp, " +
                    "gutter=${(gapPx / density).toInt()}dp, reason=$reason"
            )
        } catch (t: Throwable) {
            XposedBridge.log(
                "StatusLab DualPanel: apply failed safely: ${t.javaClass.name}: ${t.message}"
            )
        } finally {
            applying.set(false)
        }
    }
}
