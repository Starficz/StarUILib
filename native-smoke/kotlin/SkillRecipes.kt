// The recipes of the starsector-starui skill (skill/starsector-starui/references/recipes.md), compiled and run here so
// the skill never ships code that was not built and exercised. Keep the two in step: a change to a recipe changes
// both files.

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.ui.ButtonAPI
import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.CutStyle
import com.fs.starfarer.api.ui.LabelAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import com.fs.starfarer.api.ui.UIPanelAPI
import org.lwjgl.input.Keyboard
import org.lwjgl.opengl.GL11
import org.starficz.starui.*
import org.starficz.starui.components.*
import org.starficz.starui.modifier.*
import org.starficz.starui.vanilla.Font
import org.starficz.starui.vanilla.VanillaColors
import org.starficz.starui.vanilla.getChildrenNonCopy
import org.starficz.starui.vanilla.withAlpha
import org.starficz.starui.window.*
import java.awt.Color

// --- recipe: change row ---

/** "Label ........ old -> new": the old value gray and struck through, the new one in highlight. */
fun UIPanelAPI.ChangeRow(label: String, old: String, new: String) {
    Row(Size.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label)
        FlexSpacer()
        Text(old, color = VanillaColors.gray, modifier = Modifier.onRender { alpha ->
            // the strike line: text colour, 1 px, 2 px longer than the digits on each side; y up, from the bottom edge
            val lineY = (y + height / 2f).toInt().toFloat()
            val c = VanillaColors.text
            GL11.glDisable(GL11.GL_TEXTURE_2D)
            GL11.glColor4f(c.red / 255f, c.green / 255f, c.blue / 255f, alpha)
            GL11.glRectf(x - 2f, lineY, x + width + 2f, lineY + 1f)
            GL11.glEnable(GL11.GL_TEXTURE_2D)
        })
        Text(" -> ", color = VanillaColors.gray)
        Text(new, color = VanillaColors.highlight)
    }
}

// --- recipe: guarded button ---

/**
 * A button that stays in place when it is blocked: [reason] non-null greys it out and shows the reason in red on a
 * line under it whose 20 px are reserved also while the button is enabled, so nothing below it jumps.
 */
fun UIPanelAPI.GuardedButton(
    text: String, reason: String?, size: Size = Size.exact(120f, 20f), backgroundColor: Color = VanillaColors.dark,
    tooltip: String? = null, onClick: () -> Unit
): ButtonAPI {
    lateinit var button: ButtonAPI
    Column(spacing = 3f) {
        button = Button(text, size, backgroundColor = backgroundColor, enabled = reason == null,
            modifier = if (tooltip != null) Modifier.tooltip(tooltip) else Modifier) { onClick() }
        // its own width (the reason may be wider than the button), a fixed 20 px height
        Box(Size.mixed(Axis.WrapContent, Axis.Exact(20f))) {
            if (reason != null) Text(reason, color = VanillaColors.negative, modifier = Modifier.align(Alignment.CenterLeft))
        }
    }
    return button
}

// --- recipe: cost button ---

/**
 * A button with its price on the face: icon, label, amount (red when the player is short). The face is a Row laid
 * over an empty button; the button takes the click under it.
 */
fun UIPanelAPI.CostButton(
    label: String, iconSprite: String, amount: Int, affordable: Boolean, width: Float = 140f,
    cutStyle: CutStyle = CutStyle.ALL, backgroundColor: Color = VanillaColors.dark, onClick: () -> Unit
): ButtonAPI {
    lateinit var button: ButtonAPI
    Box(Size.exact(width, 20f)) {
        button = Button("", Size.fillMaxSize(), backgroundColor = backgroundColor, cutStyle = cutStyle, enabled = affordable) { onClick() }
        Row(modifier = Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, spacing = 4f) {
            Image(iconSprite, Size.exact(16f, 16f))
            Text(label, font = Font.ORBITRON_12_CONDENSED, color = if (affordable) VanillaColors.base else VanillaColors.gray)
            Text("$amount", color = if (affordable) VanillaColors.highlight else VanillaColors.negative)
        }
    }
    return button
}

// --- recipe: tabs ---

