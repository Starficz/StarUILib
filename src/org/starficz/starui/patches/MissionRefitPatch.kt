package org.starficz.starui.patches

import com.fs.starfarer.api.campaign.CoreUIAPI
import com.fs.starfarer.api.ui.UIPanelAPI
import org.starficz.starui.StarUIManager
import patchlib.api.context.AfterContext
import patchlib.api.match.ClassMatch
import patchlib.api.match.MethodMatch
import patchlib.api.match.MethodType
import patchlib.api.match.StaticType
import patchlib.api.patch.After
import patchlib.api.patch.Patch

/**
 * The mission screen's refit (title screen Missions Refit and Variants Editor) is its own core UI, a singleton
 * (`getMissionInstance()`) whose one tab, the refit, is made with it and reused across opens without calling
 * `clearChildren()`. On the title screen, vanilla calls `showAsDialog(parent, listener, dim)` before calling
 * `setPlugin(null)` and `setPlugin(plugin)`, whereas the campaign's `showNewInstanceAsDialog` calls `setPlugin`
 * before `showAsDialog`.
 *
 * Hooking both `showAsDialog(3)` and `setPlugin(1)` ensures `addPanelToRefitTab` runs once per open with the active
 * plugin and fleet already populated, and rebuilds cleanly on subsequent opens when switching missions or variants.
 * `subtype = CoreUIAPI` (API) plus the readable `showAsDialog(3)` and `setPlugin(1)` (inferred: re-check after a game
 * update); the campaign core UI has neither method. Additive: nothing replaced.
 */
// 0.98.5a-RC10 Windows: com.fs.starfarer.coreui.p (extends com.fs.starfarer.ui.int, whose holo switches tabs)
@Patch(target = ClassMatch(subtype = CoreUIAPI::class))
internal object MissionRefitPatch {
    private const val PLUGIN_READY_KEY = "staruilib:mission-refit-plugin-ready"

    /** True while the mission core UI is mounted inside a dialog attached to a screen panel. */
    private fun isShown(missionUI: UIPanelAPI): Boolean = missionUI.parent?.parent != null

    @JvmStatic
    @After(
        target = MethodMatch(
            methodName = "showAsDialog",
            parameterCount = 3,
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun afterShow(context: AfterContext) {
        if (context.isSkipOriginal || !context.isMostDerivedCall) return
        val missionUI = context.self as? UIPanelAPI ?: return
        val pluginReady = context.data.has(PLUGIN_READY_KEY)
        context.data.remove(PLUGIN_READY_KEY)
        if (pluginReady) {
            StarUIManager.onMissionRefitShown(missionUI)
        } else {
            // Title Screen Mission Refit and Variants Editor call showAsDialog() before setPlugin(null) +
            // setPlugin(plugin). Drop any stale overlay from the previous open now and wait for afterSetPlugin(nonNull).
            StarUIManager.onMissionRefitCleared(missionUI)
        }
    }

    @JvmStatic
    @After(
        target = MethodMatch(
            methodName = "setPlugin",
            parameterCount = 1,
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun afterSetPlugin(context: AfterContext) {
        if (context.isSkipOriginal || !context.isMostDerivedCall) return
        val missionUI = context.self as? UIPanelAPI ?: return
        if (context.getArg(0) == null) {
            context.data.remove(PLUGIN_READY_KEY)
            StarUIManager.onMissionRefitCleared(missionUI)
            return
        }
        if (isShown(missionUI)) {
            context.data.remove(PLUGIN_READY_KEY)
            StarUIManager.onMissionRefitShown(missionUI)
        } else {
            context.data.put(PLUGIN_READY_KEY, true)
        }
    }
}
