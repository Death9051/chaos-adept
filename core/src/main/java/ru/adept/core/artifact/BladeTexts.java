package ru.adept.core.artifact;

import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.artifact.StepTexts.Step;
import ru.adept.core.config.BalanceConfig;
import ru.adept.core.config.BladeConfig;
import ru.adept.core.config.GaussConfig;
import ru.adept.core.config.WeaponFocusConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static ru.adept.core.artifact.StepTexts.format;

/** Описания ступеней и вершин энергоклинка с числами из конфига (как {@link GaussTexts}). */
final class BladeTexts {
    private BladeTexts() {
    }

    private static String pct(double v) {
        return format(100 * v);
    }

    private static String apex() {
        return pct(BladeConfig.APEX_BONUS.get());
    }

    static List<Step> steps() {
        List<Step> out = new ArrayList<>();
        add(out, Segment.BLADE_EMITTER, 0, 1, () -> new Object[]{format(BladeConfig.FORM_REACH.get())});
        add(out, Segment.BLADE_EMITTER, 0, 2, () -> new Object[]{format(BladeConfig.SWEEP_TARGETS.get()), pct(BladeConfig.SWEEP_DAMAGE.get())});
        add(out, Segment.BLADE_EMITTER, 0, 3, () -> new Object[]{});
        add(out, Segment.BLADE_EMITTER, 1, 1, () -> new Object[]{format(BalanceConfig.BLADE_EDGE_DAMAGE_PER_STEP.get()),
                format(BalanceConfig.BLADE_BASE_DAMAGE.get() + BalanceConfig.BLADE_EDGE_DAMAGE_PER_STEP.get())});
        add(out, Segment.BLADE_EMITTER, 1, 2, () -> new Object[]{pct(BladeConfig.EDGE_ARMOR.get())});
        add(out, Segment.BLADE_EMITTER, 1, 3, () -> new Object[]{format(BladeConfig.BLEED_DAMAGE.get()), format(BladeConfig.BLEED_SECONDS.get())});
        apex(out, Segment.BLADE_EMITTER, () -> new Object[]{format(BladeConfig.SERIES_LENGTH.get()), format(BladeConfig.WAVE_RANGE.get()),
                pct(BladeConfig.WAVE_DAMAGE.get()), apex()});

        add(out, Segment.BLADE_DRIVE, 0, 1, () -> new Object[]{pct(BladeConfig.DANCE_SPEED.get())});
        add(out, Segment.BLADE_DRIVE, 0, 2, () -> new Object[]{pct(BladeConfig.DANCE_STEP.get()), pct(BladeConfig.DANCE_MAX.get())});
        add(out, Segment.BLADE_DRIVE, 0, 3, () -> new Object[]{});
        add(out, Segment.BLADE_DRIVE, 1, 1, () -> new Object[]{format(BladeConfig.DASH_RANGE.get()),
                format(BladeConfig.DASH_COST.get()), format(BladeConfig.DASH_COOLDOWN.get() / 20.0)});
        add(out, Segment.BLADE_DRIVE, 1, 2, () -> new Object[]{pct(BladeConfig.DASH_DAMAGE.get())});
        add(out, Segment.BLADE_DRIVE, 1, 3, () -> new Object[]{});
        apex(out, Segment.BLADE_DRIVE, () -> new Object[]{pct(BladeConfig.DASH_DAMAGE.get()), apex()});

        for (int step = 1; step <= 3; step++) {
            int s = step;
            add(out, Segment.BLADE_BATTERY, 0, s, () -> new Object[]{
                    format(GaussConfig.stepValue(BladeConfig.CAPACITY_STEPS.get(), s, BladeConfig.CHARGE.get())),
                    format(GaussConfig.stepValue(BladeConfig.CAPACITY_STEPS.get(), s - 1, BladeConfig.CHARGE.get()))});
            add(out, Segment.BLADE_CONTOUR, 0, s, () -> new Object[]{
                    format(GaussConfig.stepValue(BladeConfig.RESERVE_STEPS.get(), s, BladeConfig.MANA.get())),
                    format(GaussConfig.stepValue(BladeConfig.RESERVE_STEPS.get(), s - 1, BladeConfig.MANA.get()))});
            add(out, Segment.BLADE_SYNC, 0, s, () -> new Object[]{
                    format(GaussConfig.stepValue(BladeConfig.SYNC_STEPS.get(), s, BladeConfig.SYNC_THRESHOLD.get())),
                    format(GaussConfig.stepValue(BladeConfig.SYNC_STEPS.get(), s - 1, BladeConfig.SYNC_THRESHOLD.get()))});
        }
        add(out, Segment.BLADE_BATTERY, 1, 1, () -> new Object[]{format(BladeConfig.RECUP_HIT.get())});
        add(out, Segment.BLADE_BATTERY, 1, 2, () -> new Object[]{format(BladeConfig.RECUP_KILL.get())});
        add(out, Segment.BLADE_BATTERY, 1, 3, () -> new Object[]{pct(BladeConfig.CONVERTER_LOSS_LOW.get()), pct(BladeConfig.CONVERTER_LOSS.get())});
        apex(out, Segment.BLADE_BATTERY, () -> new Object[]{format(BladeConfig.OVERLOAD_COST.get()), format(BladeConfig.OVERLOAD_TICKS.get() / 20.0),
                format(BladeConfig.OVERLOAD_REACH.get()), pct(BladeConfig.OVERLOAD_DAMAGE.get()), apex()});

        add(out, Segment.BLADE_FOCUS, 0, 1, () -> new Object[]{});
        add(out, Segment.BLADE_FOCUS, 0, 2, () -> new Object[]{});
        add(out, Segment.BLADE_FOCUS, 0, 3, () -> new Object[]{format(WeaponFocusConfig.CHAIN_SWITCH.get() / 20.0)});
        add(out, Segment.BLADE_FOCUS, 1, 1, () -> new Object[]{pct(WeaponFocusConfig.ECONOMY_MANA.get()),
                format(WeaponFocusConfig.MANA.get() * (1 - WeaponFocusConfig.ECONOMY_MANA.get())), format(WeaponFocusConfig.MANA.get())});
        add(out, Segment.BLADE_FOCUS, 1, 2, () -> new Object[]{pct(WeaponFocusConfig.ECONOMY_WEAR.get())});
        add(out, Segment.BLADE_FOCUS, 1, 3, () -> new Object[]{pct(WeaponFocusConfig.ECONOMY_CRACK.get()),
                pct(ru.adept.core.config.FocusConfig.FOCUS_CRACK_CHANCE.get())});
        apex(out, Segment.BLADE_FOCUS, () -> new Object[]{format(WeaponFocusConfig.SPILL_RADIUS.get()), pct(WeaponFocusConfig.SPILL_POWER.get()), apex()});
        apex(out, Segment.BLADE_CONTOUR, () -> new Object[]{apex()});
        add(out, Segment.BLADE_CONTOUR, 1, 1, () -> new Object[]{format(BladeConfig.ABSORB_HIT.get())});
        add(out, Segment.BLADE_CONTOUR, 1, 2, () -> new Object[]{format(BladeConfig.ABSORB_STEP.get()), format(BladeConfig.ABSORB_MAX.get())});
        add(out, Segment.BLADE_CONTOUR, 1, 3, () -> new Object[]{format(BladeConfig.ABSORB_ELITE.get()), format(BladeConfig.ABSORB_BOSS.get())});

        add(out, Segment.BLADE_SYNC, 1, 1, () -> new Object[]{pct(BladeConfig.SYNC_SPEED_HIGH.get()), pct(BladeConfig.SYNC_SPEED.get())});
        add(out, Segment.BLADE_SYNC, 1, 2, () -> new Object[]{pct(BladeConfig.SYNC_DAMAGE.get())});
        add(out, Segment.BLADE_SYNC, 1, 3, () -> new Object[]{format(BladeConfig.SYNC_HOLD.get() / 20.0)});
        apex(out, Segment.BLADE_SYNC, () -> new Object[]{pct(BladeConfig.OVERFLOW_LOSS.get()), apex()});
        return out;
    }

    private static void add(List<Step> out, Segment s, int path, int step, Supplier<Object[]> args) {
        out.add(new Step(s.key(path), step, args));
    }

    private static void apex(List<Step> out, Segment s, Supplier<Object[]> args) {
        out.add(new Step(s.apexKey(), 1, args));
    }
}