/** TOP cut buttons on one `UIState<Int>`: the selected tab bright on the opaque dark fill. */
fun UIPanelAPI.Tabs(labels: List<String>, selected: UIState<Int>, width: Float? = null, height: Float = 20f) {
    val rowSize = if (width != null) Size.wrapContent() else Size.fillMaxWidth(height = height)
    Row(rowSize, spacing = 2f) {
        val current = selected.value
        labels.forEachIndexed { i, label ->
            key(label) {
                val on = i == current
                val tabSize = if (width != null) Size.exact(width, height) else Size.fillMaxSize(1f)
                Button(label, tabSize, cutStyle = CutStyle.TOP,
                    color = if (on) VanillaColors.bright else VanillaColors.base,
                    backgroundColor = if (on) VanillaColors.dark.withAlpha(255) else VanillaColors.dark.withAlpha(153)) {
                    selected.value = i
                }
            }
        }
    }
}

// --- recipe: toggle bank and filter chips ---

/** Exclusive single-choice bank: equal whole-pixel widths at 22 px high so INSIGNIA_15 descenders never clip. */
fun <T> UIPanelAPI.ToggleBank(
    options: List<Pair<T, String>>, selected: UIState<T>, spacing: Float = 5f, height: Float = 22f
) {
    Row(Size.fillMaxWidth(height = height), spacing = spacing) {
        val current = selected.value
        for ((value, label) in options) {
            key(value ?: label) {
                AreaCheckbox(label, checked = value == current, size = Size.fillMaxSize(1f)) {
                    selected.value = value
                }
            }
        }
    }
}

/** Multi-select wrapping chip bank backed by a [Set], 22 px high per chip so INSIGNIA_15 descenders never clip. */
fun <T> UIPanelAPI.FilterChips(
    options: List<Pair<T, String>>, selected: UIState<Set<T>>, spacing: Float = 4f, height: Float = 22f
) {
    FlowRow(Size.fillMaxWidth(), spacing = spacing, crossAxisSpacing = spacing) {
        val current = selected.value
        for ((value, label) in options) {
            key(value ?: label) {
                val on = value in current
                AreaCheckbox(label, checked = on, size = Size.mixed(Axis.WrapContent, Axis.Exact(height))) {
                    selected.value = if (on) current - value else current + value
                }
            }
        }
    }
}

// --- recipe: stepper ---

/** Vanilla 20x20 `-` / value / `+` stepper; Shift steps x10 and Ctrl steps x100 when [allowModifiers] is true. */
fun UIPanelAPI.Stepper(
    value: UIState<Int>, range: IntRange, step: Int = 1, valueWidth: Float = 44f, allowModifiers: Boolean = true
) {
    fun delta(): Int {
        if (!allowModifiers) return step
        val ctrl = Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL)
        val shift = Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT)
        return step * when { ctrl -> 100; shift -> 10; else -> 1 }
    }
    Row(verticalAlignment = Alignment.CenterVertically, spacing = 4f) {
        val current = value.value
        val btn = Size.exact(20f, 20f)
        Button("-", btn, cutStyle = CutStyle.ALL, enabled = current > range.first) {
            value.value = (value.peek() - delta()).coerceIn(range)
        }
        Text("$current", Size.mixed(Axis.Exact(valueWidth), Axis.WrapContent), textAlign = TextAlign.Center,
            color = if (current > 0) VanillaColors.highlight else VanillaColors.gray)
        Button("+", btn, cutStyle = CutStyle.ALL, enabled = current < range.last) {
            value.value = (value.peek() + delta()).coerceIn(range)
        }
    }
}

// --- recipe: search bar ---

/** Filter bar: a [TextField] with Enter-to-submit and a flush 22x22 clear button beside it. */
fun UIPanelAPI.SearchBar(
    query: UIState<String>, placeholder: String = "Search...", onSubmit: ((String) -> Unit)? = null
) {
    Row(Size.fillMaxWidth(height = 22f), spacing = 2f, verticalAlignment = Alignment.CenterVertically) {
        TextField(query, Size.fillMaxSize(1f), placeholder = placeholder, onSubmit = onSubmit)
        Button("X", Size.exact(22f, 22f), cutStyle = CutStyle.ALL, enabled = query.value.isNotEmpty(),
            modifier = Modifier.tooltip("Clear search")) { query.value = "" }
    }
}

