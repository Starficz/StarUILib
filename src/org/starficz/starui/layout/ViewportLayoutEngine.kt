package org.starficz.starui.layout

import com.fs.starfarer.api.ui.ScrollPanelAPI
import org.starficz.starui.AspectRatioAxis
import org.starficz.starui.Axis
import org.starficz.starui.AxisOverflow
import org.starficz.starui.BoundedAxis
import org.starficz.starui.Overflow
import org.starficz.starui.ScrollTheme
import org.starficz.starui.runtime.StarUIPanelPlugin
import org.starficz.starui.runtime.nodeOf
import org.starficz.starui.vanilla.applyAnchor
import org.starficz.starui.vanilla.getChildrenNonCopy
import org.starficz.starui.vanilla.setSize
import kotlin.math.abs

/**
 * The layout of a scrolling container's vanilla scroll panel ([host]): sizes the panel by the container's `size`
 * ([size]), then lays the StarUI container inside it ([content]) out at the content size.
 *
 * Per axis, with the visible size (the viewport) known:
 * - `Scroll`: the children are measured with the viewport as their room; the content is max(viewport, what they
 *   need), so a fill child gets what is left of the viewport (0 once the content overflows);
 * - `Clip`: the content is the viewport.
 * A wrapping axis has no viewport: the panel takes what the children need there and never scrolls on it.
 *
 * When [reserveScrollbarSpace] is true, the content is statically inset by [ScrollTheme.SCROLLBAR_GUTTER] on vertical
 * scrolling containers (shifted right when [isLeftScrollbar] is true) and by [ScrollTheme.HORIZONTAL_SCROLLBAR_GUTTER]
 * on horizontal scrolling containers, keeping content clear of vanilla's overlay scrollbars without changing layout
 * boundary stability.
 */
