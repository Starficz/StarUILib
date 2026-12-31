// Table and the vanilla TooltipMakerAPI content (stat grids, bars, icons, ship lists, codex links) as StarUI components.
// Compiled in the same Kotlin module as the framework (run-test-suite.ps1), so `internal` members are reachable.

import com.fs.starfarer.api.campaign.PersonImportance
import com.fs.starfarer.api.combat.MutableStat
import com.fs.starfarer.api.fleet.FleetMemberType
import com.fs.starfarer.api.Global
import com.fs.starfarer.api.impl.codex.CodexDataV2
import com.fs.starfarer.api.ui.*
import org.starficz.starui.*
import org.starficz.starui.Alignment
import org.starficz.starui.components.*
import org.starficz.starui.layout.VanillaElementEngine
import org.starficz.starui.modifier.align
import org.starficz.starui.modifier.anchor
import org.starficz.starui.modifier.Modifier
import org.starficz.starui.runtime.StarUIPanelPlugin
import org.starficz.starui.components.sectorMap
import org.starficz.starui.vanilla.VanillaColors
import org.starficz.starui.vanilla.hasTooltip

private data class TestShip(val id: Int, val name: String, val cost: Int)
private class CounterShip(val id: Int, val name: String, val cost: Int) {
    val count = UIState(0)
}
private val testShips = listOf(TestShip(1, "Onslaught", 300), TestShip(2, "Eagle", 150), TestShip(3, "Wolf", 40))
private fun elementAt(x: Float, y: Float) = Modifier.anchor(Anchor.inside.topLeft.ofParent(x, y))

/** The vanilla component inside a VanillaElementEngine-backed port (StatGrid, ShipList, CommodityIcons). */
private fun vanillaElement(panel: CustomPanelAPI): UIComponentAPI =
    (StarUIPanelPlugin.getAttached(panel)!!.layoutEngine as VanillaElementEngine).current!!

private fun tableHeader(panel: CustomPanelAPI): CustomPanelAPI? =
    panel.find { it.kind == "TableHeader" }?.component as? CustomPanelAPI

private fun tableHeaderCells(panel: CustomPanelAPI): List<CustomPanelAPI> =
    tableHeader(panel)?.getChildrenCopy2()?.filterIsInstance<CustomPanelAPI>().orEmpty()

private fun tableRows(panel: CustomPanelAPI): List<CustomPanelAPI> =
    panel.findAll { it.kind == "TableRow" }.map { it.component as CustomPanelAPI }

private fun tableCell(row: CustomPanelAPI, col: Int): UIComponentAPI = row.getChildrenCopy2()[col]

private fun tableRowTexts(row: CustomPanelAPI): List<String> =
    row.getChildrenCopy2().map { (it as? LabelAPI)?.text ?: "" }

