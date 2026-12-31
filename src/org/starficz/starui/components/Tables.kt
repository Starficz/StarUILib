package org.starficz.starui.components

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.graphics.SpriteAPI
import com.fs.starfarer.api.ui.*
import org.lazywizard.lazylib.opengl.ColorUtils
import org.lwjgl.opengl.GL11
import org.starficz.starui.*
import org.starficz.starui.Alignment
import org.starficz.starui.layout.LayoutEngine
import org.starficz.starui.layout.NodeSize
import org.starficz.starui.layout.commitChildLayout
import org.starficz.starui.layout.measureChildPaddedIntrinsic
import org.starficz.starui.modifier.Modifier
import org.starficz.starui.modifier.align
import org.starficz.starui.modifier.margin
import org.starficz.starui.modifier.tooltip
import org.starficz.starui.runtime.ClickableConfig
import org.starficz.starui.runtime.StarUIPanelPlugin
import org.starficz.starui.runtime.childNode
import org.starficz.starui.runtime.nodeOf
import org.starficz.starui.vanilla.Font
import org.starficz.starui.vanilla.VanillaColors
import org.starficz.starui.vanilla.applyAnchor
import org.starficz.starui.vanilla.relativeToBase
import org.starficz.starui.vanilla.setSize
import org.starficz.starui.vanilla.withAlpha
import java.awt.Color
import java.util.IdentityHashMap
import kotlin.experimental.ExperimentalTypeInference
import kotlin.math.ceil
import kotlin.math.floor

/**
 * What one cell of a [Table] shows: styled text, made with [TableCellScope.cell], or StarUI components, made with
 * [TableCellScope.custom].
 */
sealed class TableCell {
    internal data class Text(
        val text: String, val color: Color?, val align: TextAlign?, val highlightedText: List<Pair<String, Color>>?
    ) : TableCell()

    internal class Custom(val builder: CustomPanelAPI.() -> Unit) : TableCell() {
        override fun equals(other: Any?) = other is Custom
        override fun hashCode() = 1
    }
}

/**
 * Persistent state for a [Table] across rebuilds: owns the table's internal sort state (when no external `sort` is
 * passed) and holds references to the newest callbacks so reused headers and rows always call the latest lambdas.
 */
private class TableState<T> {
    val ownSort = UIState<TableSort?>(null)
    var sortState: UIState<TableSort?> = ownSort
    var specs: List<TableColumnSpec<T>> = emptyList()
    var rowTooltip: (TooltipMakerAPI.(T) -> Unit)? = null
    var onRowClick: ((T) -> Unit)? = null
    var bodyScrollPanel: ScrollPanelAPI? = null
}

/**
 * How a [Table] is sorted: by the column at index [column] (0 is the first declared), in [descending] order. Only a
 * column with a `sortBy` can sort a table.
 *
 * @property column the index of the column the rows are sorted by
 * @property descending whether the rows are in descending order
 */
data class TableSort(val column: Int, val descending: Boolean = false)

/**
 * Receiver scope of a [Table] column's content, for cells that are more than plain text.
 */
object TableCellScope {
    /**
     * A text cell with its own style. Text too long for the column is cut to fit.
     *
     * @param text the text of the cell
     * @param color the colour of the text, or `null` for the table's `baseColor`
     * @param align the alignment of the text, or `null` for the column's
     * @param highlightedText parts of [text] drawn in another colour, each one a piece of the text and its colour
     * @return the cell
     */
    fun cell(
        text: String,
        color: Color? = null,
        align: TextAlign? = null,
        highlightedText: Collection<Pair<String, Color>>? = null
    ): TableCell = TableCell.Text(text, color, align, highlightedText?.toList())

    /**
     * A cell of StarUI components. [builder] runs in a [Box] the size of the cell, so its children are placed with
     * `Modifier.align(...)`. It is reactive like any builder. In a wrap-height table, a row grows to fit its tallest
     * custom cell; in a bounded-height table, every row uses [itemHeight].
     *
     * @param builder the content of the cell
     * @return the cell
     */
    fun custom(builder: (@StarUIDsl CustomPanelAPI).() -> Unit): TableCell = TableCell.Custom(builder)
}

internal class TableColumnSpec<T>(
    val title: String,
    val width: Float?,
    val weight: Float,
    val align: TextAlign,
    val tooltip: String?,
    val content: TableCellScope.(T) -> TableCell
) {
    var sortBy: ((T) -> Comparable<*>?)? = null
    var sortDescendingFirst = false
}

/**
 * A column of a [Table], as [TableScope.column] returns it: for making the column sortable with [sortBy].
 */
class TableColumn<T> internal constructor(private val spec: TableColumnSpec<T>) {
    /**
     * Makes the column sortable: a click on its header sorts the table's rows by [selector], and another click
     * reverses the order. Sorting is optional: a table where no column calls this is never sorted.
     *
     * ```kotlin
     * column("Cost", width = 80f) { "${it.cost}" }.sortBy(descendingFirst = true) { it.cost }
     * ```
     *
     * @param descendingFirst whether the first click on the header sorts in descending order
     * @param selector the value the rows are sorted by; `null` values come first in ascending order
     * @return this column
     */
    fun sortBy(descendingFirst: Boolean = false, selector: (T) -> Comparable<*>?): TableColumn<T> {
        spec.sortBy = selector
        spec.sortDescendingFirst = descendingFirst
        return this
    }
}

/**
 * Receiver scope of a [Table]'s trailing block, where its columns are declared, left to right.
 */
