// Serialization: StarUI runtime objects must stay transient if a vanilla or mod bug leaks a live UI tree into
// XStream's save graph, and saves written with StarUILib enabled must still load even if StarUILib is removed.

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.campaign.BaseCustomUIPanelPlugin
import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.UIPanelAPI
import com.thoughtworks.xstream.XStream
import com.thoughtworks.xstream.io.xml.StaxDriver
import org.lwjgl.input.Keyboard
import org.starficz.starui.Size
import org.starficz.starui.StarUITheme
import org.starficz.starui.UIState
import org.starficz.starui.components.*
import org.starficz.starui.inject
import org.starficz.starui.internal.ModPlugin
import org.starficz.starui.modifier.*
import org.starficz.starui.runtime.StarUIPanelPlugin
import org.starficz.starui.window.Layers
import org.starficz.starui.window.showLayer
import org.starficz.staruisamples.showcase.Showcase

private class LeakedSaveGraph(
    val leakedDialogPanel: CustomPanelAPI,
    val duplicatePluginA: StarUIPanelPlugin,
    val duplicatePluginB: StarUIPanelPlugin,
    val duplicateThemeA: StarUITheme,
    val duplicateThemeB: StarUITheme,
    val duplicateModifierA: Modifier,
    val duplicateModifierB: Modifier,
    val showcasePlugin: Showcase.Plugin,
)

private class SavedModState(
    val filter: UIState<String>,
)

/** Configures an XStream the same way CampaignGameManager does (StaxDriver, ID references, short system attrs). */
private fun campaignXStream(withStarUI: Boolean, classLoader: ClassLoader? = null): XStream {
    val x = XStream(StaxDriver())
    x.setMode(XStream.ID_REFERENCES)
    x.aliasSystemAttribute("ref", "reference")
    x.aliasSystemAttribute("cl", "class")
    x.aliasSystemAttribute("z", "id")
    x.aliasSystemAttribute("defined-in", "d-i")
    if (classLoader != null) x.classLoader = classLoader
    if (withStarUI) ModPlugin().configureXStream(x)
    return x
}

/** Rejects any StarUILib class, simulating loading the save after StarUILib has been uninstalled. */
private fun withoutStarUIClassLoader(parent: ClassLoader): ClassLoader = object : ClassLoader(parent) {
    override fun loadClass(name: String, resolve: Boolean): Class<*> {
        if (name.startsWith("org.starficz.starui.") || name.startsWith("org.starficz.staruisamples.")) {
            throw ClassNotFoundException("Simulated StarUILib uninstalled: $name")
        }
        return super.loadClass(name, resolve)
    }
}

