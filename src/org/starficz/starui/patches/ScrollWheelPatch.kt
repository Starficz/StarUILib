package org.starficz.starui.patches

import com.fs.graphics.util.Fader
import com.fs.starfarer.api.input.InputEventAPI
import com.fs.starfarer.api.ui.ScrollPanelAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import com.fs.starfarer.api.ui.UIPanelAPI
import org.starficz.starui.runtime.StarUIPanelPlugin
import org.starficz.starui.vanilla.getChildrenNonCopy
import patchlib.api.context.AfterContext
import patchlib.api.context.BeforeContext
import patchlib.api.context.ExceptContext
import patchlib.api.context.HookContext
import patchlib.api.match.ClassMatch
import patchlib.api.match.MethodMatch
import patchlib.api.match.MethodType
import patchlib.api.match.StaticType
import patchlib.api.patch.After
import patchlib.api.patch.Before
import patchlib.api.patch.Except
import patchlib.api.patch.Patch
import patchlib.api.query.MethodQuery
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.sign

/**
 * Nested scroll routing and horizontal mouse-wheel support for StarUI scroll panels (including nesting with vanilla
 * scroll panels in either direction).
 *
 * Vanilla's scroll panel handles the wheel before passing input to its children, and only vertically, so a StarUI
 * panel inside another scroll panel (StarUI or vanilla) never gets the wheel and horizontal content cannot be wheeled.
 * Before a panel handles its scroll input, this finds visible scroll panels under the cursor from that panel down and
 * picks the deepest topmost one that can still move in the wheel's direction (at the end of an inner list the wheel
 * continues to the next panel out):
 * - pure vanilla panels and vanilla-in-vanilla nesting stay untouched (horizontal wheel and Shift+wheel horizontal
 *   switching apply only to StarUI scroll panels, and nested routing/hiding only runs when a StarUI scroller is
 *   involved);
 * - `ScrollPanelAPI.setUseMWheel(false)` is tracked for all panels so disabled panels never hijack or swallow wheel
 *   events;
 * - vertical scrolling keeps vanilla's own code and feel: when the target is further in, the event is moved off screen
 *   for the duration of this call (restored on both normal exit and exception) so the target's own handling takes it;
 * - horizontal scrolling on StarUI panels eases via the content container's target offset and consumes the event;
 * - right-button press (right-drag pan) goes to the deepest overflowing panel when a StarUI scroller is involved.
 *
 * `processScrollInputOnly` (two parameters) is a readable engine method on the class implementing ScrollPanelAPI,
 * not an API method: an inferred target, the first to re-check after a game update. `setUseMWheel(boolean)` is an API
 * method. The events' `setX(int)` / `setY(int)` and the content container offset / visibility getters are inferred
 * readable engine methods, guarded with `hasMethod`.
 */
// 0.98.5a-RC10 Windows: com.fs.starfarer.ui.g.processScrollInputOnly(com.fs.starfarer.util.oOOO.new, boolean)
@Patch(
    target = ClassMatch(
        subtype = ScrollPanelAPI::class,
        methodMatches = [
            MethodMatch(methodName = "processScrollInputOnly", parameterCount = 2, returnTypeName = "void", methodType = MethodType.METHOD, staticType = StaticType.INSTANCE)
        ]
    )
)
internal object ScrollWheelPatch {
    private const val HIDDEN = "staruilib.wheelHidden"
    private const val OFF_SCREEN = Int.MAX_VALUE

    /** False until the first StarUI scroll host is created, so vanilla scroll panels bail out immediately. */
    @Volatile
    internal var hasAnyScrollPanels = false

