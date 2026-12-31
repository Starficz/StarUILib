// SkillIcon: vanilla's framed skill icon (the engine's own, found at load by its readable methods), at a level given
// or at a person's level read live; made at its final size and made again when that changes.
// Compiled in the same Kotlin module as the framework (run-test-suite.ps1), so `internal` members are reachable.

import com.fs.starfarer.api.characters.SkillEffectType
import com.fs.starfarer.api.characters.SkillSpecAPI
import com.fs.starfarer.api.Global
import com.fs.starfarer.api.ui.CustomPanelAPI
import com.fs.starfarer.api.ui.LabelAPI
import com.fs.starfarer.api.ui.UIComponentAPI
import com.fs.starfarer.api.ui.UIPanelAPI
import com.fs.starfarer.ui.impl.StandardTooltipV2
import com.fs.starfarer.ui.impl.StandardTooltipV2Expandable
import org.starficz.starui.*
import org.starficz.starui.components.*
import org.starficz.starui.layout.VanillaElementEngine
import org.starficz.starui.modifier.anchor
import org.starficz.starui.modifier.Modifier
import org.starficz.starui.modifier.tooltip
import org.starficz.starui.modifier.vanillaTooltip
import org.starficz.starui.runtime.StarUIPanelPlugin
import org.starficz.starui.vanilla.ReflectionUtils.get
import org.starficz.starui.vanilla.ReflectionUtils.invoke
import org.starficz.starui.vanilla.StarUITooltip
import org.starficz.starui.vanilla.VanillaClasses
import org.starficz.starui.vanilla.children
import org.starficz.starui.vanilla.fader
import org.starficz.starui.vanilla.hasTooltip
import org.starficz.starui.vanilla.xAlignOffset

/** The vanilla icon a SkillIcon holds now. */
private fun iconOf(panel: CustomPanelAPI): UIComponentAPI =
    (StarUIPanelPlugin.getAttached(panel)!!.layoutEngine as VanillaElementEngine).current!!

