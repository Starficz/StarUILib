# StarUILib 1.0.0-alpha.5 - Public API Cheatsheet

Auto-generated from `src/org/starficz/starui/` by `scripts/gen_api_signatures.py`. Exact parameter names, types, defaults (`theme` = `StarUITheme.current`, `settings` = `Global.getSettings()`, `TooltipLocation` = `TooltipMakerAPI.TooltipLocation`, `UICheckboxSize` = `ButtonAPI.UICheckboxSize`), and return types; see `api/org/starficz/starui/` (skill) or `src/` (install) for full KDoc.

**Packages:** [`starui`](#orgstarficzstarui) | [`starui.components`](#orgstarficzstaruicomponents) | [`starui.window`](#orgstarficzstaruiwindow) | [`starui.modifier`](#orgstarficzstaruimodifier) | [`starui.vanilla`](#orgstarficzstaruivanilla) | [`starui.runtime`](#orgstarficzstaruiruntime)

## `org.starficz.starui`

```kotlin
package org.starficz.starui
// Alignment.kt
class Alignment {
  class Horizontal
  class Vertical
  companion object {
    val TopLeft: Alignment; val TopCenter: Alignment; val TopRight: Alignment; val CenterLeft: Alignment; val Center: Alignment; val CenterRight: Alignment
    val BottomLeft: Alignment; val BottomCenter: Alignment; val BottomRight: Alignment; val entries: List<Alignment>; val Left: Horizontal
    val CenterHorizontally: Horizontal; val Right: Horizontal; val Top: Vertical; val CenterVertically: Vertical; val Bottom: Vertical
  }
}
enum class TextAlign { Left, Center, Right }
enum class TextOverflow { Wrap, Ellipsis }
enum class VGrow { Downwards, Upwards }
enum class HGrow { Rightwards, Leftwards }
enum class ContentScale { Fit, FillBounds, None }
// Anchor.kt
sealed interface Anchor {
  sealed class AnchorReference {
    data object Previous : AnchorReference
    data object Parent : AnchorReference
    data class Sibling(val component: UIComponentAPI) : AnchorReference
  }
  data class AnchorData(val reference: AnchorReference, val refAnchorX: Float, val refAnchorY: Float, val targetAnchorX: Float, val targetAnchorY: Float,
    val offsetX: Float = 0f, val offsetY: Float = 0f)
  sealed interface VerticalAligner {
    fun matchingLeftEdge(ySpacing: Float = 0f): AnchorData; fun matchingCenter(ySpacing: Float = 0f): AnchorData
    fun matchingRightEdge(ySpacing: Float = 0f): AnchorData
  }
  sealed interface HorizontalAligner {
    fun matchingTopEdge(xSpacing: Float = 0f): AnchorData; fun matchingCenter(xSpacing: Float = 0f): AnchorData
    fun matchingBottomEdge(xSpacing: Float = 0f): AnchorData
  }
  sealed interface InPositioner
  sealed interface InBiMarginPositioner : InPositioner {
    fun ofParent(xSpacing: Float = 0f, ySpacing: Float = 0f): AnchorData; fun ofPreviousComponent(xSpacing: Float = 0f, ySpacing: Float = 0f): AnchorData
    fun ofSibling(sibling: UIComponentAPI, xSpacing: Float = 0f, ySpacing: Float = 0f): AnchorData
  }
  sealed interface InYMarginPositioner : InPositioner {
    fun ofParent(ySpacing: Float = 0f): AnchorData; fun ofPreviousComponent(ySpacing: Float = 0f): AnchorData
    fun ofSibling(sibling: UIComponentAPI, ySpacing: Float = 0f): AnchorData
  }
  sealed interface InXMarginPositioner : InPositioner {
    fun ofParent(xSpacing: Float = 0f): AnchorData; fun ofPreviousComponent(xSpacing: Float = 0f): AnchorData
    fun ofSibling(sibling: UIComponentAPI, xSpacing: Float = 0f): AnchorData
  }
  sealed interface MyPositioner {
    fun ofParent(xSpacing: Float = 0f, ySpacing: Float = 0f): AnchorData; fun ofPreviousComponent(xSpacing: Float = 0f, ySpacing: Float = 0f): AnchorData
    fun ofSibling(sibling: UIComponentAPI, xSpacing: Float = 0f, ySpacing: Float = 0f): AnchorData
  }
  sealed interface MyTargetSelector {
    val toTopLeft: MyPositioner; val toTopCenter: MyPositioner; val toTopRight: MyPositioner; val toCenterLeft: MyPositioner; val toCenter: MyPositioner
    val toCenterRight: MyPositioner; val toBottomLeft: MyPositioner; val toBottomCenter: MyPositioner; val toBottomRight: MyPositioner
    fun toXY(refX: Float, refY: Float): MyPositioner
  }
  companion object {
    interface VerticalEntryPoint { val parent: VerticalAligner; val previousComponent: VerticalAligner; fun sibling(sibling: UIComponentAPI): VerticalAligner }
    interface HorizontalEntryPoint {
      val parent: HorizontalAligner; val previousComponent: HorizontalAligner
      fun sibling(sibling: UIComponentAPI): HorizontalAligner
    }
    interface InEntryPoint {
      val topLeft: InBiMarginPositioner; val topCenter: InYMarginPositioner; val topRight: InBiMarginPositioner; val centerLeft: InXMarginPositioner
      val center: InBiMarginPositioner; val centerRight: InXMarginPositioner; val bottomLeft: InBiMarginPositioner; val bottomCenter: InYMarginPositioner
      val bottomRight: InBiMarginPositioner
    }
    interface MyEntryPoint {
      fun xy(x: Float, y: Float): MyTargetSelector
      val topLeft: MyTargetSelector; val topCenter: MyTargetSelector; val topRight: MyTargetSelector; val centerLeft: MyTargetSelector
      val center: MyTargetSelector; val centerRight: MyTargetSelector; val bottomLeft: MyTargetSelector; val bottomCenter: MyTargetSelector
      val bottomRight: MyTargetSelector
    }
    val above: VerticalEntryPoint; val below: VerticalEntryPoint; val leftOf: HorizontalEntryPoint; val rightOf: HorizontalEntryPoint
    val inside: InEntryPoint; val my: MyEntryPoint; val None: AnchorData
  }
}
// Dsl.kt
@DslMarker
annotation class StarUIDsl
// Find.kt
class FoundComponent {
  val component: UIComponentAPI; val kind: String; val text: String?; val key: Any?; val parent: FoundComponent?; val left: Float; val top: Float
  val width: Float; val height: Float; val opacity: Float; val isStarUI: Boolean; val right: Float; val bottom: Float; val centerX: Float; val centerY: Float
  val isShown: Boolean; val visibleLeft: Float; val visibleTop: Float; val visibleRight: Float; val visibleBottom: Float; val visibleCenterX: Float
  val visibleCenterY: Float; val path: String
  fun findAll(predicate: (FoundComponent) -> Boolean = { true }): List<FoundComponent>; fun find(predicate: (FoundComponent) -> Boolean): FoundComponent?
}
fun UIComponentAPI.findAll(predicate: (FoundComponent) -> Boolean = { true }): List<FoundComponent>
fun UIComponentAPI.find(predicate: (FoundComponent) -> Boolean): FoundComponent?
// Injection.kt
sealed class InjectPlacement {
  data object Top : InjectPlacement
  data object Bottom : InjectPlacement
  class Below(val sibling: (host: UIPanelAPI) -> UIComponentAPI?) : InjectPlacement {
    constructor(component: UIComponentAPI)
  }
  class Above(val sibling: (host: UIPanelAPI) -> UIComponentAPI?) : InjectPlacement {
    constructor(component: UIComponentAPI)
  }
}
fun UIPanelAPI.inject(key: String, size: Size = Size.wrapContent(), modifier: Modifier = Modifier, placement: InjectPlacement = InjectPlacement.Top,
  builder: StarUIBuilder): CustomPanelAPI
fun UIPanelAPI.injection(key: String): CustomPanelAPI?
fun UIPanelAPI.removeInjection(key: String)
// LayoutDump.kt
fun UIComponentAPI.dumpLayout(): String
// Overflow.kt
enum class AxisOverflow { Visible, Clip, Scroll }
data class Overflow(val horizontal: AxisOverflow, val vertical: AxisOverflow) {
  val scrolls: Boolean; val clips: Boolean
  companion object { val Visible: Overflow; val Clip: Overflow; val ScrollVertical: Overflow; val ScrollHorizontal: Overflow; val Scroll: Overflow }
}
// RequestLayout.kt
fun UIComponentAPI.requestLayout()
// SidePanel.kt
fun VisualPanelAPI.showStarUIPanel(width: Float, height: Float, background: Color? = Color.BLACK, builder: StarUIBuilder): CustomPanelAPI
// Sizing.kt
sealed interface Axis {
  data object WrapContent : Axis
  data class FillMax(val weight: Float = 1f) : BoundedAxis
  data class Exact(val pixels: Float) : BoundedAxis
}
sealed interface BoundedAxis : Axis
sealed interface ImageSize {
  companion object { fun native(scale: Float = 1f, maxWidth: Float? = null, maxHeight: Float? = null): ImageSize; fun aspectWrap(): ImageSize }
}
sealed interface Size : ImageSize {
  companion object {
    fun wrapContent(): Size; fun fillMaxWidth(weight: Float = 1f): Size; fun fillMaxWidth(height: Float, weight: Float = 1f): BoundedSize
    fun fillMaxHeight(weight: Float = 1f): Size; fun fillMaxHeight(width: Float, weight: Float = 1f): BoundedSize
    fun fillMaxSize(weight: Float = 1f): BoundedSize; fun exact(width: Float, height: Float): BoundedSize; fun mixed(width: Axis, height: Axis): Size
    fun mixed(width: BoundedAxis, height: BoundedAxis): BoundedSize
  }
}
sealed interface BoundedSize : Size
// StarUIManager.kt
object StarUIManager {
  val coreUI: UIPanelAPI?; val currentCoreUITabID: CoreUITabId?; val currentCoreUITabPanel: UIPanelAPI?; val combatShipInfo: UIPanelAPI?
  val combatWidgetPanel: UIPanelAPI?; val combatWarroom: UIPanelAPI?; val liveScopeCount: Int
  fun registerPlugin(plugin: StarUIPlugin); fun unregisterPlugin(plugin: StarUIPlugin)
}
// StarUIPlugin.kt
typealias StarUIBuilder = (@StarUIDsl CustomPanelAPI).() -> Unit
interface StarUIPlugin {
  val addPanelToTitleScreen: StarUIBuilder?; val addPanelToCampaignUI: StarUIBuilder?; val addPanelToCharacterTab: StarUIBuilder?
  val addPanelToFleetTab: StarUIBuilder?; val addPanelToRefitTab: StarUIBuilder?; val addPanelToCargoTab: StarUIBuilder?; val addPanelToMapTab: StarUIBuilder?
  val addPanelToIntelTab: StarUIBuilder?; val addPanelToOutpostsTab: StarUIBuilder?; val addPanelAboveCombatShipInfo: StarUIBuilder?
  val addPanelBelowCombatShipInfo: StarUIBuilder?; val addPanelToCombatScreen: StarUIBuilder?; val addPanelToCombatWarroom: StarUIBuilder?
}
// StarUITheme.kt
data class TextTheme(val size: Size = Size.wrapContent(), val font: Font? = null, val color: Color? = null, val textAlign: TextAlign = TextAlign.Left,
  val overflow: TextOverflow = TextOverflow.Wrap)
data class TextFieldTheme(val size: Size = Size.fillMaxWidth(), val contentPadding: PaddingValues = PaddingValues.symmetric(vertical = 1f),
  val font: Font = Font.INSIGNIA_15)
data class ButtonTheme(val size: Size = Size.wrapContent(), val contentPadding: PaddingValues = PaddingValues.symmetric(horizontal = 10f, vertical = 4f),
  val color: Color? = null, val backgroundColor: Color? = null, val font: ButtonFont = ButtonFont.ORBITRON_12_CONDENSED,
  val textAlign: TextAlign = TextAlign.Center, val cutStyle: CutStyle = CutStyle.TL_BR)
data class AreaCheckboxTheme(val size: Size = Size.wrapContent(), val contentPadding: PaddingValues = PaddingValues.symmetric(horizontal = 10f, vertical = 4f),
  val baseColor: Color? = null, val darkColor: Color? = null, val brightColor: Color? = null, val font: Font? = null, val leftAlign: Boolean = false)
data class CheckboxTheme(val size: Size = Size.wrapContent(), val contentPadding: PaddingValues = PaddingValues.Zero,
  val checkboxSize: UICheckboxSize = UICheckboxSize.SMALL, val font: Font = Font.INSIGNIA_15, val color: Color? = null)
data class SliderTheme(val size: BoundedSize = Size.exact(200f, 25f), val barColor: Color? = null, val widgetColor: Color? = null)
data class ProgressBarTheme(val size: BoundedSize = Size.exact(200f, 12f), val barColor: Color? = null)
data class ScrollTheme(val isLeftScrollbar: Boolean = false, val renderShadows: Boolean = true, val maxShadowHeight: Float? = null,
  val shadowColor: Color? = null, val scrollWidgetColor: Color? = null, val scrollRailColor: Color? = null, val showScrollbars: Boolean = true,
  val useMouseWheel: Boolean = true, val reserveScrollbarSpace: Boolean = false) {
  companion object { const val SCROLLBAR_GUTTER: Float = 10f; const val HORIZONTAL_SCROLLBAR_GUTTER: Float = 4f }
}
data class DividerTheme(val thickness: Float = 2f, val color: Color? = null)
data class SectionHeadingTheme(val size: Size = Size.fillMaxWidth(), val color: Color? = null, val backgroundColor: Color? = null,
  val textAlign: TextAlign = TextAlign.Center)
data class SectionTheme(val size: Size = Size.fillMaxWidth(), val contentPadding: PaddingValues = PaddingValues.symmetric(horizontal = 10f, vertical = 8f),
  val spacing: Float = 6f, val backgroundColor: Color? = null, val borderColor: Color? = null)
data class TableTheme(val size: Size = Size.wrapContent(), val itemHeight: Float = 20f, val withHeader: Boolean = true, val withBorder: Boolean = true,
  val baseColor: Color? = null, val darkColor: Color? = null, val sortIconColor: Color? = null, val textFont: Font = Font.INSIGNIA_15)
data class ShipDisplayTheme(val size: BoundedSize = Size.exact(100f, 100f), val style: BoxedUIShipPreview.Style = BoxedUIShipPreview.Style.NORMAL,
  val labelColor: Color? = null, val showFighters: Boolean = false, val showDestroyedFighters: Boolean = false, val showBorder: Boolean = false,
  val newBorderStyle: Boolean = true, val scaleSmallerShips: Boolean = false, val scanlines: Float = 0f)
data class ImageTheme(val size: ImageSize = ImageSize.native(), val contentScale: ContentScale = ContentScale.Fit, val withOutline: Boolean = false,
  val renderSchematic: Boolean = false, val showBorder: Boolean = false, val borderColor: Color? = null, val textureClamp: Boolean = false,
  val forceNoRounding: Boolean = false, val color: Color? = null)
data class LayerTheme(val dim: Float = 0.6f)
data class StarUITheme(val text: TextTheme = TextTheme(), val textField: TextFieldTheme = TextFieldTheme(), val button: ButtonTheme = ButtonTheme(),
  val areaCheckbox: AreaCheckboxTheme = AreaCheckboxTheme(), val checkbox: CheckboxTheme = CheckboxTheme(), val slider: SliderTheme = SliderTheme(),
  val progressBar: ProgressBarTheme = ProgressBarTheme(), val scroll: ScrollTheme = ScrollTheme(), val divider: DividerTheme = DividerTheme(),
  val sectionHeading: SectionHeadingTheme = SectionHeadingTheme(), val section: SectionTheme = SectionTheme(),
  val shipDisplay: ShipDisplayTheme = ShipDisplayTheme(), val image: ImageTheme = ImageTheme(), val table: TableTheme = TableTheme(),
  val layer: LayerTheme = LayerTheme()) {
  companion object { val Default: StarUITheme; val current: StarUITheme }
}
// Testing.kt
object StarUITesting { var instantAnimations: Boolean; var windowHost: UIPanelAPI?; fun reset() }
// UIState.kt
class UIState<T>(initialValue: T) {
  var value: T
  fun peek(): T; operator fun getValue(thisRef: Any?, property: KProperty<*>): T
  operator fun setValue(thisRef: Any?, property: KProperty<*>, newValue: T)
  fun onChange(action: (T) -> Unit); fun observeForever(action: (T) -> Unit); fun removeObserver(action: (T) -> Unit)
}
fun <T> mutableStateOf(value: T): UIState<T>
```

## `org.starficz.starui.components`

```kotlin
package org.starficz.starui.components
// ButtonGroup.kt
sealed class ButtonGroup
class FilterGroup : ButtonGroup
class RadioGroup : ButtonGroup
// Containers.kt
val CustomPanelAPI.scrollPanel: ScrollPanelAPI?
fun <R> key(id: Any, block: () -> R): R
fun UIPanelAPI.Theme(theme: StarUITheme, builder: (@StarUIDsl UIPanelAPI).() -> Unit)
fun UIPanelAPI.CustomPanel(size: BoundedSize = Size.fillMaxSize(), modifier: Modifier = Modifier, overflow: Overflow = Overflow.Visible,
  builder: StarUIBuilder = {}): CustomPanelAPI
fun UIPanelAPI.AnchorPanel(size: Size = Size.wrapContent(), modifier: Modifier = Modifier, overflow: Overflow = Overflow.Visible, builder: StarUIBuilder = {}
): CustomPanelAPI
fun UIPanelAPI.Box(size: Size = Size.wrapContent(), modifier: Modifier = Modifier, overflow: Overflow = Overflow.Visible, builder: StarUIBuilder = {}): CustomPanelAPI
fun UIPanelAPI.Column(size: Size = Size.wrapContent(), modifier: Modifier = Modifier, grow: VGrow = VGrow.Downwards,
  horizontalAlignment: Alignment.Horizontal = Alignment.Left, spacing: Float = 0f, overflow: Overflow = Overflow.Visible, builder: StarUIBuilder = {}): CustomPanelAPI
fun UIPanelAPI.Row(size: Size = Size.wrapContent(), modifier: Modifier = Modifier, grow: HGrow = HGrow.Rightwards,
  verticalAlignment: Alignment.Vertical = Alignment.Top, spacing: Float = 0f, overflow: Overflow = Overflow.Visible, builder: StarUIBuilder = {}): CustomPanelAPI
fun UIPanelAPI.FlowRow(size: Size = Size.wrapContent(), modifier: Modifier = Modifier, horizontalAlignment: Alignment.Horizontal = Alignment.Left,
  verticalAlignment: Alignment.Vertical = Alignment.Top, spacing: Float = 0f, crossAxisSpacing: Float = spacing, overflow: Overflow = Overflow.Visible,
  builder: StarUIBuilder = {}): CustomPanelAPI
// Content.kt
fun UIPanelAPI.Text(text: String, size: Size = theme.text.size, modifier: Modifier = Modifier, font: Font? = theme.text.font, color: Color? = theme.text.color,
  textAlign: TextAlign = theme.text.textAlign, highlightedText: Collection<Pair<String, Color>>? = null, overflow: TextOverflow = theme.text.overflow): LabelAPI
fun UIPanelAPI.Image(spritePath: String, size: ImageSize = theme.image.size, modifier: Modifier = Modifier,
  contentScale: ContentScale = theme.image.contentScale, withOutline: Boolean = theme.image.withOutline, textureClamp: Boolean = theme.image.textureClamp,
  forceNoRounding: Boolean = theme.image.forceNoRounding, renderSchematic: Boolean = theme.image.renderSchematic, showBorder: Boolean = theme.image.showBorder,
  borderColor: Color? = theme.image.borderColor, color: Color? = theme.image.color, angle: Float = 0f): BoxedUIImage
fun UIPanelAPI.ShipDisplay(size: BoundedSize = theme.shipDisplay.size, modifier: Modifier = Modifier, fleetMember: FleetMemberAPI? = null,
  variant: ShipVariantAPI? = null, style: BoxedUIShipPreview.Style? = null, labelColor: Color? = null, shipName: String? = null, hideLabels: Boolean = false,
  showFighters: Boolean = theme.shipDisplay.showFighters, showDestroyedFighters: Boolean = theme.shipDisplay.showDestroyedFighters,
  showBorder: Boolean = theme.shipDisplay.showBorder, newBorderStyle: Boolean = theme.shipDisplay.newBorderStyle, borderColor: Color? = null,
  scaleSmallerShips: Boolean = theme.shipDisplay.scaleSmallerShips, scanlines: Float = theme.shipDisplay.scanlines, exactScale: Float? = null): BoxedUIShipPreview
// Controls.kt
fun UIPanelAPI.TextField(bind: UIState<String>, size: Size = theme.textField.size, modifier: Modifier = Modifier,
  contentPadding: PaddingValues = theme.textField.contentPadding, font: Font = theme.textField.font, placeholder: String? = null, enabled: Boolean = true,
  onSubmit: ((String) -> Unit)? = null): TextFieldAPI
fun UIPanelAPI.Button(text: String, size: Size = theme.button.size, modifier: Modifier = Modifier, contentPadding: PaddingValues = theme.button.contentPadding,
  color: Color = theme.button.color ?: settings.basePlayerColor, backgroundColor: Color = theme.button.backgroundColor ?: settings.darkPlayerColor,
  font: ButtonFont = theme.button.font, textAlign: TextAlign = theme.button.textAlign, cutStyle: CutStyle = theme.button.cutStyle, shortcut: Int? = null,
  shortcutPutLast: Boolean = true, enabled: Boolean = true, onClick: (() -> Unit)? = null): ButtonAPI
fun UIPanelAPI.AreaCheckbox(text: String, bind: UIState<Boolean>? = null, size: Size = theme.areaCheckbox.size, modifier: Modifier = Modifier,
  contentPadding: PaddingValues = theme.areaCheckbox.contentPadding, baseColor: Color = theme.areaCheckbox.baseColor ?: settings.basePlayerColor,
  darkColor: Color = theme.areaCheckbox.darkColor ?: settings.darkPlayerColor,
  brightColor: Color = theme.areaCheckbox.brightColor ?: settings.brightPlayerColor, font: Font? = theme.areaCheckbox.font,
  leftAlign: Boolean = theme.areaCheckbox.leftAlign, buttonGroup: ButtonGroup? = null, enabled: Boolean = true): ButtonAPI
fun UIPanelAPI.AreaCheckbox(text: String, checked: Boolean, size: Size = theme.areaCheckbox.size, modifier: Modifier = Modifier,
  contentPadding: PaddingValues = theme.areaCheckbox.contentPadding, baseColor: Color = theme.areaCheckbox.baseColor ?: settings.basePlayerColor,
  darkColor: Color = theme.areaCheckbox.darkColor ?: settings.darkPlayerColor,
  brightColor: Color = theme.areaCheckbox.brightColor ?: settings.brightPlayerColor, font: Font? = theme.areaCheckbox.font,
  leftAlign: Boolean = theme.areaCheckbox.leftAlign, enabled: Boolean = true, onClick: (() -> Unit)? = null): ButtonAPI
fun UIPanelAPI.Checkbox(text: String? = null, bind: UIState<Boolean>? = null, size: Size = theme.checkbox.size, modifier: Modifier = Modifier,
  contentPadding: PaddingValues = theme.checkbox.contentPadding, checkboxSize: UICheckboxSize? = theme.checkbox.checkboxSize, font: Font = theme.checkbox.font,
  color: Color = theme.checkbox.color ?: settings.basePlayerColor, buttonGroup: ButtonGroup? = null, enabled: Boolean = true): ButtonAPI
fun UIPanelAPI.Checkbox(text: String? = null, checked: Boolean, size: Size = theme.checkbox.size, modifier: Modifier = Modifier,
  contentPadding: PaddingValues = theme.checkbox.contentPadding, checkboxSize: UICheckboxSize? = theme.checkbox.checkboxSize, font: Font = theme.checkbox.font,
  color: Color = theme.checkbox.color ?: settings.basePlayerColor, enabled: Boolean = true, onCheckedChange: ((Boolean) -> Unit)? = null): ButtonAPI
fun UIPanelAPI.Slider(bind: UIState<Float>, size: BoundedSize = theme.slider.size, modifier: Modifier = Modifier,
  valueRange: ClosedFloatingPointRange<Float> = 0f..100f, text: String? = null,
  barColor: Color = theme.slider.barColor ?: settings.getColor("progressBarStandardColor") ?: VanillaColors.base,
  widgetColor: Color = theme.slider.widgetColor ?: settings.getColor("widgetBorderColorBright") ?: VanillaColors.bright,
  configure: (SliderAPI.() -> Unit)? = null, step: Float? = null, labelFormat: ((Float) -> String)? = null, enabled: Boolean = true,
  onValueChange: ((Float) -> Unit)? = null): BoxedUISlider
fun UIPanelAPI.ProgressBar(progress: Float, size: BoundedSize = theme.progressBar.size, modifier: Modifier = Modifier,
  valueRange: ClosedFloatingPointRange<Float> = 0f..100f, text: String? = null,
  barColor: Color = theme.progressBar.barColor ?: settings.getColor("progressBarStandardColor") ?: VanillaColors.base,
  configure: (SliderAPI.() -> Unit)? = null, animate: Boolean = true): BoxedUISlider
// Holo.kt
fun UIPanelAPI.Holo(size: BoundedSize, modifier: Modifier = Modifier, open: Boolean = true, background: HoloBackground = HoloBackground.Dialog,
  contentKey: Any? = null, foldDuration: Float = 0.25f, animateFirstOpen: Boolean = true, contentInset: Float = 7f, builder: StarUIBuilder = {}): BoxedUIHolo
// LazyLists.kt
fun <T> UIPanelAPI.LazyColumn(items: List<T>, size: BoundedSize = Size.fillMaxSize(), modifier: Modifier = Modifier, itemHeight: Float,
  key: ((T) -> Any)? = null, spacing: Float = 0f, fitWholeRows: Boolean = false, itemContent: (@StarUIDsl CustomPanelAPI).(item: T) -> Unit): CustomPanelAPI
fun <T> UIPanelAPI.LazyRow(items: List<T>, size: BoundedSize = Size.fillMaxWidth(height = 100f), modifier: Modifier = Modifier, itemWidth: Float,
  key: ((T) -> Any)? = null, spacing: Float = 0f, itemContent: (@StarUIDsl CustomPanelAPI).(item: T) -> Unit): CustomPanelAPI
// Sections.kt
fun UIPanelAPI.SectionHeading(text: String, size: Size = theme.sectionHeading.size, modifier: Modifier = Modifier,
  color: Color = theme.sectionHeading.color ?: VanillaColors.base, backgroundColor: Color = theme.sectionHeading.backgroundColor ?: VanillaColors.dark,
  textAlign: TextAlign = theme.sectionHeading.textAlign): LabelAPI
fun UIPanelAPI.Section(title: String?, size: Size = theme.section.size, modifier: Modifier = Modifier,
  contentPadding: PaddingValues = theme.section.contentPadding, spacing: Float = theme.section.spacing,
  backgroundColor: Color = theme.section.backgroundColor ?: VanillaColors.panel, borderColor: Color = theme.section.borderColor ?: VanillaColors.dark,
  builder: StarUIBuilder = {}): CustomPanelAPI
// Spacers.kt
fun UIPanelAPI.Spacer(size: BoundedSize = Size.fillMaxSize(), modifier: Modifier = Modifier): CustomPanelAPI
fun UIPanelAPI.Divider(modifier: Modifier = Modifier, thickness: Float = theme.divider.thickness, color: Color = theme.divider.color ?: VanillaColors.dark): CustomPanelAPI
fun UIPanelAPI.FlexSpacer(weight: Float = 1f, modifier: Modifier = Modifier): CustomPanelAPI
// Tables.kt
sealed class TableCell
data class TableSort(val column: Int, val descending: Boolean = false)
object TableCellScope {
  fun cell(text: String, color: Color? = null, align: TextAlign? = null, highlightedText: Collection<Pair<String, Color>>? = null): TableCell
  fun custom(builder: StarUIBuilder): TableCell
}
class TableColumn<T> { fun sortBy(descendingFirst: Boolean = false, selector: (T) -> Comparable<*>?): TableColumn<T> }
class TableScope<T> {
  fun column(title: String, width: Float? = null, weight: Float = 1f, align: TextAlign = TextAlign.Center, tooltip: String? = null,
    content: TableCellScope.(T) -> String): TableColumn<T>
  fun column(title: String, width: Float? = null, weight: Float = 1f, align: TextAlign = TextAlign.Center, tooltip: String? = null,
    content: TableCellScope.(T) -> TableCell): TableColumn<T>
}
fun <T> UIPanelAPI.Table(items: List<T>, size: Size = theme.table.size, modifier: Modifier = Modifier, rowKey: ((T) -> Any)? = null,
  itemHeight: Float = theme.table.itemHeight, withHeader: Boolean = theme.table.withHeader, withBorder: Boolean = theme.table.withBorder,
  baseColor: Color = theme.table.baseColor ?: VanillaColors.base, darkColor: Color = theme.table.darkColor ?: VanillaColors.dark,
  sortIconColor: Color = theme.table.sortIconColor ?: VanillaColors.bright, emptyText: String = "", rowTooltipWidth: Float = 300f,
  rowTooltipLocation: TooltipLocation = TooltipLocation.ABOVE, rowTooltip: ((@StarUIDsl TooltipMakerAPI).(T) -> Unit)? = null,
  onRowClick: ((T) -> Unit)? = null, sort: UIState<TableSort?>? = null, rowModifier: ((T) -> Modifier)? = null, headerHeight: Float = 20f,
  textFont: Font = theme.table.textFont, fitWholeRows: Boolean = false, columns: TableScope<T>.() -> Unit): CustomPanelAPI
// VanillaElements.kt
fun UIPanelAPI.TooltipMakerPanel(size: Size = Size.wrapContent(), modifier: Modifier = Modifier, inputs: Any? = null,
  onButtonClick: ((data: Any?) -> Unit)? = null, content: TooltipMakerAPI.(width: Float) -> Unit): CustomPanelAPI
class StatGridScope { fun entry(label: String, value: String, valueColor: Color? = null) }
fun UIPanelAPI.StatGrid(size: Size = Size.wrapContent(), modifier: Modifier = Modifier, columns: Int = 1, labelColor: Color? = null,
  valueFirst: Boolean = false, valueWidth: Float = 50f, valuePad: Float = 10f, entries: StatGridScope.() -> Unit): CustomPanelAPI
fun UIPanelAPI.StatModGrid(stat: MutableStat, size: Size = Size.wrapContent(), modifier: Modifier = Modifier, valueWidth: Float = 50f, valuePad: Float = 10f,
  getter: TooltipMakerAPI.StatModValueGetter? = null): CustomPanelAPI
fun UIPanelAPI.StatModGrid(stat: StatBonus, size: Size = Size.wrapContent(), modifier: Modifier = Modifier, valueWidth: Float = 50f, valuePad: Float = 10f,
  getter: TooltipMakerAPI.StatModValueGetter? = null): CustomPanelAPI
fun UIPanelAPI.LabelledValue(label: String, value: String, size: Size = Size.wrapContent(), modifier: Modifier = Modifier,
  labelColor: Color = VanillaColors.text, valueColor: Color = VanillaColors.highlight): CustomPanelAPI
fun UIPanelAPI.RelationshipBar(value: Float, size: Size = Size.wrapContent(), modifier: Modifier = Modifier): CustomPanelAPI
fun UIPanelAPI.RelationshipBar(faction: FactionAPI, size: Size = Size.wrapContent(), modifier: Modifier = Modifier): CustomPanelAPI
fun UIPanelAPI.RelationshipBar(person: PersonAPI, size: Size = Size.wrapContent(), modifier: Modifier = Modifier): CustomPanelAPI
fun UIPanelAPI.ImportanceIndicator(importance: PersonImportance, size: Size = Size.wrapContent(), modifier: Modifier = Modifier): CustomPanelAPI
class CommodityIconsScope {
  fun icons(commodityId: String, count: Int, mode: IconRenderMode = IconRenderMode.NORMAL)
  fun icons(commodity: CommoditySpecAPI, count: Int, mode: IconRenderMode = IconRenderMode.NORMAL)
}
fun UIPanelAPI.CommodityIcons(size: Size = Size.wrapContent(), modifier: Modifier = Modifier, rowHeight: Float? = null, rows: Int? = null,
  centered: Boolean = false, icons: CommodityIconsScope.() -> Unit): CustomPanelAPI
class CostDisplayScope { fun cost(commodityId: String, quantity: Int, consumed: Boolean = true) }
fun UIPanelAPI.CostDisplay(size: Size = Size.wrapContent(), modifier: Modifier = Modifier, title: String? = null, withAvailable: Boolean = false,
  color: Color = VanillaColors.base, darkColor: Color = VanillaColors.dark, boxHeight: Float? = null, costs: CostDisplayScope.() -> Unit): CustomPanelAPI
fun UIPanelAPI.ShipList(ships: List<FleetMemberAPI>, size: Size = Size.wrapContent(), modifier: Modifier = Modifier, columns: Int = 8, rows: Int = 1,
  iconSize: Float = 48f, baseColor: Color = VanillaColors.base): CustomPanelAPI
fun UIPanelAPI.FleetSummary(ships: List<FleetMemberAPI>, size: Size = Size.wrapContent(), modifier: Modifier = Modifier, sort: Boolean = true,
  showBaseHullForDHulls: Boolean = false): CustomPanelAPI
fun UIPanelAPI.CodexEntries(title: String, entryIds: Set<String>, size: Size = Size.wrapContent(), modifier: Modifier = Modifier, sort: Boolean = true): CustomPanelAPI
enum class SkillTooltip { None, Full, Officer, Admin }
fun UIPanelAPI.SkillIcon(skillId: String, size: BoundedSize = Size.exact(40f, 40f), modifier: Modifier = Modifier, learned: Boolean = true,
  elite: Boolean = false, thinBorder: Boolean = false, tooltip: SkillTooltip = SkillTooltip.None, tooltipLocation: TooltipLocation = TooltipLocation.ABOVE): CustomPanelAPI
fun UIPanelAPI.SkillIcon(skillId: String, person: PersonAPI, size: BoundedSize = Size.exact(40f, 40f), modifier: Modifier = Modifier,
  thinBorder: Boolean = false, tooltip: SkillTooltip = SkillTooltip.None, tooltipLocation: TooltipLocation = TooltipLocation.ABOVE): CustomPanelAPI
fun UIPanelAPI.SkillPanel(person: PersonAPI, size: Size = Size.wrapContent(), modifier: Modifier = Modifier, admin: Boolean = false, oneColumn: Boolean = false
): CustomPanelAPI
fun UIPanelAPI.EventProgressBar(intel: BaseEventIntel, size: Size = Size.wrapContent(), modifier: Modifier = Modifier): CustomPanelAPI
fun UIPanelAPI.PlanetInfo(planet: PlanetAPI, size: BoundedSize = Size.exact(400f, 400f), modifier: Modifier = Modifier, showName: Boolean = true,
  withClass: Boolean = false, showConditions: Boolean = false, showHazardRating: Boolean = false): CustomPanelAPI
fun UIPanelAPI.SurveyRequirements(planet: PlanetAPI, size: Size = Size.wrapContent(), modifier: Modifier = Modifier, withText: Boolean = true): CustomPanelAPI
fun UIPanelAPI.CargoList(cargo: CargoAPI, size: Size = Size.wrapContent(), modifier: Modifier = Modifier, max: Int = 100, sort: Boolean = true,
  itemHeight: Float = 20f, itemPad: Float = 3f): CustomPanelAPI
fun UIPanelAPI.PlaythroughData(size: BoundedSize = Size.fillMaxSize(), modifier: Modifier = Modifier): CustomPanelAPI
val CustomPanelAPI.sectorMap: BoxedSectorMap?
fun UIPanelAPI.SectorMap(params: MapParams, size: BoundedSize = Size.fillMaxSize(), modifier: Modifier = Modifier, title: String? = null,
  color: Color = Global.getSector()?.playerFaction?.baseUIColor ?: VanillaColors.base,
  dark: Color = Global.getSector()?.playerFaction?.darkUIColor ?: VanillaColors.dark): CustomPanelAPI
```

## `org.starficz.starui.window`

```kotlin
package org.starficz.starui.window
// Dialogs.kt
data class DialogStatic(val onOpen: Boolean = true, val onConfirm: Boolean = true, val onCancel: Boolean = true) {
  companion object { val Vanilla: DialogStatic; val CancelOnly: DialogStatic; val None: DialogStatic }
}
class StarUIDialog { val isOpen: Boolean; fun confirm(); fun cancel() }
fun UIPanelAPI.Dialog(onDismissRequest: () -> Unit, size: Size = Size.wrapContent(), confirmText: String? = "Confirm", cancelText: String? = null,
  onConfirm: () -> Unit = onDismissRequest, onCancel: () -> Unit = onDismissRequest, static: DialogStatic = DialogStatic.Vanilla, contentKey: Any? = null,
  codexEntryId: String? = null, background: HoloBackground = HoloBackground.Default, pause: Boolean = true,
  footerLeft: ((@StarUIDsl CustomPanelAPI).(dialog: StarUIDialog) -> Unit)? = null, builder: (@StarUIDsl CustomPanelAPI).(dialog: StarUIDialog) -> Unit): StarUIDialog
fun showDialog(size: Size = Size.wrapContent(), confirmText: String? = "Confirm", cancelText: String? = null, onConfirm: () -> Unit = {},
  onCancel: () -> Unit = {}, static: DialogStatic = DialogStatic.Vanilla, contentKey: Any? = null, codexEntryId: String? = null,
  background: HoloBackground = HoloBackground.Default, pause: Boolean = true, footerLeft: ((@StarUIDsl CustomPanelAPI).(dialog: StarUIDialog) -> Unit)? = null,
  builder: (@StarUIDsl CustomPanelAPI).(dialog: StarUIDialog) -> Unit): StarUIDialog
// Layers.kt
class StarUILayer { val panel: CustomPanelAPI; val isOpen: Boolean; fun close() }
fun showLayer(modal: Boolean = true, dim: Float = if (modal) theme.layer.dim else 0f, pause: Boolean = modal, closeOnEscape: Boolean = modal,
  onClose: () -> Unit = {}, builder: (@StarUIDsl CustomPanelAPI).(layer: StarUILayer) -> Unit): StarUILayer
fun UIPanelAPI.Layer(onDismissRequest: () -> Unit, modal: Boolean = true, dim: Float = if (modal) theme.layer.dim else 0f, pause: Boolean = modal,
  dismissOnEscape: Boolean = modal, builder: StarUIBuilder): StarUILayer
// Toasts.kt
class StarUIToast { val isOpen: Boolean; fun close() }
fun showToast(text: String, duration: Float = 3f, alignment: Alignment = Alignment.BottomRight, color: Color? = null): StarUIToast
fun showToast(duration: Float = 3f, alignment: Alignment = Alignment.BottomRight, builder: StarUIBuilder): StarUIToast
```

## `org.starficz.starui.modifier`

```kotlin
package org.starficz.starui.modifier
// EventModifiers.kt
fun Modifier.hitBoxPadding(all: Float): Modifier; fun Modifier.hitBoxPadding(horizontal: Float, vertical: Float): Modifier
fun Modifier.hitBoxPadding(vararg namedArgumentsOnly: NamedArgumentsOnly, horizontal: Float = 0f, vertical: Float = 0f, left: Float = horizontal,
  top: Float = vertical, right: Float = horizontal, bottom: Float = vertical): Modifier
fun Modifier.consumeInput(mouse: Boolean = true, keyboard: Boolean = false): Modifier
fun Modifier.clickable(enabled: Boolean = true, clickSound: String? = "ui_button_pressed", hoverSound: String? = "ui_button_mouseover",
  disabledClickSound: String? = "ui_button_disabled_pressed", consume: Boolean = true, onClick: () -> Unit): Modifier
fun Modifier.onClick(action: (InputEventAPI) -> Unit): Modifier; fun Modifier.onClickRelease(action: (InputEventAPI) -> Unit): Modifier
fun Modifier.onClickOutside(action: (InputEventAPI) -> Unit): Modifier; fun Modifier.onHover(action: (InputEventAPI) -> Unit): Modifier
fun Modifier.onHoverEnter(action: (InputEventAPI) -> Unit): Modifier; fun Modifier.onHoverExit(action: (InputEventAPI) -> Unit): Modifier
fun Modifier.hoverState(hovered: UIState<Boolean>): Modifier; fun Modifier.onMouseHeld(action: (InputEventAPI) -> Unit): Modifier
fun Modifier.onKeyDown(action: (InputEventAPI) -> Unit): Modifier; fun Modifier.onKeyUp(action: (InputEventAPI) -> Unit): Modifier
fun Modifier.onKeyHeld(action: (InputEventAPI) -> Unit): Modifier
// LayoutModifiers.kt
class NamedArgumentsOnly
data class PaddingValues(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f) {
  val horizontal: Float; val vertical: Float
  operator fun plus(other: PaddingValues): PaddingValues
  companion object { val Zero: PaddingValues; fun all(all: Float): PaddingValues; fun symmetric(horizontal: Float = 0f, vertical: Float = 0f): PaddingValues }
}
fun Modifier.margin(all: Float): Modifier; fun Modifier.margin(horizontal: Float, vertical: Float): Modifier
fun Modifier.margin(vararg namedArgumentsOnly: NamedArgumentsOnly, horizontal: Float = 0f, vertical: Float = 0f, left: Float = horizontal,
  top: Float = vertical, right: Float = horizontal, bottom: Float = vertical): Modifier
fun Modifier.padding(all: Float): Modifier; fun Modifier.padding(horizontal: Float, vertical: Float): Modifier
fun Modifier.padding(vararg namedArgumentsOnly: NamedArgumentsOnly, horizontal: Float = 0f, vertical: Float = 0f, left: Float = horizontal,
  top: Float = vertical, right: Float = horizontal, bottom: Float = vertical): Modifier
fun Modifier.padding(values: PaddingValues): Modifier; fun Modifier.align(alignment: Alignment): Modifier
fun Modifier.anchor(anchor: Anchor.AnchorData): Modifier; fun Modifier.fitVanillaDialog(): Modifier
// Modifier.kt
interface Modifier {
  val operations: List<(UIComponentAPI) -> Unit>
  fun then(action: (UIComponentAPI) -> Unit): Modifier; infix fun then(other: Modifier): Modifier
  companion object : Modifier { val operations: List<(UIComponentAPI) -> Unit> }
}
fun Modifier.onAdvance(action: StarUIPanelPlugin.(amount: Float) -> Unit): Modifier; fun Modifier.onLayout(action: StarUIPanelPlugin.() -> Unit): Modifier
fun Modifier.onFirstLayout(action: StarUIPanelPlugin.() -> Unit): Modifier
fun Modifier.onPositionChanged(action: StarUIPanelPlugin.(PositionAPI) -> Unit): Modifier
fun Modifier.onRender(action: StarUIPanelPlugin.(alphaMult: Float) -> Unit): Modifier
fun Modifier.onRenderBelow(action: StarUIPanelPlugin.(alphaMult: Float) -> Unit): Modifier; fun Modifier.plugin(action: StarUIPanelPlugin.() -> Unit): Modifier
// VisualModifiers.kt
fun Modifier.tooltip(text: String, width: Float = 300f, location: TooltipLocation = TooltipLocation.ABOVE, margin: Float? = null, bgAlpha: Float? = null): Modifier
fun Modifier.tooltip(width: Float = 300f, location: TooltipLocation = TooltipLocation.ABOVE, margin: Float? = null, bgAlpha: Float? = null,
  builder: (@StarUIDsl TooltipMakerAPI).() -> Unit): Modifier
fun Modifier.vanillaTooltip(key: Any?, location: TooltipLocation = TooltipLocation.ABOVE, margin: Float? = null, bgAlpha: Float? = null,
  create: () -> UIComponentAPI): Modifier
fun Modifier.background(color: Color): Modifier; fun Modifier.hoverBackground(color: Color = VanillaColors.dark.withAlpha(140)): Modifier
fun Modifier.hoverBorder(color: Color = VanillaColors.bright, width: Float = 1f): Modifier
fun Modifier.border(color: Color = VanillaColors.dark, width: Float = 1f): Modifier
enum class VanillaFrame {
  TitleMenu;
  val depth: Float
}
fun Modifier.border(frame: VanillaFrame): Modifier
```

## `org.starficz.starui.vanilla`

```kotlin
package org.starficz.starui.vanilla
// Font.kt
enum class Font {
  ARIAL_10, ARIAL_12_BOLD, ARIAL_16_BOLD, INSIGNIA_15, INSIGNIA_16, INSIGNIA_16_A, INSIGNIA_21, INSIGNIA_25, ORBITRON_10, ORBITRON_12, ORBITRON_12_CONDENSED,
  ORBITRON_20, ORBITRON_20_AA, ORBITRON_20_BOLD, ORBITRON_20_AA_BOLD, ORBITRON_24, ORBITRON_24_BOLD, SMALL_FONTS_8, VICTOR_10, VICTOR_12, VICTOR_14, VICTOR_16,
  VICTOR_21
}
enum class ButtonFont {
  ORBITRON_12_CONDENSED, ORBITRON_20, ORBITRON_20_BOLD, ORBITRON_24, ORBITRON_24_BOLD, VICTOR_10, VICTOR_14;
  val font: Font
}
val Font.path: String
// Sound.kt
fun playSound(id: String, volume: Float = 1f, pitch: Float = 1f)
// UIExtensions.kt
fun UIComponentAPI.setMouseOverPad(leftPad: Float, rightPad: Float, topPad: Float, bottomPad: Float)
fun UIComponentAPI.setSize(width: Float, height: Float)
val UIComponentAPI.left: Float; val UIComponentAPI.bottom: Float; val UIComponentAPI.top: Float; val UIComponentAPI.right: Float
fun UIComponentAPI.setLocation(x: Float, y: Float)
val UIComponentAPI.centerX: Float; val UIComponentAPI.centerY: Float; var UIComponentAPI.xAlignOffset: Float; var UIComponentAPI.yAlignOffset: Float
var UIComponentAPI.fader: Fader?; val UIComponentAPI.mouseoverHighlightFader: Fader?; val UIComponentAPI.topAncestor: UIPanelAPI?
var UIComponentAPI.isEnabled: Boolean
fun UIComponentAPI.setTooltipOffsetFromCenter(xMargin: Float, yMargin: Float)
fun UIComponentAPI.setTooltipPositionRelativeToAnchor(xMargin: Float, yMargin: Float, anchor: UIComponentAPI)
fun UIComponentAPI.setSlideData(xOffset: Float, yOffset: Float, durationIn: Float, durationOut: Float)
fun UIComponentAPI.slideIn(); fun UIComponentAPI.slideOut(); fun UIComponentAPI.forceSlideIn(); fun UIComponentAPI.forceSlideOut()
val UIComponentAPI.isSliding: Boolean; val UIComponentAPI.isSlidIn: Boolean; val UIComponentAPI.isSlidOut: Boolean; val UIComponentAPI.isSlidingIn: Boolean
fun UIComponentAPI.setAbsoluteLocation(x: Float, y: Float); fun UIComponentAPI.applyAnchor(anchor: AnchorData)
fun UIPanelAPI.getChildrenNonCopy(): List<UIComponentAPI>
val UIPanelAPI.children: List<UIComponentAPI>
fun UIPanelAPI.findChildWithMethod(name: String? = null, returnType: Class<*>? = null, numOfParams: Int? = null, parameterTypes: Array<Class<*>?>? = null): UIComponentAPI?
fun UIPanelAPI.allChildrenWithMethod(methodName: String): List<UIComponentAPI>
val UIPanelAPI.lastComponent: UIComponentAPI?
fun measureTextSize(text: String, font: Font? = null): Pair<Float, Float>
// VanillaColors.kt
object VanillaColors {
  val base: Color; val dark: Color; val bright: Color; val text: Color; val gray: Color; val highlight: Color; val positive: Color; val negative: Color
  val story: Color; val storyDark: Color; val storyBright: Color; val panel: Color
}
fun Color.withAlpha(alpha: Int): Color
// VanillaHelpers.kt
fun UIComponentAPI.addTooltip(location: TooltipLocation, width: Float, margin: Float? = null, bgAlpha: Float? = null, lambda: (TooltipMakerAPI) -> Unit)
fun UIComponentAPI.addVanillaTooltip(tooltip: UIComponentAPI, location: TooltipLocation = TooltipLocation.ABOVE, margin: Float? = null, bgAlpha: Float? = null)
val SliderAPI.asComponent: UIComponentAPI
fun ButtonAPI.onClick(function: () -> Unit)
// VanillaWrappers.kt
abstract class BoxedUIElement(val vanillaComponent: UIComponentAPI)
var ScrollPanelAPI.renderShadows: Boolean; var ScrollPanelAPI.shadowColor: Color
fun ScrollPanelAPI.addToOverlay(uiComponent: UIComponentAPI)
fun ScrollPanelAPI.removeFromOverlay(uiComponent: UIComponentAPI)
fun LabelAPI.autoSize()
class BoxedUIImage(vanillaComponent: UIComponentAPI) : BoxedUIElement, UIComponentAPI {
  var spriteName: String; var sprite: Sprite; var color: Color; var angle: Float; var borderColor: Color; var outline: Boolean; var textureClamp: Boolean
  var forceNoRounding: Boolean; val originalAspectRatio: Float; var resize: Boolean
  fun setShowBorder(show: Boolean); fun setStretch(stretch: Boolean); fun setRenderSchematic(renderSchematic: Boolean); fun restoreImageSize()
  fun sizeToOriginalSpriteSize(); fun sizeToOriginalAspectRatioWithWidth(width: Float); fun sizeToOriginalAspectRatioWithHeight(height: Float)
}
class BoxedUIShipPreview(vanillaComponent: UIPanelAPI) : BoxedUIElement, UIPanelAPI {
  enum class Style { NONE, NORMAL, MINI }
  var exactScale: Float?
  fun getShips(): Array<ShipAPI>; fun cleanupShips()
  var showFighters: Boolean; var showDestroyedFighters: Boolean; var highlightBrightness: Float
  fun highlight(); fun unhighlight(); fun getHighlightFader(): Fader
  var borderColor: Color
  fun setShowBorder(show: Boolean); fun setBorderNewStyle(newStyle: Boolean)
  var variant: ShipVariantAPI?
  fun setVariant(variant: ShipVariantAPI, shipName: String?)
  fun updateWithStatus(fleetMember: FleetMemberAPI, fleetStatus: FleetMemberStatusAPI)
  fun setWingSpec(fighterWingSpec: FighterWingSpecAPI); fun setScaleDownSmallerShips(enabled: Boolean); fun setScanlines(alpha: Float)
  fun setLabelColor(color: Color); fun hideLabels()
}
class BoxedUISlider(slider: SliderAPI) : BoxedUIElement, UIComponentAPI, SliderAPI
class BoxedSectorMap(map: SectorMapAPI) : BoxedUIElement, UIPanelAPI, SectorMapAPI {
  fun centerOn(location: Vector2f); fun centerOnEntity(entity: SectorEntityToken); fun zoomOutAndCenter()
  val worldCenter: Vector2f
}
class BoxedUIHolo : BoxedUIElement, UIComponentAPI {
  val content: CustomPanelAPI
  fun open(duration: Float = 0.25f, flicker: Boolean = true); fun close(duration: Float = 0.25f, flicker: Boolean = true); fun forceOpen(); fun forceClose()
  val fold: Fader; val isOpen: Boolean; val isClosed: Boolean; var noiseAlpha: Float
  fun flickerNoise(rampUp: Float, decay: Float)
  val contentInset: Float
  fun setRenderBackground(render: Boolean); fun setBackgroundAlpha(lines: Int, offsetLines: Int); fun setAlwaysScissor(scissor: Boolean)
  var transitionsEnabled: Boolean
}
data class HoloBackground(val lines: Int, val offsetLines: Int) {
  companion object { val Dialog: HoloBackground; val Default: HoloBackground; val TitleScreen: HoloBackground }
}
```

## `org.starficz.starui.runtime`

```kotlin
package org.starficz.starui.runtime
// StarUIPanelPlugin.kt
class StarUIPanelPlugin : BaseCustomUIPanelPlugin {
  companion object { fun getAttached(component: UIComponentAPI): StarUIPanelPlugin?; fun getOrCreate(component: UIComponentAPI): StarUIPanelPlugin }
  val component: UIComponentAPI; val width: Float; val height: Float; val x: Float; val y: Float; val left: Float; val bottom: Float; val top: Float
  val right: Float; val centerX: Float; val centerY: Float; val isDisposed: Boolean; val delegate: CustomUIPanelPlugin?; var customData: Any?
  val isHovering: Boolean; var consumeMouseEvents: Boolean; var consumeKeyEvents: Boolean; var consumeEvents: Boolean
  fun requestLayout(); fun dispose(); fun onPositionChanged(function: (PositionAPI) -> Unit); fun onRenderBelow(function: (alphaMult: Float) -> Unit)
  fun onLayout(function: () -> Unit); fun onFirstLayout(function: () -> Unit); fun onRender(function: (alphaMult: Float) -> Unit)
  fun onAdvance(function: (amount: Float) -> Unit); fun onClick(function: (InputEventAPI) -> Unit); fun onClickRelease(function: (InputEventAPI) -> Unit)
  fun onClickOutside(function: (InputEventAPI) -> Unit); fun onHover(function: (InputEventAPI) -> Unit); fun onHoverEnter(function: (InputEventAPI) -> Unit)
  fun onHoverExit(function: (InputEventAPI) -> Unit); fun onMouseHeld(function: (InputEventAPI) -> Unit); fun onKeyDown(function: (InputEventAPI) -> Unit)
  fun onKeyUp(function: (InputEventAPI) -> Unit); fun onKeyHeld(function: (InputEventAPI) -> Unit)
}
```
