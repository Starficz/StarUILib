package org.starficz.starui.vanilla

import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin
import com.fs.starfarer.api.Global
import com.fs.starfarer.api.ui.*
import com.fs.starfarer.ui.impl.StandardTooltipV2
import com.fs.starfarer.ui.impl.StandardTooltipV2Expandable
import org.starficz.starui.runtime.nodeFor
import org.starficz.starui.runtime.nodeOf
import org.starficz.starui.runtime.TooltipRecord
import org.starficz.starui.vanilla.ReflectionUtils.invoke
import java.lang.ref.WeakReference

private const val DEFAULT_VANILLA_TOOLTIP_BG_ALPHA = 0.85f

/**
 * Reusable [StandardTooltipV2Expandable] for StarUI tooltips: holds mutable configuration and [fill] so rebuilding
 * a reused component updates its tooltip in place without replacing the vanilla tooltip instance (replacing a live
 * tooltip orphans the previous one on `screenPanel` and flickers under the cursor).
 */
internal class StarUITooltip(
    var configuredWidth: Float,
    var configuredLocation: TooltipMakerAPI.TooltipLocation,
    var configuredMargin: Float?,
    var configuredBgAlpha: Float?,
    recreateEveryFrame: Boolean,
    var fill: (TooltipMakerAPI) -> Unit
) : StandardTooltipV2Expandable(configuredWidth, false, recreateEveryFrame) {
    override fun createImpl(expanded: Boolean) {
        fill(this)
    }

    fun update(
        width: Float,
        location: TooltipMakerAPI.TooltipLocation,
        margin: Float?,
        bgAlpha: Float?,
        recreateEveryFrame: Boolean,
        fill: (TooltipMakerAPI) -> Unit
    ) {
        if (configuredWidth != width) {
            configuredWidth = width
            setTooltipWidth(width)
        }
        configuredLocation = location
        configuredMargin = margin
        if (configuredBgAlpha != bgAlpha) {
            configuredBgAlpha = bgAlpha
            setBgAlpha(bgAlpha ?: DEFAULT_VANILLA_TOOLTIP_BG_ALPHA)
        }
        setRecreateEveryFrame(recreateEveryFrame)
        this.fill = fill
    }
}

/** Positions [tooltip] relative to [anchor] using vanilla's exact offsets for all four [TooltipMakerAPI.TooltipLocation]s. */
private fun applyTooltipPosition(
    anchor: UIComponentAPI,
    tooltip: UIComponentAPI,
    location: TooltipMakerAPI.TooltipLocation,
    margin: Float?
) {
    val gap = margin ?: 0f
    when (location) {
        TooltipMakerAPI.TooltipLocation.LEFT ->
            anchor.setTooltipPositionRelativeToAnchor(-tooltip.width - gap, -(tooltip.height - anchor.height), anchor)
        TooltipMakerAPI.TooltipLocation.RIGHT ->
            anchor.setTooltipPositionRelativeToAnchor(anchor.width + gap, -(tooltip.height - anchor.height), anchor)
        TooltipMakerAPI.TooltipLocation.ABOVE ->
            anchor.setTooltipPositionRelativeToAnchor(-2f, anchor.height + gap, anchor)
        TooltipMakerAPI.TooltipLocation.BELOW ->
            anchor.setTooltipPositionRelativeToAnchor(-2f, -tooltip.height - gap, anchor)
    }
}

/**
 * Adds a vanilla tooltip to the component, shown while the cursor is over it and filled by [lambda]. Vanilla keeps
 * one tooltip per component, so this replaces any other (detaching an actively showing previous tooltip cleanly).
 * For StarUI components, `Modifier.tooltip` does the same and reuses the tooltip in place across rebuilds.
 *
 * @param location where the tooltip shows, relative to the component
 * @param width the width of the tooltip
 * @param margin the gap between the component and the tooltip, or `null` for vanilla's
 * @param bgAlpha the opacity of the tooltip's background (`0f` to `1f`), or `null` for vanilla's default (`0.85f`)
 * @param lambda fills the tooltip
 */
fun UIComponentAPI.addTooltip(
    location: TooltipMakerAPI.TooltipLocation,
    width: Float,
    margin: Float? = null,
    bgAlpha: Float? = null,
    lambda: (TooltipMakerAPI) -> Unit
) {
    val target = if (this is BoxedUIElement) vanillaComponent else this
    target.removeTooltip(immediate = true)
    val tooltip = StarUITooltip(width, location, margin, bgAlpha, recreateEveryFrame = true, fill = lambda)
    bgAlpha?.let { tooltip.setBgAlpha(it) }
    tooltip.setBeforeShowing(Runnable {
        applyTooltipPosition(target, tooltip, tooltip.configuredLocation, tooltip.configuredMargin)
    })
    target.invoke("setTooltip", 0f, tooltip)
    val node = if (target is LabelAPI) nodeFor(target) else nodeOf(target)
    node?.tooltipRecord = TooltipRecord(
        activeTooltipRef = WeakReference(tooltip),
        starUITooltip = tooltip,
        location = location,
        width = width,
        margin = margin,
        bgAlpha = bgAlpha
    )
}

