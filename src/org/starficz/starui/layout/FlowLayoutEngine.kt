package org.starficz.starui.layout

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.ui.UIComponentAPI
import org.apache.log4j.Logger
import org.starficz.starui.AspectRatioAxis
import org.starficz.starui.Axis
import org.starficz.starui.AxisOverflow
import org.starficz.starui.modifier.PaddingValues
import org.starficz.starui.runtime.StarUIPanelPlugin
import org.starficz.starui.runtime.childNode
import org.starficz.starui.vanilla.relativeToBase
import org.starficz.starui.vanilla.setSize
import java.util.IdentityHashMap

/**
 * Lays out a [FlowRow][org.starficz.starui.components.FlowRow]: packs children left to right and wraps onto a new
 * line whenever the next child would exceed the available width.
 *
 * - Children with `Axis.FillMax` width (including `FlexSpacer`) throw, because greedy line wrapping needs each
 *   child's intrinsic or exact width.
 * - Children with `Axis.FillMax` height stretch to their line's height (once the non-filling siblings on that line
 *   establish it), like the cross axis of a `Row`.
 * - Every child is placed directly relative to the container's top-left (never chained on siblings).
 */
internal class FlowLayoutEngine(
    private val plugin: StarUIPanelPlugin
) : LayoutEngine {
    /** Where each line sits horizontally within the container: 0 left .. 1 right. */
    internal var horizontalAlignValue = 0f
    /** Where shorter children sit vertically within their line: 1 top .. 0 bottom. */
    internal var verticalAlignValue = 1f
    /** Horizontal gap between neighbouring children on the same line. */
    internal var spacing = 0f
    /** Vertical gap between neighbouring lines. */
    internal var crossAxisSpacing = 0f

    companion object {
        val log: Logger = Global.getLogger(FlowLayoutEngine::class.java)
        var DEBUG_LAYOUT = false
    }

    private val debugId: String get() = "FlowRow@${Integer.toHexString(plugin.component.hashCode())}"

    private inline fun debugLog(msg: () -> String) {
        if (DEBUG_LAYOUT) log.info(msg())
    }

    private class FlowItem(
        val child: UIComponentAPI,
        val width: Float,
        val height: Float,
        val margin: PaddingValues,
        val fillsHeight: Boolean
    )

    private class FlowLine(
        val items: List<FlowItem>,
        val width: Float,
        val height: Float
    )

    private var measuredWidth = 0f
    private var measuredHeight = 0f
    private var packedAvailableW = Float.NaN
    private var packedChildren: List<UIComponentAPI> = emptyList()
    private var lines: List<FlowLine> = emptyList()

    /** Where each child was last placed (x, -y): an unchanged placement is not redone. */
    private val placed = IdentityHashMap<UIComponentAPI, Long>()

    internal fun forgetPlacements() = placed.clear()

    override val contentSize: Pair<Float, Float>
        get() = Pair(measuredWidth, measuredHeight)

    override val remeasuresOnHeightGrowth: Boolean get() = false

    private fun minus(space: Float, amount: Float): Float =
        if (space == Float.MAX_VALUE) Float.MAX_VALUE else maxOf(0f, space - amount)

    private fun pack(children: List<UIComponentAPI>, availableW: Float, wrapAvailH: Float) {
        val padding = plugin.node.padding
        val packedLines = ArrayList<FlowLine>()
        var curItems = ArrayList<FlowItem>()
        var curW = 0f
        var curH = 0f
        var anyAllFillHeightLine = false

        fun flushLine() {
            if (curItems.isEmpty()) return
            if (curH == 0f && curItems.all { it.fillsHeight }) {
                anyAllFillHeightLine = true
            } else if (curH > 0f) {
                // Re-measure any height-filling children on this line at their settled line height.
                for (item in curItems) {
                    if (!item.fillsHeight) continue
                    val targetH = maxOf(0f, curH - item.margin.vertical)
                    measureChildPaddedIntrinsic(item.child, plugin, item.width, targetH)
                }
            }
            packedLines.add(FlowLine(curItems, curW, curH))
            curItems = ArrayList()
            curW = 0f
            curH = 0f
        }

        for (child in children) {
            val node = childNode(child)
            val size = node.size
            val margin = node.margin

            if (size.width is Axis.FillMax) {
                throw IllegalStateException(
                    "StarUI Layout Exception: FlowRow wraps children by their intrinsic width and cannot contain " +
                    "children that FillMax width (including FlexSpacer). Use WrapContent or Exact width, or a Row " +
                    "for weighted columns."
                )
            }

            val fillsHeight = size.height is Axis.FillMax
            val wRoom = when (val w = size.width) {
                is Axis.Exact -> w.pixels
                else -> minus(availableW, margin.horizontal)
            }
            val hRoom = when (val h = size.height) {
                is Axis.Exact -> h.pixels
                is Axis.FillMax -> minus(wrapAvailH, margin.vertical)
                else -> minus(wrapAvailH, margin.vertical)
            }

            val (paddedW, paddedH) = measureChildPaddedIntrinsic(child, plugin, wRoom, hRoom)

            val childW = when (val w = size.width) {
                is Axis.Exact -> w.pixels
                else -> paddedW
            }
            val childH = when (val h = size.height) {
                is Axis.Exact -> h.pixels
                is Axis.FillMax -> 0f
                is AspectRatioAxis -> childW / aspectRatioOf(child, plugin)
                is Axis.WrapContent -> paddedH
            }

            val footW = childW + margin.horizontal
            val footH = if (fillsHeight) 0f else childH + margin.vertical

            val needed = if (curItems.isEmpty()) footW else spacing + footW
            if (curItems.isNotEmpty() && availableW != Float.MAX_VALUE && curW + needed > availableW + 0.5f) {
                flushLine()
            }

            curW = if (curItems.isEmpty()) footW else curW + spacing + footW
            curH = maxOf(curH, footH)
            curItems.add(FlowItem(child, childW, childH, margin, fillsHeight))
        }
        flushLine()

        if (anyAllFillHeightLine) {
            log.warn(
                "StarUI Layout Paradox: A line in FlowRow contains only children set to FillMax height. " +
                "That line has no intrinsic height to wrap around, causing it to collapse to 0."
            )
        }

        val maxLineW = packedLines.maxOfOrNull { it.width } ?: 0f
        val totalLinesH = packedLines.sumOf { it.height.toDouble() }.toFloat() +
            maxOf(0, packedLines.size - 1) * crossAxisSpacing

        lines = packedLines
        measuredWidth = maxLineW + padding.horizontal
        measuredHeight = totalLinesH + padding.vertical
        packedAvailableW = availableW
        packedChildren = children
    }

    override fun measure(maxWidth: Float, maxHeight: Float): Pair<Float, Float> {
        debugLog { "[$debugId] === MEASURE START === maxW=$maxWidth, maxH=$maxHeight, size=${plugin.node.size}" }

        val padding = plugin.node.padding
        val mySize = plugin.node.size

        val effectiveMaxW = when (val w = mySize.width) {
            is Axis.Exact -> w.pixels
            else -> maxWidth
        }
        val effectiveMaxH = when (val h = mySize.height) {
            is Axis.Exact -> h.pixels
            else -> maxHeight
        }

        if (effectiveMaxW != Float.MAX_VALUE && effectiveMaxW < padding.horizontal) {
            log.warn("StarUI Layout Warning: Container horizontal padding (${padding.horizontal}) exceeds explicit maximum bound ($effectiveMaxW). Available space clamped to 0.")
        }
        if (effectiveMaxH != Float.MAX_VALUE && effectiveMaxH < padding.vertical) {
            log.warn("StarUI Layout Warning: Container vertical padding (${padding.vertical}) exceeds explicit maximum bound ($effectiveMaxH). Available space clamped to 0.")
        }

        val availableW = minus(effectiveMaxW, padding.horizontal)
        val availableH = minus(effectiveMaxH, padding.vertical)
        val wrapAvailH = if (plugin.overflow.vertical == AxisOverflow.Scroll) Float.MAX_VALUE else availableH

        val children = plugin.panel.getChildrenCopy2()
        pack(children, availableW, wrapAvailH)

        val finalW = when (val w = mySize.width) {
            is Axis.Exact -> w.pixels
            is Axis.FillMax -> maxWidth
            else -> measuredWidth
        }
        val finalH = when (val h = mySize.height) {
            is Axis.Exact -> h.pixels
            is Axis.FillMax -> maxHeight
            else -> measuredHeight
        }

        debugLog { "[$debugId] MEASURE END | measured=${measuredWidth}x${measuredHeight} | final=${finalW}x${finalH} | lines=${lines.size}" }
        return Pair(finalW, finalH)
    }

    override fun layout(assignedWidth: Float, assignedHeight: Float) {
        val children = plugin.panel.getChildrenCopy2()
        val padding = plugin.node.padding
        val mySize = plugin.node.size

        debugLog { "[$debugId] === LAYOUT START === assigned=${assignedWidth}x${assignedHeight}" }

        var finalContainerW = when (val w = mySize.width) {
            is Axis.Exact -> w.pixels
            is Axis.FillMax -> assignedWidth
            else -> measuredWidth
        }
        val innerW = maxOf(0f, (if (mySize.width is Axis.WrapContent && assignedWidth < finalContainerW - 0.5f) assignedWidth else finalContainerW) - padding.horizontal)

        val childrenChanged = packedChildren.size != children.size ||
            children.indices.any { packedChildren[it] !== children[it] }
        val contentInnerW = measuredWidth - padding.horizontal
        val needsRepack = childrenChanged ||
            packedAvailableW.isNaN() ||
            (innerW < packedAvailableW - 0.5f && contentInnerW > innerW + 0.5f) ||
            (innerW > packedAvailableW + 0.5f && lines.size > 1)

        if (needsRepack) {
            val wrapAvailH = if (plugin.overflow.vertical == AxisOverflow.Scroll) Float.MAX_VALUE
                             else maxOf(0f, assignedHeight - padding.vertical)
            pack(children, innerW, wrapAvailH)
            if (mySize.width is Axis.WrapContent) {
                finalContainerW = measuredWidth
            }
        }

        val finalContainerH = when (val h = mySize.height) {
            is Axis.Exact -> h.pixels
            is Axis.FillMax -> assignedHeight
            else -> measuredHeight
        }

        val clips = plugin.overflow.clips
        if (measuredWidth > finalContainerW + 0.5f && !clips) {
            log.warn("StarUI Layout Overflow: Horizontal boundaries exceeded by ${measuredWidth - finalContainerW}px in $debugId.")
        }
        if (measuredHeight > finalContainerH + 0.5f && !clips) {
            log.warn("StarUI Layout Overflow: Vertical boundaries exceeded by ${measuredHeight - finalContainerH}px in $debugId.")
        }

        plugin.panel.setSize(finalContainerW, finalContainerH)
        if (children.isEmpty()) return

        val layoutInnerW = maxOf(0f, finalContainerW - padding.horizontal)
        val downAlign = 1f - verticalAlignValue
        var lineTop = padding.top

        for (line in lines) {
            var curX = padding.left + maxOf(0f, layoutInnerW - line.width) * horizontalAlignValue
            for (item in line.items) {
                val child = item.child
                val margin = item.margin
                val finalW = item.width
                val finalH = if (item.fillsHeight) maxOf(0f, line.height - margin.vertical) else item.height

                commitChildLayout(child, plugin, finalW, finalH)

                val offsetX = curX + margin.left
                val slackY = maxOf(0f, line.height - (finalH + margin.vertical))
                val offsetY = -(lineTop + margin.top + slackY * downAlign)

                val key = (offsetX.toRawBits().toLong() shl 32) or (offsetY.toRawBits().toLong() and 0xffffffffL)
                if (placed.put(child, key) != key) {
                    child.position.relativeToBase(null, 0f, 1f, 0f, -1f, offsetX, offsetY)
                }

                curX += finalW + margin.horizontal + spacing
            }
            lineTop += line.height + crossAxisSpacing
        }

        if (placed.size > children.size) placed.keys.retainAll(children.toSet())
        debugLog { "[$debugId] LAYOUT END" }
    }
}