fun registerSkillIconTests() {
    StarUITestSuite.group("skill-icon") {
        expect(VanillaClasses.skillIconConstructor != null, "vanilla's skill icon and its constructor are found at load")
        val person = Global.getSettings().createPerson()
        val big = UIState(false)
        val made = linkedMapOf<String, CustomPanelAPI>()
        lateinit var live: CustomPanelAPI
        lateinit var sized: CustomPanelAPI
        root.Column(Size.wrapContent(), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f)), spacing = 10f) {
            Row(spacing = 6f) {
                made["not learned"] = SkillIcon("helmsmanship", learned = false)
                made["learned"] = SkillIcon("helmsmanship")
                made["elite"] = SkillIcon("helmsmanship", elite = true)
                made["thin"] = SkillIcon("target_analysis", thinBorder = true)
                made["64 elite"] = SkillIcon("point_defense", Size.exact(64f, 64f), elite = true)
            }
            Row(spacing = 6f) {
                live = SkillIcon("helmsmanship", person)
                val side = if (big.value) 56f else 40f
                sized = SkillIcon("target_analysis", Size.exact(side, side), elite = true)
            }
        }
        frame(); frame()
        for ((name, panel) in made) {
            val icon = iconOf(panel)
            expect(icon.javaClass == VanillaClasses.skillIconClass, "$name holds vanilla's skill icon")
            near(icon.position.width, panel.position.width, "$name's icon fills its panel")
        }
        near(made["learned"]!!.position.width, 40f, "40 x 40 by default, vanilla's skill panel size")
        near(made["64 elite"]!!.position.height, 64f, "an exact size is kept")
        val spec = iconOf(made["learned"]!!).invoke("getSkill") as SkillSpecAPI
        expect(spec.id == "helmsmanship", "the icon shows the skill asked for (${spec.id})")
        screenshot("states")

        // the person overload reads the person's level every frame: no remake when it changes
        val liveIcon = iconOf(live)
        expect(liveIcon.invoke("getStats") === person.stats, "the person overload reads that person's stats")
        person.stats.setSkillLevel("helmsmanship", 2f)
        frame(); frame()
        expect(iconOf(live) === liveIcon, "a level change shows on the same icon, without making it again")
        screenshot("person-elite")

        // it builds its sprites for its first size: a new size makes a new icon at that size
        val before = iconOf(sized)
        big.value = true
        frame(); frame()
        expect(iconOf(sized) !== before, "a new size makes the icon again")
        near(iconOf(sized).position.width, 56f, "at the new size (${iconOf(sized).position.width})")
    }

    StarUITestSuite.group("skill-icon-title-screen-and-tooltips") {
        // #3: SkillIcon(skillId, learned, elite) works outside a campaign (Global.getFactory() == null)
        val savedFactory = Global.getFactory()
        val titleError = try {
            Global.setFactory(null)
            thrown {
                root.Row(Size.wrapContent(), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 40f)), spacing = 6f) {
                    SkillIcon("helmsmanship", learned = true, elite = true, tooltip = SkillTooltip.Officer)
                }
                frame(); frame()
            }
        } finally {
            Global.setFactory(savedFactory)
        }
        expect(titleError == null, "SkillIcon works without a campaign factory (got $titleError)")

        // #14: SkillIcon built-in vanilla skill tooltips (Full on damage_control, Officer & Full on helmsmanship,
        // and caller Modifier.tooltip precedence)
        lateinit var damageFull: CustomPanelAPI
        lateinit var helmOfficer: CustomPanelAPI
        lateinit var helmFull: CustomPanelAPI
        lateinit var customOverride: CustomPanelAPI
        root.Row(Size.wrapContent(), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 120f)), spacing = 8f) {
            damageFull = SkillIcon("damage_control", tooltip = SkillTooltip.Full)
            helmOfficer = SkillIcon("helmsmanship", elite = true, tooltip = SkillTooltip.Officer)
            helmFull = SkillIcon("helmsmanship", elite = true, tooltip = SkillTooltip.Full)
            customOverride = SkillIcon(
                "helmsmanship",
                tooltip = SkillTooltip.Officer,
                modifier = Modifier.tooltip("Custom override")
            )
        }
        frame(); frame()

        // Verify damage_control Full tooltip: showBorder (14 px border overhead), bgAlpha == 1f,
        // recreateEveryFrame == false, 10 px left inset, and DescriptionSkillEffect footnote reflowed into flow
        val dmgTip = damageFull.invoke("getTooltip") as? StandardTooltipV2
        expect(dmgTip != null, "SkillTooltip.Full attaches a StandardTooltipV2 on damage_control")
        if (dmgTip != null) {
            expect(dmgTip is StandardTooltipV2Expandable && !dmgTip.isRecreateEveryFrame(),
                "SkillIcon tooltip sets recreateEveryFrame = false")
            near(dmgTip.get("bgAlpha", searchSuperclass = true) as Float, 1f, "SkillTooltip.Full sets bgAlpha = 1f")
            dmgTip.beforeShown()
            val innerPanel = dmgTip.invoke("getPanel") as UIPanelAPI
            near(dmgTip.position.width - innerPanel.position.width, 14f, "showBorder = true adds 14 px horizontal border")
            near(dmgTip.position.height - innerPanel.position.height, 14f, "showBorder = true adds 14 px vertical border")
            near(innerPanel.children.first().xAlignOffset, 10f, "Full tooltip applies 10 px bordered left inset")
            expect(innerPanel.children.none { it is UIPanelAPI && kotlin.math.abs(it.position.height - 1234f) < 1f },
                "fixed-height DescriptionSkillEffect overlay panel is stripped")
            val descSpec = Global.getSettings().getSkillSpec("damage_control")
                .effectsAPI.firstOrNull { it.type == SkillEffectType.DESCRIPTION }?.asDescriptionEffect?.string?.trim('\n', '\r')
            if (!descSpec.isNullOrEmpty()) {
                val snippet = descSpec.take(24)
                val footnote = innerPanel.children.filterIsInstance<LabelAPI>().firstOrNull { it.text.contains(snippet) }
                expect(footnote != null, "DescriptionSkillEffect footnote is reflowed as a flow LabelAPI")
                expect(innerPanel.position.height >= (footnote?.position?.height ?: 0f),
                    "reflowed footnote fits inside bordered panel height (${innerPanel.position.height})")
            }
        }

        // Verify helmsmanship Officer & Full tooltips
        val officerTip = helmOfficer.invoke("getTooltip") as? StandardTooltipV2
        expect(officerTip != null, "SkillTooltip.Officer attaches a StandardTooltipV2 on helmsmanship")
        if (officerTip != null) {
            expect(officerTip is StandardTooltipV2Expandable && !officerTip.isRecreateEveryFrame(),
                "Officer tooltip sets recreateEveryFrame = false")
            near(officerTip.get("bgAlpha", searchSuperclass = true) as Float, 0.85f, "Officer tooltip keeps vanilla 0.85f bgAlpha")
            officerTip.beforeShown()
            val officerInner = officerTip.invoke("getPanel") as UIPanelAPI
            near(officerTip.position.width - officerInner.position.width, 14f, "Officer tooltip has visible border")
        }
        val helmFullTip = helmFull.invoke("getTooltip") as? StandardTooltipV2
        expect(helmFullTip != null, "SkillTooltip.Full attaches a StandardTooltipV2 on helmsmanship")
        helmFullTip?.beforeShown()

        // Verify caller Modifier.tooltip takes precedence over SkillTooltip
        expect(customOverride.invoke("getTooltip") is StarUITooltip,
            "caller Modifier.tooltip takes precedence over SkillIcon's built-in SkillTooltip")

        // #14: Modifier.vanillaTooltip(key) caches across unrelated rebuilds, recreates on key change,
        // and detaches cleanly on disposal
        val person = Global.getSettings().createPerson()
        val tick = UIState(0)
        val tipKey = UIState("helmsmanship")
        val showTarget = UIState(true)
        var createCalls = 0
        lateinit var target: CustomPanelAPI
        root.Column(Size.wrapContent(), Modifier.anchor(Anchor.inside.topLeft.ofParent(40f, 200f))) {
            @Suppress("UNUSED_VARIABLE")
            val t = tick.value
            val k = tipKey.value
            if (showTarget.value) {
                target = Box(
                    Size.exact(80f, 30f),
                    Modifier.vanillaTooltip(key = k) {
                        createCalls++
                        createVanillaSkillTooltip(k, person.stats, SkillTooltip.Officer)!!
                    }
                )
            }
        }
        frame(); frame()
        val tip0 = target.invoke("getTooltip") as? UIComponentAPI
        expect(createCalls == 1 && tip0 != null, "vanillaTooltip calls create once initially (calls=$createCalls)")

        tick.value++
        frame(); frame()
        expect(createCalls == 1 && target.invoke("getTooltip") === tip0,
            "unrelated scope rebuild keeps cached vanillaTooltip without calling create again (calls=$createCalls)")

        tipKey.value = "target_analysis"
        frame(); frame()
        val tip1 = target.invoke("getTooltip") as? UIComponentAPI
        expect(createCalls == 2 && tip1 != null && tip1 !== tip0,
            "key change recreates vanillaTooltip (calls=$createCalls)")

        // Simulate showing tooltip on screenPanel (faded in so StandardTooltipV2.advance does not self-remove),
        // then dispose the owning Box
        if (tip1 != null) {
            (tip1 as StandardTooltipV2).beforeShown()
            tip1.fader?.forceIn()
            root.addComponent(tip1)
            frame()
            expect(tip1.parent === root, "active vanillaTooltip is mounted on root")
        }
        showTarget.value = false
        frame(); frame()
        expect(!target.hasTooltip(), "disposed component clears its vanillaTooltip")
        if (tip1 != null) {
            expect(tip1.parent == null, "active vanillaTooltip is detached from screen on disposal")
        }
    }
}
