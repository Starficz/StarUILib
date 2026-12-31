// FlowRow / FlowLayoutEngine: wrapping, sizing, spacing, per-line alignment, margins, oversized children,
// FillMax rules, Overflow.ScrollVertical (+ reserveScrollbarSpace), and keyed reactive reflow.

import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import org.starficz.starui.*
import org.starficz.starui.Alignment
import org.starficz.starui.components.*
import org.starficz.starui.modifier.*
import java.awt.Color

private val FLOW_BG = Color(30, 30, 40)
private val C_RED = Color(200, 60, 60)
private val C_GREEN = Color(60, 200, 60)
private val C_BLUE = Color(60, 60, 200)
private val C_GOLD = Color(210, 170, 50)
private val C_CYAN = Color(60, 180, 200)

private fun flowAt(x: Float, y: Float) = Modifier.anchor(Anchor.inside.topLeft.ofParent(x, y))

fun registerFlowRowTests() {
    StarUITestSuite.group("flowrow-basic-wrapping") {
        // Exact 200x120 FlowRow, padding 10, spacing 5, crossAxisSpacing 8: innerW = 180.
        // Items: 80 + 5 + 80 = 165 (line 0); next 60 would be 230 > 180 -> line 1: 60 + 5 + 100 = 165;
        // next 50 -> line 2: 50.
        val items = ArrayList<CustomPanelAPI>()
        val exactFlow = root.FlowRow(
            Size.exact(200f, 120f),
            flowAt(40f, 40f).background(FLOW_BG).padding(10f),
            spacing = 5f,
            crossAxisSpacing = 8f
        ) {
            for ((w, c) in listOf(80f to C_RED, 80f to C_GREEN, 60f to C_BLUE, 100f to C_GOLD, 50f to C_CYAN)) {
                items += Spacer(Size.exact(w, 20f), Modifier.background(c))
            }
        }

        // Fill-width FlowRow inside an exact 210 px Column: innerW = 210, spacing 10 -> 100 + 10 + 100 = 210 on line 0, 70 on line 1.
        lateinit var fillFlow: CustomPanelAPI
        val fillItems = ArrayList<CustomPanelAPI>()
        root.Column(Size.exact(210f, 200f), flowAt(280f, 40f).background(Color(20, 20, 28))) {
            fillFlow = FlowRow(Size.fillMaxWidth(), Modifier.background(FLOW_BG), spacing = 10f, crossAxisSpacing = 6f) {
                fillItems += Spacer(Size.exact(100f, 24f), Modifier.background(C_RED))
                fillItems += Spacer(Size.exact(100f, 24f), Modifier.background(C_GREEN))
                fillItems += Spacer(Size.exact(70f, 24f), Modifier.background(C_BLUE))
            }
        }
        frame()

        expectRect(items[0], exactFlow, 10f, 10f, 80f, 20f, "exact item 0 (line 0)")
        expectRect(items[1], exactFlow, 95f, 10f, 80f, 20f, "exact item 1 (line 0)")
        expectRect(items[2], exactFlow, 10f, 38f, 60f, 20f, "exact item 2 (line 1)")
        expectRect(items[3], exactFlow, 75f, 38f, 100f, 20f, "exact item 3 (line 1)")
        expectRect(items[4], exactFlow, 10f, 66f, 50f, 20f, "exact item 4 (line 2)")

        near(fillFlow.w, 210f, "fillMaxWidth FlowRow takes parent width")
        near(fillFlow.h, 24f + 6f + 24f, "fillMaxWidth FlowRow wraps height to 2 lines")
        expectRect(fillItems[0], fillFlow, 0f, 0f, 100f, 24f, "fill item 0")
        expectRect(fillItems[1], fillFlow, 110f, 0f, 100f, 24f, "fill item 1")
        expectRect(fillItems[2], fillFlow, 0f, 30f, 70f, 24f, "fill item 2")
        screenshot("final")
    }

    StarUITestSuite.group("flowrow-wrap-content") {
        // WrapContent FlowRow inside a bounded 200 px Column: wraps at 200 px, shrinks width to widest line (164 px).
        lateinit var bounded: CustomPanelAPI
        val boundedItems = ArrayList<CustomPanelAPI>()
        root.Column(Size.exact(200f, 200f), flowAt(40f, 40f).background(Color(20, 20, 28))) {
            bounded = FlowRow(Size.wrapContent(), Modifier.background(FLOW_BG), spacing = 4f, crossAxisSpacing = 6f) {
                boundedItems += Spacer(Size.exact(80f, 20f), Modifier.background(C_RED))
                boundedItems += Spacer(Size.exact(80f, 20f), Modifier.background(C_GREEN))
                boundedItems += Spacer(Size.exact(70f, 20f), Modifier.background(C_BLUE))
            }
        }

        // WrapContent FlowRow inside a horizontally scrolling Row (maxWidth = Float.MAX_VALUE): stays on 1 single line.
        lateinit var unbounded: CustomPanelAPI
        val unboundedItems = ArrayList<CustomPanelAPI>()
        root.Row(Size.exact(200f, 60f), flowAt(280f, 40f).background(Color(20, 20, 28)), overflow = Overflow.ScrollHorizontal) {
            unbounded = FlowRow(Size.wrapContent(), Modifier.background(FLOW_BG), spacing = 5f) {
                for ((w, c) in listOf(90f to C_RED, 90f to C_GREEN, 90f to C_BLUE, 90f to C_GOLD)) {
                    unboundedItems += Spacer(Size.exact(w, 24f), Modifier.background(c))
                }
            }
        }
        frame()

        near(bounded.w, 164f, "bounded wrapContent shrinks to widest line (80 + 4 + 80)")
        near(bounded.h, 46f, "bounded wrapContent height = 20 + 6 + 20")
        expectRect(boundedItems[2], bounded, 0f, 26f, 70f, 20f, "bounded item 2 wrapped to line 1")

        near(unbounded.w, 90f * 4f + 5f * 3f, "unbounded wrapContent lays out on one line")
        near(unbounded.h, 24f, "unbounded wrapContent stays 1 line tall")
        expectRect(unboundedItems[3], unbounded, 285f, 0f, 90f, 24f, "unbounded item 3 stays on line 0")
        screenshot("final")
    }

    StarUITestSuite.group("flowrow-spacing-and-alignment") {
        // Per-line horizontalAlignment (Left, CenterHorizontally, Right) on a 240 px FlowRow.
        // Line 0: 80 + 10 + 80 = 170 (slack 70); Line 1: 100 (slack 140).
        for ((idx, hAlign) in listOf(Alignment.Left, Alignment.CenterHorizontally, Alignment.Right).withIndex()) {
            lateinit var a: CustomPanelAPI; lateinit var b: CustomPanelAPI; lateinit var c: CustomPanelAPI
            val flow = root.FlowRow(
                Size.exact(240f, 90f),
                flowAt(40f + idx * 260f, 40f).background(FLOW_BG),
                horizontalAlignment = hAlign,
                spacing = 10f,
                crossAxisSpacing = 12f
            ) {
                a = Spacer(Size.exact(80f, 20f), Modifier.background(C_RED))
                b = Spacer(Size.exact(80f, 20f), Modifier.background(C_GREEN))
                c = Spacer(Size.exact(100f, 20f), Modifier.background(C_BLUE))
            }
            frame()
            val line0X = when (hAlign) {
                Alignment.Left -> 0f
                Alignment.CenterHorizontally -> 35f
                else -> 70f
            }
            val line1X = when (hAlign) {
                Alignment.Left -> 0f
                Alignment.CenterHorizontally -> 70f
                else -> 140f
            }
            expectRect(a, flow, line0X, 0f, 80f, 20f, "$hAlign line0 a")
            expectRect(b, flow, line0X + 90f, 0f, 80f, 20f, "$hAlign line0 b")
            expectRect(c, flow, line1X, 32f, 100f, 20f, "$hAlign line1 c")
        }

        // Per-line verticalAlignment (Top, CenterVertically, Bottom) with mixed heights:
        // Line 0: 30 px and 10 px tall; Line 1: 40 px and 20 px tall (crossAxisSpacing = 8).
        for ((idx, vAlign) in listOf(Alignment.Top, Alignment.CenterVertically, Alignment.Bottom).withIndex()) {
            lateinit var l0Tall: CustomPanelAPI; lateinit var l0Short: CustomPanelAPI
            lateinit var l1Tall: CustomPanelAPI; lateinit var l1Short: CustomPanelAPI
            val flow = root.FlowRow(
                Size.exact(180f, 100f),
                flowAt(40f + idx * 200f, 160f).background(FLOW_BG),
                verticalAlignment = vAlign,
                spacing = 6f,
                crossAxisSpacing = 8f
            ) {
                l0Tall = Spacer(Size.exact(80f, 30f), Modifier.background(C_RED))
                l0Short = Spacer(Size.exact(80f, 10f), Modifier.background(C_GREEN))
                l1Tall = Spacer(Size.exact(80f, 40f), Modifier.background(C_BLUE))
                l1Short = Spacer(Size.exact(80f, 20f), Modifier.background(C_GOLD))
            }
            frame()
            val l0ShortY = when (vAlign) {
                Alignment.Top -> 0f
                Alignment.CenterVertically -> 10f
                else -> 20f
            }
            val l1ShortY = 38f + when (vAlign) {
                Alignment.Top -> 0f
                Alignment.CenterVertically -> 10f
                else -> 20f
            }
            expectRect(l0Tall, flow, 0f, 0f, 80f, 30f, "$vAlign l0Tall")
            expectRect(l0Short, flow, 86f, l0ShortY, 80f, 10f, "$vAlign l0Short")
            expectRect(l1Tall, flow, 0f, 38f, 80f, 40f, "$vAlign l1Tall")
            expectRect(l1Short, flow, 86f, l1ShortY, 80f, 20f, "$vAlign l1Short")
        }
        screenshot("final")
    }

    StarUITestSuite.group("flowrow-margin-and-oversized") {
        // Margins count toward line wrapping and positions.
        // Container width 200, spacing 4:
        // Item 0: w=80, margin(left=10, right=10, top=4, bottom=6) -> footW=100, footH=30.
        // Item 1: w=90, margin(left=5, right=5) -> footW=100. 100 + 4 + 100 = 204 > 200 -> wraps to line 1!
        lateinit var m0: CustomPanelAPI; lateinit var m1: CustomPanelAPI
        val marginFlow = root.FlowRow(Size.exact(200f, 100f), flowAt(40f, 40f).background(FLOW_BG), spacing = 4f, crossAxisSpacing = 6f) {
            m0 = Spacer(Size.exact(80f, 20f), Modifier.margin(left = 10f, right = 10f, top = 4f, bottom = 6f).background(C_RED))
            m1 = Spacer(Size.exact(90f, 20f), Modifier.margin(horizontal = 5f, vertical = 2f).background(C_GREEN))
        }

        // Oversized child (240 px in a 150 px container): stays on its own line without hanging, next wraps below.
        lateinit var before: CustomPanelAPI; lateinit var wide: CustomPanelAPI; lateinit var after: CustomPanelAPI
        val oversizedFlow = root.FlowRow(Size.exact(150f, 100f), flowAt(280f, 40f).background(FLOW_BG), spacing = 4f, crossAxisSpacing = 5f) {
            before = Spacer(Size.exact(60f, 20f), Modifier.background(C_RED))
            wide = Spacer(Size.exact(240f, 24f), Modifier.background(C_GOLD))
            after = Spacer(Size.exact(60f, 20f), Modifier.background(C_BLUE))
        }
        frame()

        expectRect(m0, marginFlow, 10f, 4f, 80f, 20f, "margin item 0")
        expectRect(m1, marginFlow, 5f, 38f, 90f, 20f, "margin item 1 wrapped by margin footprint")

        expectRect(before, oversizedFlow, 0f, 0f, 60f, 20f, "before oversized")
        expectRect(wide, oversizedFlow, 0f, 25f, 240f, 24f, "oversized stays on own line")
        expectRect(after, oversizedFlow, 0f, 54f, 60f, 20f, "after oversized wraps below")
        screenshot("final")
    }

    StarUITestSuite.group("flowrow-fill-rules") {
        // FillMax width throws IllegalStateException
        val badFill = root.FlowRow(Size.exact(200f, 100f), flowAt(40f, 40f)) {
            Spacer(Size.fillMaxWidth(height = 20f))
        }
        val errFill = thrown { frame() }
        expect(errFill is IllegalStateException, "Axis.FillMax width inside FlowRow throws IllegalStateException (got $errFill)")
        root.removeComponent(badFill)

        // FlexSpacer throws IllegalStateException
        val badFlex = root.FlowRow(Size.exact(200f, 100f), flowAt(40f, 40f)) {
            Spacer(Size.exact(40f, 20f))
            FlexSpacer()
        }
        val errFlex = thrown { frame() }
        expect(errFlex is IllegalStateException, "FlexSpacer inside FlowRow throws IllegalStateException (got $errFlex)")
        root.removeComponent(badFlex)

        // Axis.FillMax height stretches to its own line's height (30 on line 0, 50 on line 1).
        lateinit var sep0: CustomPanelAPI; lateinit var sep1: CustomPanelAPI
        val fillHFlow = root.FlowRow(Size.exact(160f, 120f), flowAt(40f, 40f).background(FLOW_BG), spacing = 4f, crossAxisSpacing = 6f) {
            Spacer(Size.exact(70f, 30f), Modifier.background(C_RED))
            sep0 = Spacer(Size.fillMaxHeight(width = 6f), Modifier.background(C_GOLD))
            Spacer(Size.exact(70f, 20f), Modifier.background(C_GREEN))
            // line 1
            Spacer(Size.exact(70f, 50f), Modifier.background(C_BLUE))
            sep1 = Spacer(Size.fillMaxHeight(width = 6f), Modifier.margin(vertical = 4f).background(C_CYAN))
        }
        frame()
        expectRect(sep0, fillHFlow, 74f, 0f, 6f, 30f, "FillMax height on line 0 stretches to 30")
        expectRect(sep1, fillHFlow, 74f, 40f, 6f, 42f, "FillMax height on line 1 stretches to 50 - 8 margin")
        screenshot("final")
    }

    StarUITestSuite.group("flowrow-scroll-vertical") {
        // 200x80 scrolling FlowRow: 2 items per line (90 + 6 + 90 = 186 <= 200), 10 items = 5 lines.
        // Expected content height = 5 * 22 + 4 * 6 = 134 > 80.
        val flow = root.FlowRow(
            Size.exact(200f, 80f),
            flowAt(40f, 40f).background(FLOW_BG),
            spacing = 6f,
            crossAxisSpacing = 6f,
            overflow = Overflow.ScrollVertical
        ) {
            for (i in 0 until 10) Spacer(Size.exact(90f, 22f), Modifier.background(if (i % 2 == 0) C_RED else C_BLUE))
        }

        // ScrollTheme(reserveScrollbarSpace = true) insets contentW by SCROLLBAR_GUTTER (10f):
        // 210 px viewport -> 200 px innerW; two 102 px items (204 > 200) wrap onto 2 lines!
        lateinit var gutterFlow: CustomPanelAPI
        val gutterItems = ArrayList<CustomPanelAPI>()
        root.Theme(StarUITheme.current.copy(scroll = StarUITheme.current.scroll.copy(reserveScrollbarSpace = true))) {
            gutterFlow = FlowRow(
                Size.exact(210f, 80f),
                flowAt(280f, 40f).background(FLOW_BG),
                spacing = 4f,
                crossAxisSpacing = 6f,
                overflow = Overflow.ScrollVertical
            ) {
                for (i in 0 until 4) gutterItems += Spacer(Size.exact(102f, 24f), Modifier.background(if (i % 2 == 0) C_GREEN else C_GOLD))
            }
        }
        frame()

        val sp = flow.scrollPanel
        if (!expect(sp != null, "scrolling FlowRow has a ScrollPanelAPI")) return@group
        sp!!
        near(sp.w, 200f, "scroll viewport width")
        near(sp.h, 80f, "scroll viewport height")
        near(flow.w, 200f, "content width without gutter")
        near(flow.h, 134f, "content height = 5 lines * 22 + 4 * 6")
        sp.scrollToY(50f)
        frame()
        near(sp.yOffset, 50f, "scrolling FlowRow accepts scrollToY")

        near(gutterFlow.w, 210f - ScrollTheme.SCROLLBAR_GUTTER, "reserveScrollbarSpace insets FlowRow content width by SCROLLBAR_GUTTER")
        expectRect(gutterItems[1], gutterFlow, 0f, 30f, 102f, 24f, "gutter-inset FlowRow wraps 102+4+102 onto line 1")
        screenshot("final")
    }

    StarUITestSuite.group("flowrow-reactive-reflow") {
        // Adding/removing a chip at the front shifts existing chips across lines while preserving their native instances (===).
        val tags = UIState(listOf("Alpha", "Beta", "Gamma", "Delta"))
        val refs = LinkedHashMap<String, UIComponentAPI>()
        val flow = root.FlowRow(
            Size.exact(200f, 120f),
            flowAt(40f, 40f).background(FLOW_BG),
            spacing = 6f,
            crossAxisSpacing = 6f
        ) {
            for (tag in tags.value) key(tag) {
                val chip = Box(Size.exact(80f, 22f), Modifier.background(C_BLUE)) {
                    Text(tag, modifier = Modifier.align(Alignment.Center))
                }
                refs[tag] = chip
            }
        }
        frame()
        val before = refs.toMap()
        // Line 0: Alpha (0), Beta (86); Line 1: Gamma (0, 28), Delta (86, 28)
        expectRect(before["Beta"]!!, flow, 86f, 0f, 80f, 22f, "Beta starts on line 0")
        expectRect(before["Gamma"]!!, flow, 0f, 28f, 80f, 22f, "Gamma starts on line 1")

        // Prepend "Lead" -> Beta moves to line 1 (0, 28), Gamma stays on line 1 (86, 28), Delta moves to line 2 (0, 56).
        tags.value = listOf("Lead", "Alpha", "Beta", "Gamma", "Delta")
        frame()
        expect(refs["Alpha"] === before["Alpha"], "Alpha kept its native Box across reflow")
        expect(refs["Beta"] === before["Beta"], "Beta kept its native Box when wrapping from line 0 to line 1")
        expect(refs["Gamma"] === before["Gamma"], "Gamma kept its native Box across reflow")
        expect(refs["Delta"] === before["Delta"], "Delta kept its native Box when wrapping from line 1 to line 2")
        expectRect(refs["Beta"]!!, flow, 0f, 28f, 80f, 22f, "Beta reflowed to line 1")
        expectRect(refs["Delta"]!!, flow, 0f, 56f, 80f, 22f, "Delta reflowed to line 2")

        // Remove "Lead" -> Beta returns to line 0, still the exact same native Box.
        tags.value = listOf("Alpha", "Beta", "Gamma", "Delta")
        frame()
        expect(refs["Beta"] === before["Beta"], "Beta kept its native Box when unwrapping back to line 0")
        expectRect(refs["Beta"]!!, flow, 86f, 0f, 80f, 22f, "Beta back on line 0")
        screenshot("final")
    }
}
