package org.starficz.staruisamples.showcase

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.ui.ButtonAPI
import com.fs.starfarer.api.ui.CutStyle
import com.fs.starfarer.api.ui.UIPanelAPI
import org.lwjgl.input.Keyboard
import org.lwjgl.opengl.GL11
import org.starficz.starui.*
import org.starficz.starui.components.*
import org.starficz.starui.modifier.*
import org.starficz.starui.vanilla.*
import org.starficz.starui.window.Dialog
import org.starficz.starui.window.showToast
import java.awt.Color

// The recipes of the agent skill's references/recipes.md, each next to a use of it. Keep the three copies (recipes.md,
// the suite's SkillRecipes.kt, this file) the same.

private const val FILE = "RecipePages.kt"

// snippet: change-row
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
// end snippet

// snippet: guarded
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

private val stock = UIState(25)
// end snippet

// snippet: cost-button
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
// end snippet

// snippet: tabs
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

private val tab = UIState(0)
// end snippet

// snippet: toggle-bank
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

private val toggleMode = UIState("all")
private val hullTags = UIState(setOf("Frigate", "Destroyer"))
// end snippet

// snippet: stepper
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

private val stepCount = UIState(5)
// end snippet

// snippet: search-bar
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

private val searchQuery = UIState("")
private val lastSubmitted = UIState("")
// end snippet

// snippet: confirm-dialog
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

private val confirmOpen = UIState(false)
private val officerDismissed = UIState(false)
// end snippet

// snippet: picker-dialog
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

private val pickerHulls = listOf(
    "Wolf" to "Frigate", "Tempest" to "Frigate", "Hammerhead" to "Destroyer", "Sunder" to "Destroyer",
    "Eagle" to "Cruiser", "Aurora" to "Cruiser", "Apogee" to "Cruiser", "Champion" to "Cruiser",
    "Onslaught" to "Capital", "Paragon" to "Capital", "Conquest" to "Capital", "Odyssey" to "Capital"
)
private val pickerOpen = UIState(false)
private val pickerQuery = UIState("")
private val pickerSelected = UIState<Pair<String, String>?>(null)
private val pickerChosen = UIState<String?>(null)
// end snippet

// snippet: toasts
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
// end snippet

