// Input modifier contracts, driven with REAL engine events (StarUITestSupport), through the same entry points the
// engine uses. Every handler must run exactly once per dispatched event.

import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import org.lwjgl.input.Keyboard
import org.starficz.starui.Alignment
import org.starficz.starui.Anchor
import org.starficz.starui.Overflow
import org.starficz.starui.Size
import org.starficz.starui.StarUITesting
import org.starficz.starui.UIState
import org.starficz.starui.components.*
import org.starficz.starui.modifier.*
import org.starficz.starui.runtime.StarUIPanelPlugin
import org.starficz.starui.vanilla.fader
import java.awt.Color

class Counts {
    var click = 0; var release = 0; var outside = 0
    var hover = 0; var enter = 0; var exit = 0
    var keyDown = 0; var keyUp = 0
    override fun toString() =
        "click=$click release=$release outside=$outside hover=$hover enter=$enter exit=$exit keyDown=$keyDown keyUp=$keyUp"
}

fun Modifier.counting(c: Counts): Modifier = this
    .onClick { c.click++ }.onClickRelease { c.release++ }.onClickOutside { c.outside++ }
    .onHover { c.hover++ }.onHoverEnter { c.enter++ }.onHoverExit { c.exit++ }
    .onKeyDown { c.keyDown++ }.onKeyUp { c.keyUp++ }

/** A 400x300 host panel at (40,40) from the top-left with one centred, instrumented Text. Returns (host, label). */
private fun TestContext.instrumentedLabel(counts: Counts, text: String = "Input target"): Pair<UIComponentAPI, UIComponentAPI> {
    var label: UIComponentAPI? = null
    val host = root.CustomPanel(Size.exact(400f, 300f), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f))) {
        label = Text(text, modifier = Modifier.counting(counts).anchor(Anchor.inside.center.ofParent()))
    }
    frame()
    return host to label!!
}

