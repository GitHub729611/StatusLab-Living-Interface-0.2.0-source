package com.statuslab.living

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

/**
 * Re-enables MIUI's own two-column main panel in portrait.
 *
 * Important: MIUI's setUseSeparatedPanels(true) owns the horizontal container
 * orientation and the resource-defined center gutter. MIUI's updateResources /
 * updatePanelStyle / updatePanelSize pipeline owns panel sizing. We must not
 * replace those values with display-width-derived dimensions or hard-coded
 * margins, because that bypasses the native layout contract and can displace
 * the whole panel.
 */
internal object NativeDualPanelHook {
    private const val MAIN_PANEL =
        "miui.systemui.controlcenter.panel.main.MainPanelController"
    private const val DISTRIBUTOR =
        "miui.systemui.controlcenter.panel.main.MainPanelContentDistributor"

    @Volatile private var installedLoader: ClassLoader? = null
    @Volatile private var panelController: Any? = null
    @Volatile private var pluginContext: Context? = null
    @Volatile private var applying = false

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

            XposedHelpers.findAndHookMethod(
                MAIN_PANEL,
                loader,
                "updateUseSeparatedPanels",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (applying) return
                        val orientation = context.resources.configuration.orientation
                        if (orientation != Configuration.ORIENTATION_PORTRAIT) return
                        panelController = param.thisObject
                        applyNativeColumns("updateUseSeparatedPanels")
                    }
                }
            )

            // MIUI can request the single-column distribution during a style
            // refresh. Restore the native separated distribution after that
            // request, without modifying the distributor's view hierarchy.
            XposedHelpers.findAndHookMethod(
                DISTRIBUTOR,
                loader,
                "distributePanels",
                Boolean::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (applying) return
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

    /**
     * Use only the OEM's native mode switch and distributor. In this mode
     * setUseSeparatedPanels(true) inserts the left RecyclerView, sets the
     * horizontal orientation and reads control_center_horizontal_margin_center.
     * The OEM resource/style callbacks then calculate panelWidth and apply it.
     */
    private fun applyNativeColumns(reason: String) {
        val controller = panelController ?: return
        val context = pluginContext ?: return
        if (applying) return

        applying = true
        try {
            if (context.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) {
                XposedBridge.log("StatusLab DualPanel: skipped outside portrait ($reason).")
                return
            }

            val container = XposedHelpers.getObjectField(controller, "mainPanelContainer") as? ViewGroup
                ?: throw IllegalStateException("mainPanelContainer is unavailable")
            val leftPanel = XposedHelpers.getObjectField(controller, "leftMainPanel") as? View
                ?: throw IllegalStateException("leftMainPanel is unavailable")
            val rightPanel = XposedHelpers.getObjectField(controller, "rightMainPanel") as? View
                ?: throw IllegalStateException("rightMainPanel is unavailable")

            logGeometry("BEFORE_NATIVE_MODE", container, leftPanel, rightPanel, reason)

            // This OEM method owns insertion order, orientation and center gutter.
            XposedHelpers.callMethod(controller, "setUseSeparatedPanels", true)

            // Keep content placement in the OEM distributor. No manual width,
            // margin, gravity, translation, or displayMetrics calculations.
            val distributor = XposedHelpers.getObjectField(controller, "distributor")
                ?: throw IllegalStateException("native distributor is unavailable")
            XposedHelpers.callMethod(distributor, "distributePanels", true)
            XposedHelpers.callMethod(distributor, "handleNotifyChanged", false, false)

            leftPanel.requestLayout()
            rightPanel.requestLayout()
            container.requestLayout()

            logGeometry("NATIVE_MODE_REQUESTED", container, leftPanel, rightPanel, reason)
            XposedBridge.log(
                "StatusLab DualPanel: requested OEM separated-panel mode; " +
                    "OEM owns panel width and center gutter, reason=$reason"
            )
        } catch (t: Throwable) {
            XposedBridge.log(
                "StatusLab DualPanel: native mode request failed safely: ${t.javaClass.name}: ${t.message}"
            )
        } finally {
            applying = false
        }
    }

    private fun logGeometry(
        stage: String,
        container: ViewGroup,
        leftPanel: View,
        rightPanel: View,
        reason: String
    ) {
        XposedBridge.log(
            "StatusLab Geometry $stage: " +
                "container={${viewGeometry(container)}}; " +
                "left={${viewGeometry(leftPanel)}}; " +
                "right={${viewGeometry(rightPanel)}}; reason=$reason"
        )
        val parent = container.parent as? View
        if (parent != null) {
            XposedBridge.log("StatusLab Geometry $stage PARENT: ${viewGeometry(parent)}")
        }
    }

    private fun viewGeometry(view: View): String {
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        val lp = view.layoutParams
        val margins = (lp as? ViewGroup.MarginLayoutParams)?.let {
            " margins=${it.leftMargin},${it.topMargin},${it.rightMargin},${it.bottomMargin}"
        } ?: ""
        val childCount = if (view is ViewGroup) " childCount=${view.childCount}" else ""
        return "class=${view.javaClass.simpleName}" +
            " size=${view.width}x${view.height}" +
            " bounds=${view.left},${view.top},${view.right},${view.bottom}" +
            " screen=${location[0]},${location[1]}" +
            " padding=${view.paddingLeft},${view.paddingTop},${view.paddingRight},${view.paddingBottom}" +
            " lp=${lp?.javaClass?.simpleName}:${lp?.width}x${lp?.height}" +
            " margins=$margins" +
            " measured=${view.measuredWidth}x${view.measuredHeight}" +
            " attached=${view.isAttachedToWindow} laidOut=${view.isLaidOut}" +
            " visibility=${view.visibility}$childCount"
    }
}
