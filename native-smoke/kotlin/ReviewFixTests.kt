// Regression tests for four review findings: a reused component keeps a tooltip it no longer asks for; Box ignores
// child margins when measuring and sizing; ButtonGroup keeps the states of buttons that are gone; an emptied
// Column/Row returns from layout before sizing itself.
// Compiled in the same Kotlin module as the framework (run-test-suite.ps1), so `internal` members are reachable.

import com.fs.starfarer.api.Global
import com.fs.starfarer.api.ui.ButtonAPI
import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.LabelAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import org.starficz.starui.Anchor
import org.starficz.starui.components.*
import org.starficz.starui.inject
import org.starficz.starui.Injections
import org.starficz.starui.modifier.*
import org.starficz.starui.removeInjection
import org.starficz.starui.runtime.nodeOf
import org.starficz.starui.Size
import org.starficz.starui.UIState
import org.starficz.starui.vanilla.children
import org.starficz.starui.vanilla.hasTooltip
import org.starficz.starui.vanilla.ReflectionUtils.invoke
import org.starficz.starui.vanilla.VanillaClasses
import java.awt.Color
import java.lang.ref.WeakReference

private val FIX_BG = Color(30, 40, 30)

private fun at(x: Float, y: Float) = Modifier.anchor(Anchor.inside.topLeft.ofParent(x, y))

/** Non-null while vanilla holds a tooltip for the component (one slot per component; labels and panels alike). */
private fun UIComponentAPI.vanillaTooltip(): Any? = invoke("getTooltipLogic")

private fun createClearedAbandonedHost(): WeakReference<CustomPanelAPI> {
    val host = Global.getSettings().createCustom(200f, 60f, null)
    host.inject("fix:abandoned-host", Size.exact(200f, 60f)) {
        Text("abandoned")
    }
    host.clearChildren()
    return WeakReference(host)
}

private fun TestContext.clickOn(c: UIComponentAPI) {
    Input.sendList(root, Input.move(c.cx, c.cy))
    Input.sendList(root, Input.down(c.cx, c.cy))
    Input.sendList(root, Input.up(c.cx, c.cy))
    NativeSmokeSupport.advance(root, 2)
}