fun registerVanillaElementTests() {
    StarUITestSuite.group("table-columns-and-size") {
        lateinit var weighted: CustomPanelAPI
        lateinit var exact: CustomPanelAPI
        lateinit var empty: CustomPanelAPI
        root.Column(Size.exact(500f, 600f), elementAt(40f, 40f), spacing = 10f) {
            weighted = Table(testShips, Size.fillMaxWidth()) {
                column("Ship", weight = 1f) { it.name }
                column("Cost", width = 80f, align = TextAlign.Right) { cell("${it.cost}", color = VanillaColors.highlight) }
            }
            exact = Table(testShips) {
                column("A", width = 100f) { it.name }
                column("B", width = 60f) { "${it.cost}" }
            }
            empty = Table(emptyList<TestShip>(), Size.fillMaxWidth(), emptyText = "No ships") { column("Ship") { it.name } }
        }
        frame()
        near(weighted.w, 500f, "a fill-width table takes its column's width")
        near(tableHeader(weighted)!!.w, 500f, "and so does its header row")
        near(exact.w, 163f, "a table of exact columns is as wide as they are, plus the 3 px column gap")
        val rows = tableRows(weighted)
        expect(rows.size == 3, "one row per item (${rows.size})")
        expect(tableRowTexts(rows[0]) == listOf("Onslaught", "300"), "the first row shows the first item's cells (${tableRowTexts(rows[0])})")
        val headers = tableHeaderCells(weighted)
        near(headers[1].w, 80f, "the exact column header is 80 wide")
        near(headers[0].w, 417f, "the weighted column header takes the rest (500 - 80 - 3)")
        near(tableCell(rows[0], 1).w, 70f, "text cell width is column width minus 10 px horizontal inset")
        near(tableCell(rows[0], 0).w, 407f, "weighted text cell width is column width minus 10 px horizontal inset")
        expect(weighted.h in 75f..110f, "the table is as tall as its header and three 20 px rows (${weighted.h})")
        expect(empty.h >= weighted.h - 2f, "an empty table keeps the height of three rows (${empty.h})")
        screenshot("final")
    }

    StarUITestSuite.group("table-custom-cells") {
        val sold = ArrayList<String>()
        lateinit var table: CustomPanelAPI
        root.Column(Size.exact(400f, 300f), elementAt(40f, 40f)) {
            table = Table(testShips, Size.fillMaxWidth(), rowKey = { it.id }) {
                column("Ship") { it.name }
                column("", width = 80f) { ship -> custom { Button("Sell", modifier = Modifier.align(Alignment.Center)) { sold += ship.name } } }
            }
        }
        frame(); frame()
        val rows = tableRows(table)
        val header = tableHeader(table)!!
        val headerCell1 = tableHeaderCells(table)[1]
        expect(rows.size == 3, "three rows (${rows.size})")
        rows.forEachIndexed { i, row ->
            val box = tableCell(row, 1) as CustomPanelAPI
            near(box.relLeft(row), headerCell1.relLeft(header), "custom cell $i aligns with its column header", tolerance = 1f)
            near(box.w, 80f, "at the column's width", tolerance = 1f)
            near(box.h, row.h, "and the row's height", tolerance = 1f)
            val button = box.getChildrenCopy2().filterIsInstance<ButtonAPI>().firstOrNull()
            if (button != null) expect(button.position.height <= box.h + 0.5f,
                "rows grow to fit their custom cells: the button (${button.position.height}) fits the row (${box.h})")
        }
        val button = (tableCell(rows[1], 1) as CustomPanelAPI).getChildrenCopy2().filterIsInstance<ButtonAPI>().firstOrNull()
        expect(button != null, "the second custom cell holds its button")
        if (button != null) {
            Input.sendList(root, Input.move(button.cx, button.cy))
            Input.sendList(root, Input.down(button.cx, button.cy))
            Input.sendList(root, Input.up(button.cx, button.cy))
            frame()
            expect(sold == listOf("Eagle"), "clicking a custom cell's button runs its handler for that row's item ($sold)")
        }
        screenshot("final")
    }

    StarUITestSuite.group("table-follows-state-and-width") {
        val ships = UIState(testShips)
        val width = UIState(300f)
        lateinit var table: CustomPanelAPI
        root.Column(Size.exact(600f, 400f), elementAt(40f, 40f)) {
            Column(Size.mixed(Axis.Exact(width.value), Axis.WrapContent)) {
                table = Table(ships.value, Size.fillMaxWidth()) {
                    column("Ship") { it.name }
                    column("Cost", width = 60f) { "${it.cost}" }
                }
            }
        }
        frame()
        expect(tableRows(table).size == 3, "three rows to start")
        ships.value = ships.value + TestShip(4, "Hound", 20)
        frame(); frame()
        expect(tableRows(table).size == 4, "adding an item adds a row on the next frame (${tableRows(table).size})")
        width.value = 450f
        frame(); frame()
        near(table.w, 450f, "a wider column makes the table wider")
        near(tableHeader(table)!!.w, 450f, "the header follows the new width")
        near(tableRows(table)[0].w, 450f, "the rows follow the new width")
        screenshot("final")
    }

    StarUITestSuite.group("table-row-click") {
        var clicked: TestShip? = null
        lateinit var table: CustomPanelAPI
        root.Column(Size.exact(400f, 300f), elementAt(40f, 40f)) {
            table = Table(testShips, Size.fillMaxWidth(), onRowClick = { clicked = it }) { column("Ship") { it.name } }
        }
        frame(); frame()
        val row = tableRows(table)[2]
        Input.sendList(root, Input.move(row.cx, row.cy))
        Input.sendList(root, Input.down(row.cx, row.cy))
        Input.sendList(root, Input.up(row.cx, row.cy))
        frame()
        expect(clicked?.name == "Wolf", "clicking the third row reports the third item (got ${clicked?.name})")
    }

    StarUITestSuite.group("table-sort") {
        // A header click sorts by that column; again reverses; a column without sortBy, or a table with none, ignores it.
        fun names(panel: CustomPanelAPI) = tableRows(panel).map { tableRowTexts(it)[0] }
        fun clickHeader(panel: CustomPanelAPI, col: Int) {
            val cell = tableHeaderCells(panel)[col]
            Input.sendList(root, Input.move(cell.cx, cell.cy))
            Input.sendList(root, Input.down(cell.cx, cell.cy))
            Input.sendList(root, Input.up(cell.cx, cell.cy))
            frame(); frame()
        }
        lateinit var sortable: CustomPanelAPI
        lateinit var plain: CustomPanelAPI
        lateinit var external: CustomPanelAPI
        val sort = UIState<TableSort?>(TableSort(column = 1, descending = false))
        root.Column(Size.exact(420f, 700f), elementAt(40f, 40f), spacing = 12f) {
            sortable = Table(testShips, Size.fillMaxWidth()) {
                column("Ship") { it.name }.sortBy { it.name }
                column("Cost") { "${it.cost}" }.sortBy(descendingFirst = true) { it.cost }
                column("Id") { "${it.id}" }
            }
            plain = Table(testShips, Size.fillMaxWidth()) { column("Ship") { it.name }; column("Cost") { "${it.cost}" } }
            external = Table(testShips, Size.fillMaxWidth(), sort = sort) {
                column("Ship") { it.name }.sortBy { it.name }
                column("Cost") { "${it.cost}" }.sortBy { it.cost }
            }
        }
        frame(); frame()
        expect(names(sortable) == listOf("Onslaught", "Eagle", "Wolf"), "unsorted until a header is clicked (${names(sortable)})")
        clickHeader(sortable, 0)
        expect(names(sortable) == listOf("Eagle", "Onslaught", "Wolf"), "a header click sorts ascending (${names(sortable)})")
        clickHeader(sortable, 0)
        expect(names(sortable) == listOf("Wolf", "Onslaught", "Eagle"), "a second click reverses (${names(sortable)})")
        clickHeader(sortable, 1)
        expect(names(sortable) == listOf("Onslaught", "Eagle", "Wolf"), "descendingFirst starts descending (${names(sortable)})")
        clickHeader(sortable, 2)
        expect(names(sortable) == listOf("Onslaught", "Eagle", "Wolf"), "a column without sortBy ignores clicks (${names(sortable)})")
        clickHeader(plain, 0)
        expect(names(plain) == listOf("Onslaught", "Eagle", "Wolf"), "a table without sortBy is never sorted (${names(plain)})")

        expect(names(external) == listOf("Wolf", "Eagle", "Onslaught"), "a sort state given to the table sorts it (${names(external)})")
        clickHeader(external, 0)
        expect(sort.value == TableSort(0, false), "a header click writes the given state (${sort.value})")
        expect(names(external) == listOf("Eagle", "Onslaught", "Wolf"), "and the rows follow (${names(external)})")
        sort.value = null
        frame(); frame()
        expect(names(external) == listOf("Onslaught", "Eagle", "Wolf"), "a null sort shows the items in their order (${names(external)})")
        screenshot("final")
    }

    StarUITestSuite.group("table-keeps-sibling-order") {
        // A Table (with custom cells) inside the middle Column of a Row must not move that Column.
        lateinit var a: CustomPanelAPI; lateinit var b: CustomPanelAPI; lateinit var c: CustomPanelAPI
        lateinit var row: CustomPanelAPI
        val fleet = UIState(testShips)
        row = root.Row(Size.mixed(Axis.Exact(900f), Axis.WrapContent), elementAt(40f, 40f), spacing = 10f) {
            a = Column(Size.fillMaxWidth()) { Text("first") }
            b = Column(Size.fillMaxWidth()) {
                Text("second")
                Table(fleet.value, Size.fillMaxWidth()) {
                    column("Ship") { it.name }
                    column("", width = 60f) { ship -> custom { Button("Sell") { fleet.value = fleet.value - ship } } }
                }
            }
            c = Column(Size.fillMaxWidth()) { Text("third") }
        }
        frame(); frame()
        expect(a.position.x < b.position.x && b.position.x < c.position.x,
            "the Row keeps its call order: first, second (with the table), third (x = ${a.position.x}, ${b.position.x}, ${c.position.x})")
        log(dumpLayout("tree", row))
        fleet.value = fleet.value.drop(1)
        frame(); frame()
        expect(a.position.x < b.position.x && b.position.x < c.position.x,
            "and after the table rebuilds (x = ${a.position.x}, ${b.position.x}, ${c.position.x})")
    }

    StarUITestSuite.group("table-width") {
        // 3 px between each two columns: a Table of any column count is exactly its size wide
        fun check(columns: Int, width: Float, x: Float, y: Float) {
            val table = root.Table(testShips, Size.mixed(Axis.Exact(width), Axis.WrapContent), elementAt(x, y)) {
                for (i in 0 until columns) {
                    if (i == minOf(1, columns - 1)) column("Name") { it.name } else column("C$i", width = 50f) { "${it.cost}" }
                }
            }
            frame(); frame()
            near(table.position.width, width, "$columns columns: the Table")
            near(tableHeader(table)!!.position.width, width, "$columns columns: its header")
            near(tableRows(table)[0].position.width, width, "$columns columns: its rows")
        }
        check(1, 200f, 40f, 40f)
        check(2, 300f, 40f, 160f)
        check(6, 620f, 40f, 280f)
    }

    StarUITestSuite.group("table-bounded-scroll") {
        val items = (1..40).map { TestShip(it, "Ship $it", it * 10) }
        val table = root.Table(items, Size.exact(400f, 160f), elementAt(40f, 40f), rowKey = { it.id }, itemHeight = 24f) {
            column("Ship") { it.name }
            column("Cost", width = 80f, align = TextAlign.Right) { "${it.cost}" }
        }
        frame(); frame()
        near(table.w, 400f, "bounded table keeps its exact width")
        near(table.h, 160f, "bounded table keeps its exact height (no overflow)")
        val sp = table.scrollPanel
        if (!expect(sp != null, "bounded table exposes its ScrollPanelAPI via .scrollPanel")) return@group
        sp!!
        near(sp.w, 400f, "body scroll viewport takes table width")
        near(sp.h, 160f - 23f, "body scroll viewport sits below 20 px header + 3 px gap")
        val header = tableHeader(table)!!
        val rows = tableRows(table)
        val expectedRowW = 400f - ScrollTheme.SCROLLBAR_GUTTER
        near(header.w, expectedRowW, "header width reserves ScrollTheme.SCROLLBAR_GUTTER")
        near(rows[0].w, expectedRowW, "body row width matches header width")
        val hCells = tableHeaderCells(table)
        near(tableCell(rows[0], 1).relLeft(rows[0]), hCells[1].relLeft(header) + 5f, "col 1 aligns with its header (+5 px text inset)")
        sp.scrollToY(240f)
        frame(); frame()
        near(sp.yOffset, 240f, "bounded table scrolls to y=240")
        screenshot("final")
    }

    StarUITestSuite.group("table-pinned-header") {
        val items = (1..40).map { TestShip(it, "Vessel %02d".format(it), it * 5) }
        val table = root.Table(items, Size.exact(400f, 160f), elementAt(40f, 40f), rowKey = { it.id }, itemHeight = 24f) {
            column("Ship") { it.name }.sortBy(descendingFirst = true) { it.name }
            column("Cost", width = 80f) { "${it.cost}" }.sortBy(descendingFirst = true) { it.cost }
        }
        frame(); frame()
        val header = tableHeader(table)!!
        val headerYBefore = header.position.y
        val sp = table.scrollPanel!!
        sp.scrollToY(300f)
        frame(); frame()
        near(header.position.y, headerYBefore, "header stays pinned at top when body scrolls")
        expect(table.find { it.kind == "TableHeader" }?.isShown == true, "pinned header remains shown after scroll")
        val h0 = tableHeaderCells(table)[0]
        Input.sendList(root, Input.move(h0.cx, h0.cy))
        Input.sendList(root, Input.down(h0.cx, h0.cy))
        Input.sendList(root, Input.up(h0.cx, h0.cy))
        frame(); frame()
        sp.scrollToY(0f)
        frame(); frame()
        val topRow = tableRows(table).minByOrNull { it.relTop(table) }!!
        val topText = tableRowTexts(topRow)[0]
        expect(topText == "Vessel 40", "clicking pinned header sorted descending (top row: $topText)")
        screenshot("final")
    }

    StarUITestSuite.group("table-virtualized-1000") {
        val items = (0 until 1000).map { TestShip(it, "Ship #$it", it) }
        val table = root.Table(items, Size.exact(420f, 200f), elementAt(40f, 40f), rowKey = { it.id }, itemHeight = 25f) {
            column("Ship") { it.name }
            column("Cost", width = 80f) { "${it.cost}" }
        }
        frame(); frame()
        val initialRows = tableRows(table)
        expect(initialRows.size in 5..35, "only rows near viewport are built (${initialRows.size} of 1000)")
        val sp = table.scrollPanel!!
        sp.yOffset = 500 * 25f
        frame(); frame()
        val midRows = tableRows(table)
        expect(midRows.size <= 35, "still only buffered rows after scrolling to item 500 (${midRows.size})")
        expect(midRows.any { tableRowTexts(it)[0] == "Ship #500" }, "item 500 is materialized")
        expect(midRows.none { tableRowTexts(it)[0] == "Ship #0" }, "item 0 was virtualized away")
        screenshot("final")
    }

    StarUITestSuite.group("table-custom-cell-scroll") {
        val bought = ArrayList<String>()
        val items = (0 until 30).map { TestShip(it, "Hull $it", it * 10) }
        val table = root.Table(items, Size.exact(400f, 160f), elementAt(40f, 40f), rowKey = { it.id }, itemHeight = 28f) {
            column("Ship") { it.name }
            column("", width = 80f) { ship ->
                custom { Button("Buy ${ship.id}", modifier = Modifier.align(Alignment.Center)) { bought += ship.name } }
            }
        }
        frame(); frame()
        val sp = table.scrollPanel!!
        sp.yOffset = 15 * 28f
        frame(); frame()
        val header = tableHeader(table)!!
        val targetRow = tableRows(table).firstOrNull { tableRowTexts(it)[0] == "Hull 15" }
        if (!expect(targetRow != null, "row 15 materialized after scrolling")) return@group
        val box = tableCell(targetRow!!, 1) as CustomPanelAPI
        expect(box.position.y + box.h <= header.position.y + 0.5f, "scrolled custom cell sits below pinned header")
        expect(box.position.y >= table.position.y - 0.5f, "scrolled custom cell sits inside table bottom")
        val btn = box.getChildrenCopy2().filterIsInstance<ButtonAPI>().firstOrNull()
        if (!expect(btn != null, "row 15 custom cell holds its button")) return@group
        Input.sendList(root, Input.move(btn!!.cx, btn.cy))
        Input.sendList(root, Input.down(btn.cx, btn.cy))
        Input.sendList(root, Input.up(btn.cx, btn.cy))
        frame()
        expect(bought == listOf("Hull 15"), "clicking scrolled custom cell button runs its handler ($bought)")
        screenshot("final")
    }

    StarUITestSuite.group("table-cell-update-keeps-scroll") {
        val items = (0 until 50).map { CounterShip(it, "Unit $it", it * 5) }
        val rowBuilds = IntArray(50)
        val table = root.Table(items, Size.exact(400f, 160f), elementAt(40f, 40f), rowKey = { it.id }, itemHeight = 24f) {
            column("Unit") { it.name }
            column("Count", width = 80f) { ship ->
                rowBuilds[ship.id]++
                "${ship.count.value}"
            }
        }
        frame(); frame()
        val sp = table.scrollPanel!!
        sp.yOffset = 15 * 24f
        frame(); frame()
        val rowBefore = tableRows(table).firstOrNull { tableRowTexts(it)[0] == "Unit 16" }
        if (!expect(rowBefore != null, "Unit 16 is visible after scroll")) return@group
        val buildsBefore = rowBuilds.copyOf()
        items[16].count.value = 42
        frame()
        near(sp.yOffset, 15 * 24f, "per-row state update preserves scroll offset")
        val rowAfter = tableRows(table).firstOrNull { tableRowTexts(it)[0] == "Unit 16" }
        expect(rowAfter === rowBefore, "per-row state update reuses the same TableRow panel")
        expect(rowAfter != null && tableRowTexts(rowAfter)[1] == "42", "updated cell text reflects new state")
        expect(rowBuilds[16] == buildsBefore[16] + 1, "only Unit 16 rebuilt (${buildsBefore[16]} -> ${rowBuilds[16]})")
        expect((0 until 50).all { it == 16 || rowBuilds[it] == buildsBefore[it] }, "no other row rebuilt")
        screenshot("final")
    }

    StarUITestSuite.group("table-row-tooltip-suppresses-ellipsis") {
        val longItems = listOf(TestShip(1, "VeryLongShipDesignationThatDefinitelyExceedsTheColumnWidth", 100))
        val withRowTip = root.Table(
            longItems, Size.exact(140f, 80f), elementAt(40f, 40f),
            rowTooltip = { addPara("Row tooltip", 0f) }
        ) {
            column("Ship", width = 80f) { it.name }
            column("OP", width = 50f) { "${it.cost}" }
        }
        val withoutRowTip = root.Table(
            longItems, Size.exact(140f, 80f), elementAt(220f, 40f)
        ) {
            column("Ship", width = 80f) { it.name }
            column("OP", width = 50f) { "${it.cost}" }
        }
        frame(); frame()
        val rowA = tableRows(withRowTip)[0]
        val labelA = tableCell(rowA, 0) as LabelAPI
        expect(rowA.hasTooltip(), "row with rowTooltip attaches tooltip to the row")
        expect(!labelA.hasTooltip(), "truncated cell suppresses its auto-ellipsis tooltip when rowTooltip is set")

        val rowB = tableRows(withoutRowTip)[0]
        val labelB = tableCell(rowB, 0) as LabelAPI
        expect(!rowB.hasTooltip(), "row without rowTooltip has no row tooltip")
        expect(labelB.hasTooltip(), "truncated cell shows its auto-ellipsis tooltip when rowTooltip is null")
        screenshot("final")
    }

    StarUITestSuite.group("table-order-variants") {
        fun check(name: String, middle: CustomPanelAPI.() -> Unit) {
            lateinit var a: CustomPanelAPI; lateinit var b: CustomPanelAPI; lateinit var c: CustomPanelAPI
            val host = root.Row(Size.mixed(Axis.Exact(900f), Axis.WrapContent), elementAt(40f, 40f), spacing = 10f) {
                a = Column(Size.fillMaxWidth()) { Text("first") }
                b = Column(Size.fillMaxWidth()) { middle() }
                c = Column(Size.fillMaxWidth()) { Text("third") }
            }
            frame(); frame()
            expect(a.position.x < b.position.x && b.position.x < c.position.x,
                "$name: order kept (x = ${a.position.x}, ${b.position.x}, ${c.position.x})")
            root.removeComponent(host)
        }
        val state = UIState(1)
        check("reactive column, no table") { Text("n = ${state.value}") }
        check("plain table") { Table(testShips, Size.fillMaxWidth()) { column("Ship") { it.name } } }
        check("table with a custom cell") {
            Table(testShips, Size.fillMaxWidth()) { column("Ship") { it.name }; column("", width = 60f) { custom { Text("x") } } }
        }
        check("StatGrid") { StatGrid { entry("a", "1") } }
    }

    StarUITestSuite.group("vanilla-elements") {
        val members = listOf("onslaught_Standard", "eagle_Assault", "wolf_Assault").map {
            Global.getSettings().createFleetMember(FleetMemberType.SHIP, it)
        }
        val stat = MutableStat(100f).apply { modifyFlat("hullmod", 20f, "Hullmod"); modifyMult("skill", 1.5f, "Skill") }
        val made = linkedMapOf<String, CustomPanelAPI>()
        root.Column(Size.exact(420f, 760f), elementAt(40f, 20f), spacing = 6f) {
            made["StatGrid"] = StatGrid(columns = 2) {
                entry("Speed", "100"); entry("Armor", "500", VanillaColors.negative); entry("Hull", "1000")
            }
            made["StatGrid flipped"] = StatGrid(valueFirst = true) { entry("Flux capacity", "5000"); entry("Dissipation", "300") }
            made["StatModGrid"] = StatModGrid(stat)
            made["LabelledValue"] = LabelledValue("Credits", "12,000")
            made["RelationshipBar"] = RelationshipBar(0.5f)
            made["ImportanceIndicator"] = ImportanceIndicator(PersonImportance.HIGH)
            made["CommodityIcons"] = CommodityIcons { icons("supplies", 3); icons("fuel", 2, IconRenderMode.DIM) }
            made["ShipList"] = ShipList(members, columns = 4)
            made["FleetSummary"] = FleetSummary(members)
        }
        // codex links need the codex, which may not be set up at application load: built apart, so a failure is clear
        val codexError = thrown {
            root.Column(Size.exact(300f, 120f), elementAt(500f, 20f)) {
                made["CodexEntries"] = CodexEntries("Related", setOf(CodexDataV2.getShipEntryId("onslaught")))
            }
        }
        frame(); frame()
        for ((name, panel) in made) expect(panel.w > 0f && panel.h > 0f, "$name has a size (${panel.w} x ${panel.h})")
        expect(made["StatGrid"]!!.w in 400f..420f, "StatGrid is built at its column's width, less vanilla's inset (${made["StatGrid"]!!.w})")
        near(made["RelationshipBar"]!!.h, 19f, "RelationshipBar is vanilla's 19 tall")
        near(made["LabelledValue"]!!.h, 42f, "LabelledValue is vanilla's 42 tall")
        expect(codexError == null, "CodexEntries builds at application load (got $codexError)")
        for ((name, panel) in made) log("$name: ${panel.w} x ${panel.h}")
        screenshot("final")
    }

    StarUITestSuite.group("vanilla-elements-keep-unchanged") {
        // A builder running again for something else keeps vanilla content whose arguments did not change.
        val members = listOf(Global.getSettings().createFleetMember(FleetMemberType.SHIP, "wolf_Assault"))
        val tick = UIState(0)
        val speed = UIState("100")
        val ships = UIState(testShips)
        var clicked: String? = null
        var tooltipFrom = -1
        lateinit var grid: CustomPanelAPI; lateinit var shipList: CustomPanelAPI; lateinit var table: CustomPanelAPI
        lateinit var icons: CustomPanelAPI
        root.Column(Size.exact(500f, 700f), elementAt(40f, 40f), spacing = 6f) {
            val t = tick.value
            Text("built for tick $t")
            grid = StatGrid { entry("Speed", speed.value); entry("Armor", "500") }
            icons = CommodityIcons { icons("supplies", 3) }
            shipList = ShipList(members)
            table = Table(ships.value.map { it.copy() }, Size.fillMaxWidth(),
                rowTooltip = { tooltipFrom = t; addPara("tooltip", 0f) },
                onRowClick = { clicked = "${it.name} at tick $t" }) {
                column("Ship") { it.name }
                column("Cost", width = 60f) { "${it.cost}" }
            }
        }
        frame(); frame()
        val grid0 = vanillaElement(grid); val icons0 = vanillaElement(icons); val ships0 = vanillaElement(shipList)
        val row0 = tableRows(table)[0]

        tick.value = 1
        frame(); frame()
        expect(vanillaElement(grid) === grid0, "a rebuild with the same entries keeps the StatGrid")
        expect(vanillaElement(icons) === icons0, "and the CommodityIcons")
        expect(tableRows(table)[0] === row0, "and the Table reuses its rows across rebuilds")
        expect(vanillaElement(shipList) !== ships0, "a ShipList (live fleet members) is made again")

        // the kept table calls the newest handlers, with the newest items
        val row2 = tableRows(table)[2]
        Input.sendList(root, Input.move(row2.cx, row2.cy))
        Input.sendList(root, Input.down(row2.cx, row2.cy))
        Input.sendList(root, Input.up(row2.cx, row2.cy))
        frame()
        expect(clicked == "Wolf at tick 1", "a reused table's row click runs the newest handler (got $clicked)")

        speed.value = "120"
        frame(); frame()
        expect(vanillaElement(grid) !== grid0, "a changed entry makes the StatGrid again")
        ships.value = ships.value.drop(1)
        frame(); frame()
        expect(tableRows(table).size == 2, "a changed item list updates the Table (${tableRows(table).size} rows)")
        log("tooltip last built for tick $tooltipFrom")
    }

    StarUITestSuite.group("table-rows-follow-custom-cells") {
        // Only the custom cell reads `tall`: the table's call does not change, but its rows must grow.
        val tall = UIState(false)
        lateinit var table: CustomPanelAPI
        root.Column(Size.exact(400f, 400f), elementAt(40f, 40f)) {
            table = Table(testShips.take(2), Size.fillMaxWidth()) {
                column("Ship") { it.name }
                column("", width = 80f) { custom { Spacer(Size.exact(10f, if (tall.value) 60f else 10f)) } }
            }
        }
        frame(); frame()
        val row0 = tableRows(table)[0]
        val short = row0.h
        expect(short < 30f, "rows start at the item height ($short)")
        tall.value = true
        frame(); frame()
        val grown = tableRows(table)[0].h
        expect(grown >= 59f, "a custom cell that grows makes the row taller ($grown)")
        val box = tableCell(tableRows(table)[0], 1) as CustomPanelAPI
        near(box.h, grown, "and its Box follows the new row height", tolerance = 1f)
        screenshot("final")
    }

    StarUITestSuite.group("table-fit-whole-rows") {
        val items = (1..40).map { TestShip(it, "Ship $it", it * 10) }

        // 1. Exact bounded height with header: 160 px -> header(20) + gap(3) + 5*24 = 143 px
        val exactTable = root.Table(
            items, Size.exact(360f, 160f), elementAt(40f, 40f),
            rowKey = { it.id }, itemHeight = 24f, fitWholeRows = true
        ) {
            column("Ship") { it.name }.sortBy { it.name }
            column("Cost", width = 80f) { "${it.cost}" }
        }

        // 2. FillMax inside Column with custom headerHeight=22, itemHeight=28:
        //    available = 220 - 30 - 6 = 184 -> chrome(25) + 5*28(140) = 165 px
        val tick = UIState(0)
        lateinit var fillTable: CustomPanelAPI
        root.Column(Size.exact(360f, 220f), elementAt(420f, 40f), spacing = 6f) {
            Spacer(Size.exact(360f, 30f))
            if (tick.value >= 0) {
                fillTable = Table(
                    items, Size.fillMaxSize(),
                    rowKey = { it.id }, itemHeight = 28f, headerHeight = 22f, fitWholeRows = true
                ) {
                    column("Ship") { it.name }
                    column("Cost", width = 80f) { "${it.cost}" }
                }
            }
        }

        // 3. n == 0 with header: 35 px < 23 + 24 -> snaps to headerHeight (20 px)
        val zeroRowsTable = root.Table(
            items, Size.exact(240f, 35f), elementAt(40f, 220f),
            rowKey = { it.id }, itemHeight = 24f, headerHeight = 20f, fitWholeRows = true
        ) { column("Ship") { it.name } }

        // 4. without header: 160 px -> 6*24 = 144 px
        val noHeaderTable = root.Table(
            items, Size.exact(240f, 160f), elementAt(300f, 280f),
            rowKey = { it.id }, itemHeight = 24f, withHeader = false, fitWholeRows = true
        ) { column("Ship") { it.name } }

        // 5. empty bounded table with fitWholeRows keeps consistent snapped height (143 px)
        val emptyTable = root.Table(
            emptyList<TestShip>(), Size.exact(240f, 160f), elementAt(560f, 280f),
            itemHeight = 24f, emptyText = "None", fitWholeRows = true
        ) { column("Ship") { it.name } }

        // 6. wrap height ignores fitWholeRows (shows all 3 rows = 20 + 3 + 3*24 = 95 px)
        val wrapTable = root.Table(
            testShips, Size.mixed(Axis.Exact(240f), Axis.WrapContent), elementAt(40f, 280f),
            itemHeight = 24f, fitWholeRows = true
        ) { column("Ship") { it.name } }

        frame(); frame()
        near(exactTable.h, 143f, "Exact Table(fitWholeRows=true) snaps to headerHeight(20) + 3 + 5*24 = 143")
        near(exactTable.scrollPanel!!.h, 120f, "Exact Table body scroll viewport snaps to 5*24 = 120")
        near(fillTable.h, 165f, "FillMax Table(fitWholeRows=true) snaps to headerHeight(22) + 3 + 5*28 = 165")
        near(fillTable.scrollPanel!!.h, 140f, "FillMax Table body scroll viewport snaps to 5*28 = 140")
        tick.value = 1
        frame(); frame()
        near(fillTable.h, 165f, "FillMax Table keeps snapped height after rebuild")
        near(zeroRowsTable.h, 20f, "n == 0 bounded Table with header snaps to headerHeight (20)")
        near(noHeaderTable.h, 144f, "no-header bounded Table snaps to 6*24 = 144")
        near(noHeaderTable.scrollPanel!!.h, 144f, "no-header body scroll viewport snaps to 144")
        near(emptyTable.h, 143f, "empty bounded Table with fitWholeRows snaps consistently to 143")
        near(wrapTable.h, 95f, "wrap-height Table ignores fitWholeRows (20 + 3 + 3*24 = 95)")
        screenshot("final")
    }

    StarUITestSuite.group("table-header-sort-clearance") {
        val table = root.Table(testShips, Size.exact(320f, 120f), elementAt(40f, 40f)) {
            column("Sortable Column Header Title", width = 150f) { it.name }.sortBy { it.name }
            column("Plain Column Header Title", width = 150f) { "${it.cost}" }
        }
        frame(); frame()
        val cells = tableHeaderCells(table)
        val sortableCell = cells[0]
        val plainCell = cells[1]
        val sortableLabel = sortableCell.getChildrenCopy2().filterIsInstance<LabelAPI>().first()
        val plainLabel = plainCell.getChildrenCopy2().filterIsInstance<LabelAPI>().first()

        near(sortableLabel.relLeft(sortableCell), 4f, "sortable header label keeps 4 px left margin")
        val sortableRightClearance = sortableCell.w - (sortableLabel.relLeft(sortableCell) + sortableLabel.w)
        near(sortableRightClearance, 21f, "sortable header label reserves 21 px right clearance (3 px before 15 px arrow at cellRight - 18..3)")
        near(plainLabel.relLeft(plainCell), 4f, "non-sortable header label keeps 4 px left margin")
        val plainRightClearance = plainCell.w - (plainLabel.relLeft(plainCell) + plainLabel.w)
        near(plainRightClearance, 4f, "non-sortable header label keeps 4 px right margin")
        screenshot("final")
    }
}

