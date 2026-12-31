package org.starficz.starui.patches

import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.LabelAPI
import org.starficz.starui.runtime.StarUIPanelPlugin
import patchlib.api.context.BeforeContext
import patchlib.api.match.ClassMatch
import patchlib.api.match.MethodMatch
import patchlib.api.match.MethodType
import patchlib.api.match.StaticType
import patchlib.api.patch.Before
import patchlib.api.patch.Patch

/**
 * A label's text decides its measured size, so a label inside a StarUI layout that gets a different string asks that
 * layout to run again (on the next frame). This covers `Text(...)` labels and vanilla labels placed in StarUI
 * containers alike. `setText(String)` is the `LabelAPI` method, so nothing obfuscated is named.
 */
// 0.98.5a-RC4 Windows: matches com.fs.starfarer.ui.dosuper (Label)
@Patch(
    target = ClassMatch(
        subtype = LabelAPI::class,
        methodMatches = [
            MethodMatch(methodName = "setText", parameterTypes = [String::class], returnTypeName = "void", methodType = MethodType.METHOD, staticType = StaticType.INSTANCE)
        ]
    )
)
internal object LabelTextPatch {
    /** True while StarUI sets a label's text in a layout pass that already sized it (a cut [Text]'s shortened text). */
    private var ownWriteInProgress = false

    /** Runs [write], a text change the running layout pass already accounts for: it asks for no layout. */
    internal fun ownWrite(write: () -> Unit) {
        val outer = ownWriteInProgress
        ownWriteInProgress = true
        try { write() } finally { ownWriteInProgress = outer }
    }

    @JvmStatic
    @Before(
        target = MethodMatch(
            methodName = "setText",
            parameterTypes = [String::class],
            returnTypeName = "void",
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun onSetText(context: BeforeContext) {
        if (!StarUIPanelPlugin.hasAnyPlugins || !context.isMostDerivedCall || context.isSkipOriginal || ownWriteInProgress) return
        val self = context.self as? LabelAPI ?: return
        val parent = self.parent as? CustomPanelAPI ?: return
        val plugin = parent.plugin as? StarUIPanelPlugin ?: return
        if (self.text == context.getArg(0)) return
        plugin.requestLayout()
    }
}