// --- recipe: confirm dialog ---

/** Canonical vanilla 500x130 confirmation dialog: Insignia 21 question with highlighted target, short verb on [G]. */
fun UIPanelAPI.ConfirmDialog(
    question: String,
    highlight: String? = null,
    detail: String? = null,
    confirmText: String = "Confirm",
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit
) {
    Dialog(onDismissRequest = onDismissRequest, size = Size.exact(500f, 130f),
        confirmText = confirmText, cancelText = "Cancel", onConfirm = onConfirm) {
        Column(Size.fillMaxWidth(), Modifier.align(Alignment.CenterLeft), spacing = 8f) {
            Text(question, Size.fillMaxWidth(), font = Font.INSIGNIA_21,
                highlightedText = highlight?.let { listOf(it to VanillaColors.highlight) })
            if (detail != null) Text(detail, Size.fillMaxWidth(), color = VanillaColors.gray)
        }
    }
}

// --- recipe: searchable picker dialog ---

/** Vanilla picker dialog: heading, filter field, whole-row lazy list, borderless selected-only rows. */
fun <T> UIPanelAPI.SearchablePickerDialog(
    title: String,
    items: List<T>,
    selected: UIState<T?>,
    query: UIState<String>,
    label: (T) -> String,
    detail: ((T) -> String)? = null,
    key: (T) -> Any = { it as Any },
    onDismissRequest: () -> Unit,
    onConfirm: (T) -> Unit,
    size: Size = Size.exact(460f, 380f),
    itemHeight: Float = 26f,
    confirmText: String = "Select"
) {
    Dialog(onDismissRequest = onDismissRequest, size = size, confirmText = confirmText, cancelText = "Cancel",
        onConfirm = { selected.peek()?.let(onConfirm) ?: onDismissRequest() }) { dialog ->
        Column(Size.fillMaxSize(), spacing = 6f) {
            SectionHeading(title)
            TextField(query, placeholder = "Filter...", onSubmit = {
                val q = query.peek().trim()
                val first = items.firstOrNull { q.isEmpty() || label(it).contains(q, ignoreCase = true) }
                if (first != null) { selected.value = first; dialog.confirm() }
            })
            Box(Size.fillMaxSize(), Modifier.background(Color.BLACK).border()) {
                val q = query.value.trim()
                val filtered = if (q.isEmpty()) items else items.filter { label(it).contains(q, ignoreCase = true) }
                if (filtered.isEmpty()) {
                    Text("No matches", modifier = Modifier.align(Alignment.Center), color = VanillaColors.gray)
                } else {
                    LazyColumn(filtered, Size.fillMaxSize(), Modifier.padding(right = ScrollTheme.SCROLLBAR_GUTTER),
                        itemHeight = itemHeight, key = key, fitWholeRows = true) { item ->
                        val sel = selected.value == item
                        Row(Size.fillMaxSize(),
                            Modifier.background(if (sel) VanillaColors.dark else Color.BLACK)
                                .hoverBackground()
                                .clickable { selected.value = item }
                                .padding(horizontal = 8f),
                            verticalAlignment = Alignment.CenterVertically, spacing = 8f) {
                            Text(label(item), Size.fillMaxWidth(1f),
                                color = if (sel) VanillaColors.bright else VanillaColors.base,
                                overflow = TextOverflow.Ellipsis)
                            if (detail != null) Text(detail(item), color = VanillaColors.gray)
                        }
                    }
                }
            }
        }
    }
}

// --- recipe: toast content ---

/** A toast like vanilla's intel notices: an icon, the title in the faction colour, the text in gray. */
fun UIPanelAPI.IntelToast(title: String, text: String, icon: String) {
    Row(spacing = 8f, verticalAlignment = Alignment.CenterVertically) {
        Image(icon, ImageSize.native(maxWidth = 32f, maxHeight = 32f))
        Column(spacing = 2f) {
            Text(title, font = Font.INSIGNIA_21, color = VanillaColors.base)
            Text(text, color = VanillaColors.gray)
        }
    }
}

