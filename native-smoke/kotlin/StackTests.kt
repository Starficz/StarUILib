// StackLayoutEngine geometry: exact child rectangles relative to the container's top-left.
// Children are exact-size Spacers (plain CustomPanels), so the numbers depend only on the engine.

import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import org.starficz.starui.*
import org.starficz.starui.Alignment
import org.starficz.starui.components.*
import org.starficz.starui.modifier.*
import java.awt.Color

private val ORIGIN = Anchor.inside.topLeft.ofParent(40f, 40f)

/** Three exact children used by most cases: 100x30, 50x40, 200x10. */
private class Three { lateinit var a: CustomPanelAPI; lateinit var b: CustomPanelAPI; lateinit var c: CustomPanelAPI }

private fun CustomPanelAPI.addThree(t: Three) {
    t.a = Spacer(Size.exact(100f, 30f), Modifier.background(Color(200, 60, 60)))
    t.b = Spacer(Size.exact(50f, 40f), Modifier.background(Color(60, 200, 60)))
    t.c = Spacer(Size.exact(200f, 10f), Modifier.background(Color(60, 60, 200)))
}

fun registerStackTests() {
    StarUITestSuite.group("stack-column-align") {
        // Column 300x400, padding 10 across and 20 up and down, spacing 5. Children flow down from the top padding.
        for ((i, align) in listOf(Alignment.Left, Alignment.CenterHorizontally, Alignment.Right).withIndex()) {
            val t = Three()
            val col = root.Column(
                Size.exact(300f, 400f), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f + i * 320f, 40f)).background(Color(30, 30, 40)).padding(10f, 20f),
                horizontalAlignment = align, spacing = 5f
            ) { addThree(t) }
            frame()
            fun x(w: Float) = when (align) {
                Alignment.Left -> 10f
                Alignment.CenterHorizontally -> 10f + (280f - w) / 2f
                else -> 300f - 10f - w
            }
            expectRect(t.a, col, x(100f), 20f, 100f, 30f, "$align a")
            expectRect(t.b, col, x(50f), 55f, 50f, 40f, "$align b")
            expectRect(t.c, col, x(200f), 100f, 200f, 10f, "$align c")
        }
        screenshot("final")
    }

    StarUITestSuite.group("stack-column-upwards") {
        val t = Three()
        val col = root.Column(
            Size.exact(300f, 400f), Modifier.anchor(ORIGIN).background(Color(30, 30, 40)).padding(10f, 20f),
            grow = VGrow.Upwards, spacing = 5f
        ) { addThree(t) }
        frame()
        // first child sits on the bottom padding, the rest stack above it
        expectRect(t.a, col, 10f, 400f - 20f - 30f, 100f, 30f, "a")
        expectRect(t.b, col, 10f, 350f - 5f - 40f, 50f, 40f, "b")
        expectRect(t.c, col, 10f, 305f - 5f - 10f, 200f, 10f, "c")
        screenshot("final")
    }

    StarUITestSuite.group("stack-row-align-grow") {
        // Row 400x100, padding 10 across and 20 up and down, spacing 5.
        val cases = listOf(
            Triple(HGrow.Rightwards, Alignment.Top, "right-top"),
            Triple(HGrow.Rightwards, Alignment.CenterVertically, "right-center"),
            Triple(HGrow.Rightwards, Alignment.Bottom, "right-bottom"),
            Triple(HGrow.Leftwards, Alignment.Top, "left-top"),
        )
        for ((i, case) in cases.withIndex()) {
            val (grow, align, label) = case
            val t = Three()
            val row = root.Row(
                Size.exact(400f, 100f), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f + i * 120f)).background(Color(30, 30, 40)).padding(10f, 20f),
                grow = grow, verticalAlignment = align, spacing = 5f
            ) { addThree(t) }
            frame()
            fun top(h: Float) = when (align) {
                Alignment.Top -> 20f
                Alignment.CenterVertically -> 20f + (60f - h) / 2f
                else -> 100f - 20f - h
            }
            val xs = if (grow == HGrow.Rightwards) listOf(10f, 115f, 170f) else listOf(290f, 235f, 30f)
            expectRect(t.a, row, xs[0], top(30f), 100f, 30f, "$label a")
            expectRect(t.b, row, xs[1], top(40f), 50f, 40f, "$label b")
            expectRect(t.c, row, xs[2], top(10f), 200f, 10f, "$label c")
        }
        screenshot("final")
    }

    StarUITestSuite.group("stack-fill-weights") {
        // Column 300x400, padding 20 up and down, spacing 5: 350px of flex split 1:2:1.
        lateinit var a: CustomPanelAPI; lateinit var b: CustomPanelAPI; lateinit var c: CustomPanelAPI
        val col = root.Column(Size.exact(300f, 400f), Modifier.anchor(ORIGIN).background(Color(30, 30, 40)).padding(10f, 20f),
            spacing = 5f) {
            a = Spacer(Size.mixed(Axis.Exact(100f), Axis.FillMax(1f)), Modifier.background(Color(200, 60, 60)))
            b = Spacer(Size.mixed(Axis.FillMax(1f), Axis.FillMax(2f)), Modifier.background(Color(60, 200, 60)))
            c = Spacer(Size.mixed(Axis.Exact(100f), Axis.FillMax(1f)), Modifier.background(Color(60, 60, 200)))
        }
        frame()
        expectRect(a, col, 10f, 20f, 100f, 87.5f, "weight1 a", 1.01f)
        expectRect(b, col, 10f, 112.5f, 280f, 175f, "weight2 b (cross Fill = inner width)", 1.01f)
        expectRect(c, col, 10f, 292.5f, 100f, 87.5f, "weight1 c", 1.01f)

        // FlexSpacer pushes the last child to the far edge of a Row.
        lateinit var left: CustomPanelAPI; lateinit var right: CustomPanelAPI
        val row = root.Row(Size.exact(400f, 50f), Modifier.anchor(Anchor.inside.topLeft.ofParent(400f, 40f)).background(Color(30, 30, 40))) {
            left = Spacer(Size.exact(100f, 50f), Modifier.background(Color(200, 60, 60)))
            FlexSpacer()
            right = Spacer(Size.exact(50f, 50f), Modifier.background(Color(60, 60, 200)))
        }
        frame()
        near(left.relLeft(row), 0f, "FlexSpacer row: left child at x=0")
        near(right.relLeft(row), 350f, "FlexSpacer row: right child pushed to x=350")
        screenshot("final")
    }

    StarUITestSuite.group("stack-margins") {
        // Margins are (left, right, top, bottom); named arguments everywhere.
        lateinit var a: CustomPanelAPI; lateinit var b: CustomPanelAPI
        val col = root.Column(Size.exact(300f, 300f), Modifier.anchor(ORIGIN).background(Color(30, 30, 40)), spacing = 5f) {
            a = Spacer(Size.exact(100f, 30f), Modifier.margin(left = 7f, top = 3f, bottom = 11f).background(Color(200, 60, 60)))
            b = Spacer(Size.exact(100f, 30f), Modifier.margin(left = 2f, top = 4f).background(Color(60, 200, 60)))
        }
        frame()
        expectRect(a, col, 7f, 3f, 100f, 30f, "a with margin l7 t3 b11")
        // b.top = a.bottom + a.margin.bottom + spacing + b.margin.top = 33 + 11 + 5 + 4
        expectRect(b, col, 2f, 53f, 100f, 30f, "b after a's bottom margin")

        // Positional two-argument margin(x, y) resolves to margin(horizontal, vertical).
        lateinit var p: CustomPanelAPI
        val col2 = root.Column(Size.exact(200f, 100f), Modifier.anchor(Anchor.inside.topLeft.ofParent(400f, 40f)).background(Color(30, 30, 40))) {
            p = Spacer(Size.exact(50f, 20f), Modifier.margin(6f, 9f).background(Color(200, 200, 60)))
        }
        frame()
        near(p.relLeft(col2), 6f, "margin(6f, 9f) = horizontal 6")
        near(p.relTop(col2), 9f, "margin(6f, 9f) = vertical 9")
        screenshot("final")
    }

    StarUITestSuite.group("stack-row-text-measure") {
        // A short Row must not measure its children against its own height: text inside a 600x24 Row
        // should keep its single-line width, not wrap to ~24px.
        val text = "This label is much wider than the row is tall"
        lateinit var label: UIComponentAPI
        lateinit var columnLabel: UIComponentAPI
        root.Row(Size.exact(600f, 24f), Modifier.anchor(ORIGIN).background(Color(30, 30, 40))) {
            label = Text(text)
        }
        root.Column(Size.exact(600f, 60f), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 100f)).background(Color(30, 30, 40))) {
            columnLabel = Text(text)
        }
        frame()
        log("row label ${label.w}x${label.h}, column label ${columnLabel.w}x${columnLabel.h}")
        expect(label.w > 150f, "Text in a short Row keeps its unwrapped width (got ${label.w})")
        near(label.w, columnLabel.w, "Row and Column measure the same text to the same width", 1.01f)
        screenshot("final")
    }

    StarUITestSuite.group("stack-nested-drift") {
        // Centre-aligned children with odd widths in a nested Column must keep a common centre line.
        val kids = mutableListOf<CustomPanelAPI>()
        lateinit var inner: CustomPanelAPI
        root.Column(Size.exact(301f, 400f), Modifier.anchor(Anchor.inside.topLeft.ofParent(40.5f, 40f)).background(Color(30, 30, 40)),
            horizontalAlignment = Alignment.CenterHorizontally, spacing = 3f) {
            inner = Column(Size.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, spacing = 3f) {
                for (w in listOf(33f, 71f, 12f, 99f, 7f, 55f, 101f, 3f)) kids += Spacer(Size.exact(w, 9f), Modifier.background(Color(200, 120, 60)))
            }
        }
        frame()
        val centre = inner.cx
        for ((i, k) in kids.withIndex()) near(k.cx, centre, "child $i centre stays on the parent centre line", 1.01f)
        screenshot("final")
    }

    StarUITestSuite.group("stack-default-sizes-nest") {
        // Column and Row wrap by default (as in Compose), so either nests in the other with no size given: a fill
        // default on the outer container's wrapping main axis would throw
        val t = Three()
        val t2 = Three()
        lateinit var row: CustomPanelAPI
        lateinit var column: CustomPanelAPI
        val outerColumn = root.Column(modifier = Modifier.anchor(ORIGIN)) {
            row = Row { addThree(t) }
        }
        val outerRow = root.Row(modifier = Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 300f))) {
            column = Column { addThree(t2) }
        }
        frame()
        expectRect(row, outerColumn, 0f, 0f, 350f, 40f, "a default Row in a default Column wraps its children")
        expectRect(column, outerRow, 0f, 0f, 200f, 80f, "a default Column in a default Row wraps its children")
        expect(outerColumn.position.width == 350f && outerColumn.position.height == 40f, "the outer Column wraps the Row (${outerColumn.position.width} x ${outerColumn.position.height})")
        screenshot("final")
    }

    StarUITestSuite.group("stack-fill-integer-remainder") {
        // 5 equal FillMax children in 1170 px with spacing = 2f -> flexSpace = 1162 px.
        // Must split into exact integer widths (no .4f fractional widths) summing cleanly to 1162 px.
        val cells = mutableListOf<CustomPanelAPI>()
        val row = root.Row(Size.exact(1170f, 30f), Modifier.anchor(ORIGIN).background(Color(30, 30, 40)), spacing = 2f) {
            repeat(5) { i ->
                cells += Spacer(Size.fillMaxSize(), Modifier.background(if (i % 2 == 0) Color(180, 70, 70) else Color(70, 120, 180)))
            }
        }
        frame()
        var widthSum = 0f
        var expectedLeft = 0f
        for ((i, cell) in cells.withIndex()) {
            val w = cell.w
            expect(w == kotlin.math.floor(w), "cell $i width is an exact integer (got $w)")
            expect(w == 232f || w == 233f, "cell $i width is 232 or 233 (got $w)")
            near(cell.relLeft(row), expectedLeft, "cell $i left at integer offset $expectedLeft", tolerance = 0.01f)
            widthSum += w
            expectedLeft += w + 2f
        }
        near(widthSum, 1162f, "five integer cell widths sum exactly to 1162", tolerance = 0.01f)
        near(cells.last().relLeft(row) + cells.last().w, 1170f, "last cell right edge lands flush on 1170", tolerance = 0.01f)

        // Sub-pixel fractional tail from an unrounded sibling (49.4f in 200f -> 150.6f flex) is absorbed cleanly on
        // the last fill child while earlier fill children stay whole pixels and container total never drifts.
        val tailCells = mutableListOf<CustomPanelAPI>()
        val tailRow = root.Row(Size.exact(200f, 30f), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 100f))) {
            Spacer(Size.exact(49.4f, 30f), Modifier.background(Color(80, 80, 80)))
            repeat(3) {
                tailCells += Spacer(Size.fillMaxSize(), Modifier.background(Color(70, 160, 90)))
            }
        }
        frame()
        near(tailCells[0].w, 50f, "first fill child gets integer 50", tolerance = 0.01f)
        near(tailCells[1].w, 50f, "second fill child gets integer 50", tolerance = 0.01f)
        near(tailCells[2].w, 50.6f, "last fill child absorbs 0.6 fractional tail cleanly", tolerance = 0.01f)
        near(49.4f + tailCells.sumOf { it.w.toDouble() }.toFloat(), 200f, "row child widths sum exactly to 200", tolerance = 0.01f)

        // Weighted Column: 1:2:3 in 100 px -> 16.67, 33.33, 50.0 -> integer [17, 33, 50].
        val colCells = mutableListOf<CustomPanelAPI>()
        root.Column(Size.exact(120f, 100f), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 160f))) {
            for (weight in listOf(1f, 2f, 3f)) {
                colCells += Spacer(Size.mixed(Axis.FillMax(), Axis.FillMax(weight)), Modifier.background(Color(120, 90, 180)))
            }
        }
        frame()
        near(colCells[0].h, 17f, "weight 1 gets integer 17 (largest remainder .667)", tolerance = 0.01f)
        near(colCells[1].h, 33f, "weight 2 gets integer 33", tolerance = 0.01f)
        near(colCells[2].h, 50f, "weight 3 gets integer 50", tolerance = 0.01f)
        screenshot("final")
    }
}