/**
 * Attaches a pre-built vanilla tooltip (a `StandardTooltipV2`, such as `createSkillTooltip`) to this component.
 * Preserves any existing `beforeShowing` callback on [tooltip] (running it before positioning so size changes
 * inside `beforeShowing` are respected) and cleanly detaches any previously active tooltip.
 *
 * @param tooltip the vanilla `StandardTooltipV2` component
 * @param location where the tooltip shows, relative to the component
 * @param margin the gap between the component and the tooltip, or `null` for vanilla's
 * @param bgAlpha the opacity of the tooltip's background (`0f` to `1f`), or `null` to keep the tooltip's own
 * @throws IllegalArgumentException if [tooltip] is not a vanilla `StandardTooltipV2`
 */
fun UIComponentAPI.addVanillaTooltip(
    tooltip: UIComponentAPI,
    location: TooltipMakerAPI.TooltipLocation = TooltipMakerAPI.TooltipLocation.ABOVE,
    margin: Float? = null,
    bgAlpha: Float? = null
) {
    require(tooltip is StandardTooltipV2) {
        "StarUI: addVanillaTooltip expects a vanilla StandardTooltipV2 (got ${tooltip.javaClass.name})"
    }
    val target = if (this is BoxedUIElement) vanillaComponent else this
    target.removeTooltip(immediate = true)
    bgAlpha?.let { tooltip.setBgAlpha(it) }
    val record = TooltipRecord(
        activeTooltipRef = WeakReference(tooltip),
        location = location,
        margin = margin,
        bgAlpha = bgAlpha
    )
    val prevBeforeShowing = tooltip.getBeforeShowing()
    tooltip.setBeforeShowing(Runnable {
        prevBeforeShowing?.run()
        applyTooltipPosition(target, tooltip, record.location ?: location, record.margin)
    })
    target.invoke("setTooltip", 0f, tooltip)
    val node = if (target is LabelAPI) nodeFor(target) else nodeOf(target)
    node?.tooltipRecord = record
}

/**
 * Reuse-safe StarUI tooltip attachment for `Modifier.tooltip`: updates an existing [StarUITooltip] in place when
 * this component is rebuilt, avoiding both flicker under the cursor and orphaned tooltips on `screenPanel`.
 */
internal fun UIComponentAPI.applyStarUITooltip(
    location: TooltipMakerAPI.TooltipLocation,
    width: Float,
    margin: Float?,
    bgAlpha: Float?,
    recreateEveryFrame: Boolean = true,
    fill: (TooltipMakerAPI) -> Unit
) {
    val target = if (this is BoxedUIElement) vanillaComponent else this
    val node = nodeFor(target)
    val record = node.tooltipRecord
    val existing = record?.starUITooltip
    if (existing != null && target.hasTooltip() && record.activeTooltipRef?.get() === existing) {
        existing.update(width, location, margin, bgAlpha, recreateEveryFrame, fill)
        record.location = location
        record.width = width
        record.margin = margin
        record.bgAlpha = bgAlpha
        return
    }
    target.removeTooltip(immediate = true)
    val tooltip = StarUITooltip(width, location, margin, bgAlpha, recreateEveryFrame, fill)
    bgAlpha?.let { tooltip.setBgAlpha(it) }
    tooltip.setBeforeShowing(Runnable {
        applyTooltipPosition(target, tooltip, tooltip.configuredLocation, tooltip.configuredMargin)
    })
    target.invoke("setTooltip", 0f, tooltip)
    node.tooltipRecord = TooltipRecord(
        activeTooltipRef = WeakReference(tooltip),
        starUITooltip = tooltip,
        location = location,
        width = width,
        margin = margin,
        bgAlpha = bgAlpha
    )
}

/**
 * Reuse-safe vanilla tooltip attachment for `Modifier.vanillaTooltip`: keeps an identical tooltip (matched by [key]
 * or instance identity) attached across rebuilds without re-chaining `beforeShowing` or closing it under the cursor.
 */