fun registerInputTests() {
    StarUITestSuite.group("input-tree-dispatch") {
        // Engine path: root receives the List, panels hand the internal list to children.
        val c = Counts()
        val (_, label) = instrumentedLabel(c)
        val x = label.cx; val y = label.cy
        val outX = label.position.x - 60f

        Input.sendList(root, Input.down(x, y))
        expect(c.click == 1, "mouse down inside fires onClick once ($c)")
        expect(c.enter == 1, "first event inside fires onHoverEnter once ($c)")
        expect(c.hover == 1, "mouse down inside fires onHover once ($c)")

        Input.sendList(root, Input.up(x, y))
        expect(c.release == 1, "mouse up after down inside fires onClickRelease once ($c)")

        Input.sendList(root, Input.move(x + 1f, y))
        expect(c.hover == 3, "every inside mouse event fires onHover; 3 events so far ($c)")
        expect(c.enter == 1, "onHoverEnter does not repeat while still inside ($c)")

        Input.sendList(root, Input.move(outX, y))
        expect(c.exit == 1, "leaving fires onHoverExit once ($c)")
        expect(c.hover == 3, "outside event does not fire onHover ($c)")

        Input.sendList(root, Input.down(outX, y))
        expect(c.outside == 1, "mouse down outside fires onClickOutside once ($c)")
        expect(c.click == 1, "mouse down outside does not fire onClick ($c)")
        Input.sendList(root, Input.up(outX, y))
        expect(c.release == 1, "mouse up outside does not fire onClickRelease ($c)")

        Input.sendList(root, Input.up(x, y))
        expect(c.release == 1, "mouse up inside without a preceding down inside does not fire onClickRelease ($c)")

        Input.sendList(root, Input.keyDown(Keyboard.KEY_A, 'a'))
        expect(c.keyDown == 1, "key down fires onKeyDown once ($c)")
        Input.sendList(root, Input.keyUp(Keyboard.KEY_A, 'a'))
        expect(c.keyUp == 1, "key up fires onKeyUp once ($c)")
        log("final counts: $c")
    }

    StarUITestSuite.group("input-direct-list-to-leaf") {
        // A native leaf handed a raw List (top-level component, or a mod calling processInput itself).
        // UIComponentLifecyclePatch hooks processInput by parameterCount = 1, which also matches the internal
        // overload that processInput(List) delegates to on the same object.
        val c = Counts()
        val (_, label) = instrumentedLabel(c)
        Input.sendList(label, Input.down(label.cx, label.cy))
        expect(c.click == 1, "processInput(List) on a leaf fires onClick exactly once ($c)")
        expect(c.hover == 1, "processInput(List) on a leaf fires onHover exactly once ($c)")
        Input.sendList(label, Input.keyDown(Keyboard.KEY_B, 'b'))
        expect(c.keyDown == 1, "processInput(List) on a leaf fires onKeyDown exactly once ($c)")
    }

    StarUITestSuite.group("input-internal-to-leaf") {
        val c = Counts()
        val (_, label) = instrumentedLabel(c)
        Input.sendInternal(label, Input.down(label.cx, label.cy))
        expect(c.click == 1, "internal-list dispatch on a leaf fires onClick exactly once ($c)")
    }

    StarUITestSuite.group("input-consumed-events") {
        // Engine InputEvent getters throw "Attempt to access data of a consumed InputEvent". The parent only purges
        // consumed events after all children ran, so a leaf's after-hook can still see them.
        val c = Counts()
        val (_, label) = instrumentedLabel(c)
        val consumed = Input.down(label.cx, label.cy).also { it.consume() }
        val error = thrown { Input.sendList(root, consumed) }
        expect(error == null, "a consumed event in the list does not throw from a modified leaf (got $error)")
        expect(c.click == 0, "a consumed event does not fire onClick ($c)")

        // A native Button that consumes its own click, carrying StarUI input modifiers.
        val bc = Counts()
        var pressed = 0
        var button: UIComponentAPI? = null
        root.CustomPanel(Size.exact(300f, 120f), Modifier.anchor(Anchor.inside.topRight.ofParent(40f, 40f))) {
            button = Button("Press me", modifier = Modifier.counting(bc).anchor(Anchor.inside.center.ofParent())) { pressed++ }
        }
        frame()
        val b = button!!
        val err2 = thrown {
            Input.sendList(root, Input.move(b.cx, b.cy))
            Input.sendList(root, Input.down(b.cx, b.cy))
            Input.sendList(root, Input.up(b.cx, b.cy))
        }
        expect(err2 == null, "hover + click on a Button with input modifiers does not throw (got $err2)")
        log("button modifier counts: $bc, vanilla onClick callbacks: $pressed")
        frame()
        screenshot("final")
    }

    StarUITestSuite.group("input-consume-input") {
        val behind = Counts()
        val parentCounts = Counts()
        lateinit var underPanel: CustomPanelAPI
        lateinit var overlay: CustomPanelAPI
        root.Box(
            Size.exact(320f, 160f),
            Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f))
                .onKeyDown { parentCounts.keyDown++ }
                .onKeyUp { parentCounts.keyUp++ }
        ) {
            underPanel = Box(Size.fillMaxSize(), Modifier.counting(behind))
            overlay = Box(
                Size.exact(160f, 100f),
                Modifier.align(Alignment.CenterRight).consumeInput()
            )
        }
        frame()

        val overlayPlugin = StarUIPanelPlugin.getAttached(overlay)!!
        expect(overlayPlugin.consumeMouseEvents, "consumeInput() sets consumeMouseEvents=true")
        expect(!overlayPlugin.consumeKeyEvents, "consumeInput() leaves consumeKeyEvents=false")
        expect(!overlayPlugin.consumeEvents, "consumeEvents reads false when only mouse is consumed")

        // Mouse inside overlay is consumed; underlying panel sees nothing.
        Input.sendList(root, Input.move(overlay.cx, overlay.cy))
        Input.sendList(root, Input.down(overlay.cx, overlay.cy))
        Input.sendList(root, Input.up(overlay.cx, overlay.cy))
        expect(behind.hover == 0 && behind.click == 0 && behind.release == 0,
            "mouse-only consumeInput blocks hover/click/release inside bounds ($behind)")

        // Mouse outside overlay (left half of underPanel) still reaches underPanel.
        val leftX = underPanel.position.x + 20f
        Input.sendList(root, Input.down(leftX, underPanel.cy))
        Input.sendList(root, Input.up(leftX, underPanel.cy))
        expect(behind.click == 1 && behind.release == 1,
            "mouse outside overlay bounds reaches panel behind ($behind)")

        // Keyboard events pass through to BOTH lower-z sibling and parent onKeyDown/onKeyUp.
        Input.sendList(root, Input.keyDown(Keyboard.KEY_Q, 'q'))
        Input.sendList(root, Input.keyUp(Keyboard.KEY_Q, 'q'))
        expect(behind.keyDown == 1 && behind.keyUp == 1,
            "mouse-only consumeInput lets keyboard events reach panel behind ($behind)")
        expect(parentCounts.keyDown == 1 && parentCounts.keyUp == 1,
            "mouse-only consumeInput lets keyboard events reach parent ($parentCounts)")

        // consumeEvents = true consumes both mouse and keyboard.
        overlayPlugin.consumeEvents = true
        expect(overlayPlugin.consumeMouseEvents && overlayPlugin.consumeKeyEvents && overlayPlugin.consumeEvents,
            "consumeEvents = true enables both mouse and key consumption")
        Input.sendList(root, Input.down(overlay.cx, overlay.cy))
        Input.sendList(root, Input.keyDown(Keyboard.KEY_E, 'e'))
        expect(behind.click == 1 && behind.keyDown == 1 && parentCounts.keyDown == 1,
            "consumeEvents = true blocks both mouse inside bounds and keyboard ($behind, $parentCounts)")

        // dispose() resets both consumption flags even if the panel stays in the tree.
        overlayPlugin.dispose()
        expect(!overlayPlugin.consumeMouseEvents && !overlayPlugin.consumeKeyEvents,
            "dispose() clears consumeMouseEvents and consumeKeyEvents")
        Input.sendList(root, Input.down(overlay.cx, overlay.cy))
        Input.sendList(root, Input.keyDown(Keyboard.KEY_R, 'r'))
        expect(behind.click == 2 && behind.keyDown == 2 && parentCounts.keyDown == 2,
            "disposed panel stops consuming mouse and keyboard events ($behind, $parentCounts)")
    }

    StarUITestSuite.group("input-clip-and-except-restore") {
        var childClicks = 0
        var shouldThrow = false
        val clipBox = root.Column(
            Size.exact(100f, 60f),
            Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f)),
            overflow = Overflow.Clip
        ) {
            Spacer(Size.exact(260f, 60f), Modifier
                .onClick { childClicks++ }
                .onClickOutside { if (shouldThrow) throw RuntimeException("expected-clip-input-boom") })
        }
        frame()

        val c = clipBox.position
        val outsideX = c.x + 180f
        val outsideY = c.y + 30f
        val outsideEvent = Input.down(outsideX, outsideY)
        val origX = outsideEvent.x
        val origY = outsideEvent.y

        Input.sendList(root, outsideEvent)
        expect(childClicks == 0, "ClipInputPatch on CustomPanelAPI#processInputImpl blocks clicks outside clip bounds ($childClicks)")
        expect(outsideEvent.x == origX && outsideEvent.y == origY,
            "ClipInputPatch restores event coords after processInputImpl (expected $origX,$origY got ${outsideEvent.x},${outsideEvent.y})")

        // Inside clip bounds still clicks normally.
        Input.sendList(root, Input.down(c.x + 50f, c.y + 30f))
        expect(childClicks == 1, "click inside clip bounds reaches child ($childClicks)")

        // Exception during processInputImpl still restores moved event coords via @Except.
        shouldThrow = true
        val throwingEvent = Input.down(outsideX, outsideY)
        val tx = throwingEvent.x
        val ty = throwingEvent.y
        val err = thrown { Input.sendList(root, throwingEvent) }
        expect(err != null && err.message == "expected-clip-input-boom", "input exception propagates (got $err)")
        expect(throwingEvent.x == tx && throwingEvent.y == ty,
            "ClipInputPatch @Except restores event coords after throw (expected $tx,$ty got ${throwingEvent.x},${throwingEvent.y})")
    }

    StarUITestSuite.group("input-culled-panel-reparent-reset") {
        var clicks = 0
        lateinit var child: CustomPanelAPI
        val clipHost = root.CustomPanel(
            Size.exact(100f, 100f),
            Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f)),
            overflow = Overflow.Clip
        ) {
            child = CustomPanel(
                Size.exact(60f, 40f),
                Modifier.anchor(Anchor.inside.topLeft.ofParent(260f, 0f)).onClick { clicks++ }
            )
        }
        frame()
        val plugin = StarUIPanelPlugin.getAttached(child)!!
        expect(plugin.culled, "panel outside clip container starts culled after render")

        // Move the culled panel out of the clip container into root (unclipped), and exercise the
        // hasAttachedPlugins == false fast-path in onRenderBefore so renderBelow must clear culled.
        clipHost.removeComponent(child)
        root.addComponent(child).inTL(200f, 200f)
        val savedAttached = StarUIPanelPlugin.hasAttachedPlugins
        StarUIPanelPlugin.hasAttachedPlugins = false
        try {
            frame()
        } finally {
            StarUIPanelPlugin.hasAttachedPlugins = savedAttached
        }

        expect(!plugin.culled, "plugin.culled resets to false after rendering outside any clip container")
        Input.sendList(root, Input.down(child.cx, child.cy))
        expect(clicks == 1, "reparented panel receives input after culled resets ($clicks)")
    }

    StarUITestSuite.group("input-faded-leaf-skipped") {
        val labelCounts = Counts()
        val buttonCounts = Counts()
        lateinit var label: UIComponentAPI
        lateinit var btn: UIComponentAPI
        root.CustomPanel(Size.exact(400f, 160f), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f))) {
            label = Text("Faded label", modifier = Modifier.counting(labelCounts).anchor(Anchor.inside.topLeft.ofParent(20f, 20f)))
            btn = Button("Faded button", Size.exact(140f, 30f),
                Modifier.counting(buttonCounts).anchor(Anchor.inside.topLeft.ofParent(20f, 80f))) {}
        }
        frame()

        // Opacity == 0f skips onProcessInputAfter on StarUI leaves.
        label.opacity = 0f
        btn.opacity = 0f
        Input.sendList(root, Input.move(label.cx, label.cy), Input.down(label.cx, label.cy), Input.up(label.cx, label.cy))
        Input.sendList(root, Input.move(btn.cx, btn.cy), Input.down(btn.cx, btn.cy), Input.up(btn.cx, btn.cy))
        expect(labelCounts.click == 0 && labelCounts.hover == 0,
            "leaf Label with opacity == 0f skips StarUI input handlers ($labelCounts)")
        expect(buttonCounts.hover == 0 && buttonCounts.enter == 0 && buttonCounts.outside == 0,
            "leaf Button with opacity == 0f skips StarUI input handlers ($buttonCounts)")

        // Restoring opacity re-enables input (vanilla Button consumes LMB down/up before @After, so check hover/enter).
        label.opacity = 1f
        btn.opacity = 1f
        Input.sendList(root, Input.move(label.cx, label.cy), Input.down(label.cx, label.cy), Input.up(label.cx, label.cy))
        Input.sendList(root, Input.move(btn.cx, btn.cy), Input.down(btn.cx, btn.cy), Input.up(btn.cx, btn.cy))
        expect(labelCounts.click == 1 && labelCounts.hover > 0,
            "leaf Label receives input once opacity is restored ($labelCounts)")
        expect(buttonCounts.hover > 0 && buttonCounts.enter == 1,
            "leaf Button receives input once opacity is restored ($buttonCounts)")

        // Faded-out fader also skips onProcessInputAfter on StarUI leaves.
        val labelFader = label.fader
        if (labelFader != null) {
            labelFader.forceOut()
            Input.sendList(root, Input.down(label.cx, label.cy))
            expect(labelCounts.click == 1, "leaf Label with faded-out fader skips StarUI input handlers ($labelCounts)")
            labelFader.forceIn()
            Input.sendList(root, Input.down(label.cx, label.cy))
            expect(labelCounts.click == 2, "leaf Label receives input once fader is forced back in ($labelCounts)")
        }
    }
}

