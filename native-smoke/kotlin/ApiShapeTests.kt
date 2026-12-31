// The API clean-up: a control's own contentPadding (themeable) with Modifier.padding added on top, a ButtonGroup
// needing bound states, an untitled Section, and sizes that fill one axis at an exact other.
// Compiled in the same Kotlin module as the framework (run-test-suite.ps1), so `internal` members are reachable.

import com.fs.starfarer.api.ui.ButtonAPI
import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.LabelAPI
import com.fs.starfarer.api.ui.TextFieldAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import org.lwjgl.input.Keyboard
import org.starficz.starui.Anchor
import org.starficz.starui.components.*
import org.starficz.starui.modifier.*
import org.starficz.starui.Size
import org.starficz.starui.StarUITheme
import org.starficz.starui.UIState
import org.starficz.starui.vanilla.BoxedUISlider
import org.starficz.starui.vanilla.ButtonFont
import org.starficz.starui.vanilla.isEnabled
import org.starficz.starui.vanilla.measureTextSize
import java.awt.Color

private fun shapeAt(x: Float, y: Float) = Modifier.anchor(Anchor.inside.topLeft.ofParent(x, y))

private fun TestContext.clickShape(c: UIComponentAPI) {
    Input.sendList(root, Input.move(c.cx, c.cy))
    Input.sendList(root, Input.down(c.cx, c.cy))
    Input.sendList(root, Input.up(c.cx, c.cy))
    NativeSmokeSupport.advance(root, 2)
}

