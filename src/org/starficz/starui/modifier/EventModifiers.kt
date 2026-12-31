package org.starficz.starui.modifier

import com.fs.starfarer.api.input.InputEventAPI
import org.starficz.starui.UIState
import org.starficz.starui.runtime.ClickableConfig

/**
 * Extends the area that takes mouse input by [all] pixels beyond the component, on every side, without changing its
 * size or how it is drawn.
 */
fun Modifier.hitBoxPadding(all: Float) = hitBoxPadding(left = all, top = all, right = all, bottom = all)
/**
 * Extends the area that takes mouse input by [horizontal] pixels on the left and right of the component, and by
 * [vertical] pixels on the top and bottom.
 */
fun Modifier.hitBoxPadding(horizontal: Float, vertical: Float) = hitBoxPadding(left = horizontal, top = vertical, right = horizontal, bottom = vertical)
/**
 * Extends the area that takes mouse input beyond the component, by side: [left], [top], [right] and [bottom], with
 * [horizontal] and [vertical] setting two sides at once (the same shapes as [margin] and [padding]).
 */
fun Modifier.hitBoxPadding(
    vararg namedArgumentsOnly: NamedArgumentsOnly,
    horizontal: Float = 0f, vertical: Float = 0f,
    left: Float = horizontal, top: Float = vertical, right: Float = horizontal, bottom: Float = vertical
) = this.then {
    it.applyToPlugin { setMouseCapturePad(leftPad = left, rightPad = right, topPad = top, bottomPad = bottom) }
}

// --- Input consumption ---

/**
 * Consumes unhandled input events on this component so lower-z siblings and ancestors behind it do not see them.
 *
 * Mouse events (`mouse = true`, the default) are consumed only when the pointer is inside this component's bounds
 * (including [hitBoxPadding]): clicks, hover moves, and scroll wheel stop here without swallowing global keyboard
 * shortcuts on uncovered panels or parent `onKeyDown` handlers. Use this on partial overlays, side drawers, and
 * floating HUD panels; for a full-screen modal screen that dims and pauses the game, prefer
 * [Layer][org.starficz.starui.window.Layer] or [showLayer][org.starficz.starui.window.showLayer].
 *
 * Keyboard events (`keyboard = true`) are consumed globally whenever they reach this component.
 *
 * @param mouse whether mouse events inside bounds are consumed (default `true`)
 * @param keyboard whether keyboard events reaching this component are consumed (default `false`)
 */
fun Modifier.consumeInput(mouse: Boolean = true, keyboard: Boolean = false): Modifier = this.then {
    it.applyToPlugin {
        consumeMouseEvents = mouse
        consumeKeyEvents = keyboard
    }
}

// --- Events (Mouse) ---
// Mouse handlers get the event; one that does not need it can ignore it: `onClick { clicks++ }`.

/**
 * Makes a custom container (`Row`, `Column`, `Box`) or leaf clickable with vanilla button interaction semantics:
 * left mouse button only, fires on release inside bounds (dragging off cancels, preventing LMB-up from leaking into
 * newly opened dialogs), gates on [enabled], consumes the press/release events by default, and plays vanilla UI
 * audio.
 *
 * Composes cleanly with [hoverBackground] and [hoverBorder] in any order: setting `enabled = false` automatically
 * suppresses hover highlights and hover audio regardless of modifier order.
 *
 * For native [ButtonAPI][com.fs.starfarer.api.ui.ButtonAPI] controls (`Button`, `AreaCheckbox`, `Checkbox`), use
 * their `onClick` / `enabled` parameters instead (vanilla buttons already play audio and consume clicks).
 *
 * Example usage:
 *
 * ```kotlin
 * Row(
 *     Size.fillMaxWidth(height = 36f),
 *     Modifier.background(VanillaColors.panel).hoverBackground().hoverBorder().clickable(enabled = canSelect) { select() }
 * ) { ... }
 * ```
 *
 * @param enabled whether clicks invoke [onClick] and hover audio/highlights play. When `false`, LMB clicks play
 *   [disabledClickSound] instead
 * @param clickSound UI sound id played when clicked while [enabled], or `null` for silence
 * @param hoverSound UI sound id played on cursor enter while [enabled], or `null` for silence
 * @param disabledClickSound UI sound id played when clicked while disabled, or `null` for silence
 * @param consume whether matching LMB press/release events are consumed so elements behind do not receive them
 * @param onClick called when a left click starting on this component is released over it while [enabled]
 * @see hoverBackground
 * @see hoverBorder
 */
fun Modifier.clickable(
    enabled: Boolean = true,
    clickSound: String? = "ui_button_pressed",
    hoverSound: String? = "ui_button_mouseover",
    disabledClickSound: String? = "ui_button_disabled_pressed",
    consume: Boolean = true,
    onClick: () -> Unit
): Modifier = this.then {
    it.applyToPlugin {
        interactiveEnabled = enabled
        clickableConfig = ClickableConfig(
            onClick = onClick,
            clickSound = clickSound,
            hoverSound = hoverSound,
            disabledClickSound = disabledClickSound,
            consume = consume
        )
    }
}

/**
 * Configure the component to receive clicks: [action] will be called when a mouse button is pressed over the
 * component, with the event. A handler that does not need the event can ignore it: `onClick { clicks++ }`.
 *
 * For a vanilla [ButtonAPI][com.fs.starfarer.api.ui.ButtonAPI], use the `onClick` argument of
 * [Button][org.starficz.starui.components.Button] instead: it runs when the button is pressed, keyboard shortcut
 * included.
 *
 * The event is not consumed: what is behind the component sees it too. Call `event.consume()` in [action], or
 * add [consumeInput] (or set `consumeMouseEvents` / `consumeEvents` with [plugin]), to stop it.
 *
 * @param action will be called when a mouse button is pressed over the component
 * @see onClickRelease
 */
