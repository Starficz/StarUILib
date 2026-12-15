package livecheck;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.api.campaign.CoreUIAPI;
import com.fs.starfarer.api.campaign.rules.MemoryAPI;
import com.fs.starfarer.api.ui.CustomPanelAPI;
import com.fs.starfarer.api.ui.UIPanelAPI;
import org.starficz.starui.UIState;
import org.starficz.starui.livecheck.LiveXStream;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

// Real-world XStream transience check: feeds real engine ESC (0x1b) and Backspace (0x08) events into both a
// freshly-built StarUI CustomPanel and the live campaign CoreUI's injected Showcase StarUIPanelPlugin, deliberately
// leaks CoreUI + the StarUI CustomPanel + a UIState("persisted_ok") (with live observer) into sector memory, saves
// and reloads the campaign, and verifies StarUI runtime plugins were transiently dropped while UIState survived.
public final class XStreamLeakChecks {
    private static final String MEM_KEY = "$starui_xstream_leak_test";
    private static final AtomicInteger PRE_SAVE_OBSERVER_CALLS = new AtomicInteger(0);

    private XStreamLeakChecks() {
    }

    public static List<Step> steps() {
        List<Step> steps = new ArrayList<>();

        // Step 1 (before save): build StarUI panel, feed ESC (0x1b) & Backspace (0x08), leak UI graph into memory, save & reload.
        steps.add(c -> {
            PRE_SAVE_OBSERVER_CALLS.set(0);
            CoreUIAPI core = Global.getSector().getCampaignUI().getCore2();
            c.expect(core instanceof UIPanelAPI, "live campaign CoreUI is present");
            UIPanelAPI corePanel = (UIPanelAPI) core;

            CustomPanelAPI coreScreenPanel = LiveXStream.coreScreenPanel(corePanel);
            c.expect(coreScreenPanel != null, "live CoreUI has StarUILib injected screen panel (Showcase.Plugin)");
            c.expect(coreScreenPanel != null && coreScreenPanel.getPlugin() != null, "live CoreUI screen panel has StarUIPanelPlugin before save");

            int corePluginsFed = coreScreenPanel == null ? 0 : LiveXStream.feedControlCharEvents(coreScreenPanel);
            c.expect(corePluginsFed >= 2, "fed ESC/BS engine InputEvents into live CoreUI StarUIPanelPlugins (count=" + corePluginsFed + ")");

            UIState<String> state = new UIState<>("persisted_ok");
            LiveXStream.observeState(state, PRE_SAVE_OBSERVER_CALLS::incrementAndGet);

            List<CustomPanelAPI> built = LiveXStream.buildStarUIPanel(state);
            CustomPanelAPI hostPanel = built.get(0);
            CustomPanelAPI staruiPanel = built.get(1);
            c.expect(staruiPanel.getPlugin() != null, "StarUI CustomPanel has StarUIPanelPlugin before save");

            int builtPluginsFed = LiveXStream.feedControlCharEvents(hostPanel);
            c.expect(builtPluginsFed >= 2, "fed ESC/BS engine InputEvents into built StarUI CustomPanel plugins (count=" + builtPluginsFed + ")");

            // Deliberately leak live CoreUI, StarUI panels, and UIState into sector memory (simulating vanilla MiscCMD leak).
            Map<String, Object> leaked = new HashMap<>();
            leaked.put("coreUI", corePanel);
            leaked.put("hostPanel", hostPanel);
            leaked.put("staruiPanel", staruiPanel);
            leaked.put("coreScreenPanel", coreScreenPanel);
            leaked.put("uiState", state);

            MemoryAPI mem = Global.getSector().getMemoryWithoutUpdate();
            mem.set(MEM_KEY, leaked);
            c.expect(mem.get(MEM_KEY) == leaked, "leaked UI graph stored in sector memory before save");

            // Step 2: real campaign save + reload
            c.reload();
        });

        // Step 3 (after reload): verify deserialized graph has null StarUI plugins and working UIState, then clean up.
        steps.add(c -> {
            MemoryAPI mem = Global.getSector().getMemoryWithoutUpdate();
            Object raw = mem.get(MEM_KEY);
            c.expect(raw instanceof Map, "leaked map survived campaign save and reload");
            if (!(raw instanceof Map)) {
                mem.unset(MEM_KEY);
                return;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> leaked = (Map<String, Object>) raw;

            c.expect(leaked.get("coreUI") instanceof UIPanelAPI, "leaked CoreUI panel deserialized cleanly");
            c.expect(leaked.get("hostPanel") instanceof CustomPanelAPI, "leaked host CustomPanel deserialized cleanly");

            Object rawStarui = leaked.get("staruiPanel");
            c.expect(rawStarui instanceof CustomPanelAPI, "leaked StarUI CustomPanel deserialized cleanly");
            if (rawStarui instanceof CustomPanelAPI) {
                CustomPanelAPI staruiPanel = (CustomPanelAPI) rawStarui;
                c.eq(staruiPanel.getPlugin(), null, "leaked StarUI CustomPanel plugin transiently dropped to null");
            }

            Object rawCoreScreen = leaked.get("coreScreenPanel");
            c.expect(rawCoreScreen instanceof CustomPanelAPI, "leaked CoreUI screen panel deserialized cleanly");
            if (rawCoreScreen instanceof CustomPanelAPI) {
                CustomPanelAPI coreScreen = (CustomPanelAPI) rawCoreScreen;
                c.eq(coreScreen.getPlugin(), null, "leaked CoreUI injected screen panel plugin transiently dropped to null");
            }

            Object rawState = leaked.get("uiState");
            c.expect(rawState instanceof UIState, "UIState survived campaign save and reload");
            if (rawState instanceof UIState) {
                @SuppressWarnings("unchecked")
                UIState<String> state = (UIState<String>) rawState;
                c.eq(state.getValue(), "persisted_ok", "UIState preserved value across save and reload");
                int before = PRE_SAVE_OBSERVER_CALLS.get();
                state.setValue("updated_after_reload");
                c.eq(state.getValue(), "updated_after_reload", "UIState write after reload works without NPE (readResolve reinitialized @Transient lists)");
                c.eq(PRE_SAVE_OBSERVER_CALLS.get(), before, "UIState dropped pre-save live observers");
            }

            mem.unset(MEM_KEY);
            c.expect(!mem.contains(MEM_KEY), "cleaned up " + MEM_KEY + " from sector memory");
        });

        return steps;
    }
}