fun registerApiShapeTests() {
    StarUITestSuite.group("api-content-padding") {
        val (textW, textH) = measureTextSize("Go", ButtonFont.ORBITRON_12_CONDENSED.font)
        lateinit var plain: ButtonAPI; lateinit var bare: ButtonAPI; lateinit var padded: ButtonAPI; lateinit var themed: ButtonAPI
        val fat = StarUITheme.Default.copy(button = StarUITheme.Default.button.copy(contentPadding = PaddingValues.all(20f)))
        root.Column(Size.wrapContent(), shapeAt(40f, 40f), spacing = 4f) {
            plain = Button("Go")
            bare = Button("Go", contentPadding = PaddingValues.Zero)
            padded = Button("Go", modifier = Modifier.padding(5f))
            Theme(fat) { themed = Button("Go") }
        }
        frame()
        near(plain.w, textW + 20f, "a button is its label plus the theme's content padding (10 a side)")
        near(plain.h, textH + 8f, "and 4 above and below")
        near(bare.w, textW, "contentPadding = Zero leaves just the label")
        near(padded.w, textW + 20f + 10f, "Modifier.padding adds to the content padding")
        near(themed.w, textW + 40f, "the theme sets the default content padding")
        screenshot("final")
    }

    StarUITestSuite.group("api-buttongroup-needs-bind") {
        val error = thrown { root.Column(Size.wrapContent(), shapeAt(40f, 40f)) { Checkbox("grouped", buttonGroup = FilterGroup()) } }
        expect(error is IllegalArgumentException && error.message?.contains("bind") == true,
            "a button in a FilterGroup without bind fails with a message naming bind (got $error)")
    }

    StarUITestSuite.group("api-section-untitled-and-fill-sizes") {
        lateinit var section: CustomPanelAPI
        lateinit var bar: CustomPanelAPI
        root.Column(Size.exact(300f, 200f), shapeAt(40f, 40f)) {
            section = Section(null, contentPadding = PaddingValues.all(6f)) {
                bar = Spacer(Size.fillMaxWidth(height = 12f), Modifier.background(Color(200, 140, 60)))
            }
        }
        frame()
        expect(section.getChildrenCopy2().none { it is LabelAPI }, "a Section with a null title has no heading")
        // plus the section's 1 px border on every side
        near(bar.relTop(section), 1f + 6f, "its content starts at the content padding, inside the border")
        near(bar.w, 300f - 2f - 12f, "Size.fillMaxWidth(height =) fills the width inside the border and padding")
        near(bar.h, 12f, "at the exact height")
        near(section.h, 2f + 12f + 12f, "and the section wraps it")
        screenshot("final")
    }

    StarUITestSuite.group("api-stateless-toggles") {
        val selected = UIState<String?>("Alpha")
        val flag = UIState(false)
        var allowToggle = false
        var radioBuilds = 0
        var lastRequested: Boolean? = null
        lateinit var alpha: ButtonAPI
        lateinit var beta: ButtonAPI
        lateinit var cb: ButtonAPI
        root.Column(Size.wrapContent(), shapeAt(40f, 40f), spacing = 6f) {
            Row(spacing = 4f) {
                radioBuilds++
                val cur = selected.value
                alpha = AreaCheckbox("Alpha", cur == "Alpha", Size.exact(90f, 24f)) { selected.value = "Alpha" }
                beta = AreaCheckbox("Beta", cur == "Beta", Size.exact(90f, 24f)) { selected.value = "Beta" }
            }
            cb = Checkbox("Gate", flag.value) { next ->
                lastRequested = next
                if (allowToggle) flag.value = next
            }
        }
        frame()
        val firstAlpha = alpha
        val firstBeta = beta
        val firstCb = cb
        expect(alpha.isChecked && !beta.isChecked, "stateless AreaCheckbox reflects initial selection")

        // Clicking the already-selected radio option writes the same UIState value (no rebuild) and must stay checked.
        clickShape(alpha)
        frame()
        expect(alpha.isChecked && !beta.isChecked, "clicking already-selected AreaCheckbox keeps it checked without rebuild")
        expect(radioBuilds == 1, "no rebuild occurred on no-op radio click ($radioBuilds)")

        clickShape(beta)
        frame()
        expect(selected.peek() == "Beta" && !alpha.isChecked && beta.isChecked, "clicking Beta switches selection cleanly")
        expect(alpha === firstAlpha && beta === firstBeta, "stateless AreaCheckbox reuses the same ButtonAPI instances")

        // Declining a stateless Checkbox click restores the controlled checked value instead of drifting out of sync.
        clickShape(cb)
        frame()
        expect(lastRequested == true && !cb.isChecked, "declined stateless Checkbox click stays unchecked (requested=$lastRequested)")

        allowToggle = true
        clickShape(cb)
        frame()
        expect(flag.peek() && cb.isChecked && cb === firstCb, "accepted stateless Checkbox click updates state and reuses ButtonAPI")
    }

    StarUITestSuite.group("api-controls-enabled") {
        val enabled = UIState(false)
        val areaState = UIState(false)
        val cbState = UIState(false)
        val fieldState = UIState("init")
        val sliderState = UIState(25f)
        var btnClicks = 0
        lateinit var btn: ButtonAPI
        lateinit var area: ButtonAPI
        lateinit var cb: ButtonAPI
        lateinit var field: TextFieldAPI
        lateinit var slider: BoxedUISlider
        root.Column(Size.wrapContent(), shapeAt(40f, 40f), spacing = 6f) {
            val on = enabled.value
            btn = Button("Act", Size.exact(120f, 24f), enabled = on) { btnClicks++ }
            area = AreaCheckbox("Mode", areaState, Size.exact(120f, 24f), enabled = on)
            cb = Checkbox("Opt", cbState, enabled = on)
            field = TextField(fieldState, Size.exact(160f, 24f), enabled = on)
            slider = Slider(sliderState, Size.exact(160f, 22f), valueRange = 0f..100f, enabled = on)
        }
        frame()
        val origBtn = btn; val origArea = area; val origCb = cb; val origField = field; val origSlider = slider
        expect(!btn.isEnabled && !area.isEnabled && !cb.isEnabled && !field.isEnabled && !slider.isEnabled,
            "all 5 controls start disabled")

        clickShape(btn)
        expect(btnClicks == 0, "disabled Button ignores clicks ($btnClicks)")

        field.grabFocus()
        Input.sendList(root, Input.keyDown(Keyboard.KEY_A, 'a'))
        Input.sendList(root, Input.keyUp(Keyboard.KEY_A, 'a'))
        expect(!field.hasFocus() && fieldState.peek() == "init", "disabled TextField releases focus and ignores typing (${fieldState.peek()})")

        val dragX = slider.position.x + 6f + 0.8f * (slider.w - 6f)
        Input.sendList(root, Input.move(dragX, slider.cy))
        Input.sendList(root, Input.down(dragX, slider.cy))
        Input.sendList(root, Input.up(dragX, slider.cy))
        near(sliderState.peek(), 25f, "disabled Slider ignores drag")

        enabled.value = true
        frame()
        expect(btn === origBtn && area === origArea && cb === origCb && field === origField && slider === origSlider,
            "toggling enabled reuses every native control in place")
        expect(btn.isEnabled && area.isEnabled && cb.isEnabled && field.isEnabled && slider.isEnabled,
            "all 5 controls become enabled")

        clickShape(btn)
        expect(btnClicks == 1, "re-enabled Button fires clicks ($btnClicks)")

        Input.sendList(root, Input.move(dragX, slider.cy))
        Input.sendList(root, Input.down(dragX, slider.cy))
        Input.sendList(root, Input.up(dragX, slider.cy))
        expect(sliderState.peek() > 70f, "re-enabled Slider responds to drag (${sliderState.peek()})")
    }
}