/** A toast with a thin bar in [accent] down its left edge, the title in highlight, the text in gray. */
fun UIPanelAPI.AccentToast(title: String, text: String, accent: Color = VanillaColors.base) {
    Column(modifier = Modifier.padding(left = 11f).onRenderBelow { alpha ->
        GL11.glDisable(GL11.GL_TEXTURE_2D)
        GL11.glColor4f(accent.red / 255f, accent.green / 255f, accent.blue / 255f, alpha)
        GL11.glRectf(left, bottom, left + 3f, top)
        GL11.glEnable(GL11.GL_TEXTURE_2D)
    }, spacing = 2f) {
        Text(title, color = VanillaColors.highlight)
        Text(text, color = VanillaColors.gray)
    }
}

/** A toast like a small intel panel: vanilla's section heading bar over the text, [width] wide. */
fun UIPanelAPI.HeadingToast(title: String, text: String, width: Float = 280f) {
    Column(spacing = 4f) {
        SectionHeading(title, Size.exact(width, 20f))
        Text(text, Size.mixed(Axis.Exact(width), Axis.WrapContent))
    }
}

// --- checks ---

private fun recipeAt(x: Float, y: Float) = Modifier.anchor(Anchor.inside.topLeft.ofParent(x, y))

private fun TestContext.recipeClick(x: Float, y: Float) {
    Input.sendList(root, Input.move(x, y))
    NativeSmokeSupport.advance(root, 2)
    Input.sendList(root, Input.down(x, y))
    Input.sendList(root, Input.up(x, y))
    NativeSmokeSupport.advance(root, 2)
}

private fun TestContext.clickCenter(c: UIComponentAPI) {
    val p = c.position
    recipeClick(p.x + p.width / 2f, p.y + p.height / 2f)
}

