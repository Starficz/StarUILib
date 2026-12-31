// Bound controls follow their native value through PatchLib hooks (TextFieldAPI.setText, ButtonAPI.setChecked,
// SliderAPI.setProgress), not by polling: a change shows in the state at once, whoever made it.
// Compiled in the same Kotlin module as the framework (run-test-suite.ps1), so `internal` members are reachable.

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.ui.ButtonAPI
import com.fs.starfarer.api.ui.SliderAPI
import com.fs.starfarer.api.ui.TextFieldAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import org.lwjgl.input.Keyboard
import org.starficz.starui.Anchor
import org.starficz.starui.components.*
import org.starficz.starui.modifier.anchor
import org.starficz.starui.modifier.background
import org.starficz.starui.modifier.Modifier
import org.starficz.starui.modifier.onLayout
import org.starficz.starui.modifier.PaddingValues
import org.starficz.starui.Size
import org.starficz.starui.StarUITheme
import org.starficz.starui.UIState
import org.starficz.starui.vanilla.asComponent
import org.starficz.starui.vanilla.Font
import org.starficz.starui.vanilla.measureTextSize
import org.starficz.starui.vanilla.ReflectionUtils.invoke
import java.awt.Color

private val HOOK_BG = Color(30, 40, 50)

private fun hookAt(x: Float, y: Float) = Modifier.anchor(Anchor.inside.topLeft.ofParent(x, y))

private fun TestContext.press(c: UIComponentAPI, x: Float = c.cx, y: Float = c.cy) {
    Input.sendList(root, Input.move(x, y))
    Input.sendList(root, Input.down(x, y))
    Input.sendList(root, Input.up(x, y))
    NativeSmokeSupport.advance(root, 2)
}

/** The x a drag must reach for [value] on a vanilla slider (6 px inset each side, as in its input handler). */
private fun SliderAPI.xFor(value: Float): Float {
    val c = asComponent
    return c.position.x + 6f + (value - rangeMin) / (rangeMax - rangeMin) * (c.w - 6f)
}