fun registerHoverStateTests() {
    StarUITestSuite.group("input-hover-state") {
        // Modifier.hoverState: the onHoverEnter / onHoverExit pair into a state, read by the builder for the look
        val hovered = org.starficz.starui.UIState(false)
        var builds = 0
        lateinit var box: com.fs.starfarer.api.ui.CustomPanelAPI
        root.Column(Size.wrapContent(), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f))) {
            builds++
            val on = hovered.value
            box = Box(Size.exact(200f, 40f),
                Modifier.hoverState(hovered).background(if (on) java.awt.Color(40, 80, 100) else java.awt.Color.BLACK)) {
                Text(if (on) "hovered" else "not hovered")
            }
        }
        frame()
        val first = box
        Input.sendList(root, Input.move(box.cx, box.cy))
        frame()
        expect(hovered.peek(), "moving onto the component sets the state true")
        expect(builds == 2 && box === first, "the builder reading it runs again and keeps the component (builds $builds)")
        screenshot("hovered")
        Input.sendList(root, Input.move(box.cx + 5f, box.cy))
        frame()
        expect(hovered.peek() && builds == 2, "moving inside it changes nothing (builds $builds)")
        Input.sendList(root, Input.move(box.position.x - 50f, box.cy))
        frame()
        expect(!hovered.peek() && builds == 3, "leaving sets it false and the builder runs again (builds $builds)")
    }

    StarUITestSuite.group("input-clickable-and-hover-visuals") {
        StarUITesting.instantAnimations = true
        try {
            val enabled = UIState(true)
            var cardClicks = 0
            var behindClicks = 0
            lateinit var card: CustomPanelAPI
            root.Box(
                Size.exact(260f, 80f),
                Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f))
                    .background(Color(15, 15, 20))
                    .onClick { if (it.isLMBDownEvent) behindClicks++ }
            ) {
                card = Box(
                    Size.exact(180f, 44f),
                    Modifier.align(Alignment.Center)
                        .background(Color(20, 20, 30))
                        .hoverBackground(Color(40, 200, 60))
                        .hoverBorder(Color(220, 40, 40), 2f)
                        .clickable(enabled = enabled.value, clickSound = null, hoverSound = null, disabledClickSound = null) {
                            cardClicks++
                        }
                ) {
                    Text("Card", modifier = Modifier.align(Alignment.Center))
                }
            }
            frame()

            // LMB down arms without firing; LMB release inside fires once and consumes so behind sees 0 clicks.
            Input.sendList(root, Input.move(card.cx, card.cy))
            Input.sendList(root, Input.down(card.cx, card.cy))
            expect(cardClicks == 0, "clickable does not fire on LMB down ($cardClicks)")
            Input.sendList(root, Input.up(card.cx, card.cy))
            expect(cardClicks == 1, "clickable fires on LMB release inside bounds ($cardClicks)")
            expect(behindClicks == 0, "clickable consumes LMB press so parent behind does not fire ($behindClicks)")

            // Dragging off cancels the press cleanly.
            Input.sendList(root, Input.down(card.cx, card.cy))
            Input.sendList(root, Input.move(card.position.x - 40f, card.cy))
            Input.sendList(root, Input.up(card.position.x - 40f, card.cy))
            expect(cardClicks == 1, "dragging off before LMB release cancels clickable ($cardClicks)")

            // RMB is ignored by clickable.
            Input.sendList(root, Input.move(card.cx, card.cy))
            Input.sendList(root, Input.down(card.cx, card.cy, button = 1))
            Input.sendList(root, Input.up(card.cx, card.cy, button = 1))
            expect(cardClicks == 1, "RMB down/up does not trigger clickable ($cardClicks)")

            // Disabled clickable blocks callback and still consumes LMB.
            enabled.value = false
            frame()
            Input.sendList(root, Input.move(card.cx, card.cy))
            Input.sendList(root, Input.down(card.cx, card.cy))
            Input.sendList(root, Input.up(card.cx, card.cy))
            expect(cardClicks == 1, "disabled clickable ignores LMB click ($cardClicks)")
            expect(behindClicks == 0, "disabled clickable still consumes LMB ($behindClicks)")

            // Rebuild-free hoverBackground + hoverBorder inside LazyColumn rows (0 rebuilds on enter/exit).
            var rowBuilds = 0
            val rows = mutableMapOf<String, CustomPanelAPI>()
            root.LazyColumn(
                items = listOf("Row 0", "Row 1"),
                size = Size.exact(220f, 90f),
                modifier = Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 160f)),
                itemHeight = 40f,
                key = { it }
            ) { item ->
                rowBuilds++
                rows[item] = Row(
                    Size.fillMaxSize(),
                    Modifier.background(Color(20, 20, 30))
                        .hoverBackground(Color(40, 200, 60))
                        .hoverBorder(Color(220, 40, 40), 2f)
                ) {
                    Text(item)
                }
            }
            frame()
            val buildsAfterInit = rowBuilds
            val row0 = rows.getValue("Row 0")
            val resting = pixel(row0.cx, row0.cy)
            expect(resting.g < 80, "resting LazyColumn row is not green (got $resting)")

            Input.sendList(root, Input.move(row0.cx, row0.cy))
            frame()
            val hoveredCenter = pixel(row0.cx, row0.cy)
            val hoveredTopEdge = pixel(row0.cx, row0.position.y + row0.h - 1f)
            expect(hoveredCenter.g > 140 && hoveredCenter.r < 90, "hoverBackground paints green on LazyColumn row (got $hoveredCenter)")
            expect(hoveredTopEdge.r > 150 && hoveredTopEdge.g < 90, "hoverBorder paints red edge on LazyColumn row (got $hoveredTopEdge)")
            expect(rowBuilds == buildsAfterInit, "hover enter triggers 0 LazyColumn row rebuilds ($rowBuilds vs $buildsAfterInit)")

            Input.sendList(root, Input.move(row0.position.x - 30f, row0.cy))
            frame()
            val afterExit = pixel(row0.cx, row0.cy)
            expect(afterExit.g < 80, "hoverBackground clears on hover exit (got $afterExit)")
            expect(rowBuilds == buildsAfterInit, "hover exit triggers 0 LazyColumn row rebuilds ($rowBuilds vs $buildsAfterInit)")
            screenshot("final")
        } finally {
            StarUITesting.reset()
        }
    }
}
