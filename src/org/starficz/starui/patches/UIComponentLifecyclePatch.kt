package org.starficz.starui.patches

import com.fs.graphics.util.Fader
import com.fs.starfarer.api.input.InputEventAPI
import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.TextFieldAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import org.lwjgl.input.Keyboard
import org.lwjgl.opengl.GL11
import org.starficz.starui.Injections
import org.starficz.starui.runtime.ClipStack
import org.starficz.starui.runtime.StarUIPanelPlugin
import org.starficz.starui.window.Layers
import patchlib.api.context.AfterContext
import patchlib.api.context.BeforeContext
import patchlib.api.context.ExceptContext
import patchlib.api.match.ClassMatch
import patchlib.api.match.MethodMatch
import patchlib.api.match.MethodType
import patchlib.api.match.StaticType
import patchlib.api.patch.After
import patchlib.api.patch.Before
import patchlib.api.patch.Except
import patchlib.api.patch.Patch
import patchlib.api.query.MethodQuery

/**
 * Attaches StarUI lifecycle hooks (`renderBelow`, `render`, `advance`, `processInput`, `positionChanged`)
 * directly to Starsector's root UI component implementations so that every [UIComponentAPI] in the game
 * natively supports all StarUI modifiers without needing wrapper [CustomPanelAPI] containers.
 *
 * The render hook also culls: inside a StarUI container whose overflow clips or scrolls, a child of a StarUI
 * container that lies entirely outside the visible rectangle ([ClipStack]) is not rendered (its `render` body is
 * skipped, as vanilla's scroll panel skips its off-screen items). Advance and input still run for it.
 */
// 0.98.5a-RC10 Windows: matches com.fs.starfarer.ui.OOOo (UIComponent base) and com.fs.starfarer.ui.d (Label)
@Patch(
    target = ClassMatch(
        subtype = UIComponentAPI::class,
        methodMatches = [
            MethodMatch(methodName = "render", parameterTypes = [Float::class], returnTypeName = "void", methodType = MethodType.METHOD, staticType = StaticType.INSTANCE),
            MethodMatch(methodName = "advance", parameterTypes = [Float::class], returnTypeName = "void", methodType = MethodType.METHOD, staticType = StaticType.INSTANCE),
            MethodMatch(methodName = "sizeChanged", parameterTypes = [Float::class, Float::class], returnTypeName = "void", methodType = MethodType.METHOD, staticType = StaticType.INSTANCE),
            MethodMatch(methodName = "locationChanged", parameterCount = 0, returnTypeName = "void", methodType = MethodType.METHOD, staticType = StaticType.INSTANCE)
        ]
    )
)
internal object UIComponentLifecyclePatch {
    private val GET_FADER = MethodQuery.create().methodName("getFader").parameterCount(0).build()
    private val IS_SLID_OUT = MethodQuery.create().methodName("isSlidOut").parameterCount(0).build()
    private val IS_ACTIVE = MethodQuery.create().methodName("isActive").parameterCount(0).build()