fun registerReviewFixTests() {
    StarUITestSuite.group("fix-tooltip-dropped-on-reuse") {
        val warn = UIState(true)
        val tick = UIState(0)
        lateinit var label: LabelAPI
        lateinit var steady: LabelAPI
        root.Column(Size.wrapContent(), at(40f, 40f).background(FIX_BG)) {
            label = Text("status ${tick.value}", modifier = if (warn.value) Modifier.tooltip("careful") else Modifier)
            steady = Text("always ${tick.value}", modifier = Modifier.tooltip("always here"))
        }
        frame()
        val first = label
        val steadyTooltip = steady.vanillaTooltip()
        expect(label.vanillaTooltip() != null, "the conditional tooltip is attached while warn is true")
        expect(steadyTooltip != null, "the unconditional tooltip is attached")

        tick.value = 1
        frame()
        expect(label === first && label.vanillaTooltip() != null, "a rebuild that applies it again keeps a tooltip")

        warn.value = false
        frame()
        expect(label === first, "the label is reused in place")
        expect(label.vanillaTooltip() == null, "and its tooltip is gone once the builder stops asking for it")
        expect(steady.vanillaTooltip() != null, "the other label's tooltip is untouched")

        warn.value = true
        frame()
        expect(label.vanillaTooltip() != null, "asking again attaches a tooltip again")
    }

    StarUITestSuite.group("fix-box-child-margins") {
        lateinit var wrapped: CustomPanelAPI
        lateinit var filled: CustomPanelAPI
        val wrapBox = root.Box(Size.wrapContent(), at(40f, 40f).background(FIX_BG)) {
            wrapped = Spacer(Size.exact(50f, 30f), Modifier.margin(left = 10f, top = 5f, right = 20f, bottom = 15f).background(Color.RED))
        }
        val fillBox = root.Box(Size.exact(200f, 100f), at(40f, 200f).background(FIX_BG)) {
            filled = Spacer(Size.fillMaxSize(), Modifier.margin(left = 10f, top = 5f, right = 20f, bottom = 15f).background(Color.BLUE))
        }
        frame()
        near(wrapBox.w, 50f + 10f + 20f, "a wrap Box is as wide as its child plus the child's left and right margin")
        near(wrapBox.h, 30f + 5f + 15f, "and as tall as the child plus its top and bottom margin")
        near(wrapped.relLeft(wrapBox), 10f, "the child sits its left margin in from the left")
        near(wrapped.relTop(wrapBox), 5f, "and its top margin down from the top")
        near(filled.w, 200f - 30f, "a fill child is narrowed by its horizontal margin")
        near(filled.h, 100f - 20f, "and shortened by its vertical margin")
        near(filled.relLeft(fillBox), 10f, "and placed inside the margins (left)")
        near(filled.relTop(fillBox), 5f, "and placed inside the margins (top)")
        screenshot("final")
    }

    StarUITestSuite.group("fix-buttongroup-forgets-removed-buttons") {
        // A group that outlives the builder, with toggles that come and go: the classic "solo / select all" group.
        val group = FilterGroup()
        val a = UIState(true); val b = UIState(true); val c = UIState(true)
        val shown = UIState(listOf("a" to a, "b" to b, "c" to c))
        val buttons = linkedMapOf<String, ButtonAPI>()
        root.Column(Size.wrapContent(), at(40f, 40f).background(FIX_BG), spacing = 4f) {
            buttons.clear()
            for ((name, state) in shown.value) key(name) {
                buttons[name] = AreaCheckbox(name.uppercase(), state, Size.exact(120f, 24f), buttonGroup = group)
            }
        }
        frame()

        shown.value = listOf("a" to a, "b" to b)   // C's button is gone; its state lives on elsewhere
        frame()
        expect(buttons.keys.toList() == listOf("a", "b"), "two buttons left (${buttons.keys})")
        c.value = false

        clickOn(buttons["a"]!!)   // solo A
        expect(a.value && !b.value, "clicking A selects only A (a=${a.value} b=${b.value})")
        clickOn(buttons["a"]!!)   // A was the only one selected: select all (of the group's buttons)
        expect(a.value && b.value, "clicking the only selected button selects every button again (a=${a.value} b=${b.value})")
        expect(!c.value, "a state whose button was removed is no longer part of the group (c=${c.value})")
    }

    StarUITestSuite.group("fix-emptied-stack-resizes") {
        val items = UIState(listOf("one", "two", "three"))
        lateinit var col: CustomPanelAPI
        root.CustomPanel(Size.exact(300f, 300f), at(40f, 40f)) {
            col = Column(Size.wrapContent(), Modifier.background(FIX_BG)) {
                for (item in items.value) Text(item)
            }
        }
        frame()
        expect(col.h > 20f, "the Column is as tall as its three rows (${col.h})")
        items.value = emptyList()
        frame()
        near(col.h, 0f, "an emptied wrap Column shrinks to nothing")
        near(col.w, 0f, "in both directions")
    }

    StarUITestSuite.group("fix-tooltip-disposal-and-reuse") {
        // (a) Disposing a component via scope rebuild while its tooltip is actively showing detaches the tooltip
        val showRow = UIState(true)
        lateinit var row: CustomPanelAPI
        root.Column(Size.wrapContent(), at(40f, 40f).background(FIX_BG)) {
            if (showRow.value) {
                row = Row(Size.exact(140f, 24f), Modifier.tooltip("row tip")) { Text("Hover me") }
            }
        }
        frame()
        row.invoke("showTooltip", null)
        frame()
        val rowTip = row.invoke("getTooltip") as? UIComponentAPI
        expect(rowTip != null && rowTip.parent === root, "active row tooltip is mounted on root")

        showRow.value = false
        frame()
        expect(rowTip?.parent == null && rowTip !in root.children, "disposing row detaches active tooltip from root")
        expect(!row.hasTooltip(), "and clears vanilla tooltip logic on the disposed row")

        // (a2) Disposing via removeInjection also detaches an active descendant tooltip
        val host = Global.getSettings().createCustom(200f, 60f, null)
        root.addComponent(host).inTL(40f, 100f)
        lateinit var injectedChild: CustomPanelAPI
        host.inject("fix:tooltip-inject", Size.exact(200f, 60f)) {
            injectedChild = Row(Size.exact(140f, 24f), Modifier.tooltip("injected tip")) { Text("Injected") }
        }
        frame()
        injectedChild.invoke("showTooltip", null)
        frame()
        val injectedTip = injectedChild.invoke("getTooltip") as? UIComponentAPI
        expect(injectedTip != null && injectedTip.parent === root, "active injected tooltip is mounted on root")

        host.removeInjection("fix:tooltip-inject")
        frame()
        expect(injectedTip?.parent == null && injectedTip !in root.children, "removeInjection detaches active descendant tooltip")
        expect(!injectedChild.hasTooltip(), "and clears vanilla tooltip logic on the injected child")

        // (b) Rebuilding a reused component while its tooltip is showing updates in place without orphaning a second tooltip
        val tick = UIState(0)
        lateinit var reusedRow: CustomPanelAPI
        root.Column(Size.wrapContent(), at(40f, 180f).background(FIX_BG)) {
            reusedRow = Row(Size.exact(160f, 24f), Modifier.tooltip("tick ${tick.value}")) { Text("Reuse ${tick.value}") }
        }
        frame()
        reusedRow.invoke("showTooltip", null)
        frame()
        val reusedTipBefore = reusedRow.invoke("getTooltip") as? UIComponentAPI
        val rootChildrenBefore = root.children.size
        expect(reusedTipBefore != null && reusedTipBefore.parent === root, "reused row tooltip is showing on root")

        tick.value = 1
        frame()
        val reusedTipAfter = reusedRow.invoke("getTooltip") as? UIComponentAPI
        expect(reusedTipAfter === reusedTipBefore, "rebuild reuses the same StarUITooltip instance in place")
        expect(reusedTipBefore?.parent === root, "showing tooltip stays mounted without flickering closed")
        expect(root.children.size == rootChildrenBefore, "no orphaned second tooltip added to root (${root.children.size} vs $rootChildrenBefore)")

        // (c) LabelAPI (which lacks vanilla getTooltip() and V.reset() on setTooltip(0f, null)) also detaches cleanly
        val showLabel = UIState(true)
        lateinit var tipLabel: LabelAPI
        root.Column(Size.wrapContent(), at(40f, 230f).background(FIX_BG)) {
            if (showLabel.value) {
                tipLabel = Text("Label with tip", modifier = Modifier.tooltip("label tooltip"))
            }
        }
        frame()
        tipLabel.invoke("showTooltip", null)
        frame()
        val labelTip = nodeOf(tipLabel)?.tooltipRecord?.activeTooltipRef?.get()
        expect(labelTip != null && labelTip.parent === root, "active LabelAPI tooltip is mounted on root")

        showLabel.value = false
        frame()
        expect(labelTip?.parent == null && labelTip !in root.children, "disposing LabelAPI detaches its active tooltip from root")
        expect(!tipLabel.hasTooltip(), "and clears tooltip logic on the disposed LabelAPI")
        expect(nodeOf(tipLabel) == null, "and releases its UINode cleanly")
    }

    StarUITestSuite.group("fix-injections-pending-clears-after-gc") {
        // An injected host cleared on teardown and GC'd without rendering again must not latch Injections.hasPending true forever.
        val hostRef = createClearedAbandonedHost()
        expect(Injections.hasPending, "clearing a host with a live injection sets Injections.hasPending")

        for (i in 0 until 10) {
            if (hostRef.get() == null) break
            System.gc()
            System.runFinalization()
            Thread.sleep(20)
        }
        expect(hostRef.get() == null, "abandoned cleared host is garbage collected")

        // Rendering any other panel must expunge the GC'd entry and clear the volatile latch back to false.
        frame()
        expect(!Injections.hasPending, "Injections.hasPending clears back to false after another panel renders")

        // Sanity check: a live cleared host still rebuilds its injection on its own next render and then clears hasPending.
        val liveHost = Global.getSettings().createCustom(200f, 60f, null)
        root.addComponent(liveHost).inTL(40f, 40f)
        var builds = 0
        liveHost.inject("fix:live-host", Size.exact(200f, 60f)) {
            builds++
            Text("build $builds")
        }
        frame()
        expect(builds == 1, "live host builds its injection initially (builds=$builds)")
        liveHost.clearChildren()
        expect(Injections.hasPending, "clearing live host marks Injections.hasPending")
        frame()
        expect(builds == 2, "live host rebuilds its injection on next render (builds=$builds)")
        expect(!Injections.hasPending, "and clears Injections.hasPending once rebuilt")
    }

    StarUITestSuite.group("fix-vanilla-classes-starsector-only-scan") {
        expect(
            VanillaClasses.hasShipPreview && VanillaClasses.shipPreviewForMember != null && VanillaClasses.shipPreviewWithStyle != null,
            "VanillaClasses finds ship preview class and constructors with excludeModClasses = true"
        )
        expect(
            VanillaClasses.hasSkillIcon && VanillaClasses.skillIconConstructor != null,
            "VanillaClasses finds skill icon class and constructor with excludeModClasses = true"
        )
        expect(
            VanillaClasses.hasHolo && VanillaClasses.holoConstructor != null,
            "VanillaClasses finds holo class and constructor with excludeModClasses = true"
        )
    }
}