fun registerSerializationTests() {
    StarUITestSuite.group("xstream-starui-is-transient") {
        val prevHost = Layers.testHost
        val leakedPanel = Global.getSettings().createCustom(600f, 400f, null)
        leakedPanel.position.setSize(600f, 400f)
        leakedPanel.position.inTL(0f, 0f)
        Layers.testHost = leakedPanel
        val state = UIState("initial")
        var observedCount = 0
        state.observeForever { observedCount++ }

        var containerPanel: CustomPanelAPI? = null
        var leafButton: Any? = null
        try {
            // Attach every kind of StarUI runtime object onto a vanilla CustomPanel (like a leaked InteractionDialog):
            // inject() (Injections.Records in ObjectRepository + StarUIPanelPlugin), ButtonListener, leaf NodeStore.Holder,
            // Modifier.tooltip (StandardTooltipV2Expandable), Table (TooltipCreator + ActionListenerDelegate),
            // TooltipMakerPanel (anonymous BaseCustomUIPanelPlugin), and a Layer (Layers.Stack in ObjectRepository).
            leakedPanel.inject("serialization:test") {
                containerPanel = Column(Size.exact(500f, 320f), Modifier.onKeyDown { }) {
                    Text("State: ${state.value}", modifier = Modifier.tooltip("plain tooltip").onClick { })
                    leafButton = Button("Click", modifier = Modifier.tooltip { addPara("rich", 0f) }.onClick { }) { }
                    Table(
                        items = listOf("Alpha", "Beta"),
                        size = Size.exact(400f, 80f),
                        rowTooltip = { item -> addPara(item, 0f) },
                        onRowClick = { _ -> }
                    ) {
                        column("Name") { it }
                    }
                    TooltipMakerPanel(Size.exact(300f, 30f), onButtonClick = { }) {
                        addPara("tm", 0f)
                    }
                }
            }
            val layer = showLayer(modal = false, pause = false) {
                Box(Size.exact(100f, 40f)) { Text("Layer") }
            }
            NativeSmokeSupport.advance(leakedPanel, 2)
            NativeSmokeSupport.render(leakedPanel)

            // Feed Esc (0x1b) and Backspace (0x08) into the panel so lastHandledEvents / spareHandledEvents would
            // hold illegal XML 1.0 control characters if StarUIPanelPlugin were ever serialized.
            Input.sendList(leakedPanel, Input.keyDown(Keyboard.KEY_ESCAPE, '\u001b'))
            Input.sendList(leakedPanel, Input.keyDown(Keyboard.KEY_BACK, '\u0008'))

            val plugin = StarUIPanelPlugin.getAttached(containerPanel!!)!!
            val theme = StarUITheme()
            val mod = Modifier.padding(4f)
            val graph = LeakedSaveGraph(
                leakedDialogPanel = leakedPanel,
                duplicatePluginA = plugin,
                duplicatePluginB = plugin,
                duplicateThemeA = theme,
                duplicateThemeB = theme,
                duplicateModifierA = mod,
                duplicateModifierB = mod,
                showcasePlugin = Showcase.Plugin()
            )

            val writerXStream = campaignXStream(
                withStarUI = true,
                classLoader = LeakedSaveGraph::class.java.classLoader
            )
            val xml = writerXStream.toXML(graph)

            expect(!xml.contains('\u001b'), "XML contains no raw ESC (0x1b) character")
            expect(!xml.contains('\u0008'), "XML contains no raw Backspace (0x08) character")
            expect(!xml.contains("lastHandledEvents"), "StarUIPanelPlugin fields are not serialized")
            expect(!xml.contains("spareHandledEvents"), "StarUIPanelPlugin spareHandledEvents is not serialized")

            // 1. Round-trip with StarUILib present.
            val loadedWithStarUI = writerXStream.fromXML(xml) as LeakedSaveGraph
            expect(loadedWithStarUI.leakedDialogPanel != null, "leaked panel deserializes with StarUILib loaded")
            expect(loadedWithStarUI.duplicatePluginA == null && loadedWithStarUI.duplicatePluginB == null,
                "duplicate StarUIPanelPlugin refs deserialize to null without Invalid reference")
            expect(loadedWithStarUI.duplicateThemeA == null && loadedWithStarUI.duplicateThemeB == null,
                "duplicate transient StarUI objects deserialize to null without Invalid reference")
            expect(loadedWithStarUI.duplicateModifierA == null && loadedWithStarUI.duplicateModifierB == null,
                "duplicate transient Modifier objects deserialize to null without Invalid reference")
            expect(loadedWithStarUI.showcasePlugin == null, "Showcase.Plugin deserializes to null")

            // 2. Round-trip with StarUILib completely absent from the ClassLoader (simulating mod removal).
            val noStarUI = campaignXStream(
                withStarUI = false,
                classLoader = withoutStarUIClassLoader(LeakedSaveGraph::class.java.classLoader)
            )
            // LeakedSaveGraph has StarUIPanelPlugin/StarUITheme/etc. as field types, so test the leaked vanilla panel
            // directly — that is what a real save actually holds when vanilla/another mod leaks UI.
            val panelXml = writerXStream.toXML(leakedPanel)
            expect(!panelXml.contains('\u001b') && !panelXml.contains('\u0008'), "panel XML has no illegal control chars")
            val loadedWithoutStarUI = noStarUI.fromXML(panelXml) as CustomPanelAPI
            expect(loadedWithoutStarUI != null, "leaked vanilla panel loads cleanly with StarUILib uninstalled")
            val injectedChild = loadedWithoutStarUI.getChildrenCopy2().firstOrNull { it is CustomPanelAPI } as? CustomPanelAPI
            expect(injectedChild?.plugin == null,
                "deserialized StarUI panel plugin resolves to null (got ${injectedChild?.plugin?.javaClass?.name})")

            // 3. UIState keeps its value if a mod explicitly puts one in saved data, while dropping all UI subscribers.
            val stateXml = writerXStream.toXML(SavedModState(state))
            expect(!stateXml.contains("scopeSubscribers"), "UIState scopeSubscribers is transient")
            expect(!stateXml.contains("strongObservers"), "UIState strongObservers is transient")
            expect(!stateXml.contains("observers"), "UIState observers is transient")
            val loadedState = (writerXStream.fromXML(stateXml) as SavedModState).filter
            expect(loadedState.value == "initial", "UIState preserves its value across save/load (got ${loadedState.value})")
            val before = observedCount
            loadedState.value = "updated"
            expect(loadedState.value == "updated", "deserialized UIState can be written without NPE")
            expect(observedCount == before, "deserialized UIState dropped old observers")

            layer.close()
        } finally {
            Layers.testHost = prevHost
            leafButton?.hashCode()
        }
    }
}