internal fun UIComponentAPI.applyVanillaTooltip(
    tooltip: UIComponentAPI,
    location: TooltipMakerAPI.TooltipLocation,
    margin: Float?,
    bgAlpha: Float?,
    key: Any? = null
) {
    require(tooltip is StandardTooltipV2) {
        "StarUI: vanillaTooltip expects a vanilla StandardTooltipV2 (got ${tooltip.javaClass.name})"
    }
    val target = if (this is BoxedUIElement) vanillaComponent else this
    val node = nodeFor(target)
    val existing = node.tooltipRecord
    if (existing != null && existing.starUITooltip == null && target.hasTooltip()) {
        val currentTip = existing.activeTooltipRef?.get() as? StandardTooltipV2
        val same = if (key != null) existing.vanillaKey == key else currentTip === tooltip
        if (same && currentTip != null) {
            existing.location = location
            existing.margin = margin
            if (existing.bgAlpha != bgAlpha) {
                existing.bgAlpha = bgAlpha
                bgAlpha?.let { currentTip.setBgAlpha(it) }
            }
            return
        }
    }
    target.addVanillaTooltip(tooltip, location, margin, bgAlpha)
    node.tooltipRecord?.vanillaKey = key
}

/** Whether the component has a vanilla tooltip ([addTooltip], `Modifier.tooltip`, or vanilla's own). */
internal fun UIComponentAPI.hasTooltip(): Boolean {
    val target = if (this is BoxedUIElement) vanillaComponent else this
    return target.invoke("getTooltipLogic") != null
}

/**
 * Removes a tooltip set on this component (vanilla keeps one per component). Resets vanilla's tooltip focus logic
 * (including on `LabelAPI`, where vanilla's `setTooltip(0f, null)` omits `reset()`). When [immediate] is `true`,
 * also removes the active tooltip directly from its own parent (safe even after this component's `parent` is `null`
 * or when the tooltip was expanded with F1).
 */
internal fun UIComponentAPI.removeTooltip(immediate: Boolean = false) {
    val target = if (this is BoxedUIElement) vanillaComponent else this
    val node = nodeOf(target)
    val record = node?.tooltipRecord
    val logic = target.invoke("getTooltipLogic")
    val tip: UIComponentAPI? =
        (if (target !is LabelAPI) runCatching { target.invoke("getTooltip") as? UIComponentAPI }.getOrNull() else null)
            ?: record?.activeTooltipRef?.get()
    if (logic != null) {
        target.invoke("hideTooltip", null)
        logic.invoke("reset")
        target.invoke("setTooltip", 0f, null)
    }
    if (immediate && tip != null) {
        tip.parent?.removeComponent(tip)
    }
    if (record != null) node.tooltipRecord = null
}

/**
 * The [UIComponentAPI] view of a vanilla slider: every vanilla [SliderAPI] is a component, though the API interface
 * does not say so. For a slider from vanilla or another mod; StarUI's own sliders are [BoxedUISlider]s, components
 * already.
 */
val SliderAPI.asComponent: UIComponentAPI
    get() = if (this is BoxedUISlider) this.vanillaComponent else this as UIComponentAPI

// CustomPanelAPI implements the same Listener that a ButtonAPI requires,
// A CustomPanel then happens to trigger its CustomUIPanelPlugin buttonPressed() method
// thus we can map our functions into a CustomUIPanelPlugin, and have them be triggered.
// A button has a single listener slot, so the listener this one replaces (vanilla's, or another mod's) is kept and
// ButtonListenerChainPatch forwards every actionPerformed(event, button) to it: the button keeps its original action.
internal class ButtonListener(button: ButtonAPI) : BaseCustomUIPanelPlugin() {
    private val onClickFunctions = mutableListOf<() -> Unit>()

    /** The listener that was on the button before this one, or null. */
    val previousListener: Any? = button.invoke("getListener")

    init {
        val buttonListener = Global.getSettings().createCustom(0f, 0f, this)
        button.invoke("setListener", buttonListener)
    }

    internal fun forwardToPrevious(event: Any?, source: Any?) {
        previousListener?.invoke("actionPerformed", event, source)
    }

    override fun buttonPressed(buttonId: Any?) { onClickFunctions.forEach { it() } }
    fun addOnClick(function: () -> Unit) { onClickFunctions.add(function) }
    fun clearOnClickFunctions() { onClickFunctions.clear() }
}

/** Drops the handlers added with [onClick]; the listener the button had before StarUI stays in place. */
internal fun ButtonAPI.clearOnClick() {
    val listener = invoke("getListener")
    if (listener is CustomPanelAPI) (listener.plugin as? ButtonListener)?.clearOnClickFunctions()
}

// Extension function for ButtonAPI
/**
 * Calls [function] when the button is pressed, by a click or its keyboard shortcut. It works on any vanilla button:
 * the listener the button had before (vanilla's, or another mod's) is kept and still gets every press, so the button
 * keeps its own action. Several calls add several handlers.
 *
 * @param function called when the button is pressed
 */
fun ButtonAPI.onClick(function: () -> Unit) {
    // Use reflection to check if this button already has a listener
    val existingListener = invoke("getListener")
    if (existingListener is CustomPanelAPI && existingListener.plugin is ButtonListener) {
        (existingListener.plugin as ButtonListener).addOnClick(function)
    } else {
        // if not, make one
        val listener = ButtonListener(this)
        listener.addOnClick(function)
    }
}
