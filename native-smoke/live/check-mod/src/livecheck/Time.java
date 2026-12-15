package livecheck;

import com.fs.starfarer.api.Global;
import com.fs.starfarer.settings.StarfarerSettings;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.invoke.VarHandle;

// test only. speedupToggle stops CampaignState resetting fastForward from the held key.
// Looked up via MethodHandles: "if" on 0.98.5a-RC6 (a Java keyword), "ö00000" on 0.98a-RC8.
public final class Time {
    public static float mult = 60f;
    private static VarHandle fastForward = null;
    private static MethodHandle setSpeedupToggle = null;

    private Time() {
    }

    private static void enableSpeedupToggle() {
        try {
            if (setSpeedupToggle == null) {
                MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(StarfarerSettings.class, MethodHandles.lookup());
                MethodType type = MethodType.methodType(void.class, boolean.class);
                for (String name : new String[]{"if", "\u00f600000"}) {
                    try {
                        setSpeedupToggle = lookup.findStatic(StarfarerSettings.class, name, type);
                        break;
                    } catch (NoSuchMethodException ignored) {
                    }
                }
            }
            if (setSpeedupToggle != null) setSpeedupToggle.invokeExact(true);
        } catch (Throwable t) {
            throw new IllegalStateException("Failed to set speedupToggle on StarfarerSettings", t);
        }
    }

    public static void fast(boolean on) {
        enableSpeedupToggle();
        Global.getSettings().setFloat("campaignSpeedupMult", on ? mult : 2f);

        Object state = Global.getSector().getCampaignUI();
        try {
            if (fastForward == null) {
                fastForward = MethodHandles.privateLookupIn(state.getClass(), MethodHandles.lookup())
                        .findVarHandle(state.getClass(), "fastForward", boolean.class);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("No fastForward field on " + state.getClass(), e);
        }
        fastForward.set(state, on);
    }
}
