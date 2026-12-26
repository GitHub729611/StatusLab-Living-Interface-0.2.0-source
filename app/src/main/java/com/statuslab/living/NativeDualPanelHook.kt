package com.statuslab.living

import android.content.Context
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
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
    private val geometryListenerPending = AtomicBoolean(false)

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

            // MIUI recalculates this flag from getInVerticalMode() during
            // resource/style refresh. In portrait that native check disables
            // separated panels again. Override only the final decision, after
            // MIUI has completed its own updateUseSeparatedPanels() method.
            XposedHelpers.findAndHookMethod(
                MAIN_PANEL,
                loader,
                "updateUseSeparatedPanels",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (applying.get()) return
                        val orientation = context.resources.configuration.orientation
                        if (orientation != Configuration.ORIENTATION_PORTRAIT) return
                        try {
                            panelController = param.thisObject
                            XposedHelpers.callMethod(param.thisObject, "setUseSeparatedPanels", true)
                            XposedBridge.log(
                                "StatusLab DualPanel: overrode MIUI updateUseSeparatedPanels() " +
                                    "to keep native separated panels enabled in portrait."
                            )
                        } catch (t: Throwable) {
                            XposedBridge.log(
                                "StatusLab DualPanel: separated-panel override failed safely: " +
                                    "${t.javaClass.name}: ${t.message}"
                            )
                        }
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

            logGeometry("BEFORE", container, leftPanel, rightPanel)

            val gapPx = (12f * density).toInt()

            // Enable MIUI's native separated-panel mode first. onChildrenCreated()
            // can run before the container has its final measured width; using the
            // display width at that point can bake an incorrect panelWidth into the
            // controller. Wait for the real container measurement before sizing.
            XposedHelpers.setIntField(controller, "panelMargin", gapPx)
            XposedHelpers.callMethod(controller, "setUseSeparatedPanels", true)
            container.requestLayout()
            leftPanel.requestLayout()
            rightPanel.requestLayout()

            if (!container.isLaidOut || container.width <= 0) {
                XposedBridge.log(
                    "StatusLab DualPanel: deferred width calculation until native container layout; " +
                        "reason=$reason, containerWidth=${container.width}, laidOut=${container.isLaidOut}"
                )
                scheduleApplyAfterLayout(container, reason)
                return
            }

            val availableWidthPx = container.width
            val availableWidthDp = availableWidthPx / density
            val sideInsetPx = (16f * density).toInt()
            val columnWidthPx = ((availableWidthPx - sideInsetPx * 2 - gapPx) / 2)
                .coerceAtLeast((120f * density).toInt())
            logGeometry("AFTER_SET_SEPARATED", container, leftPanel, rightPanel)

            // updatePanelStyle() may refresh panelWidth from MIUI resources.
            // Apply our pixel width AFTER the native style refresh, immediately
            // before updatePanelSize() writes it into both RecyclerViews.
            XposedHelpers.callMethod(controller, "updatePanelStyle")
            logGeometry("AFTER_UPDATE_STYLE", container, leftPanel, rightPanel)

            // MIUI's style refresh restores its resource-defined end margin
            // (observed as 61px on the target device). Reapply our gap and
            // explicitly clear that stale margin after the refresh.
            XposedHelpers.setIntField(controller, "panelMargin", gapPx)

            val leftLayoutParams = leftPanel.layoutParams
            if (leftLayoutParams is ViewGroup.MarginLayoutParams) {
                leftLayoutParams.rightMargin = gapPx
                leftPanel.layoutParams = leftLayoutParams
            }

            XposedHelpers.setIntField(controller, "panelWidth", columnWidthPx)
            XposedHelpers.callMethod(controller, "updatePanelSize")

            // updatePanelSize owns widths; restore the intended inter-column gap.
            val finalLeftLayoutParams = leftPanel.layoutParams
            if (finalLeftLayoutParams is ViewGroup.MarginLayoutParams) {
                finalLeftLayoutParams.rightMargin = gapPx
                leftPanel.layoutParams = finalLeftLayoutParams
            }
            logGeometry("AFTER_UPDATE_SIZE", container, leftPanel, rightPanel)

            val distributor = XposedHelpers.getObjectField(controller, "distributor")
                ?: throw IllegalStateException("native distributor is unavailable")
            XposedHelpers.callMethod(distributor, "distributePanels", true)
            logGeometry("AFTER_DISTRIBUTE", container, leftPanel, rightPanel)
            XposedHelpers.callMethod(distributor, "handleNotifyChanged", false, false)

            leftPanel.requestLayout()
            rightPanel.requestLayout()
            container.requestLayout()
            scheduleGeometryAfterLayout(container, leftPanel, rightPanel, reason)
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

    private val applyAfterLayoutPending = AtomicBoolean(false)

    /**
     * Re-run sizing only after MIUI has measured the actual native container.
     * This avoids treating displayMetrics.widthPixels as the panel's usable width.
     */
    private fun scheduleApplyAfterLayout(container: ViewGroup, reason: String) {
        if (!applyAfterLayoutPending.compareAndSet(false, true)) return
        val observer = container.viewTreeObserver
        if (!observer.isAlive) {
            applyAfterLayoutPending.set(false)
            XposedBridge.log("StatusLab DualPanel: cannot defer sizing; view-tree observer is not alive.")
            return
        }
        val listener = object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                if (!container.isAttachedToWindow || !container.isLaidOut || container.width <= 0) return
                try {
                    val current = container.viewTreeObserver
                    if (current.isAlive) current.removeOnGlobalLayoutListener(this)
                    applyAfterLayoutPending.set(false)
                    XposedBridge.log(
                        "StatusLab DualPanel: measured native container=${container.width}px; retrying sizing."
                    )
                    applyNativeColumns("post-layout:$reason")
                } catch (t: Throwable) {
                    applyAfterLayoutPending.set(false)
                    XposedBridge.log(
                        "StatusLab DualPanel: deferred sizing failed safely: ${t.javaClass.name}: ${t.message}"
                    )
                }
            }
        }
        observer.addOnGlobalLayoutListener(listener)
    }

    private fun scheduleGeometryAfterLayout(
        container: ViewGroup,
        leftPanel: View,
        rightPanel: View,
        reason: String
    ) {
        if (!geometryListenerPending.compareAndSet(false, true)) return
        val observer = container.viewTreeObserver
        if (!observer.isAlive) {
            geometryListenerPending.set(false)
            XposedBridge.log("StatusLab Geometry POST: observer is not alive; reason=$reason")
            return
        }
        val listener = object : ViewTreeObserver.OnGlobalLayoutListener {
            override fun onGlobalLayout() {
                try {
                    val parent = container.parent as? View
                    val ready = container.visibility == View.VISIBLE &&
                        (parent == null || parent.visibility == View.VISIBLE) &&
                        container.width > 0 && container.height > 0 &&
                        leftPanel.width > 0 && leftPanel.height > 0 &&
                        rightPanel.width > 0 && rightPanel.height > 0 &&
                        container.isLaidOut && leftPanel.isLaidOut && rightPanel.isLaidOut
                    if (!ready) return

                    logGeometry("POST_LAYOUT_VISIBLE", container, leftPanel, rightPanel, reason)
                    val current = container.viewTreeObserver
                    if (current.isAlive) current.removeOnGlobalLayoutListener(this)
                    geometryListenerPending.set(false)
                } catch (t: Throwable) {
                    XposedBridge.log("StatusLab Geometry POST_LAYOUT_VISIBLE failed: ${t.javaClass.name}: ${t.message}")
                    geometryListenerPending.set(false)
                }
            }
        }
        observer.addOnGlobalLayoutListener(listener)
    }

    private fun logGeometry(
        stage: String,
        container: ViewGroup,
        leftPanel: View,
        rightPanel: View,
        reason: String = ""
    ) {
        XposedBridge.log(
            "StatusLab Geometry $stage: " +
                "container={${viewGeometry(container)}}; " +
                "left={${viewGeometry(leftPanel)}}; " +
                "right={${viewGeometry(rightPanel)}}; " +
                "reason=$reason"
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
        val containerInfo = if (view is ViewGroup) " childCount=${view.childCount}" else ""
        val gravity = try {
            val field = lp?.javaClass?.getField("gravity")
            field?.getInt(lp)?.toString() ?: "n/a"
        } catch (_: Throwable) {
            "n/a"
        }
        return "class=${view.javaClass.simpleName}" +
            " size=${view.width}x${view.height}" +
            " bounds=${view.left},${view.top},${view.right},${view.bottom}" +
            " screen=${location[0]},${location[1]}" +
            " padding=${view.paddingLeft},${view.paddingTop},${view.paddingRight},${view.paddingBottom}" +
            " lp=${lp?.javaClass?.simpleName}:${lp?.width}x${lp?.height}" +
            " gravity=$gravity$margins" +
            " measured=${view.measuredWidth}x${view.measuredHeight}" +
            " attached=${view.isAttachedToWindow} laidOut=${view.isLaidOut}" +
            " visibility=${view.visibility}$containerInfo"
    }
}
