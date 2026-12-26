package com.statuslab.living

import android.app.Application
import android.content.Context
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

/**
 * Inspects the already-loaded MIUI plugin context and installs one narrowly
 * scoped layout hook after MiuiControlCenter has loaded.
 */
object PluginLoaderProbe {
    @Volatile
    private var installed = false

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
        }
    }

    @Synchronized
    fun install(systemUiLoader: ClassLoader) {
        if (installed) return

        try {
            XposedHelpers.findAndHookMethod(
                "com.android.systemui.shared.plugins.PluginInstance",
                systemUiLoader,
                "loadPlugin",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val component = XposedHelpers.getObjectField(param.thisObject, "componentName")
                            val componentName = component?.toString() ?: "unknown"
                            val isVolumePlugin =
                                componentName.contains("miui.systemui.volume.VolumeDialogPlugin")
                            val isControlCenter =
                                componentName.contains("miui.systemui.controlcenter.MiuiControlCenter")
                            if (!isVolumePlugin && !isControlCenter) return

                            val pluginData = XposedHelpers.getObjectField(param.thisObject, "pluginData")
                                ?: return
                            val pluginContext = XposedHelpers.getObjectField(pluginData, "context") as? Context
                                ?: return
                            val plugin = XposedHelpers.getObjectField(pluginData, "plugin")
                            val pluginLoader = XposedHelpers.getObjectField(pluginContext, "classLoader") as? ClassLoader
                                ?: return
                            val pluginObjectLoader = plugin?.javaClass?.classLoader

                            XposedBridge.log("StatusLab PluginProbe: loaded component=$componentName")
                            XposedBridge.log(
                                "StatusLab PluginProbe: context loader=${pluginLoader.javaClass.name}@${System.identityHashCode(pluginLoader)}"
                            )
                            XposedBridge.log(
                                "StatusLab PluginProbe: plugin object=${plugin?.javaClass?.name ?: "null"}"
                            )
                            XposedBridge.log(
                                "StatusLab PluginProbe: plugin object loader=${pluginObjectLoader?.javaClass?.name}@${pluginObjectLoader?.let { System.identityHashCode(it) }}"
                            )
                            XposedBridge.log(
                                "StatusLab PluginProbe: plugin/context loader same=${pluginObjectLoader === pluginLoader}"
                            )

                            if (isControlCenter) {
                                // The plugin instance may be defined by a parent/delegating
                                // loader while its Context exposes the loader that resolves
                                // the MIUI implementation classes. Identity equality is not
                                // a validity requirement; let the targeted class lookup decide.
                                if (pluginObjectLoader !== pluginLoader) {
                                    XposedBridge.log(
                                        "StatusLab PluginProbe: plugin/context loaders differ; " +
                                            "continuing with the plugin Context loader for target lookup."
                                    )
                                }
                                NativePanelLayoutHook.install(pluginLoader, pluginContext)
                                NativeDualPanelHook.install(pluginLoader, pluginContext)
                            }
                        } catch (t: Throwable) {
                            XposedBridge.log(
                                "StatusLab PluginProbe: post-load inspection failed: ${t.javaClass.name}: ${t.message}"
                            )
                        }
                    }
                }
            )
            installed = true
            XposedBridge.log("StatusLab PluginProbe: PluginInstance.loadPlugin hook installed.")
        } catch (t: Throwable) {
            XposedBridge.log("StatusLab PluginProbe: hook installation failed: ${t.stackTraceToString()}")
        }
    }
}