fun registerSkillRecipeTests() {
    StarUITestSuite.group("skill-recipes") {
        val blocked = UIState<String?>(null)
        var clicks = 0
        var costClicks = 0
        lateinit var guarded: ButtonAPI
        lateinit var guardHolder: CustomPanelAPI
        lateinit var cost: ButtonAPI
        lateinit var costBox: CustomPanelAPI
        val tab = UIState(0)
        val mode = UIState("all")
        val tags = UIState(setOf("Frigate"))
        val count = UIState(0)
        val query = UIState("")
        val confirmOpen = UIState(false)
        var confirmed = false
        val pickerOpen = UIState(false)
        val pickerQuery = UIState("")
        val pickerSel = UIState<String?>(null)
        var picked: String? = null
        val pickerItems = listOf("Wolf", "Tempest", "Hammerhead", "Eagle", "Aurora", "Onslaught", "Paragon", "Conquest",
            "Odyssey", "Medusa", "Apogee", "Champion")
        lateinit var tabRow: CustomPanelAPI
        lateinit var bankBox: CustomPanelAPI
        lateinit var chipsBox: CustomPanelAPI
        lateinit var stepBox: CustomPanelAPI
        lateinit var searchBox: CustomPanelAPI
        val icon = Global.getSettings().getCommoditySpec("supplies").iconName
        root.Column(Size.exact(400f, 540f), recipeAt(40f, 40f).background(Color(20, 20, 30)), spacing = 8f) {
            ChangeRow("Days left", "48", "24")
            guardHolder = Column {
                guarded = GuardedButton("Train", blocked.value, tooltip = "Starts training") { clicks++ }
            }
            costBox = Box {
                cost = CostButton("Send", icon, 40, affordable = true) { costClicks++ }
            }
            tabRow = Box(Size.fillMaxWidth()) { Tabs(listOf("Teams (4/5)", "Charter"), tab) }
            bankBox = Box(Size.fillMaxWidth()) {
                ToggleBank(listOf("all" to "All", "combat" to "Combat", "civ" to "Civilian"), mode)
            }
            chipsBox = Box(Size.fillMaxWidth()) {
                FilterChips(listOf("Frigate", "Destroyer", "Cruiser", "Capital").map { it to it }, tags)
            }
            stepBox = Box { Stepper(count, 0..10) }
            searchBox = Box(Size.fillMaxWidth()) { SearchBar(query, placeholder = "Filter...") }
            if (confirmOpen.value) ConfirmDialog(
                question = "Dismiss Ilse Varga?", highlight = "Ilse Varga",
                detail = "Her skills will no longer apply.", confirmText = "Dismiss",
                onDismissRequest = { confirmOpen.value = false },
                onConfirm = { confirmed = true; confirmOpen.value = false }
            )
            if (pickerOpen.value) SearchablePickerDialog(
                title = "Select hull", items = pickerItems, selected = pickerSel, query = pickerQuery,
                label = { it }, onDismissRequest = { pickerOpen.value = false },
                onConfirm = { picked = it; pickerOpen.value = false }
            )
        }
        frame()

        val enabledHeight = guardHolder.position.height
        expect(guarded.isEnabled, "the guarded button is enabled without a reason")
        blocked.value = "Needs 40 more Supplies"
        frame()
        expect(!guarded.isEnabled, "a reason greys it out")
        near(guardHolder.position.height, enabledHeight, "and nothing jumps: the reason line was reserved")
        fun labels(p: UIPanelAPI): List<LabelAPI> = p.getChildrenNonCopy().flatMap {
            when (it) { is LabelAPI -> listOf(it); is UIPanelAPI -> labels(it); else -> emptyList() }
        }
        fun buttonsIn(p: UIPanelAPI): List<ButtonAPI> = p.getChildrenNonCopy().flatMap {
            when (it) { is ButtonAPI -> listOf(it); is UIPanelAPI -> buttonsIn(it); else -> emptyList() }
        }
        val reasonLabel = labels(guardHolder).first { it.text.startsWith("Needs") }
        expect(reasonLabel.position.height <= 20f, "the reason stays on one line (${reasonLabel.position.height})")

        val p = costBox.position
        recipeClick(p.x + p.width / 2f, p.y + p.height / 2f)
        expect(costClicks == 1, "a click on the cost button's face reaches the button under it ($costClicks)")

        val charter = buttonsIn(tabRow).first { it.text == "Charter" }.position
        recipeClick(charter.x + charter.width / 2f, charter.y + charter.height / 2f)
        frame()
        val tabs = buttonsIn(tabRow)
        expect(tab.value == 1, "a click on a tab selects it (${tab.value})")
        expect(tabs.size == 2 && tabs.all { it.position.width == 199f },
            "tabs split 400 px with 2 px spacing into 199 px integer widths (${tabs.map { it.position.width }})")

        // ToggleBank: 22 px tall, equal whole-pixel widths, clicking switches selection
        val bankBtns = buttonsIn(bankBox)
        expect(bankBtns.size == 3 && bankBtns.all { it.position.height == 22f },
            "toggle bank buttons are 22 px tall (${bankBtns.map { it.position.height }})")
        expect(bankBtns.all { it.position.width == 130f },
            "toggle bank buttons split 400 px with 2*5 px spacing into 130 px widths (${bankBtns.map { it.position.width }})")
        clickCenter(bankBtns[1])   // "Combat"
        frame()
        expect(mode.value == "combat", "clicking toggle bank switches mode (${mode.value})")

        // FilterChips: 22 px tall, clicking toggles Set membership
        val chipBtns = buttonsIn(chipsBox)
        expect(chipBtns.size == 4 && chipBtns.all { it.position.height == 22f },
            "filter chips are 22 px tall (${chipBtns.map { it.position.height }})")
        clickCenter(chipBtns[2])   // "Cruiser"
        frame()
        expect("Cruiser" in tags.value, "clicking filter chip adds to set (${tags.value})")

        // Stepper: disabled at lower bound, + increments, - decrements
        val stepBtns = buttonsIn(stepBox)
        val minusBtn = stepBtns.first { it.text == "-" }
        val plusBtn = stepBtns.first { it.text == "+" }
        expect(!minusBtn.isEnabled && plusBtn.isEnabled, "stepper disables - at lower limit")
        clickCenter(plusBtn)
        frame()
        expect(count.value == 1 && buttonsIn(stepBox).first { it.text == "-" }.isEnabled,
            "stepper + increments and enables - (${count.value})")

        // SearchBar: clear button disabled when empty, enabled with text, click clears
        val clearBtn0 = buttonsIn(searchBox).first { it.text == "X" }
        expect(!clearBtn0.isEnabled, "search clear button disabled while empty")
        query.value = "eagle"
        frame()
        val clearBtn1 = buttonsIn(searchBox).first { it.text == "X" }
        expect(clearBtn1.isEnabled, "search clear button enabled with text")
        clickCenter(clearBtn1)
        frame()
        expect(query.value.isEmpty(), "clicking search clear empties query (${query.value})")

        // ConfirmDialog and SearchablePickerDialog exercised against Layers.testHost
        val oldScale = Layers.fadeScale
        Layers.testHost = root
        Layers.fadeScale = 0f
        try {
            confirmOpen.value = true
            frame(); frame()
            val dismissBtn = root.find { it.kind == "Button" && it.text?.startsWith("Dismiss") == true }
            expect(dismissBtn != null, "ConfirmDialog renders Dismiss button")
            if (dismissBtn != null) {
                clickCenter(dismissBtn.component)
                frame(); frame()
            }
            expect(confirmed && !confirmOpen.value, "ConfirmDialog confirms and closes ($confirmed)")

            pickerOpen.value = true
            frame(); frame()
            pickerQuery.value = "Eagle"
            frame(); frame()
            val eagleRow = root.find { it.kind == "Text" && it.text == "Eagle" }
            expect(eagleRow != null, "SearchablePickerDialog filters to Eagle")
            if (eagleRow != null) {
                clickCenter(eagleRow.component)
                frame()
            }
            val selectBtn = root.find { it.kind == "Button" && it.text?.startsWith("Select") == true }
            expect(selectBtn != null, "SearchablePickerDialog renders Select button")
            if (selectBtn != null) {
                clickCenter(selectBtn.component)
                frame(); frame()
            }
            expect(picked == "Eagle" && !pickerOpen.value, "SearchablePickerDialog confirms picked item ($picked)")
        } finally {
            confirmOpen.value = false
            pickerOpen.value = false
            frame(); frame()
            Layers.testHost = null
            Layers.fadeScale = oldScale
        }
        log(root.dumpLayout())
        screenshot("final")
    }
}