    @JvmStatic
    @Before(
        target = MethodMatch(
            methodName = "render",
            parameterTypes = [Float::class],
            returnTypeName = "void",
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun onRenderBefore(context: BeforeContext) {
        // a panel whose clearChildren() dropped an inject() container gets it back before its children draw
        if (Injections.hasPending) Injections.beforeRender(context.self)
        if (Layers.hasPending) Layers.beforeRender(context.self)
        if (context.isSkipOriginal) return
        if (ClipStack.depth == 0 && !StarUIPanelPlugin.hasAttachedPlugins) return
        val self = context.self as? UIComponentAPI ?: return
        if (self is CustomPanelAPI) {
            val plugin = self.plugin as? StarUIPanelPlugin
            if (ClipStack.depth > 0 && ClipStack.culls(self)) {
                plugin?.culled = true
                context.skipOriginal(null)
            } else {
                plugin?.culled = false
            }
            return
        }
        if (ClipStack.depth > 0 && ClipStack.culls(self)) {
            context.skipOriginal(null)
            return
        }
        if (!StarUIPanelPlugin.hasAttachedPlugins) return
        val plugin = StarUIPanelPlugin.getAttached(self) ?: return
        val alphaMult = context.getArg(0) as? Float ?: return
        plugin.renderBelow(alphaMult)
    }

    @JvmStatic
    @After(
        target = MethodMatch(
            methodName = "render",
            parameterTypes = [Float::class],
            returnTypeName = "void",
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun onRenderAfter(context: AfterContext) {
        if (context.isSkipOriginal) return
        val scissorOwner = ClipStack.scissorOwner
        if (scissorOwner == null && !StarUIPanelPlugin.hasAttachedPlugins) return
        val self = context.self as? UIComponentAPI ?: return
        // a vanilla scissor inside a child or descendant (scroll panel, ship display, holo) may have turned off
        // GL_SCISSOR_TEST after replacing a one-axis clip's scissor; checking !glIsEnabled restores it without
        // clobbering an active nested two-axis scissor
        if (scissorOwner != null && !GL11.glIsEnabled(GL11.GL_SCISSOR_TEST)) ClipStack.reapplyScissor()
        if (!StarUIPanelPlugin.hasAttachedPlugins || self is CustomPanelAPI) return
        val plugin = StarUIPanelPlugin.getAttached(self) ?: return
        val alphaMult = context.getArg(0) as? Float ?: return
        plugin.render(alphaMult)
    }

    /** Restores ClipStack and any one-axis GL scissor if a child throws during render. */
    @JvmStatic
    @Except(
        target = MethodMatch(
            methodName = "render",
            parameterTypes = [Float::class],
            returnTypeName = "void",
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun onRenderExcept(context: ExceptContext) {
        ((context.self as? CustomPanelAPI)?.plugin as? StarUIPanelPlugin)?.popClip()
    }

    /** A StarUI panel culled in the last render skips its advance when its container pauses off-screen children. */
    @JvmStatic
    @Before(target = MethodMatch(methodName = "advance", parameterTypes = [Float::class], returnTypeName = "void", methodType = MethodType.METHOD, staticType = StaticType.INSTANCE))
    fun onAdvanceBefore(context: BeforeContext) {
        if (context.isSkipOriginal || !ClipStack.cullPerFrameWork) return
        val self = context.self as? CustomPanelAPI ?: return
        val plugin = self.plugin as? StarUIPanelPlugin ?: return
        if (!plugin.culled) return
        val container = (self.parent as? CustomPanelAPI)?.plugin as? StarUIPanelPlugin ?: return
        if (container.pausesOffscreenAdvance) context.skipOriginal(null)
    }

    /** ... and its input, unless it still thinks it is hovered (so it gets the event that ends that). */
    @JvmStatic
    @Before(target = MethodMatch(methodName = "processInput", parameterCount = 1, returnTypeName = "void", methodType = MethodType.METHOD, staticType = StaticType.INSTANCE))
    fun onProcessInputBefore(context: BeforeContext) {
        if (context.isSkipOriginal || !ClipStack.cullPerFrameWork) return
        val self = context.self as? CustomPanelAPI ?: return
        val plugin = self.plugin as? StarUIPanelPlugin ?: return
        if (plugin.culled && !plugin.isHovering) context.skipOriginal(null)
    }

    @JvmStatic
    @After(
        target = MethodMatch(
            methodName = "advance",
            parameterTypes = [Float::class],
            returnTypeName = "void",
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun onAdvanceAfter(context: AfterContext) {
        // a leaf's plugin only has work in advance when it has onAdvance handlers; none anywhere: no lookup at all
        if (context.isSkipOriginal || StarUIPanelPlugin.leafAdvanceHandlers <= 0 || !StarUIPanelPlugin.hasAttachedPlugins) return
        val self = context.self as? UIComponentAPI ?: return
        if (self is CustomPanelAPI) return
        // in a StarUI container none of whose leaves has onAdvance: nothing to look up
        val parentPlugin = (self.parent as? CustomPanelAPI)?.plugin as? StarUIPanelPlugin
        if (parentPlugin != null && !parentPlugin.hasLeafAdvancers) return
        val plugin = StarUIPanelPlugin.getAttached(self) ?: return
        val amount = context.getArg(0) as? Float ?: return
        plugin.advance(amount)
    }

    @Suppress("UNCHECKED_CAST")
    @JvmStatic
    @After(
        target = MethodMatch(
            methodName = "processInput",
            parameterCount = 1,
            returnTypeName = "void",
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun onProcessInputAfter(context: AfterContext) {
        if (context.isSkipOriginal || !StarUIPanelPlugin.hasAttachedPlugins) return
        val self = context.self as? UIComponentAPI ?: return
        if (self is CustomPanelAPI) return
        val plugin = StarUIPanelPlugin.getAttached(self) ?: return
        if (self.opacity <= 0f) return
        if (context.hasMethod(GET_FADER) && context.getMethod(GET_FADER).call<Fader?>()?.isFadedOut == true) return
        if (context.hasMethod(IS_SLID_OUT) && context.getMethod(IS_SLID_OUT).call<Boolean>() == true) return
        if (context.hasMethod(IS_ACTIVE) && context.getMethod(IS_ACTIVE).call<Boolean>() == false) return
        val events = context.getArg(0) as? MutableList<InputEventAPI> ?: return
        plugin.processInput(events)
    }

    @JvmStatic
    @After(
        target = MethodMatch(
            methodName = "sizeChanged",
            parameterTypes = [Float::class, Float::class],
            returnTypeName = "void",
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun onSizeChangedAfter(context: AfterContext) {
        if (context.isSkipOriginal || !StarUIPanelPlugin.hasAttachedPlugins) return
        val self = context.self as? UIComponentAPI ?: return
        if (self is CustomPanelAPI) return
        val plugin = StarUIPanelPlugin.getAttached(self) ?: return
        plugin.positionChanged(self.position)
    }

    @JvmStatic
    @After(
        target = MethodMatch(
            methodName = "locationChanged",
            parameterCount = 0,
            returnTypeName = "void",
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun onLocationChangedAfter(context: AfterContext) {
        if (context.isSkipOriginal || !StarUIPanelPlugin.hasAttachedPlugins) return
        val self = context.self as? UIComponentAPI ?: return
        if (self is CustomPanelAPI) return
        val plugin = StarUIPanelPlugin.getAttached(self) ?: return
        plugin.positionChanged(self.position)
    }
}

/**
 * Fires [StarUIPanelPlugin.onTextFieldSubmit] when the player presses Enter or Numpad Enter in a focused, enabled
 * [TextFieldAPI]. Vanilla's `processInputImpl` consumes the Enter key-down and releases focus before StarUI's
 * `@After processInput` runs, so `@Before processInputImpl` detects the unconsumed Enter while focused and `@After`
 * delivers the final text once vanilla has finished releasing focus (letting the callback call `grabFocus()` or open
 * a dialog cleanly).
 */
// 0.98.5a-RC10 Windows: matches com.fs.starfarer.ui.new#processInputImpl
@Patch(target = ClassMatch(subtype = TextFieldAPI::class))
internal object TextFieldSubmitPatch {
    private const val SUBMITTED = "staruilib.textFieldSubmitted"
    private val IS_ENABLED = MethodQuery.create().methodName("isEnabled").parameterCount(0).build()

    @JvmStatic
    @Before(
        target = MethodMatch(
            methodName = "processInputImpl",
            parameterCount = 1,
            returnTypeName = "void",
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun beforeProcessInputImpl(context: BeforeContext) {
        if (context.isSkipOriginal || !StarUIPanelPlugin.hasAttachedPlugins || !context.isMostDerivedCall) return
        val self = context.self as? TextFieldAPI ?: return
        val plugin = StarUIPanelPlugin.getAttached(self) ?: return
        if (plugin.onTextFieldSubmit == null || !self.hasFocus()) return
        if (context.hasMethod(IS_ENABLED) && context.getMethod(IS_ENABLED).call<Boolean>() != true) return
        val events = context.getArg(0) as? List<*> ?: return
        for (raw in events) {
            val event = raw as? InputEventAPI ?: continue
            if (event.isConsumed || event.isMouseMoveEvent) continue
            if (event.isMouseDownEvent) break
            if (event.isKeyboardEvent && event.isKeyDownEvent) {
                val key = event.eventValue
                if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER) {
                    context.setLocal(SUBMITTED, true)
                    break
                }
                if (key == Keyboard.KEY_ESCAPE) break
            }
        }
    }

    @JvmStatic
    @After(
        target = MethodMatch(
            methodName = "processInputImpl",
            parameterCount = 1,
            returnTypeName = "void",
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun afterProcessInputImpl(context: AfterContext) {
        if (context.isSkipOriginal) return
        if (context.getLocal<Boolean>(SUBMITTED) != true) return
        val self = context.self as? TextFieldAPI ?: return
        val plugin = StarUIPanelPlugin.getAttached(self) ?: return
        plugin.onTextFieldSubmit?.invoke(self.text)
    }
}
