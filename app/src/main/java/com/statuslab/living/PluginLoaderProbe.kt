package com.statuslab.living

import android.app.Application
import de.robv.android.xposed.XposedBridge

/**
 * Read-only visibility probe for MIUI plugin bytecode.
 *
 * It checks resource visibility only. It does not load or initialize plugin classes,
 * install hooks, reflect into MIUI internals, or alter any SystemUI view.
 */
object PluginLoaderProbe {
    private val targets = listOf(
        "miui/systemui/volume/VolumeDialogPlugin.class",
        "miui/systemui/controlcenter/panel/secondary/volume/VolumePanelDelegate.class",
        "miui/systemui/controlcenter/panel/secondary/brightness/BrightnessPanelController.class",
        "com/android/systemui/miui/volume/VolumePanelViewController.class"
    )

    fun inspect(app: Application) {
        val candidates = linkedMapOf<String, ClassLoader?>()
        candidates["application"] = app.classLoader
        candidates["base_context"] = app.baseContext.classLoader
        candidates["thread_context"] = Thread.currentThread().contextClassLoader

        val seen = java.util.IdentityHashMap<ClassLoader, Boolean>()
        for ((label, loader) in candidates) {
            if (loader == null) {
                XposedBridge.log("StatusLab LoaderProbe: $label loader=null")
                continue
            }
            if (seen.put(loader, true) != null) {
                XposedBridge.log("StatusLab LoaderProbe: $label shares an already checked loader")
                continue
            }

            XposedBridge.log(
                "StatusLab LoaderProbe: $label loader=${loader.javaClass.name}@${System.identityHashCode(loader)}"
            )
            for (target in targets) {
                val visible = try {
                    loader.getResource(target) != null
                } catch (t: Throwable) {
                    XposedBridge.log("StatusLab LoaderProbe: resource check failed for $target: ${t.javaClass.simpleName}")
                    false
                }
                XposedBridge.log("StatusLab LoaderProbe: $label $target visible=$visible")
            }
        }
    }
}