fun registerToastRecipeTests() {
    StarUITestSuite.group("skill-recipes-toasts") {
        val icon = Global.getSettings().getCommoditySpec("supplies").iconName
        lateinit var intel: CustomPanelAPI
        lateinit var accent: CustomPanelAPI
        lateinit var heading: CustomPanelAPI
        root.Column(Size.wrapContent(), recipeAt(40f, 40f).background(Color(20, 20, 30)), spacing = 8f) {
            intel = Box { IntelToast("Not enough supplies", "Needs 40 more for the survey run.", icon) }
            accent = Box { AccentToast("Survey complete", "Halberd team found 3 ruins in Corvus.") }
            heading = Box { HeadingToast("Charter renewed", "Halberd survey team: 30 more days, and a long line that wraps.") }
        }
        frame()
        expect(intel.position.height >= 32f, "the intel toast is at least its 32 px icon high (${intel.position.height})")
        val accentTitle = labelsIn(accent).first { it.text == "Survey complete" }
        expect(accentTitle.position.x - accent.position.x >= 11f, "the accent toast's text clears its bar")
        near(heading.position.width, 280f, "the heading toast is its width wide")
        expect(labelsIn(heading).any { it.position.height > 20f }, "and its text wraps under the heading")

        val oldScale = Layers.fadeScale
        Layers.testHost = root
        Layers.fadeScale = 0f
        try {
            val toast = showToast(duration = 0f) { IntelToast("Charter renewed", "Halberd survey team: 30 more days.", icon) }
            frame(); frame()
            val panel = toast.panel!!
            expect(panel.position.width > 200f && toast.isOpen, "in a toast it is laid out in the toast's panel (${panel.position.width})")
            screenshot("in-toast")
            toast.close()
            frame(); frame()
        } finally {
            Layers.testHost = null
            Layers.fadeScale = oldScale
        }
        screenshot("final")
    }
}

private fun labelsIn(p: UIPanelAPI): List<LabelAPI> = p.getChildrenNonCopy().flatMap {
    when (it) { is LabelAPI -> listOf(it); is UIPanelAPI -> labelsIn(it); else -> emptyList() }
}