@StarUIDsl
class TableScope<T> internal constructor() {
    internal val columns = ArrayList<TableColumnSpec<T>>()

    /**
     * Adds a column of plain text.
     *
     * @param title the text of the column's header
     * @param width the exact width of the column, or `null` to take a share of the table's width that is left
     * @param weight the share of the leftover width this column takes, as related to the total of all columns without
     *   a [width]
     * @param align the alignment of the column's text
     * @param tooltip a tooltip shown over the column's header, or `null` for none
     * @param content the text of the cell for an item
     * @return the column, which [TableColumn.sortBy] makes sortable
     */
    @OptIn(ExperimentalTypeInference::class)
    @OverloadResolutionByLambdaReturnType
    fun column(
        title: String,
        width: Float? = null,
        weight: Float = 1f,
        align: TextAlign = TextAlign.Center,
        tooltip: String? = null,
        content: TableCellScope.(T) -> String
    ): TableColumn<T> {
        val spec = TableColumnSpec<T>(title, width, weight, align, tooltip) { item ->
            TableCell.Text(content(item), null, null, null)
        }
        columns += spec
        return TableColumn(spec)
    }

    /**
     * Adds a column whose cells are made with `cell(...)` (styled text) or `custom { }` (StarUI components).
     *
     * @param title the text of the column's header
     * @param width the exact width of the column, or `null` to take a share of the table's width that is left
     * @param weight the share of the leftover width this column takes, as related to the total of all columns without
     *   a [width]
     * @param align the alignment of the column's text cells, unless a cell has its own
     * @param tooltip a tooltip shown over the column's header, or `null` for none
     * @param content the cell for an item
     * @return the column, which [TableColumn.sortBy] makes sortable
     */
    @OptIn(ExperimentalTypeInference::class)
    @OverloadResolutionByLambdaReturnType
    @JvmName("cellColumn")
    fun column(
        title: String,
        width: Float? = null,
        weight: Float = 1f,
        align: TextAlign = TextAlign.Center,
        tooltip: String? = null,
        content: TableCellScope.(T) -> TableCell
    ): TableColumn<T> {
        val spec = TableColumnSpec(title, width, weight, align, tooltip, content)
        columns += spec
        return TableColumn(spec)
    }
}

/**
 * A vanilla-styled table displaying [items] with the columns declared in [columns].
 *
 * Columns with a `width` are exact; the rest share the leftover width by their `weight`. With only exact columns, the
 * table wraps to its columns plus the 3 px inter-column gaps (and scrollbar gutter when bounded); with weighted ones,
 * give the table a fill or exact width (inside an unbounded parent it falls back to 100 px per unit of weight).
 *
 * **Height modes:**
 * - **Wrap height** (`Axis.WrapContent`, e.g. `Size.wrapContent()` or `Size.fillMaxWidth()`): renders all rows in an
 *   unscrolled column (at least three rows tall when empty, showing [emptyText]). Each row is at least [itemHeight]
 *   tall and grows to fit taller `custom { }` cells.
 * - **Bounded height** (`Axis.Exact` or `Axis.FillMax`, e.g. `Size.exact(w, h)`, `Size.fillMaxWidth(height = h)` or
 *   `Size.fillMaxSize()`): pins the header at the top and virtualizes the rows inside a [LazyColumn] of fixed
 *   [itemHeight], reserving [ScrollTheme.SCROLLBAR_GUTTER] on both header and body so columns stay pixel-aligned and
 *   clear of the scrollbar thumb. Pass an [itemHeight] tall enough for any custom cells (e.g. `36f` for 32 px icons).
 *   When [withHeader] is `true`, the bounded header chrome takes `headerHeight + 3f` (`headerHeight` plus the 3 px
 *   header-to-body gap, i.e. `23f` at the default `headerHeight = 20f`), leaving `tableHeight - (headerHeight + 3f)`
 *   for the scrolling body (or `tableHeight` when [withHeader] is `false`). Set [fitWholeRows] to `true` to snap the
 *   body height down to whole rows so the table ends cleanly on a row boundary without clipping a partial bottom row.
 *
 * Each row runs in its own reactive scope: off-screen rows in bounded mode are not built, and reading a per-item
 * [UIState] inside a cell rebuilds only that row without losing scroll position or hover state.
 *
 * Sorting is optional. A column made sortable with [TableColumn.sortBy] sorts the rows on header click and reverses on
 * a second click, drawing vanilla's sort arrow in [sortIconColor]. The sort is kept by the table, or in [sort] when a
 * state is given.
 *
 * Example usage:
 *
 * ```kotlin
 * Table(ships.value, Size.fillMaxSize(), rowKey = { it.id }, itemHeight = 30f, emptyText = "No ships") {
 *     column("Ship") { ship -> ship.name }.sortBy { it.name }
 *     column("Cost", width = 80f, align = TextAlign.Right) { ship -> cell("${ship.cost}", color = VanillaColors.highlight) }
 *         .sortBy(descendingFirst = true) { it.cost }
 *     column("", width = 70f) { ship ->
 *         custom { Button("Sell", modifier = Modifier.align(Alignment.Center)) { sell(ship) } }
 *     }
 * }
 * ```
 *
 * @param items the data list, one row per item
 * @param size the size of the [Table]. Wrap height shows all rows; exact or fill height pins the header and scrolls
 *   with a virtualized [LazyColumn]
 * @param modifier the [Modifier] to be applied to this table
 * @param rowKey a factory of stable and unique keys representing the item, tying each row's native components (and
 *   scroll anchor in bounded mode) to its item, as [key] does. If `null`, list position is used
 * @param itemHeight the row height (minimum per-row height in wrap mode; fixed height in bounded mode)
 * @param withHeader whether to show the row of column titles
 * @param withBorder whether to draw vanilla's 1 px frame around the table body
 * @param baseColor the colour of the column titles, scrollbar handle, [emptyText] and text cells without a colour of
 *   their own
 * @param darkColor the colour of the frame, title borders, scrollbar rail and row hover glow
 * @param sortIconColor the colour of the sort arrow on the headers of sortable columns
 * @param emptyText the text shown when there are no [items]
 * @param rowTooltipWidth the width of the row tooltips
 * @param rowTooltipLocation where the row tooltips show, relative to the row
 * @param rowTooltip fills the tooltip of an item's row, or `null` for no row tooltips
 * @param onRowClick called with the item when its row is clicked, or `null` for rows that cannot be clicked
 * @param sort the state that holds how the table is sorted, `null` for unsorted. A header click writes it. Without
 *   one, the table keeps its sort itself
 * @param rowModifier optional per-item modifier applied to each row container (after default hover glow and click
 *   handling, so callers can customize backgrounds, selection borders or disabled state)
 * @param headerHeight the height of the column header row
 * @param textFont the font used for plain text cells and [emptyText]
 * @param fitWholeRows when `true` in bounded height mode (`Axis.Exact` or `Axis.FillMax`), snaps the table body height
 *   down to the largest whole number of rows that fits within the available height, so total table height is
 *   `headerHeight + 3f + n * itemHeight` (or `headerHeight` if `n == 0` when [withHeader] is `true`; `n * itemHeight`
 *   when [withHeader] is `false`). Ignored in wrap height mode
 * @param columns the columns of the table, declared left to right
 * @return the table's panel
 * @see TableScope
 */