    @Volatile
    private var anyWheelDisabled = false
    private val wheelDisabled: MutableSet<ScrollPanelAPI> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    private val SET_X = MethodQuery.create().methodName("setX").parameterTypes(Int::class.javaPrimitiveType).build()
    private val SET_Y = MethodQuery.create().methodName("setY").parameterTypes(Int::class.javaPrimitiveType).build()
    // the content container's own offset methods (readable names on the scroll panel's inner content class)
    private val FLOAT = Float::class.javaPrimitiveType
    private val CONTENT_SET_OFFSET = MethodQuery.create().methodName("setOffset").parameterTypes(FLOAT, FLOAT).build()
    private val CONTENT_FORCE_OFFSET = MethodQuery.create().methodName("forceOffset").parameterTypes(FLOAT, FLOAT).build()
    private val CONTENT_X_OFFSET = MethodQuery.create().methodName("getXOffset").parameterCount(0).build()
    private val CONTENT_Y_OFFSET = MethodQuery.create().methodName("getYOffset").parameterCount(0).build()
    // visibility / input-active methods on vanilla base components (OOOo / UITable)
    private val GET_FADER = MethodQuery.create().methodName("getFader").parameterCount(0).build()
    private val GET_OPACITY = MethodQuery.create().methodName("getOpacity").parameterCount(0).build()
    private val IS_SLID_OUT = MethodQuery.create().methodName("isSlidOut").parameterCount(0).build()
    private val IS_SKIP_INPUT = MethodQuery.create().methodName("isSkipInputProcessing").parameterCount(0).build()

    private fun isStarUIScroller(panel: ScrollPanelAPI): Boolean =
        StarUIPanelPlugin.getAttached(panel)?.scrollContent != null

    @JvmStatic
    @After(
        target = MethodMatch(
            methodName = "setUseMWheel",
            parameterTypes = [Boolean::class],
            returnTypeName = "void",
            methodType = MethodType.METHOD,
            staticType = StaticType.INSTANCE
        )
    )
    fun trackUseMWheel(context: AfterContext) {
        if (!context.isMostDerivedCall || context.isSkipOriginal) return
        val panel = context.self as? ScrollPanelAPI ?: return
        val enabled = context.getArg(0) != false
        if (!enabled) {
            wheelDisabled.add(panel)
            anyWheelDisabled = true
        } else if (anyWheelDisabled) {
            wheelDisabled.remove(panel)
        }
        StarUIPanelPlugin.getAttached(panel)?.let { if (it.scrollContent != null) it.wheelEnabled = enabled }
    }

    /**
     * Scrolls [panel] to [x] the way vanilla's wheel scrolls vertically: the panel's own offset (what its scrollbar and
     * clamping read) is set at once, and the content container is given [x] as its target, which its advance eases
     * towards (vanilla's `amount * (3 * distance + 200)` per frame, on both axes). The API setter also moves the
     * content at once, so the content is put back where it is drawn before it gets the target.
     */
    private fun easeX(context: BeforeContext, panel: ScrollPanelAPI, x: Float) {
        val content = panel.contentContainer
        if (!context.hasMethod(CONTENT_X_OFFSET, content) ||
            !context.hasMethod(CONTENT_Y_OFFSET, content) ||
            !context.hasMethod(CONTENT_FORCE_OFFSET, content) ||
            !context.hasMethod(CONTENT_SET_OFFSET, content)
        ) {
            panel.setXOffset(x)
            return
        }
        val drawnX = context.getMethod(CONTENT_X_OFFSET, content).call<Float>()
        val drawnY = context.getMethod(CONTENT_Y_OFFSET, content).call<Float>()
        panel.setXOffset(x)
        context.getMethod(CONTENT_FORCE_OFFSET, content).call<Any?>(drawnX, drawnY)
        context.getMethod(CONTENT_SET_OFFSET, content).call<Any?>(x, panel.yOffset)
    }

    private fun hideEvent(
        context: BeforeContext,
        event: InputEventAPI,
        x: Int,
        y: Int,
        hidden: ArrayList<Any>?
    ): ArrayList<Any>? {
        if (!context.hasMethod(SET_X, event) || !context.hasMethod(SET_Y, event)) return hidden
        val list = hidden ?: ArrayList()
        list.add(event); list.add(x); list.add(y)
        context.getMethod(SET_X, event).call<Any?>(OFF_SCREEN)
        context.getMethod(SET_Y, event).call<Any?>(OFF_SCREEN)
        return list
    }

    /** Vanilla's wheel step, capped at a third of the panel. */
    private fun step(size: Float): Float = minOf(100f, size * 0.33f)