internal class ViewportLayoutEngine(
    private val host: ScrollPanelAPI,
    private val content: StarUIPanelPlugin,
    private val overflow: Overflow,
    private val size: NodeSize,
    private val reserveScrollbarSpace: Boolean = false,
    private val isLeftScrollbar: Boolean = false
) : LayoutEngine {

    /**
     * True when the scroll panel's own size does not depend on its content (exact or fill on both axes): a change
     * inside then only needs the content laid out again, not everything above it.
     */
    val isLayoutBoundary: Boolean = size.width !is Axis.WrapContent && size.width !is AspectRatioAxis &&
        size.height !is Axis.WrapContent && size.height !is AspectRatioAxis

    private val vGutter: Float =
        if (reserveScrollbarSpace && overflow.vertical == AxisOverflow.Scroll) ScrollTheme.SCROLLBAR_GUTTER else 0f
    private val hGutter: Float =
        if (reserveScrollbarSpace && overflow.horizontal == AxisOverflow.Scroll) ScrollTheme.HORIZONTAL_SCROLLBAR_GUTTER else 0f

    /**
     * Optional viewport height snapper (used by `LazyColumn(fitWholeRows = true)`): when set and the height axis is
     * bounded ([BoundedAxis]), snaps the viewport height down so the visible scroll clip ends strictly on a whole row.
     */
    internal var snapHeight: ((Float) -> Float)? = null

    /** The inner room the content was last measured at by [measure], when both axes were known; else null. */
    private var measuredAt: Pair<Float, Float>? = null
    private var needed = Pair(0f, 0f)
    private var lastContentX = Float.NaN

    private fun resolveViewportHeight(rawHeight: Float): Float {
        val snap = snapHeight ?: return rawHeight
        if (size.height !is BoundedAxis) return rawHeight
        return maxOf(0f, snap(rawHeight))
    }

    private fun viewportAxis(dimension: Axis, room: Float): Float? = when (dimension) {
        is Axis.Exact -> dimension.pixels
        is Axis.FillMax -> if (room == Float.MAX_VALUE) null else room
        else -> null
    }

    private fun minus(space: Float, amount: Float): Float =
        if (space == Float.MAX_VALUE) Float.MAX_VALUE else maxOf(0f, space - amount)

    /** Measures the children with the content container [exactW] x [exactH] (null: wrapping), into [needed]. */
    private fun measureContent(roomW: Float, roomH: Float, exactW: Float?, exactH: Float?) {
        content.node.size = NodeSize(
            exactW?.let { Axis.Exact(it) } ?: Axis.WrapContent,
            exactH?.let { Axis.Exact(it) } ?: Axis.WrapContent
        )
        val engine = content.layoutEngine
        needed = if (engine != null) {
            val measured = content.measure(roomW, roomH)
            engine.contentSize ?: measured
        } else {
            // A CustomPanel places its children by anchors: what it needs is how far they reach from its top left.
            if (exactW != null && exactH != null) content.panel.setSize(exactW, exactH)
            val p = content.panel.position
            var w = 0f
            var h = 0f
            for (child in content.panel.getChildrenNonCopy()) {
                val c = child.position
                w = maxOf(w, c.x + c.width - p.x)
                h = maxOf(h, p.y + p.height - c.y)
            }
            Pair(w, h)
        }
    }

    override fun measure(maxWidth: Float, maxHeight: Float): Pair<Float, Float> {
        val viewW = viewportAxis(size.width, maxWidth)
        val viewH = viewportAxis(size.height, maxHeight)?.let { resolveViewportHeight(it) }
        val innerW = viewW?.let { maxOf(0f, it - vGutter) }
        val innerH = viewH?.let { maxOf(0f, it - hGutter) }
        measureContent(innerW ?: minus(maxWidth, vGutter), innerH ?: minus(maxHeight, hGutter), innerW, innerH)
        measuredAt = if (innerW != null && innerH != null) Pair(innerW, innerH) else null
        return Pair(viewW ?: (needed.first + vGutter), viewH ?: (needed.second + hGutter))
    }

    override fun layout(assignedWidth: Float, assignedHeight: Float) {
        val viewW = assignedWidth
        val viewH = resolveViewportHeight(assignedHeight)
        host.setSize(viewW, viewH)
        if (viewH != assignedHeight) nodeOf(host)?.anchor?.let { host.applyAnchor(it) }
        val innerW = maxOf(0f, viewW - vGutter)
        val innerH = maxOf(0f, viewH - hGutter)
        val at = measuredAt
        if (at == null || abs(at.first - innerW) > 0.5f || abs(at.second - innerH) > 0.5f) {
            measureContent(innerW, innerH, innerW, innerH)
        }
        measuredAt = null

        val contentW = if (overflow.horizontal == AxisOverflow.Scroll) maxOf(innerW, needed.first) else innerW
        val contentH = if (overflow.vertical == AxisOverflow.Scroll) maxOf(innerH, needed.second) else innerH

        // Engines whose measure does not depend on growth along an axis (a vertical Column or FlowRow growing taller,
        // or a horizontal Row growing wider) skip the redundant second measure pass.
        val engine = content.layoutEngine
        val widthMatters = engine != null && engine.remeasuresOnWidthGrowth
        val heightMatters = engine != null && engine.remeasuresOnHeightGrowth
        if ((widthMatters && contentW > innerW + 0.5f) || (heightMatters && contentH > innerH + 0.5f)) {
            measureContent(contentW, contentH, contentW, contentH)
        }

        val totalContentW = contentW + vGutter
        val totalContentH = contentH + hGutter
        content.node.size = NodeSize(Axis.Exact(contentW), Axis.Exact(contentH))
        content.panel.setSize(contentW, contentH)
        val contentX = if (isLeftScrollbar) vGutter else 0f
        if (contentX != lastContentX) {
            content.panel.position.inTL(contentX, 0f)
            lastContentX = contentX
        }
        host.setContentSize(totalContentW, totalContentH)
        content.beginLayout()
        content.laidOutW = contentW
        content.laidOutH = contentH
        content.layoutEngine?.layout(contentW, contentH)
        content.finishLayout()
        StarUIPanelPlugin.getAttached(host.contentContainer)?.markLayoutResolved()

        // A list that got shorter must not stay scrolled past its end. x offsets are 0 or less (content moves left),
        // y offsets 0 or more.
        val minX = minOf(0f, viewW - totalContentW)
        val maxY = maxOf(0f, totalContentH - viewH)
        val x = host.xOffset.coerceIn(minX, 0f)
        val y = host.yOffset.coerceIn(0f, maxY)
        if (x != host.xOffset || y != host.yOffset) host.setOffset(x, y)
    }
}

/**
 * On a scroll panel's content container: lets layout requests from the StarUI container inside pass up to the
 * scroll panel. The scroll panel's [ViewportLayoutEngine] does the work.
 */
internal object PassThroughLayoutEngine : LayoutEngine {
    override fun measure(maxWidth: Float, maxHeight: Float): Pair<Float, Float> = Pair(0f, 0f)
    override fun layout(assignedWidth: Float, assignedHeight: Float) {}
}