fun registerVanillaPortTests() {
    // the ports that need campaign objects, with what the startup sector gives: a cargo, a planet in a new system, a
    // map. Survey requirements and the playthrough panel need a player fleet: campaign checks.
    StarUITestSuite.group("vanilla-ports-startup") {
        if (Global.getSector() == null) Global.setSector(com.fs.starfarer.campaign.CampaignEngine.getInstance())
        val cargo = Global.getFactory().createCargo(true).apply {
            addSupplies(120f); addFuel(300f); addCrew(50); addCommodity("metals", 40f)
        }
        lateinit var cargoList: CustomPanelAPI
        root.Column(Size.exact(420f, 300f), elementAt(40f, 20f)) {
            cargoList = CargoList(cargo)
        }
        frame(); frame()
        expect(cargoList.w > 0f && cargoList.h > 20f, "CargoList has a size (${cargoList.w} x ${cargoList.h})")

        var planetPanel: CustomPanelAPI? = null
        val planetError = thrown {
            val system = Global.getSector().createStarSystem("StarUI Test")
            val star = system.initStar("staruitest_star", "star_yellow", 500f, 0f)
            val planet = system.addPlanet("staruitest_planet", star, "Testworld", "terran", 0f, 150f, 2000f, 100f)
            root.Column(Size.exact(260f, 300f), elementAt(500f, 20f)) {
                planetPanel = PlanetInfo(planet, Size.exact(240f, 240f), withClass = true)
            }
            frame(); frame()
        }
        expect(planetError == null, "PlanetInfo builds with a planet made at startup (got $planetError)")
        planetPanel?.let { p ->
            near(p.w, 240f, "PlanetInfo takes its exact width")
            expect(p.getChildrenCopy2().isNotEmpty(), "PlanetInfo holds vanilla's planet display")
        }

        var map: CustomPanelAPI? = null
        val mapError = thrown {
            val params = com.fs.starfarer.api.ui.MapParams()
            root.Column(Size.exact(400f, 300f), elementAt(800f, 20f)) {
                map = SectorMap(params, Size.exact(380f, 280f), title = "Map")
            }
            frame(); frame()
        }
        log("SectorMap at startup: ${mapError ?: "built"}; map=${map?.sectorMap}")
        screenshot("final")
    }
}
