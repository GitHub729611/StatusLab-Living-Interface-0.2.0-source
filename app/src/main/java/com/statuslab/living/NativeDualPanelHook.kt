package com.statuslab.living

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

/**
 * Enables MIUI's native two-column main panel only after its container has
 * received real measured dimensions. The OEM remains responsible for sizing,
 * margins, gravity, panel insertion and resource-driven spacing.
 */
internal object NativeDualPanelHook {
    private const val MAIN_PANEL =
        "miui.systemui.controlcenter.panel.main.MainPanelController"

    @Volatile private var installedLoader: ClassLoader? = null
    @Volatile private var panelController: Any? = null
    @Volatile private var pluginContext: Context? = null
    @Volatile private var applying = false
    @Volatile private var appliedController: Any? = null
    private var pendingContainer: ViewGroup? = null
    private var pendingLayoutListener: View.OnLayoutChangeListener? = null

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
                        scheduleNativeColumns("onChildrenCreated")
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
                        if (context.resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) return
                        panelController = param.thisObject
                        scheduleNativeColumns("updateUseSeparatedPanels")
                    }
                }
            )

            // MIUI can rebuild panel geometry after configuration/resource/style changes.
            // Re-arm native mode after OEM refreshes instead of treating the first apply
            // as permanent for the controller's entire lifetime.
            val refreshMethods = listOf(
                "updateResources",
                "updatePanelStyle",
                "updatePanelWidth",
                "updatePanelSize"
            )
            for (methodName in refreshMethods) {
                XposedBridge.hookAllMethods(
                    XposedHelpers.findClass(MAIN_PANEL, loader),
                    methodName,
                    object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            if (applying) return
                            panelController = param.thisObject
                            appliedController = null
                            scheduleNativeColumns("oem-refresh:$methodName")
                        }
                    }
                )
            }

            installedLoader = loader
            XposedBridge.log(
                "StatusLab DualPanel: measured-layout native hooks installed; " +
                    "OEM refresh re-arm hooks=${refreshMethods.joinToString()}"
            )
        } catch (t: Throwable) {
            XposedBridge.log(
                "StatusLab DualPanel: hook installation failed safely: ${t.javaClass.name}: ${t.message}"
            )
        }
    }

    /**
     * Do not run the OEM mode switch against the 0x0 container seen in earlier
     * device logs. Wait for both the panel and its parent to be measured.
     */
    @Synchronized
    private fun scheduleNativeColumns(reason: String) {
        val controller = panelController ?: return
        if (appliedController === controller) {
            XposedBridge.log("StatusLab DualPanel: already applied to this controller; reason=$reason")
            return
        }

        try {
            val container = XposedHelpers.getObjectField(controller, "mainPanelContainer") as? ViewGroup
                ?: return
            if (pendingContainer === container && pendingLayoutListener != null) return

            pendingContainer?.let { old ->
                pendingLayoutListener?.let(old::removeOnLayoutChangeListener)
            }
            pendingContainer = container

            val listener = object : View.OnLayoutChangeListener {
                override fun onLayoutChange(
                    view: View,
                    left: Int,
                    top: Int,
                    right: Int,
                    bottom: Int,
                    oldLeft: Int,
                    oldTop: Int,
                    oldRight: Int,
                    oldBottom: Int
                ) {
                    val parent = container.parent as? View
                    val ready = container.isLaidOut &&
                        container.width > 0 && container.height > 0 &&
                        (parent == null || (parent.width > 0 && parent.height > 0))
                    if (!ready) {
                        XposedBridge.log(
                            "StatusLab DualPanel: waiting for measured container; " +
                                "container=${container.width}x${container.height}, " +
                                "parent=${parent?.width}x${parent?.height}, reason=$reason"
                        )
                        return
                    }

                    container.removeOnLayoutChangeListener(this)
                    pendingLayoutListener = null
                    pendingContainer = null
                    container.post { applyNativeColumns("measured:$reason") }
                }
            }
            pendingLayoutListener = listener
            container.addOnLayoutChangeListener(listener)

            // If the OEM view was already laid out before the listener was added,
            // schedule from its real dimensions rather than waiting for another pass.
            val parent = container.parent as? View
            if (container.isLaidOut && container.width > 0 && container.height > 0 &&
                (parent == null || (parent.width > 0 && parent.height > 0))) {
                container.removeOnLayoutChangeListener(listener)
                pendingLayoutListener = null
                pendingContainer = null
                container.post { applyNativeColumns("already-measured:$reason") }
            } else {
                XposedBridge.log(
                    "StatusLab DualPanel: deferred until measured; " +
                        "container=${container.width}x${container.height}, " +
                        "parent=${parent?.width}x${parent?.height}, reason=$reason"
                )
            }
        } catch (t: Throwable) {
            XposedBridge.log("StatusLab DualPanel: defer failed: ${t.javaClass.name}: ${t.message}")
        }
    }

    private fun applyNativeColumns(reason: String) {
        val controller = panelController ?: return
        val context = pluginContext ?: return
        if (applying || appliedController === controller) return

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
            val parent = container.parent as? View

            if (!container.isLaidOut || container.width <= 0 || container.height <= 0 ||
                (parent != null && (parent.width <= 0 || parent.height <= 0))) {
                XposedBridge.log(
                    "StatusLab DualPanel: aborting premature apply; " +
                        "container=${container.width}x${container.height}, " +
                        "parent=${parent?.width}x${parent?.height}, reason=$reason"
                )
                scheduleNativeColumns("retry-after-zero-size")
                return
            }

            logGeometry("BEFORE_NATIVE_MODE", container, leftPanel, rightPanel, reason)

            // Use the OEM mode switch and distributor; never overwrite OEM
            // width, margins, gravity, translations or display-derived geometry.
            XposedHelpers.callMethod(controller, "setUseSeparatedPanels", true)
            val distributor = XposedHelpers.getObjectField(controller, "distributor")
                ?: throw IllegalStateException("native distributor is unavailable")
            XposedHelpers.callMethod(distributor, "distributePanels", true)
            XposedHelpers.callMethod(distributor, "handleNotifyChanged", false, false)

            leftPanel.requestLayout()
            rightPanel.requestLayout()
            container.requestLayout()
            appliedController = controller

            XposedBridge.log(
                "StatusLab DualPanel: native separated mode applied after measured layout; reason=$reason"
            )
            container.post {
                logGeometry("AFTER_NATIVE_LAYOUT_REQUEST", container, leftPanel, rightPanel, reason)
            }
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
