// Universal modifiers on native components: visual (pixels), sizing, lifecycle counts.

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.TextFieldAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import org.lwjgl.opengl.GL11
import org.starficz.starui.Anchor
import org.starficz.starui.AxisOverflow
import org.starficz.starui.Overflow
import org.starficz.starui.Size
import org.starficz.starui.StarUITesting
import org.starficz.starui.UIState
import org.starficz.starui.components.*
import org.starficz.starui.modifier.*
import org.starficz.starui.runtime.ClipStack
import org.starficz.starui.vanilla.BoxedUIImage
import org.starficz.starui.vanilla.BoxedUIShipPreview
import org.starficz.starui.vanilla.BoxedUISlider
import java.awt.Color

private fun Rgb.isRed() = r > 170 && g < 100 && b < 100
private fun Rgb.isGreen() = g > 170 && r < 120 && b < 120
private fun Rgb.isBlue() = b > 170 && r < 120 && g < 120

fun registerModifierVisualTests() {
    StarUITestSuite.group("modifier-background-border") {
        val panel = root.CustomPanel(Size.exact(100f, 80f), Modifier.anchor(Anchor.inside.topLeft.ofParent(100f, 100f))
            .background(Color(220, 40, 40)).border(Color(40, 220, 40), 3f))
        lateinit var label: UIComponentAPI
        root.CustomPanel(Size.exact(300f, 60f), Modifier.anchor(Anchor.inside.topLeft.ofParent(300f, 100f))) {
            label = Text("Native label with background", modifier = Modifier.background(Color(40, 40, 220))
                .anchor(Anchor.inside.center.ofParent()))
        }
        frame()
        val centre = pixel(panel.cx, panel.cy)
        expect(centre.isRed(), "CustomPanel background fills its centre (got $centre)")
        val leftEdge = fraction(panel.position.x - 2f, panel.cy - 5f, 5f, 10f) { it.isGreen() }
        expect(leftEdge > 0f, "border draws on the left edge (green fraction $leftEdge)")
        val inset = pixel(panel.position.x + 10f, panel.cy)
        expect(inset.isRed(), "border does not bleed 10px inside (got $inset)")
        val outside = pixel(panel.position.x - 15f, panel.cy)
        expect(!outside.isRed() && !outside.isGreen(), "nothing drawn 15px outside the panel (got $outside)")

        val blue = fraction(label.position.x, label.position.y, label.w, label.h) { it.isBlue() }
        expect(blue > 0.4f, "background modifier on a native label (no wrapper) covers its rect (blue fraction $blue)")
        screenshot("final")
    }

    StarUITestSuite.group("modifier-vanilla-border") {
        // vanilla's three sprite frames in use (title menu, codex, combat), and the plain line next to them
        val frames = VanillaFrame.entries.mapIndexed { i, frame ->
            frame to root.CustomPanel(Size.exact(200f, 120f), Modifier.anchor(Anchor.inside.topLeft.ofParent(60f + i * 240f, 60f))
                .border(frame))
        }
        root.CustomPanel(Size.exact(200f, 120f), Modifier.anchor(Anchor.inside.topLeft.ofParent(60f, 240f)).border(Color(40, 220, 40)))
        root.CustomPanel(Size.exact(200f, 120f), Modifier.anchor(Anchor.inside.topLeft.ofParent(300f, 240f)).border(Color(40, 220, 40), 3f))
        val big = root.CustomPanel(Size.exact(400f, 220f), Modifier.anchor(Anchor.inside.topLeft.ofParent(540f, 240f))
            .border(VanillaFrame.TitleMenu))
        frame(); frame()
        val lit = { c: Rgb -> c.r + c.g + c.b > 200 }
        for ((frame, panel) in frames) {
            val p = panel.position
            val edges = listOf(
                fraction(p.x, p.y + 20f, 4f, p.height - 40f, lit),                  // left
                fraction(p.x + p.width - 4f, p.y + 20f, 4f, p.height - 40f, lit),   // right
                fraction(p.x + 20f, p.y, p.width - 40f, 4f, lit),                   // bottom
                fraction(p.x + 20f, p.y + p.height - 4f, p.width - 40f, 4f, lit))   // top
            expect(edges.all { it > 0.1f }, "$frame draws along all four edges (lit fractions $edges)")
            val middle = fraction(p.x + 20f, p.y + 20f, p.width - 40f, p.height - 40f, lit)
            expect(middle < 0.01f, "$frame leaves the middle alone (lit fraction $middle)")
            val outside = fraction(p.x - 12f, p.y, 8f, p.height, lit)
            expect(outside < 0.01f, "$frame stays inside the component (lit fraction $outside)")
        }
        val b = big.position
        val farEdge = fraction(b.x + b.width - 4f, b.y + 20f, 4f, b.height - 40f, lit)
        expect(farEdge > 0.1f, "a bigger component's frame reaches its own right edge (lit fraction $farEdge)")
        screenshot("final")
    }

    StarUITestSuite.group("modifier-border-reserves-space") {
        // CSS's box model: a border takes its depth inside the component's edge, and padding is the gap inside it
        lateinit var lineChild: UIComponentAPI; lateinit var frameChild: UIComponentAPI; lateinit var exactChild: UIComponentAPI
        val line = root.Column(Size.wrapContent(), Modifier.anchor(Anchor.inside.topLeft.ofParent(60f, 60f))
            .border(Color(40, 220, 40), 3f).padding(5f)) {
            lineChild = Spacer(Size.exact(50f, 20f), Modifier.background(Color(220, 40, 40)))
        }
        val framed = root.Column(Size.wrapContent(), Modifier.anchor(Anchor.inside.topLeft.ofParent(200f, 60f))
            .border(VanillaFrame.TitleMenu).padding(7f)) {
            frameChild = Spacer(Size.exact(50f, 20f), Modifier.background(Color(220, 40, 40)))
        }
        val exact = root.Column(Size.exact(100f, 60f), Modifier.anchor(Anchor.inside.topLeft.ofParent(340f, 60f))
            .border(VanillaFrame.TitleMenu)) {
            exactChild = Spacer(Size.fillMaxSize(), Modifier.background(Color(220, 40, 40)))
        }
        frame(); frame()
        val depth = VanillaFrame.TitleMenu.depth
        near(depth, 8f, "TitleMenu's frame is 8 deep (its corner sprite)")
        near(lineChild.relLeft(line), 3f + 5f, "a 3 px line plus padding 5: the child starts 8 in")
        near(lineChild.relTop(line), 8f, "and 8 down")
        near(line.position.width, 50f + 2 * 8f, "a wrapping container grows by border and padding on both sides")
        near(frameChild.relLeft(framed), depth + 7f, "TitleMenu plus padding 7: the child starts 15 in, as vanilla's menu box does")
        near(framed.position.height, 20f + 2 * (depth + 7f), "and the wrapping container grows to match")
        near(exact.position.width, 100f, "an exact size stays as asked")
        near(exactChild.position.width, 100f - 2 * depth, "and its content gets the frame's depth less on each side")
        near(exactChild.position.height, 60f - 2 * depth, "on both axes")
        screenshot("final")
    }

    StarUITestSuite.group("modifier-border-corners") {
        // a thick translucent line: every corner filled, painted once (an overlap would blend twice and come out
        // brighter), nothing outside the component or inside the band
        val t = 8f
        val panel = root.CustomPanel(Size.exact(240f, 140f), Modifier.anchor(Anchor.inside.topLeft.ofParent(80f, 80f))
            .border(Color(40, 220, 40, 128), t))
        frame()
        val p = panel.position
        val edge = pixel(p.x + p.width / 2f, p.y + t / 2f)
        expect(edge.g > 60, "the line is drawn (mid-bottom edge $edge)")
        val corners = listOf(p.x to p.y, p.x + p.width - t to p.y, p.x to p.y + p.height - t, p.x + p.width - t to p.y + p.height - t)
        for ((i, c) in corners.withIndex()) {
            val (cx, cy) = c
            val odd = mutableListOf<Rgb>()
            // whole pixels: region() rounds, and a half-pixel offset lands on the next pixel out
            for (dy in 0 until t.toInt()) for (dx in 0 until t.toInt()) {
                val px = pixel(cx + dx, cy + dy)
                if (px != edge) odd += px
            }
            expect(odd.isEmpty(), "corner $i is filled once, the same colour as the edges (${odd.size} pixels differ: ${odd.take(3)})")
        }
        val outside = fraction(p.x - 6f, p.y - 6f, p.width + 12f, 5f) { it.g > 60 }
        expect(outside == 0f, "nothing below the component (fraction $outside)")
        val inside = fraction(p.x + t + 1f, p.y + t + 1f, p.width - 2 * t - 2f, p.height - 2 * t - 2f) { it.g > 60 }
        expect(inside == 0f, "nothing inside the band (fraction $inside)")
        screenshot("final")
    }

    StarUITestSuite.group("modifier-spacing-shapes") {
        // margin, padding and hitBoxPadding take the same three shapes: (all), (horizontal, vertical), sides by name
        lateinit var all: CustomPanelAPI; lateinit var pair: CustomPanelAPI; lateinit var sides: CustomPanelAPI
        val col = root.Column(Size.exact(300f, 200f),
            Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f)).background(Color(30, 30, 40)).padding(left = 10f, top = 4f)) {
            all = Spacer(Size.exact(50f, 10f), Modifier.margin(3f).background(Color(200, 60, 60)))
            pair = Spacer(Size.exact(50f, 10f), Modifier.margin(6f, 2f).background(Color(60, 200, 60)))
            sides = Spacer(Size.exact(50f, 10f), Modifier.margin(left = 20f, bottom = 5f).background(Color(60, 60, 200)))
        }
        frame()
        near(all.relLeft(col), 10f + 3f, "padding(left =) plus margin(all): left")
        near(all.relTop(col), 4f + 3f, "padding(top =) plus margin(all): top")
        near(pair.relLeft(col), 10f + 6f, "margin(horizontal, vertical): left")
        near(pair.relTop(col), 4f + 3f + 10f + 3f + 2f, "margin(horizontal, vertical): below the first child and both margins")
        near(sides.relLeft(col), 10f + 20f, "margin(left =): only that side")
        near(sides.relTop(col), pair.relTop(col) + 10f + 2f, "margin with no top: straight below the second child's bottom margin")
        screenshot("final")
    }

    StarUITestSuite.group("modifier-lifecycle-counts") {
        var advances = 0; var layouts = 0; var moves = 0
        lateinit var label: UIComponentAPI
        root.CustomPanel(Size.exact(300f, 60f), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f))) {
            label = Text("lifecycle", modifier = Modifier.onAdvance { advances++ }.onLayout { layouts++ }.onPositionChanged { moves++ }
                .anchor(Anchor.inside.center.ofParent()))
        }
        NativeSmokeSupport.advance(root, 10)
        expect(advances == 10, "onAdvance on a native label fires once per frame: 10 frames -> $advances")
        NativeSmokeSupport.render(root)
        NativeSmokeSupport.render(root)
        expect(layouts == 1, "onLayout fires exactly once across two renders ($layouts)")
        val before = moves
        label.position.setXAlignOffset(5f)
        expect(moves > before, "onPositionChanged fires when the native component moves ($before -> $moves)")

        // the lifecycle modifiers run on the component's plugin, as onRender does: its laid-out size is at hand
        var seenSize = 0f to 0f; var firstSeen = 0f; var movedTo = 0f
        val col = root.Column(Size.exact(220f, 80f), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 140f))
            .onLayout { seenSize = width to height }.onFirstLayout { firstSeen = width }
            .onPositionChanged { position -> movedTo = position.width }) {
            Spacer(Size.exact(20f, 20f))
        }
        frame()
        expect(seenSize == 220f to 80f, "onLayout's receiver gives the laid-out size ($seenSize)")
        near(firstSeen, 220f, "and onFirstLayout's")
        col.position.setXAlignOffset(5f)
        near(movedTo, 220f, "onPositionChanged gets the new position when it moves")
    }

    StarUITestSuite.group("modifier-hover-order-independence") {
        StarUITesting.instantAnimations = true
        try {
            val baseBlue = Color(30, 40, 210)
            val hoverGreen = Color(40, 220, 40)
            val bgThenHover = root.CustomPanel(
                Size.exact(80f, 50f),
                Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f))
                    .background(baseBlue).hoverBackground(hoverGreen)
            )
            val hoverThenBg = root.CustomPanel(
                Size.exact(80f, 50f),
                Modifier.anchor(Anchor.inside.topLeft.ofParent(140f, 40f))
                    .hoverBackground(hoverGreen).background(baseBlue)
            )
            val disabledThenHover = root.CustomPanel(
                Size.exact(80f, 50f),
                Modifier.anchor(Anchor.inside.topLeft.ofParent(240f, 40f))
                    .background(baseBlue)
                    .clickable(enabled = false, clickSound = null, hoverSound = null, disabledClickSound = null) {}
                    .hoverBackground(hoverGreen)
            )
            val hoverThenDisabled = root.CustomPanel(
                Size.exact(80f, 50f),
                Modifier.anchor(Anchor.inside.topLeft.ofParent(340f, 40f))
                    .background(baseBlue)
                    .hoverBackground(hoverGreen)
                    .clickable(enabled = false, clickSound = null, hoverSound = null, disabledClickSound = null) {}
            )
            frame()

            Input.sendList(root, Input.move(bgThenHover.cx, bgThenHover.cy))
            frame()
            expect(pixel(bgThenHover.cx, bgThenHover.cy).isGreen(),
                ".background().hoverBackground() paints hover over background (got ${pixel(bgThenHover.cx, bgThenHover.cy)})")

            Input.sendList(root, Input.move(hoverThenBg.cx, hoverThenBg.cy))
            frame()
            expect(pixel(hoverThenBg.cx, hoverThenBg.cy).isGreen(),
                ".hoverBackground().background() also paints hover over background (got ${pixel(hoverThenBg.cx, hoverThenBg.cy)})")

            Input.sendList(root, Input.move(disabledThenHover.cx, disabledThenHover.cy))
            frame()
            expect(pixel(disabledThenHover.cx, disabledThenHover.cy).isBlue(),
                ".clickable(enabled = false).hoverBackground() suppresses hover fill (got ${pixel(disabledThenHover.cx, disabledThenHover.cy)})")

            Input.sendList(root, Input.move(hoverThenDisabled.cx, hoverThenDisabled.cy))
            frame()
            expect(pixel(hoverThenDisabled.cx, hoverThenDisabled.cy).isBlue(),
                ".hoverBackground().clickable(enabled = false) also suppresses hover fill (got ${pixel(hoverThenDisabled.cx, hoverThenDisabled.cy)})")
            screenshot("final")
        } finally {
            StarUITesting.reset()
        }
    }

    StarUITestSuite.group("modifier-leaf-resize-position-changed") {
        val wolf = "graphics/ships/wolf/wolf_base.png"
        if (Global.getSettings().getSprite(wolf).width == 0f) runCatching { Global.getSettings().loadTexture(wolf) }
        val lasher = Global.getSettings().getVariant("lasher_Assault")
        val textState = UIState("hello")
        val sliderState = UIState(50f)

        var imgCalls = 0; var imgLastW = 0f
        var tfCalls = 0; var tfLastW = 0f
        var sliderCalls = 0; var sliderLastW = 0f
        var shipCalls = 0; var shipLastW = 0f

        lateinit var img: BoxedUIImage
        lateinit var tf: TextFieldAPI
        lateinit var slider: BoxedUISlider
        lateinit var ship: BoxedUIShipPreview

        root.CustomPanel(Size.exact(700f, 300f), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f))) {
            img = Image(wolf, Size.exact(60f, 60f),
                Modifier.anchor(Anchor.inside.topLeft.ofParent(10f, 10f))
                    .onPositionChanged { pos -> imgCalls++; imgLastW = pos.width })
            tf = TextField(textState, Size.exact(140f, 24f),
                Modifier.anchor(Anchor.inside.topLeft.ofParent(100f, 10f))
                    .onPositionChanged { pos -> tfCalls++; tfLastW = pos.width })
            slider = Slider(sliderState, Size.exact(160f, 20f),
                Modifier.anchor(Anchor.inside.topLeft.ofParent(260f, 10f))
                    .onPositionChanged { pos -> sliderCalls++; sliderLastW = pos.width })
            ship = ShipDisplay(Size.exact(100f, 100f),
                Modifier.anchor(Anchor.inside.topLeft.ofParent(440f, 10f))
                    .onPositionChanged { pos -> shipCalls++; shipLastW = pos.width },
                variant = lasher)
        }
        frame()

        val imgBefore = imgCalls
        img.position.setSize(95f, 75f)
        expect(imgCalls > imgBefore && imgLastW == 95f,
            "Image fires onPositionChanged on resize (calls $imgBefore -> $imgCalls, width $imgLastW)")

        val tfBefore = tfCalls
        tf.position.setSize(210f, 28f)
        expect(tfCalls > tfBefore && tfLastW == 210f,
            "TextField fires onPositionChanged on resize (calls $tfBefore -> $tfCalls, width $tfLastW)")

        val sliderBefore = sliderCalls
        slider.position.setSize(230f, 24f)
        expect(sliderCalls > sliderBefore && sliderLastW == 230f,
            "Slider fires onPositionChanged on resize (calls $sliderBefore -> $sliderCalls, width $sliderLastW)")

        val shipBefore = shipCalls
        ship.position.setSize(150f, 130f)
        expect(shipCalls > shipBefore && shipLastW == 150f,
            "ShipDisplay fires onPositionChanged on resize (calls $shipBefore -> $shipCalls, width $shipLastW)")
    }

    StarUITestSuite.group("modifier-one-axis-scissor-grandchild") {
        // Part A: grandchild with vanilla scissor (two-axis Overflow.Clip) inside an intermediate Column under a
        // one-axis clip container must restore the outer one-axis scissor for subsequent siblings.
        val outerA = root.Box(
            Size.exact(160f, 160f),
            Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f)),
            overflow = Overflow(AxisOverflow.Clip, AxisOverflow.Visible)
        ) {
            Column(Size.wrapContent()) {
                Box(Size.exact(100f, 60f), overflow = Overflow.Clip) {
                    Spacer(Size.exact(140f, 60f), Modifier.background(Color(40, 40, 220)))
                }
                Spacer(Size.exact(280f, 60f), Modifier.background(Color(220, 40, 40)))
            }
        }

        // Part B: nested two-axis Overflow.Clip inside a one-axis clip container must keep its own tighter scissor
        // after its own first child finishes rendering (not overwritten by outer one-axis scissor).
        lateinit var innerB: CustomPanelAPI
        root.Box(
            Size.exact(260f, 200f),
            Modifier.anchor(Anchor.inside.topLeft.ofParent(400f, 40f)),
            overflow = Overflow(AxisOverflow.Clip, AxisOverflow.Visible)
        ) {
            innerB = Box(Size.exact(200f, 60f), overflow = Overflow.Clip) {
                Spacer(Size.exact(40f, 20f), Modifier.background(Color(40, 40, 220)))
                Spacer(Size.exact(240f, 140f), Modifier.background(Color(40, 220, 40)))
            }
        }

        frame()
        screenshot("final")

        val a = outerA.position
        expect(pixel(a.x + 80f, a.y + 70f).isRed(),
            "grandchild sibling draws inside outer one-axis clip bounds (got ${pixel(a.x + 80f, a.y + 70f)})")
        expect(!pixel(a.x + 220f, a.y + 70f).isRed(),
            "grandchild sibling is still clipped past outer one-axis right edge after vanilla-scissor grandchild (got ${pixel(a.x + 220f, a.y + 70f)})")

        val b = innerB.position
        expect(pixel(b.x + 100f, b.y + 30f).isGreen(),
            "nested two-axis clip draws inside its own bounds (got ${pixel(b.x + 100f, b.y + 30f)})")
        expect(!pixel(b.x + 220f, b.y + 30f).isGreen(),
            "nested two-axis clip still cuts right edge after earlier sibling renders (got ${pixel(b.x + 220f, b.y + 30f)})")
        expect(!pixel(b.x + 100f, b.y - 30f).isGreen(),
            "nested two-axis clip still cuts bottom edge despite outer Visible Y (got ${pixel(b.x + 100f, b.y - 30f)})")
    }

    StarUITestSuite.group("modifier-except-clipstack-cleanup") {
        var shouldThrow = false
        root.Box(
            Size.exact(120f, 80f),
            Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f)),
            overflow = Overflow(AxisOverflow.Clip, AxisOverflow.Visible)
        ) {
            Spacer(Size.exact(60f, 40f), Modifier.onRender {
                if (shouldThrow) throw RuntimeException("expected-render-boom")
            })
        }
        frame()
        shouldThrow = true
        val err = thrown { NativeSmokeSupport.render(root) }
        expect(err != null && err.message == "expected-render-boom", "render exception propagates (got $err)")
        expect(ClipStack.depth == 0, "ClipStack.depth restored to 0 on render throw (got ${ClipStack.depth})")
        expect(ClipStack.scissorOwner == null, "ClipStack.scissorOwner cleared on render throw (got ${ClipStack.scissorOwner})")
        expect(!GL11.glIsEnabled(GL11.GL_SCISSOR_TEST), "GL_SCISSOR_TEST disabled after render throw")
    }
}