fun registerValueHookTests() {
    StarUITestSuite.group("hook-textfield-follows-settext") {
        val text = UIState("start")
        val tick = UIState(0)
        lateinit var field: TextFieldAPI
        root.Column(Size.wrapContent(), hookAt(40f, 40f).background(HOOK_BG)) {
            Text("tick ${tick.value}")
            field = TextField(text, size = Size.exact(200f, 24f))
        }
        frame()
        field.text = "from code"
        expect(text.peek() == "from code", "a setText call reaches the state at once, no frame needed (${text.peek()})")

        field.grabFocus()
        Input.sendList(root, Input.keyDown(Keyboard.KEY_X, 'x'))
        Input.sendList(root, Input.keyUp(Keyboard.KEY_X, 'x'))
        expect(text.peek() == "from codex", "typing reaches the state (${text.peek()})")

        tick.value = 1
        frame()
        val reused = field
        reused.text = "after rebuild"
        expect(text.peek() == "after rebuild", "the reused field is still bound after a rebuild (${text.peek()})")
        expect(text.observers.size == 1, "with one binding, not one per build (${text.observers.size})")

        text.value = "from state"
        frame()
        expect(field.text == "from state", "writing the state still updates the field (${field.text})")
    }

    StarUITestSuite.group("hook-checkbox-follows-setchecked") {
        val plain = UIState(false)
        val area = UIState(false)
        val groupA = UIState(true); val groupB = UIState(false)
        val group = FilterGroup()
        lateinit var box: ButtonAPI
        lateinit var areaBox: ButtonAPI
        lateinit var memberB: ButtonAPI
        root.Column(Size.wrapContent(), hookAt(40f, 40f).background(HOOK_BG), spacing = 4f) {
            box = Checkbox("plain", bind = plain)
            areaBox = AreaCheckbox("area", area, Size.exact(120f, 24f))
            AreaCheckbox("A", groupA, Size.exact(120f, 24f), buttonGroup = group)
            memberB = AreaCheckbox("B", groupB, Size.exact(120f, 24f), buttonGroup = group)
        }
        frame()

        box.isChecked = true
        expect(plain.peek(), "setChecked(true) from code reaches a Checkbox's state")
        areaBox.isChecked = true
        expect(area.peek(), "and an AreaCheckbox's")
        box.isChecked = false
        expect(!plain.peek(), "unchecking from code too")

        press(box)
        expect(plain.peek() && box.isChecked, "a click still toggles it (state ${plain.peek()}, box ${box.isChecked})")

        memberB.isChecked = true
        expect(groupB.peek(), "setChecked on a group member reaches its state")
        press(memberB)
        expect(groupB.peek() && !groupA.peek(), "and clicks keep the group's rules (a=${groupA.peek()} b=${groupB.peek()})")
    }

    StarUITestSuite.group("hook-slider-binding") {
        val value = UIState(50f)
        val stepped = UIState(0f)
        var layouts = 0
        lateinit var slider: org.starficz.starui.vanilla.BoxedUISlider
        lateinit var snapping: SliderAPI
        root.Column(Size.wrapContent(), hookAt(40f, 40f).background(HOOK_BG).onLayout { layouts++ }, spacing = 10f) {
            Text("value")
            slider = Slider(value, valueRange = 0f..100f, text = "Value")
            snapping = Slider(stepped, valueRange = 0f..100f, step = 10f)
        }
        frame()
        near(slider.progress, 50f, "the slider starts at the state's value")
        near(slider.asComponent.w, 200f, "at its default width")
        expect(slider.position === slider.asComponent.position && slider.parent === slider.asComponent.parent,
            "Slider returns a box that is the component itself (same position and parent)")

        slider.progress = 40f
        near(value.peek(), 40f, "setProgress from code reaches the state at once")

        value.value = 70f
        frame()
        near(slider.progress, 70f, "writing the state moves the slider")

        // A real drag: press at 25 %, move to 80 %, release there.
        val y = slider.asComponent.cy
        Input.sendList(root, Input.move(slider.xFor(25f), y))
        Input.sendList(root, Input.down(slider.xFor(25f), y))
        near(value.peek(), 25f, "pressing on the bar sets the value there", tolerance = 1f)
        Input.sendList(root, Input.move(slider.xFor(80f), y))
        near(value.peek(), 80f, "dragging follows the mouse", tolerance = 1f)
        Input.sendList(root, Input.up(slider.xFor(80f), y))
        NativeSmokeSupport.advance(root, 2)
        near(value.peek(), 80f, "and the value stays where it was released", tolerance = 1f)

        val sy = snapping.asComponent.cy
        Input.sendList(root, Input.move(snapping.xFor(27f), sy))
        Input.sendList(root, Input.down(snapping.xFor(27f), sy))
        Input.sendList(root, Input.up(snapping.xFor(27f), sy))
        NativeSmokeSupport.advance(root, 2)
        near(stepped.peek(), 30f, "with step = 10 a drag to 27 snaps the state to 30")
        near(snapping.progress, 30f, "and the slider to it")

        value.value = 150f
        frame()
        near(slider.progress, 100f, "a state above the range shows the slider full")
        expect(value.peek() == 150f, "without the state being rewritten (${value.peek()})")

        // The slider rewrites its own value label every frame; that must not re-run the layout every frame.
        frame()
        val before = layouts
        NativeSmokeSupport.advance(root, 10)
        expect(layouts == before, "ten frames of an idle slider cause no layout passes (${layouts - before})")
        screenshot("final")
    }

    StarUITestSuite.group("hook-progressbar-follows-value") {
        val progress = UIState(20f)
        lateinit var bar: SliderAPI
        root.Column(Size.wrapContent(), hookAt(40f, 40f).background(HOOK_BG), spacing = 6f) {
            Text("progress ${progress.value.toInt()}")
            bar = ProgressBar(progress.value, animate = false)
        }
        frame()
        val first = bar
        near(bar.progress, 20f, "the bar starts at the value")
        near(bar.asComponent.h, 12f, "at its default height")

        progress.value = 60f
        frame()
        expect(bar === first, "a rebuild reuses the native bar")
        near(bar.progress, 60f, "which shows the new value")

        press(bar.asComponent, bar.xFor(90f))
        near(bar.progress, 60f, "the player can't drag a progress bar")
        screenshot("final")
    }

    StarUITestSuite.group("hook-slider-defaults-and-format") {
        val plain = UIState(50f)
        val formatted = UIState(70f)
        val custom = UIState(true)
        var fmtBuilds = 0
        lateinit var defaultSlider: org.starficz.starui.vanilla.BoxedUISlider
        lateinit var defaultBar: org.starficz.starui.vanilla.BoxedUISlider
        lateinit var fmtSlider: org.starficz.starui.vanilla.BoxedUISlider
        lateinit var reusedSlider: org.starficz.starui.vanilla.BoxedUISlider
        val standardBar = Global.getSettings().getColor("progressBarStandardColor")
        val brightWidget = Global.getSettings().getColor("widgetBorderColorBright")

        root.Column(Size.wrapContent(), hookAt(40f, 40f).background(HOOK_BG), spacing = 8f) {
            defaultSlider = Slider(plain, Size.exact(200f, 22f), valueRange = 0f..100f)
            defaultBar = ProgressBar(40f, Size.exact(200f, 14f))
            Column(Size.wrapContent()) {
                fmtBuilds++
                fmtSlider = Slider(formatted, Size.exact(200f, 22f), valueRange = 0f..100f, step = 10f,
                    labelFormat = { "CR ${it.toInt()}%" })
            }
            Column(Size.wrapContent()) {
                reusedSlider = if (custom.value) {
                    Slider(plain, Size.exact(200f, 22f), valueRange = 0f..100f,
                        barColor = Color(200, 40, 40), labelFormat = { "X" })
                } else {
                    Slider(plain, Size.exact(200f, 22f), valueRange = 0f..100f, text = "Plain")
                }
            }
        }
        frame()

        expect(defaultSlider.barColor == standardBar, "Slider defaults barColor to progressBarStandardColor (got ${defaultSlider.barColor})")
        expect(defaultSlider.widgetColor == brightWidget, "Slider defaults widgetColor to widgetBorderColorBright (got ${defaultSlider.widgetColor})")
        expect(defaultBar.barColor == standardBar, "ProgressBar defaults barColor to progressBarStandardColor (got ${defaultBar.barColor})")

        expect(fmtSlider.isShowLabelOnly && !fmtSlider.isShowNoText, "labelFormat enables showLabelOnly")
        expect(fmtSlider.value.text == "CR 70%", "initial labelFormat text matches state (got '${fmtSlider.value.text}')")

        val fy = fmtSlider.asComponent.cy
        Input.sendList(root, Input.move(fmtSlider.xFor(30f), fy))
        Input.sendList(root, Input.down(fmtSlider.xFor(30f), fy))
        Input.sendList(root, Input.up(fmtSlider.xFor(30f), fy))
        frame()
        expect(fmtSlider.value.text == "CR 30%", "drag updates labelFormat text in place (got '${fmtSlider.value.text}')")
        expect(fmtBuilds == 1, "drag with labelFormat triggers 0 scope rebuilds ($fmtBuilds)")

        formatted.value = 90f
        frame()
        expect(fmtSlider.value.text == "CR 90%", "state write updates labelFormat text in place (got '${fmtSlider.value.text}')")
        expect(fmtBuilds == 1, "state write with labelFormat triggers 0 scope rebuilds ($fmtBuilds)")

        val firstReused = reusedSlider
        expect(firstReused.barColor == Color(200, 40, 40) && firstReused.isShowLabelOnly, "custom slider starts with custom color and showLabelOnly")
        custom.value = false
        frame()
        expect(reusedSlider === firstReused, "rebuilt Slider reuses the same BoxedUISlider")
        expect(reusedSlider.barColor == standardBar, "reused Slider resets barColor back to progressBarStandardColor (got ${reusedSlider.barColor})")
        expect(!reusedSlider.isShowLabelOnly, "reused Slider clears showLabelOnly when labelFormat is removed")
        screenshot("final")
    }

    StarUITestSuite.group("hook-textfield-submit-and-height") {
        val text = UIState("alpha")
        val mode = UIState(0)
        val enabled = UIState(true)
        val submittedA = mutableListOf<String>()
        val submittedB = mutableListOf<String>()
        var refocusOnSubmit = false
        lateinit var field: TextFieldAPI
        root.Column(Size.exact(240f, 120f), hookAt(40f, 40f).background(HOOK_BG), spacing = 6f) {
            val m = mode.value
            val on = enabled.value
            field = when (m) {
                0 -> TextField(text, placeholder = "Enter value", enabled = on) { s ->
                    submittedA += s
                    if (refocusOnSubmit) field.grabFocus(false)
                }
                1 -> TextField(text, placeholder = "Enter value", enabled = on) { s -> submittedB += s }
                else -> TextField(text, placeholder = "Enter value", enabled = on)
            }
        }
        frame()

        near(field.h, 22f, "default TextField wrap height is 22 px (vertical contentPadding = 1f)")
        expect(field.invoke("isCallTabPressedOnEnter") == true, "onSubmit sets callTabPressedOnEnter=true to suppress buzz")

        // Unfocused Enter does not fire onSubmit.
        Input.sendList(root, Input.keyDown(Keyboard.KEY_RETURN))
        Input.sendList(root, Input.keyUp(Keyboard.KEY_RETURN))
        expect(submittedA.isEmpty(), "unfocused Enter does not fire onSubmit ($submittedA)")

        // Focused KEY_RETURN fires onSubmit, consumes event, and releases focus.
        field.grabFocus(false)
        val enterEvent = Input.keyDown(Keyboard.KEY_RETURN)
        Input.sendList(root, enterEvent)
        Input.sendList(root, Input.keyUp(Keyboard.KEY_RETURN))
        expect(submittedA == listOf("alpha"), "focused KEY_RETURN fires onSubmit with current text ($submittedA)")
        expect(enterEvent.isConsumed, "focused KEY_RETURN event is consumed")
        expect(!field.hasFocus(), "focused KEY_RETURN releases focus after submit")

        // Focused KEY_NUMPADENTER also fires onSubmit, and callback can call grabFocus() cleanly.
        text.value = "beta"
        refocusOnSubmit = true
        field.grabFocus(false)
        Input.sendList(root, Input.keyDown(Keyboard.KEY_NUMPADENTER))
        Input.sendList(root, Input.keyUp(Keyboard.KEY_NUMPADENTER))
        expect(submittedA == listOf("alpha", "beta"), "focused KEY_NUMPADENTER fires onSubmit ($submittedA)")
        expect(field.hasFocus(), "grabFocus() called inside onSubmit persists after vanilla releaseFocus")
        refocusOnSubmit = false

        // Typing + Enter in the same event batch delivers the updated text.
        Input.sendList(root, Input.keyDown(Keyboard.KEY_X, 'x'), Input.keyDown(Keyboard.KEY_RETURN))
        expect(submittedA.lastOrNull() == "betax", "same-frame type + Enter submits updated text ($submittedA)")

        // Disabled field ignores Enter and does not fire onSubmit.
        enabled.value = false
        frame()
        field.grabFocus(false)
        Input.sendList(root, Input.keyDown(Keyboard.KEY_RETURN))
        expect(submittedA.size == 3, "disabled TextField does not fire onSubmit ($submittedA)")
        enabled.value = true
        frame()

        // Reuse updates onSubmit to the new closure without firing the old one.
        val firstField = field
        mode.value = 1
        frame()
        expect(field === firstField, "rebuild reuses the same TextFieldAPI")
        field.grabFocus(false)
        Input.sendList(root, Input.keyDown(Keyboard.KEY_RETURN))
        expect(submittedA.size == 3 && submittedB == listOf("betax"),
            "reused TextField fires only the new onSubmit closure (A=$submittedA, B=$submittedB)")

        // Removing onSubmit clears callback and resets callTabPressedOnEnter back to false.
        mode.value = 2
        frame()
        expect(field === firstField, "removing onSubmit still reuses the same TextFieldAPI")
        expect(field.invoke("isCallTabPressedOnEnter") == false, "removing onSubmit resets callTabPressedOnEnter=false")
        field.grabFocus(false)
        Input.sendList(root, Input.keyDown(Keyboard.KEY_RETURN))
        expect(submittedA.size == 3 && submittedB.size == 1, "cleared onSubmit does not fire old closures")
    }

    StarUITestSuite.group("hook-slider-onvaluechange") {
        val value = UIState(50f)
        val gen = UIState(0)
        val changesA = mutableListOf<Float>()
        val changesB = mutableListOf<Float>()
        lateinit var slider: org.starficz.starui.vanilla.BoxedUISlider
        root.Column(Size.wrapContent(), hookAt(40f, 40f).background(HOOK_BG)) {
            val g = gen.value
            slider = if (g == 0) {
                Slider(value, Size.exact(200f, 24f), valueRange = 0f..100f, step = 10f) { changesA += it }
            } else {
                Slider(value, Size.exact(200f, 24f), valueRange = 0f..100f, step = 10f) { changesB += it }
            }
        }
        frame()
        expect(changesA.isEmpty(), "initial Slider build does not fire onValueChange ($changesA)")

        // Programmatic state writes must NOT trigger onValueChange.
        value.value = 20f
        frame()
        near(slider.progress, 20f, "programmatic state write updates Slider bar")
        expect(changesA.isEmpty(), "programmatic bind.value write does NOT fire onValueChange ($changesA)")

        // User drag DOES trigger onValueChange with snapped value (and does not duplicate on mouse-up at same value).
        val sy = slider.asComponent.cy
        Input.sendList(root, Input.move(slider.xFor(68f), sy))
        Input.sendList(root, Input.down(slider.xFor(68f), sy))
        Input.sendList(root, Input.up(slider.xFor(68f), sy))
        frame()
        near(value.peek(), 70f, "drag to 68 snaps state to 70")
        expect(changesA == listOf(70f), "user drag fires onValueChange once with snapped value 70 ($changesA)")

        // Reuse updates onValueChange cleanly without leaking the old closure.
        val firstSlider = slider
        gen.value = 1
        frame()
        expect(slider === firstSlider, "rebuild reuses the same BoxedUISlider")
        value.value = 40f
        frame()
        expect(changesA.size == 1 && changesB.isEmpty(), "programmatic write after reuse does not fire either callback")

        Input.sendList(root, Input.move(slider.xFor(92f), sy))
        Input.sendList(root, Input.down(slider.xFor(92f), sy))
        Input.sendList(root, Input.up(slider.xFor(92f), sy))
        frame()
        expect(changesA.size == 1 && changesB == listOf(90f),
            "drag after reuse fires only the new onValueChange closure (A=$changesA, B=$changesB)")
    }

    StarUITestSuite.group("hook-checkbox-intrinsic-sizing") {
        expect(StarUITheme.Default.checkbox.contentPadding == PaddingValues.Zero,
            "CheckboxTheme.contentPadding defaults to PaddingValues.Zero")
        val label = "Auto-resolve"
        val (tw, th) = measureTextSize(label, Font.INSIGNIA_15)
        lateinit var tiny: ButtonAPI
        lateinit var small: ButtonAPI
        lateinit var large: ButtonAPI
        lateinit var bareTiny: ButtonAPI
        lateinit var bareSmall: ButtonAPI
        lateinit var bareLarge: ButtonAPI
        lateinit var row: com.fs.starfarer.api.ui.CustomPanelAPI
        lateinit var rowCb: ButtonAPI
        lateinit var rightSibling: com.fs.starfarer.api.ui.CustomPanelAPI

        root.Column(Size.wrapContent(), hookAt(40f, 40f).background(HOOK_BG), spacing = 6f) {
            tiny = Checkbox(label, checkboxSize = ButtonAPI.UICheckboxSize.TINY)
            small = Checkbox(label, checkboxSize = ButtonAPI.UICheckboxSize.SMALL)
            large = Checkbox(label, checkboxSize = ButtonAPI.UICheckboxSize.LARGE)
            bareTiny = Checkbox(null, checkboxSize = ButtonAPI.UICheckboxSize.TINY)
            bareSmall = Checkbox("", checkboxSize = ButtonAPI.UICheckboxSize.SMALL)
            bareLarge = Checkbox(null, checkboxSize = ButtonAPI.UICheckboxSize.LARGE)
            row = Row(Size.wrapContent(), spacing = 0f) {
                rowCb = Checkbox(label)
                rightSibling = Spacer(Size.exact(40f, 20f), Modifier.background(Color(60, 140, 200)))
            }
        }
        frame()

        near(tiny.w, 12f + 5f + tw, "TINY checkbox width = 12 + 5 + tw")
        near(tiny.h, maxOf(th, 12f), "TINY checkbox height = max(th, 12)")
        near(small.w, 20f + 5f + tw, "SMALL checkbox width = 20 + 5 + tw (zero trailing slack)")
        near(small.h, 20f, "SMALL checkbox height = 20 px")
        near(large.w, 28f + 5f + tw, "LARGE checkbox width = 28 + 5 + tw")
        near(large.h, 28f, "LARGE checkbox height = 28 px")

        near(bareTiny.w, 12f, "unlabeled TINY checkbox width = 12 (no label gap)")
        near(bareTiny.h, 12f, "unlabeled TINY checkbox height = 12")
        near(bareSmall.w, 20f, "empty-string SMALL checkbox width = 20 (no label gap)")
        near(bareSmall.h, 20f, "empty-string SMALL checkbox height = 20")
        near(bareLarge.w, 28f, "unlabeled LARGE checkbox width = 28 (no label gap)")
        near(bareLarge.h, 28f, "unlabeled LARGE checkbox height = 28")

        near(rightSibling.relLeft(row), rowCb.w, "right sibling starts cleanly at rowCb.w with no overlap or slack")
        near(row.w, rowCb.w + 40f, "row wraps checkbox + sibling tightly")
        screenshot("final")
    }
}
