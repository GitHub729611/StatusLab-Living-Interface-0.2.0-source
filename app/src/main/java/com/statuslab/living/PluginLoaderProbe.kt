package com.statuslab.living

import android.app.Application
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers

/**
 * Read-only diagnostic for the SystemUI-owned MIUI plugin lifecycle.
 *
 * It hooks only PluginInstance.loadPlugin() in SystemUI's own class loader.
 * After a plugin has loaded, it reads the already-created PluginContextWrapper
 * and reports loader identities. It does not load panel classes, invoke plugin
 * methods, change views, or modify plugin state.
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
                            val isTarget = componentName.contains("miui.systemui.volume.VolumeDialogPlugin") ||
                                componentName.contains("miui.systemui.controlcenter.MiuiControlCenter")
                            if (!isTarget) return

                            val pluginData = XposedHelpers.getObjectField(param.thisObject, "pluginData")
                                ?: return
                            val pluginContext = XposedHelpers.getObjectField(pluginData, "context")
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