    @JvmStatic
    @Before(target = MethodMatch(methodName = "processScrollInputOnly", parameterCount = 2, returnTypeName = "void", methodType = MethodType.METHOD, staticType = StaticType.INSTANCE))
    fun routeWheel(context: BeforeContext) {
        if (!hasAnyScrollPanels || context.isSkipOriginal || context.getArg(1) == true) return
        val events = context.getArg(0) as? List<*> ?: return
        if (events.isEmpty()) return
        var hasWork = false
        for (i in 0 until events.size) {
            val event = events[i] as? InputEventAPI ?: continue
            if (!event.isConsumed && (event.isMouseScrollEvent || event.isRMBDownEvent)) {
                hasWork = true
                break
            }
        }
        if (!hasWork || !context.isMostDerivedCall) return
        val self = context.self as? ScrollPanelAPI ?: return
        val selfIsStarUI = isStarUIScroller(self)

        var hidden: ArrayList<Any>? = null
        for (i in 0 until events.size) {
            val event = events[i] as? InputEventAPI ?: continue
            if (event.isConsumed) continue
            if (event.isRMBDownEvent) {
                // Right-drag pans the panel that gets the press. Vanilla gives it to the outermost one: hand it to the
                // deepest panel under the cursor that has anything to pan when a StarUI scroller is involved.
                val x = event.x
                val y = event.y
                if (x == OFF_SCREEN || !self.contains(x.toFloat(), y.toFloat())) continue
                val chain = ArrayList<ScrollPanelAPI>()
                collectUnder(context, self.contentContainer, x.toFloat(), y.toFloat(), chain)
                val shouldHide = if (selfIsStarUI) {
                    chain.any { overflows(it) }
                } else {
                    chain.any { isStarUIScroller(it) && overflows(it) }
                }
                if (shouldHide) {
                    hidden = hideEvent(context, event, x, y, hidden)
                }
                continue
            }
            if (!event.isMouseScrollEvent) continue
            val x = event.x
            val y = event.y
            if (x == OFF_SCREEN || !self.contains(x.toFloat(), y.toFloat())) continue
            val notches = event.eventValue
            if (notches == 0) continue
            val shift = event.isShiftDown

            val chain = ArrayList<ScrollPanelAPI>()
            collectUnder(context, self.contentContainer, x.toFloat(), y.toFloat(), chain)
            chain.add(self)
            var target: ScrollPanelAPI? = null
            var horizontal = false
            for (j in 0 until chain.size) {
                val panel = chain[j]
                val axis = wheelAxis(panel, notches, shift) ?: continue
                target = panel
                horizontal = axis
                break
            }
            if (target == null) continue   // nothing can move: vanilla's (no-op) handling stays as it was
            if (!selfIsStarUI && !isStarUIScroller(target)) continue

            if (horizontal) {
                val view = target.position
                val content = target.contentContainer.position
                // Shift chose the axis when the panel overflows both ways; otherwise it speeds up, as vanilla's does
                val boost = if (shift && content.height <= view.height + 0.5f) 5f else 1f
                val minX = minOf(0f, view.width - content.width)
                val newX = (target.xOffset + step(view.width) * boost * sign(notches.toFloat())).coerceIn(minX, 0f)
                easeX(context, target, newX)
                event.consume()
            } else if (target !== self) {
                hidden = hideEvent(context, event, x, y, hidden)
            }
            // target === self, vertical: vanilla's own handling, unchanged
        }
        if (hidden != null) context.setLocal(HIDDEN, hidden)
    }

    private fun restore(context: HookContext) {
        val hidden = context.getLocal<ArrayList<Any>>(HIDDEN) ?: return
        context.setLocal(HIDDEN, null)
        var i = 0
        while (i < hidden.size) {
            val event = hidden[i] as InputEventAPI
            if (!event.isConsumed && context.hasMethod(SET_X, event) && context.hasMethod(SET_Y, event)) {
                context.getMethod(SET_X, event).call<Any?>(hidden[i + 1])
                context.getMethod(SET_Y, event).call<Any?>(hidden[i + 2])
            }
            i += 3
        }
    }

