# StarUILib changelog

## 1.0.0-alpha.5

Drop-in update for 1.0.0-alpha.4: existing compiled mods (such as Refit Filters) continue to work without needing a rebuild. Compiled for Java 17 (matching Starsector 0.98.5a).

Added:

- `FlowRow`: a wrapping container that lays out chips, tags, or button banks across multiple lines automatically.
- Scrolling, virtualized `Table`: giving a `Table` an exact or fill height now keeps its column headers pinned at the top while scrolling smoothly through large lists (including custom interactive cells), preserving scroll position when rows update. Also adds `rowModifier`, `headerHeight`, `TableTheme.textFont`, and `table.scrollPanel`.
- `enabled` parameter on `Button`, `AreaCheckbox`, `Checkbox`, `TextField`, and `Slider` so disabled states can be declared inline.
- Stateless `AreaCheckbox` and `Checkbox` overloads (`checked: Boolean` + click callback), making single-value and enum option banks simple without parallel boolean states.
- `TextField` Enter-to-submit callback (`onSubmit`) for search bars, filters, and form submission.
- `Slider` live label formatting (`labelFormat`) to display compact custom labels (like `"70%"` or `"400 DP"`) while dragging without rebuilding surrounding UI, plus a drag-only `onValueChange` callback that skips programmatic state updates.
- Whole-row viewport snapping (`fitWholeRows = true`) on `LazyColumn` and bounded-height `Table` so the last visible row is never cut in half.
- `Image` color tinting and rotation (`color` and `angle`, plus `BoxedUIImage.color`/`angle` and `ImageTheme.color`).
- `Modifier.hoverBackground`, `Modifier.hoverBorder`, and `Modifier.clickable` for custom interactive rows and cards with smooth vanilla-style hover fades and UI sounds (without rebuilding on hover).
- `Dialog` and `showDialog` bottom-left footer slot (`footerLeft`) for secondary actions like Auto-assign or Reset alongside Confirm and Cancel.
- Built-in vanilla skill tooltips on `SkillIcon` (`tooltip = SkillTooltip.Full / Officer / Admin`), plus `Modifier.vanillaTooltip` and `addVanillaTooltip` for attaching pre-built vanilla tooltips, and `bgAlpha` on `Modifier.tooltip`.
- Opt-in scrollbar gutter (`ScrollTheme.reserveScrollbarSpace` and `ScrollTheme.SCROLLBAR_GUTTER`) so full-width list rows and right-aligned columns stay clear of the scrollbar.
- Sibling-relative injection placement (`InjectPlacement.Below` and `InjectPlacement.Above`) for inserting overlays behind or in front of specific vanilla widgets.
- Inline-underlined button shortcuts via `Button(..., shortcutPutLast = false)` (matching vanilla's underlined hotkey letters when the key appears in the label, falling back to `[Key]` otherwise).
- Mouse-only and keyboard-only input blocking via `Modifier.consumeInput(mouse = true, keyboard = false)` and `StarUIPanelPlugin.consumeMouseEvents` / `consumeKeyEvents` (keeping `consumeEvents` as a combined toggle for both).

Changed:

- `Slider` and `ProgressBar` now default to Starsector's standard blue progress bar color instead of neon green.
- Equal-split fill children in `Row` and `Column` (such as tab strips and toggle banks) now distribute space in whole pixels so adjacent controls never have subpixel blur or 1 px seams.
- `Dialog` `footerLeft` secondary buttons now inherit vanilla dialog footer styling (`ORBITRON_20`, `CutStyle.TL_BR`, and compact vertical padding) to match Confirm and Cancel.
- Updated the in-game showcase (`Ctrl + Shift + U`) with live demos for all new features and fixes, made it safe to open on the Title Screen, gated its global shortcut behind Starsector's `devMode`, and ignored key repeats so holding the chord does not flicker.

Fixed:

- Exact-height `Section` panels now let `fillMaxSize()` and `FlexSpacer()` children fill the remaining body height instead of throwing a layout error.
- `SkillIcon(skillId, learned, elite)` no longer crashes on the Title Screen or outside a campaign.
- Reused `Button`s with keyboard shortcuts no longer lose their `[Key]` label suffix when rebuilt.
- Tooltips on removed, scrolled-out, or rebuilt components no longer get stuck frozen on screen.
- `InjectPlacement.Bottom` now stays within its target panel instead of pushing parent panels behind their siblings.
- `addTooltip` with a custom `margin` now works on all four directions (left, right, above, below).
- Reused `Slider`, `ProgressBar`, and `Image` components now properly reset colors and label modes when changed back to defaults.
- Wrap-sized `Checkbox` and `TextField` controls now measure accurately to vanilla's bounds without clipping labels or requiring manual padding workarounds.
- `find` / `findAll` and `dumpLayout` now locate `Checkbox` components by their label text, and clamp `ButtonAPI` (such as `LabelledValue`) visible click bounds to the widget's actual bounds.
- Improved scroll-wheel compatibility so vanilla and other mods' scroll panels (including fleet and cargo drag-scrolling) are left untouched, while nested and overlaid StarUI scroll lists route wheel input reliably.
- Fixed `Modifier.onPositionChanged` not firing on resize for `Image`, `TextField`, `Slider`, `ProgressBar`, `ShipDisplay`, `SkillIcon`, and `Table`, and hardened clipping and injection cleanup so discarded or erroring panels never leave stale state behind.
- Excluded other mods' jars from StarUILib's startup widget lookup so third-party classes cannot conflict with `Holo`, `SkillIcon`, or `ShipDisplay`.
- Fixed Title Screen Mission Refit and Variants Editor overlays so they wait for the active fleet to load and refresh cleanly every time the screen opens.

## 1.0.0-alpha.4

- Changed the LazyLib dependency in `mod_info.json` from 3.1.0 to 3.0.0 (and targeted Kotlin 2.1 to match).

## 1.0.0-alpha.3

Drop-in fix for 1.0.0-alpha.2 (no API or binary changes; dependent mods do not need a rebuild).

Fixed:

- Campaign saves no longer break on load when vanilla or another mod retains a live UI panel in the save graph.
  All StarUILib runtime objects (plugins, nodes, layers, injections, scopes, handled input events) are now transient
  in XStream and omitted from saves—avoiding save bloat, XML errors from held control-key events like Escape, and
  missing-class errors if StarUILib is later removed.
- `UIState` marks its observer and subscriber lists transient and re-initializes them on load, so a `UIState`
  stored in campaign save data persists only its value.

## 1.0.0-alpha.2

Second alpha: the API may still change before 1.0.0.

Breaking:

- Renamed from StarUIFramework to StarUILib: mod id `staruilib` (was `staruiframework`), jars/StarUILib.jar,
  staruilib.version. Update the dependency in your mod_info.json. Packages stay `org.starficz.starui`.
- Requires LazyLib 3.1 (its Kotlin 2.4 runtime). Compile with Kotlin 2.3 or newer, `-api-version` 2.4 at most.
- CustomPanel is the escape hatch again: it neither places nor sizes its children, and its size is exact or fill
  (fill by default); wrap no longer compiles. Anchored children in a panel that wraps around them: the new
  AnchorPanel.
- Dialog and showDialog take the content's `size: Size` instead of a width and height.

Added:

- AnchorPanel: places children by Modifier.anchor, sizes them and wraps around them. inject builds one: fill
  follows the vanilla panel, no anchor goes top left.
- Dialogs size to their content by default (wrap), follow it as it changes, and never come closer than 50 px to
  the screen edge. They are opaque by default (vanilla's dialog background), with vanilla's odd window heights.
  Modifier.fitVanillaDialog() sizes vanilla's own dialogs to StarUI content.
- findAll / find on any panel, vanilla's included (holo and dialog content, panel-drawn buttons): kind, text, key,
  screen position, whether it is shown, click point. dumpLayout walks the same tree and lists holo content.
- StarUITesting: instant animations and a window host for scripted tests.
- TooltipMakerPanel: a last resort for TooltipMakerAPI content StarUI has no component for, laid out and updated
  like the rest.
- SkillIcon: vanilla's framed skill icon on its own (learned, elite, thin border, or a person's level live).
- Modifier.hoverState(state): hover into a UIState<Boolean>.
- The KDoc is inside jars/StarUILib.jar, next to the classes: no separate sources jar to attach.
- The starui.dump system property logs every StarUI panel on screen as dumpLayout text.

Fixed:

- A fill or wrap injection no longer stays 1x1 at the vanilla panel's bottom left.
- No layout warnings for a vanilla panel that has no size yet.
- An injection without an anchor starts at the panel's top left once; placing it yourself afterwards sticks instead
  of snapping back on every layout.

Agent skills (starsector-starui, starsector-hotreload 2.1.0): RC6, terser docs, a gallery of 68 vanilla parts,
console, campaign, find, click, wheel and dump commands for the hot game.

## 1.0.0-alpha

First release, an alpha: the API may still change before 1.0.0.

- Kotlin DSL that builds the game's own UI objects (labels, buttons, panels) directly, with layout, input and
  rendering added through PatchLib.
- Containers: Column, Row, Box, CustomPanel with anchors, Section, Holo, Theme. Sizes per axis (exact, fill,
  wrap), spacing, padding and margins, Spacer, FlexSpacer, Divider.
- Overflow per axis on every container: visible, clip or scroll, with the mouse wheel going to the innermost
  scrolling container. LazyColumn and LazyRow for long lists.
- Content and controls: Text, Image, ShipDisplay, Button, Checkbox, AreaCheckbox, radio groups, TextField, Slider,
  ProgressBar, Table (optionally sortable), tooltips.
- Vanilla parts as components: StatGrid, StatModGrid, LabelledValue, CostDisplay, FleetSummary, ShipList,
  CargoList, CommodityIcons, PlanetInfo, SectorMap, SkillPanel, RelationshipBar, ImportanceIndicator,
  EventProgressBar, SurveyRequirements, PlaythroughData, CodexEntries.
- Reactive state: UIState / mutableStateOf. A builder that reads a state rebuilds when it changes; key() keeps
  list items' UI when they move.
- Windows on any screen: showLayer, showDialog (Holo windows that stack) and showToast.
- Screens through StarUIPlugin: title screen, campaign, combat, and the refit, fleet, cargo, character, intel,
  map and outposts tabs. inject() adds UI to any other vanilla panel from a PatchLib hook.
- KDoc on the whole public API, shipped as jars/StarUIFramework-sources.jar for your IDE.
- A showcase in game: Ctrl + Shift + U on the title screen, in the campaign or in combat opens a page for every
  feature, each demo next to its code.
- Built for Starsector 0.98.5a-RC6. Requires LazyLib and PatchLib.
- Licences: the library is LGPL-3.0-only, the samples and showcase are CC0 1.0 (full texts in licenses/).