fun <T> UIPanelAPI.Table(
    items: List<T>,
    size: Size = StarUITheme.current.table.size,
    modifier: Modifier = Modifier,
    rowKey: ((T) -> Any)? = null,
    itemHeight: Float = StarUITheme.current.table.itemHeight,
    withHeader: Boolean = StarUITheme.current.table.withHeader,
    withBorder: Boolean = StarUITheme.current.table.withBorder,
    baseColor: Color = StarUITheme.current.table.baseColor ?: VanillaColors.base,
    darkColor: Color = StarUITheme.current.table.darkColor ?: VanillaColors.dark,
    sortIconColor: Color = StarUITheme.current.table.sortIconColor ?: VanillaColors.bright,
    emptyText: String = "",
    rowTooltipWidth: Float = 300f,
    rowTooltipLocation: TooltipMakerAPI.TooltipLocation = TooltipMakerAPI.TooltipLocation.ABOVE,
    rowTooltip: ((@StarUIDsl TooltipMakerAPI).(T) -> Unit)? = null,
    onRowClick: ((T) -> Unit)? = null,
    sort: UIState<TableSort?>? = null,
    rowModifier: ((T) -> Modifier)? = null,
    headerHeight: Float = 20f,
    textFont: Font = StarUITheme.current.table.textFont,
    fitWholeRows: Boolean = false,
    columns: TableScope<T>.() -> Unit
): CustomPanelAPI {
    checkDslTarget()
    val specs = TableScope<T>().apply(columns).columns
    require(specs.isNotEmpty()) { "Table: declare at least one column in its trailing block" }

    val nodeSize = size.toNodeSize()
    val isBoundedHeight = nodeSize.height is BoundedAxis
    val scrollThemeBase = StarUITheme.current.scroll
    val gutter = if (isBoundedHeight && scrollThemeBase.showScrollbars) ScrollTheme.SCROLLBAR_GUTTER else 0f
    val isLeftScrollbar = isBoundedHeight && scrollThemeBase.isLeftScrollbar

    val slot = childSlot("Table")
    val (panel, plugin) = containerPanel(slot, size)
    val engine = (plugin.layoutEngine as? TableLayoutEngine)
        ?: TableLayoutEngine(plugin).also { plugin.layoutEngine = it }

    @Suppress("UNCHECKED_CAST")
    val state = (engine.callerState as? TableState<T>) ?: TableState<T>().also { engine.callerState = it }
    val sortState = sort ?: state.ownSort
    state.sortState = sortState
    state.specs = specs
    state.rowTooltip = rowTooltip
    state.onRowClick = onRowClick

    engine.configure(
        specs = specs,
        withHeader = withHeader,
        headerHeight = headerHeight,
        itemHeight = itemHeight,
        isBoundedHeight = isBoundedHeight,
        fitWholeRows = fitWholeRows,
        gutter = gutter,
        isLeftScrollbar = isLeftScrollbar
    )

    registerComponentSizing(panel, size, isContainer = true, containerPlugin = plugin)
    slot.remember(panel, panel)
    modifier.operations.forEach { it(panel) }
    if (isBoundedHeight && fitWholeRows) {
        if (nodeSize.height is Axis.Exact) {
            val snappedH = engine.snapOuterHeight(nodeSize.height.pixels)
            plugin.node.size = NodeSize(nodeSize.width, Axis.Exact(snappedH))
            if (panel.position.height != snappedH) panel.setSize(panel.position.width, snappedH)
        }
        plugin.node.layout = { w, h ->
            val snapped = engine.snapOuterHeight(h)
            if (snapped != h) panel.setSize(w, snapped)
        }
    }

    // Draw vanilla's 1 px table body frame in onRender (omitting the right edge when bounded and scrolling on the
    // right, matching UITable.renderImpl so the scrollbar rail sits cleanly on the edge).
    if (withBorder) {
        plugin.onRender { alphaMult ->
            val pad = plugin.node.padding
            val bx = plugin.left + pad.left
            val by = plugin.bottom + pad.bottom
            val bw = maxOf(0f, plugin.width - pad.horizontal)
            val headerSpace = if (withHeader) headerHeight + TABLE_HEADER_BODY_GAP else 0f
            val bh = maxOf(0f, plugin.height - pad.vertical - headerSpace)
            if (bw <= 0f || bh <= 0f) return@onRender
            val sp = state.bodyScrollPanel
            val scrollsVert = isBoundedHeight && sp != null &&
                sp.contentContainer.position.height > sp.position.height + 0.5f
            val drawRight = !scrollsVert || isLeftScrollbar
            val drawLeft = !scrollsVert || !isLeftScrollbar
            drawTableBodyBorder(bx, by, bw, bh, !withHeader, drawLeft, drawRight, darkColor, alphaMult)
        }
    }

    val sortable = specs.any { it.sortBy != null }
    val tableScrollTheme = StarUITheme.current.copy(
        scroll = scrollThemeBase.copy(
            reserveScrollbarSpace = true,
            scrollWidgetColor = scrollThemeBase.scrollWidgetColor ?: baseColor,
            scrollRailColor = scrollThemeBase.scrollRailColor ?: darkColor
        )
    )

    plugin.attachScope("Table", columns) {
        val activeSort = if (sortable) sortState.value else null
        val shown = if (sortable) sortedItems(items, specs, activeSort) else items

        engine.headerComp = if (withHeader) {
            key("table:header") {
                panel.TableHeaderRow(
                    specs = specs,
                    widthsProvider = { engine.colWidths },
                    headerHeight = headerHeight,
                    baseColor = baseColor,
                    darkColor = darkColor,
                    sortIconColor = sortIconColor,
                    activeSort = activeSort,
                    state = state
                )
            }
        } else null

        if (shown.isEmpty()) {
            state.bodyScrollPanel = null
            plugin.ownedScrollPanel = null
            val emptySize = if (isBoundedHeight) Size.fillMaxSize() else Size.mixed(Axis.FillMax(), Axis.Exact(3f * itemHeight))
            engine.bodyComp = key("table:empty") {
                panel.Box(emptySize) {
                    if (emptyText.isNotEmpty()) {
                        Text(
                            text = emptyText,
                            modifier = Modifier.align(Alignment.Center),
                            font = textFont,
                            color = baseColor,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else if (isBoundedHeight) {
            lateinit var lazyPanel: CustomPanelAPI
            key("table:lazy") {
                panel.Theme(tableScrollTheme) {
                    lazyPanel = LazyColumn(
                        items = shown,
                        size = Size.fillMaxSize(),
                        itemHeight = itemHeight,
                        key = rowKey,
                        spacing = 0f,
                        fitWholeRows = fitWholeRows
                    ) { item ->
                        TableDataRow(
                            item = item,
                            specs = specs,
                            widthsProvider = { engine.colWidths },
                            itemHeight = itemHeight,
                            fixedHeight = itemHeight,
                            baseColor = baseColor,
                            darkColor = darkColor,
                            textFont = textFont,
                            rowTooltipWidth = rowTooltipWidth,
                            rowTooltipLocation = rowTooltipLocation,
                            hasRowTooltip = rowTooltip != null,
                            hasRowClick = onRowClick != null,
                            rowModifier = rowModifier,
                            state = state
                        )
                    }
                }
            }
            val sp = lazyPanel.scrollPanel
            state.bodyScrollPanel = sp
            plugin.ownedScrollPanel = sp
            engine.bodyComp = sp ?: lazyPanel
        } else {
            state.bodyScrollPanel = null
            plugin.ownedScrollPanel = null
            engine.bodyComp = key("table:body") {
                panel.Column(Size.fillMaxWidth(), spacing = 0f) {
                    shown.forEachIndexed { rowIdx, item ->
                        key(rowKey?.invoke(item) ?: rowIdx) {
                            TableDataRow(
                                item = item,
                                specs = specs,
                                widthsProvider = { engine.colWidths },
                                itemHeight = itemHeight,
                                fixedHeight = null,
                                baseColor = baseColor,
                                darkColor = darkColor,
                                textFont = textFont,
                                rowTooltipWidth = rowTooltipWidth,
                                rowTooltipLocation = rowTooltipLocation,
                                hasRowTooltip = rowTooltip != null,
                                hasRowClick = onRowClick != null,
                                rowModifier = rowModifier,
                                state = state
                            )
                        }
                    }
                }
            }
        }
    }
    return panel
}

private fun <T> UIPanelAPI.TableHeaderRow(
    specs: List<TableColumnSpec<T>>,
    widthsProvider: () -> FloatArray,
    headerHeight: Float,
    baseColor: Color,
    darkColor: Color,
    sortIconColor: Color,
    activeSort: TableSort?,
    state: TableState<T>
): CustomPanelAPI {
    val slot = childSlot("TableHeader")
    val rowSize = Size.mixed(Axis.FillMax(), Axis.Exact(headerHeight))
    val (rowPanel, rowPlugin) = containerPanel(slot, rowSize)
    val rowEngine = (rowPlugin.layoutEngine as? TableRowLayoutEngine)
        ?: TableRowLayoutEngine(rowPlugin).also { rowPlugin.layoutEngine = it }
    rowEngine.configure(widthsProvider, TABLE_COLUMN_GAP, headerHeight, fixedHeight = headerHeight)
    registerComponentSizing(rowPanel, rowSize, isContainer = true, containerPlugin = rowPlugin)
    slot.remember(rowPanel, rowPanel)

    rowPlugin.attachScope("TableHeader", specs) {
        specs.forEachIndexed { col, spec ->
            key(col) {
                val isSortable = spec.sortBy != null
                val isActive = isSortable && activeSort != null && activeSort.column == col
                val isAscending = isActive && !activeSort!!.descending
                val headerMod = if (spec.tooltip != null) {
                    Modifier.tooltip(spec.tooltip, width = 300f, location = TooltipMakerAPI.TooltipLocation.ABOVE)
                } else Modifier

                val cellBox = rowPanel.Box(Size.fillMaxSize(), modifier = headerMod) {
                    if (spec.title.isNotEmpty()) {
                        TextWithOverflowControl(
                            text = spec.title,
                            size = Size.fillMaxWidth(),
                            modifier = Modifier.align(Alignment.Center).margin(
                                left = 4f,
                                right = if (isSortable) 21f else 4f
                            ),
                            font = Font.ORBITRON_12_CONDENSED,
                            color = baseColor,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis,
                            showOverflowTooltip = (spec.tooltip == null)
                        )
                    }
                }
                val cellPlugin = cellBox.plugin as StarUIPanelPlugin
                // Match vanilla o0oO header button: 0.67 alpha black fill, 1 px darkColor border + inner black border,
                // sortIconColor 0.33 alpha hover glow on sortable columns, and 15x15 ui/sortIcon 3 px from right edge.
                cellPlugin.backgroundColor = HEADER_BG_COLOR
                if (isSortable) {
                    cellPlugin.hoverBackgroundColor = sortIconColor.withAlpha(84)
                    cellPlugin.clickableConfig = ClickableConfig(
                        onClick = {
                            val latestSpec = state.specs.getOrNull(col) ?: return@ClickableConfig
                            val now = state.sortState.peek()
                            state.sortState.value = if (now?.column == col) {
                                now.copy(descending = !now.descending)
                            } else {
                                TableSort(col, latestSpec.sortDescendingFirst)
                            }
                        }
                    )
                }
                cellPlugin.onRender { alphaMult ->
                    drawHeaderCellBorder(cellPlugin.left, cellPlugin.bottom, cellPlugin.width, cellPlugin.height, darkColor, alphaMult)
                    if (isSortable) {
                        drawSortIcon(cellPlugin.right, cellPlugin.centerY, sortIconColor, isActive, isAscending, alphaMult)
                    }
                }
            }
        }
    }
    return rowPanel
}

private fun <T> UIPanelAPI.TableDataRow(
    item: T,
    specs: List<TableColumnSpec<T>>,
    widthsProvider: () -> FloatArray,
    itemHeight: Float,
    fixedHeight: Float?,
    baseColor: Color,
    darkColor: Color,
    textFont: Font,
    rowTooltipWidth: Float,
    rowTooltipLocation: TooltipMakerAPI.TooltipLocation,
    hasRowTooltip: Boolean,
    hasRowClick: Boolean,
    rowModifier: ((T) -> Modifier)?,
    state: TableState<T>
): CustomPanelAPI {
    val slot = childSlot("TableRow")
    val rowSize = if (fixedHeight != null) Size.fillMaxSize() else Size.fillMaxWidth()
    val (rowPanel, rowPlugin) = containerPanel(slot, rowSize)
    val rowEngine = (rowPlugin.layoutEngine as? TableRowLayoutEngine)
        ?: TableRowLayoutEngine(rowPlugin).also { rowPlugin.layoutEngine = it }
    rowEngine.configure(widthsProvider, TABLE_COLUMN_GAP, itemHeight, fixedHeight)
    registerComponentSizing(rowPanel, rowSize, isContainer = true, containerPlugin = rowPlugin)
    slot.remember(rowPanel, rowPanel)

    // Default vanilla row glow (UITable.addRow sets glowBrightness = 0.75f in darkColor) + click/tooltip.
    // Applied before rowModifier so callers can override hoverBackground, background, border or clickable.
    if (hasRowClick || hasRowTooltip) {
        rowPlugin.hoverBackgroundColor = darkColor.withAlpha(191)
    }
    if (hasRowClick) {
        rowPlugin.clickableConfig = ClickableConfig(
            onClick = { state.onRowClick?.invoke(item) }
        )
    }
    if (hasRowTooltip) {
        Modifier.tooltip(width = rowTooltipWidth, location = rowTooltipLocation) {
            state.rowTooltip?.invoke(this, item)
        }.operations.forEach { it(rowPanel) }
    }
    rowModifier?.invoke(item)?.operations?.forEach { it(rowPanel) }

    rowPlugin.attachScope("TableRow", specs) {
        specs.forEachIndexed { col, spec ->
            key(col) {
                when (val cell = spec.content(TableCellScope, item)) {
                    is TableCell.Text -> {
                        rowPanel.TextWithOverflowControl(
                            text = cell.text,
                            size = Size.wrapContent(),
                            font = textFont,
                            color = cell.color ?: baseColor,
                            textAlign = cell.align ?: spec.align,
                            highlightedText = cell.highlightedText,
                            overflow = TextOverflow.Ellipsis,
                            showOverflowTooltip = !hasRowTooltip
                        )
                    }
                    is TableCell.Custom -> {
                        rowPanel.Box(Size.fillMaxSize()) {
                            cell.builder(this)
                        }
                    }
                }
            }
        }
    }
    return rowPanel
}

/**
 * Outer layout engine for [Table]: resolves the table width once (handling exact-only columns, bounded parents, and
 * unbounded fallback width without FillMax-in-WrapContent crashes), computes pixel-floored [colWidths] shared by both
 * header and data rows, and positions the pinned header above the scrolling or wrapping body.
 */
internal class TableLayoutEngine(private val plugin: StarUIPanelPlugin) : LayoutEngine {
    internal var callerState: Any? = null

    private var specs: List<TableColumnSpec<*>> = emptyList()
    private var exactWidth = 0f
    private var weightSum = 0f
    private var fixedWidth: Float? = null
    private var fallbackWidth = 300f
    private var withHeader = true
    private var headerHeight = 20f
    private var itemHeight = 20f
    private var isBoundedHeight = false
    private var fitWholeRows = false
    private var gutter = 0f
    private var isLeftScrollbar = false

    internal var colWidths: FloatArray = FloatArray(0)
        private set
    internal var headerComp: UIComponentAPI? = null
    internal var bodyComp: UIComponentAPI? = null

    private var measuredW = 0f
    private var measuredH = 0f

    override val contentSize: Pair<Float, Float>
        get() = Pair(measuredW, measuredH)

    override val remeasuresOnHeightGrowth: Boolean get() = false

    fun configure(
        specs: List<TableColumnSpec<*>>,
        withHeader: Boolean,
        headerHeight: Float,
        itemHeight: Float,
        isBoundedHeight: Boolean,
        fitWholeRows: Boolean,
        gutter: Float,
        isLeftScrollbar: Boolean
    ) {
        val geometryChanged = this.withHeader != withHeader ||
            this.headerHeight != headerHeight ||
            this.itemHeight != itemHeight ||
            this.isBoundedHeight != isBoundedHeight ||
            this.fitWholeRows != fitWholeRows ||
            this.gutter != gutter ||
            this.isLeftScrollbar != isLeftScrollbar
        this.specs = specs
        this.exactWidth = specs.sumOf { (it.width ?: 0f).toDouble() }.toFloat()
        this.weightSum = specs.filter { it.width == null }.sumOf { it.weight.toDouble() }.toFloat()
        val frame = tableFrameWidth(specs.size)
        this.fixedWidth = if (weightSum == 0f) exactWidth + frame + gutter else null
        this.fallbackWidth = exactWidth + 100f * weightSum + frame + gutter
        this.withHeader = withHeader
        this.headerHeight = headerHeight
        this.itemHeight = itemHeight
        this.isBoundedHeight = isBoundedHeight
        this.fitWholeRows = fitWholeRows
        this.gutter = gutter
        this.isLeftScrollbar = isLeftScrollbar
        if (geometryChanged) {
            plugin.laidOutH = Float.NaN
            plugin.forgetMeasure()
            plugin.requestLayout()
        }
    }

    internal fun snapOuterHeight(rawOuterH: Float): Float {
        if (!isBoundedHeight || !fitWholeRows) return rawOuterH
        if (!rawOuterH.isFinite() || rawOuterH == Float.MAX_VALUE) return rawOuterH
        val padV = plugin.node.padding.vertical
        val innerAvail = maxOf(0f, rawOuterH - padV)
        val headerChrome = if (withHeader) headerHeight + TABLE_HEADER_BODY_GAP else 0f
        val bodyAvail = maxOf(0f, innerAvail - headerChrome)
        val snappedBody = snapToWholeRows(bodyAvail, itemHeight, 0f)
        val innerH = if (snappedBody > 0f) {
            headerChrome + snappedBody
        } else if (withHeader) {
            minOf(innerAvail, headerHeight)
        } else {
            0f
        }
        return padV + innerH
    }

    private fun resolveOuterWidth(maxWidth: Float): Float {
        val padH = plugin.node.padding.horizontal
        val wAxis = plugin.node.size.width
        return when (wAxis) {
            is Axis.Exact -> wAxis.pixels
            is Axis.FillMax -> if (maxWidth == Float.MAX_VALUE || maxWidth <= 0f) fallbackWidth + padH else maxWidth
            else -> fixedWidth?.let { it + padH }
                ?: if (maxWidth == Float.MAX_VALUE || maxWidth <= 0f) fallbackWidth + padH else maxWidth
        }
    }

    private fun updateColWidths(innerW: Float) {
        val rowW = maxOf(0f, innerW - gutter)
        colWidths = computeColumnWidths(specs, rowW, exactWidth, weightSum)
    }

    override fun measure(maxWidth: Float, maxHeight: Float): Pair<Float, Float> {
        val pad = plugin.node.padding
        val tableW = resolveOuterWidth(maxWidth)
        val innerW = maxOf(0f, tableW - pad.horizontal)
        updateColWidths(innerW)

        val headerTotal = if (withHeader && headerComp != null) headerHeight + TABLE_HEADER_BODY_GAP else 0f
        val rawOuterH = if (isBoundedHeight) {
            when (val hAxis = plugin.node.size.height) {
                is Axis.Exact -> hAxis.pixels
                is Axis.FillMax -> if (maxHeight == Float.MAX_VALUE) headerTotal + 3f * itemHeight + pad.vertical else maxHeight
                else -> headerTotal + 3f * itemHeight + pad.vertical
            }
        } else 0f
        val snappedOuterH = if (isBoundedHeight && fitWholeRows) snapOuterHeight(rawOuterH) else rawOuterH

        val bodyH = if (isBoundedHeight) {
            maxOf(0f, snappedOuterH - pad.vertical - headerTotal)
        } else {
            val body = bodyComp
            if (body != null) {
                (childNode(body).size.height as? Axis.Exact)?.pixels
                    ?: measureChildPaddedIntrinsic(body, plugin, innerW, Float.MAX_VALUE).second
            } else 3f * itemHeight
        }

        measuredW = tableW
        measuredH = if (isBoundedHeight && fitWholeRows) snappedOuterH else headerTotal + bodyH + pad.vertical

        val finalH = when (val hAxis = plugin.node.size.height) {
            is Axis.Exact -> if (fitWholeRows) snappedOuterH else hAxis.pixels
            is Axis.FillMax -> if (maxHeight == Float.MAX_VALUE) measuredH else if (fitWholeRows) snappedOuterH else maxHeight
            else -> measuredH
        }
        return Pair(tableW, finalH)
    }

    override fun layout(assignedWidth: Float, assignedHeight: Float) {
        val pad = plugin.node.padding
        val finalW = when (val wAxis = plugin.node.size.width) {
            is Axis.Exact -> wAxis.pixels
            else -> assignedWidth
        }
        val rawFinalH = when (val hAxis = plugin.node.size.height) {
            is Axis.Exact -> hAxis.pixels
            is Axis.FillMax -> assignedHeight
            else -> measuredH
        }
        val finalH = if (isBoundedHeight && fitWholeRows) snapOuterHeight(rawFinalH) else rawFinalH

        plugin.panel.setSize(finalW, finalH)
        if (finalH != rawFinalH) nodeOf(plugin.panel)?.anchor?.let { plugin.panel.applyAnchor(it) }

        val innerW = maxOf(0f, finalW - pad.horizontal)
        val innerH = maxOf(0f, finalH - pad.vertical)
        updateColWidths(innerW)

        val header = headerComp
        var bodyTop = pad.top
        if (withHeader && header != null) {
            val rowW = maxOf(0f, innerW - gutter)
            val headerX = pad.left + if (isLeftScrollbar) gutter else 0f
            commitChildLayout(header, plugin, rowW, headerHeight)
            header.position.relativeToBase(null, 0f, 1f, 0f, -1f, headerX, -pad.top)
            bodyTop = pad.top + headerHeight + TABLE_HEADER_BODY_GAP
        }

        val body = bodyComp
        if (body != null) {
            val bodyH = maxOf(0f, innerH - (bodyTop - pad.top))
            commitChildLayout(body, plugin, innerW, bodyH)
            body.position.relativeToBase(null, 0f, 1f, 0f, -1f, pad.left, -bodyTop)
        }
    }
}

/**
 * Lays out one row (header or data row) of a [Table] using the shared [widthsProvider] array so header and body
 * columns stay pixel-aligned without intermediate wrapper panels on text cells.
 */
internal class TableRowLayoutEngine(private val plugin: StarUIPanelPlugin) : LayoutEngine {
    private var widthsProvider: () -> FloatArray = { FloatArray(0) }
    private var gap = TABLE_COLUMN_GAP
    private var minHeight = 20f
    private var fixedHeight: Float? = null

    private val placed = IdentityHashMap<UIComponentAPI, Long>()

    override val remeasuresOnHeightGrowth: Boolean get() = false

    fun configure(widthsProvider: () -> FloatArray, gap: Float, minHeight: Float, fixedHeight: Float?) {
        this.widthsProvider = widthsProvider
        this.gap = gap
        this.minHeight = minHeight
        this.fixedHeight = fixedHeight
    }

    override fun measure(maxWidth: Float, maxHeight: Float): Pair<Float, Float> {
        val widths = widthsProvider()
        val totalW = widths.sum() + gap * maxOf(0, widths.size - 1)
        val fixed = fixedHeight
        if (fixed != null) return Pair(totalW, fixed)

        var rowH = minHeight
        val children = plugin.panel.getChildrenCopy2()
        for (col in children.indices) {
            val child = children[col]
            val colW = widths.getOrElse(col) { 0f }
            val roomW = if (child is LabelAPI) maxOf(0f, colW - TEXT_CELL_INSET * 2f) else colW
            val (_, h) = measureChildPaddedIntrinsic(child, plugin, roomW, Float.MAX_VALUE)
            rowH = maxOf(rowH, ceil(h))
        }
        return Pair(totalW, rowH)
    }

    override fun layout(assignedWidth: Float, assignedHeight: Float) {
        val widths = widthsProvider()
        val rowH = fixedHeight ?: maxOf(minHeight, assignedHeight)
        plugin.panel.setSize(assignedWidth, rowH)

        val children = plugin.panel.getChildrenCopy2()
        var curX = 0f
        for (col in children.indices) {
            val child = children[col]
            val colW = widths.getOrElse(col) { 0f }
            if (child is LabelAPI) {
                val labelW = maxOf(0f, colW - TEXT_CELL_INSET * 2f)
                val (_, h) = measureChildPaddedIntrinsic(child, plugin, labelW, rowH)
                val labelH = minOf(rowH, ceil(h))
                commitChildLayout(child, plugin, labelW, labelH)
                placeChild(child, curX + TEXT_CELL_INSET, floor((rowH - labelH) / 2f))
            } else {
                commitChildLayout(child, plugin, colW, rowH)
                placeChild(child, curX, 0f)
            }
            curX += colW + gap
        }
        if (placed.size > children.size) placed.keys.retainAll(children.toSet())
    }

    private fun placeChild(child: UIComponentAPI, offsetX: Float, topOffset: Float) {
        val offsetY = -topOffset
        val key = (offsetX.toRawBits().toLong() shl 32) or (offsetY.toRawBits().toLong() and 0xffffffffL)
        if (placed.put(child, key) == key) return
        child.position.relativeToBase(null, 0f, 1f, 0f, -1f, offsetX, offsetY)
    }
}

/**
 * [items] in the order [sort] asks for: by the sorted column's `sortBy`, stable, so equal items keep their order. The
 * items as they are when there is no sort, or its column has no `sortBy`.
 */
private fun <T> sortedItems(items: List<T>, specs: List<TableColumnSpec<T>>, sort: TableSort?): List<T> {
    if (sort == null) return items
    val selector = specs.getOrNull(sort.column)?.sortBy ?: return items
    val ascending = Comparator<T> { a, b -> compareValues(selector(a), selector(b)) }
    return items.sortedWith(if (sort.descending) ascending.reversed() else ascending)
}

private var sortIcon: SpriteAPI? = null

private fun drawSortIcon(
    cellRight: Float,
    cellCenterY: Float,
    color: Color,
    active: Boolean,
    ascending: Boolean,
    alphaMult: Float
) {
    val icon = sortIcon ?: Global.getSettings().getSprite("ui", "sortIcon").also { sortIcon = it }
    icon.setSize(15f, 15f)
    icon.color = color
    icon.angle = if (ascending) 180f else 0f
    icon.alphaMult = alphaMult * (if (active) 1f else 0.4f)
    icon.renderAtCenter(cellRight - 3f - 7.5f, cellCenterY)
}

private fun drawHeaderCellBorder(x: Float, y: Float, w: Float, h: Float, darkColor: Color, alphaMult: Float) {
    if (w < 2f || h < 2f) return
    GL11.glDisable(GL11.GL_TEXTURE_2D)
    GL11.glEnable(GL11.GL_BLEND)
    GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA)
    // Outer 1 px darkColor frame
    ColorUtils.glColor(darkColor, alphaMult, false)
    drawRectOutline(x, y, w, h, top = true, bottom = true, left = true, right = true)
    // Inner 1 px black frame (matching vanilla o0oO)
    if (w >= 4f && h >= 4f) {
        ColorUtils.glColor(Color.BLACK, alphaMult, false)
        drawRectOutline(x + 1f, y + 1f, w - 2f, h - 2f, top = true, bottom = true, left = true, right = true)
    }
    GL11.glEnable(GL11.GL_TEXTURE_2D)
}

private fun drawTableBodyBorder(
    x: Float, y: Float, w: Float, h: Float,
    top: Boolean, left: Boolean, right: Boolean,
    color: Color, alphaMult: Float
) {
    GL11.glDisable(GL11.GL_TEXTURE_2D)
    GL11.glEnable(GL11.GL_BLEND)
    GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA)
    ColorUtils.glColor(color, alphaMult, false)
    drawRectOutline(x, y, w, h, top = top, bottom = true, left = left, right = right)
    GL11.glEnable(GL11.GL_TEXTURE_2D)
}

private fun drawRectOutline(
    x: Float, y: Float, w: Float, h: Float,
    top: Boolean, bottom: Boolean, left: Boolean, right: Boolean
) {
    val r = x + w
    val t = y + h
    if (top) GL11.glRectf(x, t - 1f, r, t)
    if (bottom) GL11.glRectf(x, y, r, y + 1f)
    if (left) GL11.glRectf(x, y, x + 1f, t)
    if (right) GL11.glRectf(r - 1f, y, r, t)
}

/** The gap vanilla's table puts between two columns (header buttons 3 px apart, none at the ends). */
private const val TABLE_COLUMN_GAP = 3f

/** The vertical gap vanilla's UITable puts between its header row and scrolling body. */
private const val TABLE_HEADER_BODY_GAP = 3f

/** Horizontal inset inside plain text cells, matching vanilla's 5 px left/right padding. */
private const val TEXT_CELL_INSET = 5f

/** Semi-opaque black fill behind vanilla header cells (`o0oO` draws Color.black at 0.67 alpha). */
private val HEADER_BG_COLOR = Color(0, 0, 0, 171)

/** How much wider a table is than the sum of its [columnCount] columns: one gap between each two. */
private fun tableFrameWidth(columnCount: Int): Float = TABLE_COLUMN_GAP * maxOf(0, columnCount - 1)

/**
 * Each column's width for a row [width] wide: exact ones as given, weighted ones sharing the rest (whole pixels), so
 * that the columns plus the inter-column gaps make [width].
 */
private fun computeColumnWidths(
    specs: List<TableColumnSpec<*>>,
    width: Float,
    exactWidth: Float,
    weightSum: Float
): FloatArray {
    val columnsWidth = maxOf(0f, width - tableFrameWidth(specs.size))
    val leftover = maxOf(0f, columnsWidth - exactWidth)
    val widths = FloatArray(specs.size) { i ->
        val spec = specs[i]
        spec.width ?: if (weightSum > 0f) floor(leftover * spec.weight / weightSum) else 0f
    }
    // the rounding remainder goes to the last weighted column, so the columns fill the width exactly
    val lastWeighted = specs.indexOfLast { it.width == null }
    if (lastWeighted >= 0) widths[lastWeighted] += columnsWidth - widths.sum()
    return widths
}