    @JvmStatic
    @After(target = MethodMatch(methodName = "processScrollInputOnly", parameterCount = 2, returnTypeName = "void", methodType = MethodType.METHOD, staticType = StaticType.INSTANCE))
    fun restoreHidden(context: AfterContext) = restore(context)

    @JvmStatic
    @Except(target = MethodMatch(methodName = "processScrollInputOnly", parameterCount = 2, returnTypeName = "void", methodType = MethodType.METHOD, staticType = StaticType.INSTANCE))
    fun restoreHiddenOnExcept(context: ExceptContext) = restore(context)

    /**
     * The axis this wheel event would scroll [panel] on (true = horizontal), or null when the panel does not take the
     * wheel, has nothing to scroll, or is already at its end in the wheel's direction. Wheel up (notches > 0) moves
     * towards the top or the left. Horizontal wheel and Shift+wheel horizontal switching apply only to StarUI panels.
     */
    private fun wheelAxis(panel: ScrollPanelAPI, notches: Int, shift: Boolean): Boolean? {
        if (anyWheelDisabled && panel in wheelDisabled) return null
        val plugin = StarUIPanelPlugin.getAttached(panel)
        if (plugin?.wheelEnabled == false) return null
        val allowHorizontal = plugin?.scrollContent != null
        val view = panel.position
        val content = panel.contentContainer.position
        val overY = content.height > view.height + 0.5f
        val overX = content.width > view.width + 0.5f
        val horizontal = when {
            allowHorizontal && shift && overX && overY -> true
            overY -> false
            allowHorizontal && overX -> true
            else -> return null
        }
        return if (horizontal) {
            val minX = view.width - content.width
            val canMove = if (notches < 0) panel.xOffset > minX + 0.5f else panel.xOffset < -0.5f
            if (canMove) true else null
        } else {
            val maxY = content.height - view.height
            val canMove = if (notches > 0) panel.yOffset > 0.5f else panel.yOffset < maxY - 0.5f
            if (canMove) false else null
        }
    }

    private fun overflows(panel: ScrollPanelAPI): Boolean {
        val view = panel.position
        val content = panel.contentContainer.position
        return content.height > view.height + 0.5f || content.width > view.width + 0.5f
    }

    private fun isInputActive(context: BeforeContext, c: UIComponentAPI): Boolean {
        if (context.hasMethod(GET_OPACITY, c) && context.getMethod(GET_OPACITY, c).call<Float>() <= 0f) return false
        if (context.hasMethod(IS_SLID_OUT, c) && context.getMethod(IS_SLID_OUT, c).call<Boolean>()) return false
        if (context.hasMethod(GET_FADER, c)) {
            val fader = context.getMethod(GET_FADER, c).call<Fader?>()
            if (fader != null && (fader.isFadedOut || fader.isFadingOut || fader.brightness <= 0f)) return false
        }
        if (context.hasMethod(IS_SKIP_INPUT, c) && context.getMethod(IS_SKIP_INPUT, c).call<Boolean>()) return false
        return true
    }

    /**
     * Adds visible scroll panels under (x, y) inside [panel], deepest and highest z-order first.
     * Recurses through all containing children in reverse z-order so overlay siblings (badges, boxes) above a
     * scrolling list never block wheel routing, and skips faded/invisible/slid-out/input-skipped subtrees.
     */
    private fun collectUnder(
        context: BeforeContext,
        panel: UIPanelAPI,
        x: Float,
        y: Float,
        out: MutableList<ScrollPanelAPI>
    ) {
        val children = panel.getChildrenNonCopy()
        for (i in children.size - 1 downTo 0) {
            val child = children[i]
            if (child !is UIPanelAPI) continue
            if (!child.contains(x, y) || !isInputActive(context, child)) continue
            if (child is ScrollPanelAPI) {
                collectUnder(context, child.contentContainer, x, y, out)
                out.add(child)
            } else {
                collectUnder(context, child, x, y, out)
            }
        }
    }

    private fun UIComponentAPI.contains(x: Float, y: Float): Boolean {
        val p = position
        return x >= p.x && x < p.x + p.width && y >= p.y && y < p.y + p.height
    }
}
