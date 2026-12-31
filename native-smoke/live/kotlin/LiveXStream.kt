package org.starficz.starui.livecheck

// TEST-ONLY. Compiled into the staged StarUI jar for the campaign checks (build-jar.ps1), never shipped:
// helpers for the "xstream_leak" group (XStreamLeakChecks.java).

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.input.InputEventAPI
import com.fs.starfarer.api.input.InputEventClass
import com.fs.starfarer.api.input.InputEventType
import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.UIPanelAPI
import org.lwjgl.input.Keyboard
import org.starficz.starui.Size
import org.starficz.starui.StarUIBuilder
import org.starficz.starui.StarUIManager
import org.starficz.starui.StarUIPlugin
import org.starficz.starui.UIState
import org.starficz.starui.components.Box
import org.starficz.starui.components.Button
import org.starficz.starui.components.Column
import org.starficz.starui.components.Table
import org.starficz.starui.components.Text
import org.starficz.starui.components.TooltipMakerPanel
import org.starficz.starui.inject
import org.starficz.starui.injection
import org.starficz.starui.modifier.Modifier
import org.starficz.starui.modifier.onClick
import org.starficz.starui.modifier.onKeyDown
import org.starficz.starui.modifier.tooltip
import org.starficz.starui.runtime.StarUIPanelPlugin
import org.starficz.starui.vanilla.ReflectionUtils.get
import org.starficz.starui.vanilla.ReflectionUtils.getConstructorsMatching
import org.starficz.starui.vanilla.getChildrenNonCopy
import patchlib.api.PatchLib
import patchlib.api.query.ClassQuery

object LiveXStream {
    private var eventCtor: org.starficz.starui.vanilla.ReflectionUtils.ReflectedConstructor? = null

    /** Resolves the real engine InputEvent constructor and registers a campaign screen plugin during onApplicationLoad. */
    @JvmStatic
    fun initAtApplicationLoad() {
        // Register a minimal campaign screen plugin so xstream_leak works standalone with Showcase devMode-gated.
        StarUIManager.registerPlugin(object : StarUIPlugin {
            override val addPanelToCampaignUI: StarUIBuilder = { Box(Size.fillMaxSize()) {} }
        })
        val query = ClassQuery.create().subtype(InputEventAPI::class.java).build()
        val candidates = PatchLib.scan(query, false, true).map { it.type }.filter { !it.isInterface }
        eventCtor = candidates.firstNotNullOfOrNull { cls ->
            cls.getConstructorsMatching(
                parameterTypes = arrayOf(
                    InputEventClass::class.java,
                    InputEventType::class.java,
                    Int::class.javaPrimitiveType!!,
                    Int::class.javaPrimitiveType!!,
                    Int::class.javaPrimitiveType!!,
                    Char::class.javaPrimitiveType!!
                )
            ).firstOrNull()
        } ?: throw IllegalStateException(
            "Expected 6-arg InputEvent constructor not found among ${candidates.map { it.name }}"
        )
    }

    /** Constructs a real engine InputEventAPI instance (not a proxy) via PatchLib + ReflectionUtils. */
    @JvmStatic
    fun makeEngineKeyEvent(keyCode: Int, ch: Char): InputEventAPI {
        val ctor = eventCtor ?: throw IllegalStateException(
            "LiveXStream.initAtApplicationLoad() was not called"
        )
        return ctor.newInstance(
            InputEventClass.KEYBOARD_EVENT,
            InputEventType.KEY_DOWN,
            0,
            0,
            keyCode,
            ch
        ) as InputEventAPI
    }

    private fun collectPlugins(root: UIPanelAPI, out: MutableList<StarUIPanelPlugin>) {
        if (root is CustomPanelAPI) {
            val p = StarUIPanelPlugin.getAttached(root)
            if (p != null) out += p
        }
        for (child in root.getChildrenNonCopy()) {
            if (child is UIPanelAPI) collectPlugins(child, out)
        }
    }

    /** Feeds real engine Esc (0x1b) and Backspace (0x08) events to every StarUIPanelPlugin under [root]. */
    @JvmStatic
    fun feedControlCharEvents(root: UIPanelAPI): Int {
        val esc = makeEngineKeyEvent(Keyboard.KEY_ESCAPE, '\u001b')
        val bs = makeEngineKeyEvent(Keyboard.KEY_BACK, '\u0008')
        check(esc.eventChar == '\u001b') { "Expected ESC char 0x1b, got ${esc.eventChar.code}" }
        check(bs.eventChar == '\u0008') { "Expected BS char 0x08, got ${bs.eventChar.code}" }

        val plugins = ArrayList<StarUIPanelPlugin>()
        collectPlugins(root, plugins)
        for (plugin in plugins) {
            plugin.processInput(mutableListOf(esc, bs))
            val handled = plugin.get("lastHandledEvents") as? Collection<*>
            check(handled != null && handled.contains(esc) && handled.contains(bs)) {
                "lastHandledEvents did not retain ESC/BS events on $plugin"
            }
        }
        return plugins.size
    }

    /**
     * Builds a vanilla CustomPanelAPI hosting a StarUI inject() tree (Column, Text, Button, Modifier.tooltip,
     * Modifier.onKeyDown, Table, TooltipMakerPanel) wired to [state]. Returns [hostPanel, columnPanel].
     */
    @JvmStatic
    fun buildStarUIPanel(state: UIState<String>): List<CustomPanelAPI> {
        val host = Global.getSettings().createCustom(500f, 320f, null)
        host.position.setSize(500f, 320f)
        host.position.inTL(0f, 0f)
        var columnPanel: CustomPanelAPI? = null
        host.inject("xstream_leak:test") {
            columnPanel = Column(Size.exact(460f, 280f), Modifier.onKeyDown { }) {
                Text("State: ${state.value}", modifier = Modifier.tooltip("plain tooltip").onClick { })
                Button("Click", modifier = Modifier.tooltip { addPara("rich tooltip", 0f) }.onClick { }) { }
                Table(
                    items = listOf("Alpha", "Beta"),
                    size = Size.exact(380f, 80f),
                    rowTooltip = { item -> addPara(item, 0f) },
                    onRowClick = { _ -> }
                ) {
                    column("Name") { it }
                }
                TooltipMakerPanel(Size.exact(260f, 30f), onButtonClick = { }) {
                    addPara("tm", 0f)
                }
            }
        }
        val inner = columnPanel ?: throw IllegalStateException("Column panel not created")
        return listOf(host, inner)
    }

    /** Returns the injected StarUI screen panel on [core], or null. */
    @JvmStatic
    fun coreScreenPanel(core: UIPanelAPI?): CustomPanelAPI? = core?.injection(StarUIManager.SCREEN_KEY)

    /** Attaches a strong observer to [state] that runs [onWrite] on every change. */
    @JvmStatic
    fun observeState(state: UIState<String>, onWrite: Runnable) {
        state.observeForever { onWrite.run() }
    }
}