private val recipes = Page("Recipes", "Recipes",
    "Small component functions for parts StarUI has no component for, built from its components. Copy them into a " +
        "mod and rename freely.", FILE) {

    card("Change row", "change-row", "A value before and after a change, the old one struck through.") {
        // snippet: change-row
        ChangeRow("Max burn", "9", "10")
        ChangeRow("Supplies a month", "48", "52")
        // end snippet
    }

    card("Guarded button", "guarded",
        "A blocked button stays in place, grey, with its reason on a line that keeps its height when there is none.") {
        // snippet: guarded
        Row(spacing = 6f) {
            Button("+10 supplies") { stock.value += 10 }
            Button("-10") { stock.value = maxOf(0, stock.value - 10) }
        }
        val short = 40 - stock.value
        GuardedButton("Train", reason = if (short > 0) "Needs $short more supplies" else null) { stock.value -= 40 }
        Text("Supplies: ${stock.value}", color = VanillaColors.gray)
        // end snippet
    }

    card("Cost button", "cost-button", "One cost on its button: icon, label and amount, red when the player is short.") {
        // snippet: cost-button
        val supplies = Global.getSettings().getCommoditySpec("supplies").iconName
        Row(spacing = 6f) {
            CostButton("Send", supplies, 40, affordable = true) { }
            CostButton("Send", supplies, 400, affordable = false) { }
        }
        // end snippet
    }

    card("Tabs", "tabs", "TOP cut buttons, equal whole-pixel widths by default, a divider under them.") {
        // snippet: tabs
        Tabs(listOf("Ships", "Weapons", "Fighters"), tab)
        Divider(thickness = 1f)
        Text(listOf("Ships", "Weapons", "Fighters")[tab.value] + " go here", color = VanillaColors.gray)
        // end snippet
    }

    card("Toggle bank and filter chips", "toggle-bank",
        "Stateless AreaCheckbox loops at 22 px height: equal-width single choice in a Row, wrapping multi-select in a FlowRow.") {
        // snippet: toggle-bank
        ToggleBank(listOf("all" to "All", "combat" to "Combat", "civ" to "Civilian"), toggleMode)
        FilterChips(listOf("Frigate", "Destroyer", "Cruiser", "Capital").map { it to it }, hullTags)
        Text("Mode: ${toggleMode.value}, Tags: ${hullTags.value.joinToString(", ").ifEmpty { "none" }}",
            color = VanillaColors.gray)
        // end snippet
    }

    card("Stepper", "stepper",
        "Vanilla 20x20 CutStyle.ALL - / value / + controls; hold Shift for x10 or Ctrl for x100.") {
        // snippet: stepper
        Stepper(stepCount, range = 0..500)
        // end snippet
    }

    card("Search bar", "search-bar", "TextField with Enter-to-submit and a flush 22x22 clear button.") {
        // snippet: search-bar
        SearchBar(searchQuery, placeholder = "Filter hulls...") { lastSubmitted.value = it }
        if (lastSubmitted.value.isNotEmpty()) Text("Submitted: ${lastSubmitted.value}", color = VanillaColors.gray)
        // end snippet
    }

    card("Confirm dialog", "confirm-dialog",
        "Canonical vanilla 500x130 popup: Insignia 21 question with highlighted noun and a short 1-word verb on [G].") {
        // snippet: confirm-dialog
        Row(spacing = 8f, verticalAlignment = Alignment.CenterVertically) {
            Button("Dismiss") { confirmOpen.value = true }
            Text(if (officerDismissed.value) "Officer dismissed" else "Active duty", color = VanillaColors.gray)
        }
        if (confirmOpen.value) ConfirmDialog(
            question = "Dismiss Ilse Varga from active duty?",
            highlight = "Ilse Varga",
            detail = "Her skills will no longer apply to the fleet.",
            confirmText = "Dismiss",
            onDismissRequest = { confirmOpen.value = false },
            onConfirm = { officerDismissed.value = true; confirmOpen.value = false }
        )
        // end snippet
    }

    card("Searchable picker dialog", "picker-dialog",
        "Heading, filter field with Enter-to-submit, whole-row LazyColumn, and borderless selected-only rows.") {
        // snippet: picker-dialog
        Row(spacing = 8f, verticalAlignment = Alignment.CenterVertically) {
            Button("Pick hull...") { pickerQuery.value = ""; pickerOpen.value = true }
            Text(pickerChosen.value ?: "None selected", color = VanillaColors.gray)
        }
        if (pickerOpen.value) SearchablePickerDialog(
            title = "Select hull",
            items = pickerHulls,
            selected = pickerSelected,
            query = pickerQuery,
            label = { it.first },
            detail = { it.second },
            onDismissRequest = { pickerOpen.value = false },
            onConfirm = { pick -> pickerChosen.value = pick.first; pickerOpen.value = false }
        )
        // end snippet
    }

    card("Toast content", "toasts", "Three looks for showToast's content; the toast keeps its panel and slide around them.") {
        // snippet: toasts
        val icon = Global.getSettings().getCommoditySpec("supplies").iconName
        Row(spacing = 6f) {
            Button("Intel") { showToast(duration = 5f) { IntelToast("Charter renewed", "Halberd survey team: 30 more days.", icon) } }
            Button("Accent") { showToast(duration = 5f) { AccentToast("Not enough fuel", "The jump needs 40.", VanillaColors.negative) } }
            Button("Heading") { showToast(duration = 5f) { HeadingToast("Bounty posted", "A pirate fleet near Askonia, 80,000 credits.") } }
        }
        // end snippet
    }
}

internal val recipePages = listOf(recipes)