fun Modifier.onClick(action: (InputEventAPI) -> Unit) = this.then { it.applyToPlugin { onClick(action) } }
/**
 * [action] will be called when the mouse button is released over the component, after a press that started on it.
 *
 * The event is not consumed: what is behind the component sees it too. Call `event.consume()` in [action], or
 * add [consumeInput] (or set `consumeMouseEvents` / `consumeEvents` with [plugin]), to stop it.
 *
 * @param action will be called when the press on the component ends over it
 * @see onClick
 */
fun Modifier.onClickRelease(action: (InputEventAPI) -> Unit) = this.then { it.applyToPlugin { onClickRelease(action) } }
/**
 * [action] will be called when a mouse button is pressed outside the component's own bounds: to close a popup or a
 * menu, for example. Put it on the menu itself, not on a full-screen parent: a component that covers the screen has
 * no outside, so it never fires there. Like every input modifier it only sees events that reach this component
 * (a modal layer or a panel consuming events above it takes them first).
 *
 * @param action will be called when a mouse button is pressed outside the component
 */
fun Modifier.onClickOutside(action: (InputEventAPI) -> Unit) = this.then { it.applyToPlugin { onClickOutside(action) } }
/**
 * [action] will be called on every mouse event, moves included, while the cursor is over the component.
 *
 * @param action will be called with each mouse event over the component
 * @see onHoverEnter
 * @see onHoverExit
 */
fun Modifier.onHover(action: (InputEventAPI) -> Unit) = this.then { it.applyToPlugin { onHover(action) } }
/**
 * [action] will be called when the cursor moves onto the component.
 *
 * @param action will be called with the event that brought the cursor onto the component
 * @see onHoverExit
 */
fun Modifier.onHoverEnter(action: (InputEventAPI) -> Unit) = this.then { it.applyToPlugin { onHoverEnter(action) } }
/**
 * [action] will be called when the cursor leaves the component.
 *
 * @param action will be called with the event that took the cursor off the component
 * @see onHoverEnter
 */
fun Modifier.onHoverExit(action: (InputEventAPI) -> Unit) = this.then { it.applyToPlugin { onHoverExit(action) } }
/**
 * Keeps [hovered] true while the cursor is over the component and false once it leaves: the usual [onHoverEnter] /
 * [onHoverExit] pair. Read the state in a builder when hover must change structure or text; the component is reused
 * when that builder runs again, so it keeps its hover.
 *
 * For pure visual hover feedback (hover fills or borders), prefer [hoverBackground] and [hoverBorder], which paint
 * with zero scope rebuilds and smooth vanilla fade timing.
 *
 * Note: never declare `val hovered = UIState(false)` inside a `LazyColumn` or reactive row builder, because the
 * rebuild triggered on hover re-executes the row and resets the local state to `false`.
 *
 * Example usage:
 *
 * ```kotlin
 * val hovered = UIState(false)
 * Box(Size.exact(200f, 40f), Modifier.hoverState(hovered).background(if (hovered.value) VanillaColors.dark else Color.BLACK)) {
 *     Text(if (hovered.value) "Hovered" else "Hover me", modifier = Modifier.align(Alignment.Center))
 * }
 * ```
 *
 * The state changes with the mouse events over the component, so a component removed while the cursor is over it
 * leaves the state true: set it back yourself when that matters.
 *
 * @param hovered set to true when the cursor moves onto the component, to false when it leaves
 * @see hoverBackground
 * @see hoverBorder
 */
fun Modifier.hoverState(hovered: UIState<Boolean>) = onHoverEnter { hovered.value = true }.onHoverExit { hovered.value = false }
/**
 * [action] will be called on every mouse event over the component while the left mouse button is held down: for
 * dragging.
 *
 * @param action will be called with each mouse event over the component while the button is down
 */
fun Modifier.onMouseHeld(action: (InputEventAPI) -> Unit) = this.then { it.applyToPlugin { onMouseHeld(action) } }

// --- Events (Keyboard) ---
// Key handlers see every key event that reaches the component, whether or not the cursor is over it.

/**
 * [action] will be called when a key is pressed. `event.eventValue` is the `Keyboard.KEY_*` code.
 *
 * Key handlers see every key event that reaches the component, whether or not the cursor is over it.
 *
 * @param action will be called with the key event
 * @see onKeyUp
 * @see onKeyHeld
 */
fun Modifier.onKeyDown(action: (InputEventAPI) -> Unit) = this.then { it.applyToPlugin { onKeyDown(action) } }
/**
 * [action] will be called when a key is released. Key handlers see every key event that reaches the component,
 * whether or not the cursor is over it.
 *
 * @param action will be called with the key event
 * @see onKeyDown
 */
fun Modifier.onKeyUp(action: (InputEventAPI) -> Unit) = this.then { it.applyToPlugin { onKeyUp(action) } }
/**
 * [action] will be called on each key repeat while a key is held down. Key handlers see every key event that
 * reaches the component, whether or not the cursor is over it.
 *
 * @param action will be called with each repeat event
 * @see onKeyDown
 */
fun Modifier.onKeyHeld(action: (InputEventAPI) -> Unit) = this.then { it.applyToPlugin { onKeyHeld(action) } }
