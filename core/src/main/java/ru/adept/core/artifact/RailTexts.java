package ru.adept.core.artifact;

import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.artifact.StepTexts.Step;
import ru.adept.core.config.GaussConfig;
import ru.adept.core.config.RailConfig;
import ru.adept.core.config.RuneConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static ru.adept.core.artifact.StepTexts.format;

/**
 * Описания всех ступеней и вершин рельсы: числа берутся из конфига в момент показа.
 * Тексты — {@code adept_core.step.rail.<сегмент>.<путь>.<ступень>.name/.desc} в языковых файлах.
 */
final class RailTexts {
    private RailTexts() {
    }

    private static double pct(double v) {
        return 100 * v;
    }

    private static double seconds(double ticks) {
        return ticks / 20.0;
    }

    private static double apex() {
        return pct(RailConfig.APEX_BONUS.get());
    }

    private static int range(int step) {
        return GaussConfig.stepValue(RailConfig.RANGE_STEPS.get(), step, RuneConfig.RAIL_RANGE.get().intValue());
    }

    private static int charge(int step) {
        return GaussConfig.stepValue(RailConfig.CHARGE_STEPS.get(), step, RuneConfig.RAIL_CHARGE_TICKS.get());
    }

    private static int capacity(int step) {
        return GaussConfig.stepValue(RailConfig.CAPACITY_STEPS.get(), step, RuneConfig.RAIL_CAPACITY.get());
    }

    static List<Step> steps() {
        List<Step> out = new ArrayList<>();
        // Ствол: «Разгон» (основа), «Пробой» (детали), вершина «Ионный след».
        add(out, Segment.RAIL_BARREL, 0, 1, () -> new Object[]{format(range(1)), format(range(0))});
        add(out, Segment.RAIL_BARREL, 0, 2, () -> new Object[]{format(range(2)), format(range(1))});
        add(out, Segment.RAIL_BARREL, 0, 3, () -> new Object[]{format(pct(RuneConfig.RAIL_FALLOFF.get()))});
        add(out, Segment.RAIL_BARREL, 1, 1, () -> new Object[]{format(pct(RuneConfig.PIERCE_DAMAGE.get()))});
        add(out, Segment.RAIL_BARREL, 1, 2, () -> new Object[]{
                format(RuneConfig.RAIL_PIERCE.get() + RuneConfig.PIERCE_TARGETS.get()), format(RuneConfig.RAIL_PIERCE.get())});
        add(out, Segment.RAIL_BARREL, 1, 3, () -> new Object[]{format(pct(RuneConfig.PIERCE_ARMOR.get()))});
        apex(out, Segment.RAIL_BARREL, () -> new Object[]{format(seconds(RailConfig.TRAIL_TICKS.get())), format(RailConfig.TRAIL_DAMAGE.get()),
                format(seconds(RailConfig.TRAIL_PERIOD.get())), format(apex())});
        // Конденсатор: «Разгон заряда», «Буфер», вершина «Отдача поля».
        add(out, Segment.RAIL_CAPACITOR, 0, 1, () -> new Object[]{format(seconds(charge(1))), format(seconds(charge(0)))});
        add(out, Segment.RAIL_CAPACITOR, 0, 2, () -> new Object[]{format(seconds(charge(2))), format(seconds(charge(1)))});
        add(out, Segment.RAIL_CAPACITOR, 0, 3, () -> new Object[]{format(RailConfig.HOLD_DRAIN.get())});
        add(out, Segment.RAIL_CAPACITOR, 1, 1, () -> new Object[]{format(seconds(RailConfig.SPARE_TICKS.get()))});
        add(out, Segment.RAIL_CAPACITOR, 1, 2, () -> new Object[]{format(pct(RailConfig.SPARE_BOOST.get())),
                format(seconds(RailConfig.SPARE_TICKS.get() / (1 + RailConfig.SPARE_BOOST.get())))});
        add(out, Segment.RAIL_CAPACITOR, 1, 3, () -> new Object[0]);
        apex(out, Segment.RAIL_CAPACITOR, () -> new Object[]{format(RailConfig.FIELD_RADIUS.get()), format(RailConfig.FIELD_PUSH.get()), format(apex())});
        // Аккумулятор: «Ёмкость», «Рекуперация», вершина «Контур маны».
        for (int step = 1; step <= 3; step++) {
            int s = step;
            add(out, Segment.RAIL_BATTERY, 0, s, () -> new Object[]{format(capacity(s)), format(capacity(s - 1)),
                    format(capacity(s) / Math.max(1, RuneConfig.RAIL_SHOT_COST.get()))});
        }
        add(out, Segment.RAIL_BATTERY, 1, 1, () -> new Object[]{format(RailConfig.RECUP_TARGET.get())});
        add(out, Segment.RAIL_BATTERY, 1, 2, () -> new Object[]{format(RailConfig.RECUP_ELITE.get()), format(RailConfig.RECUP_TARGET.get())});
        add(out, Segment.RAIL_BATTERY, 1, 3, () -> new Object[]{format(pct(RailConfig.CONVERTER_LOSS_LOW.get())),
                format(pct(RailConfig.CONVERTER_LOSS.get())), format(RailConfig.CONVERTER_RATE.get())});
        apex(out, Segment.RAIL_BATTERY, () -> new Object[]{format(RailConfig.MANA_SHOT.get()), format(apex())});
        // Казённик: «Барабан», «Подача», вершина «Холостой разряд».
        add(out, Segment.RAIL_BREECH, 0, 1, () -> new Object[]{format(2), format(seconds(RailConfig.FEED_TICKS.get()))});
        add(out, Segment.RAIL_BREECH, 0, 2, () -> new Object[]{format(3), format(2)});
        add(out, Segment.RAIL_BREECH, 0, 3, () -> new Object[]{format(4), format(3)});
        add(out, Segment.RAIL_BREECH, 1, 1, () -> new Object[]{format(seconds(RailConfig.FEED_TICKS_FAST.get())), format(seconds(RailConfig.FEED_TICKS.get()))});
        add(out, Segment.RAIL_BREECH, 1, 2, () -> new Object[0]);
        add(out, Segment.RAIL_BREECH, 1, 3, () -> new Object[]{format(pct(RailConfig.RETURN_CHANCE.get()))});
        apex(out, Segment.RAIL_BREECH, () -> new Object[]{format(pct(RailConfig.BLANK_DAMAGE.get())), format(apex())});
        // Стабилизатор: «Упор», «Подвижность», вершина «Сошки».
        add(out, Segment.RAIL_STABILIZER, 0, 1, () -> new Object[]{format(pct(RailConfig.BRACE_RECOIL.get())),
                format(RailConfig.RECOIL.get() * (1 - RailConfig.BRACE_RECOIL.get())), format(RailConfig.RECOIL.get())});
        add(out, Segment.RAIL_STABILIZER, 0, 2, () -> new Object[]{format(RailConfig.AIM_KICK.get())});
        add(out, Segment.RAIL_STABILIZER, 0, 3, () -> new Object[]{format(pct(RailConfig.BRACE_STILL.get()))});
        add(out, Segment.RAIL_STABILIZER, 1, 1, () -> new Object[]{format(seconds(RailConfig.DRAW_TICKS_FAST.get())), format(seconds(RailConfig.DRAW_TICKS.get()))});
        add(out, Segment.RAIL_STABILIZER, 1, 2, () -> new Object[]{format(RailConfig.MOVING_SPREAD.get())});
        add(out, Segment.RAIL_STABILIZER, 1, 3, () -> new Object[0]);
        apex(out, Segment.RAIL_STABILIZER, () -> new Object[]{format(seconds(RailConfig.BIPOD_TICKS.get())), format(RailConfig.BIPOD_TARGETS.get()), format(apex())});
        // Прицел: «Линза», «Сканер», вершина «Метка».
        add(out, Segment.RAIL_SCOPE, 0, 1, () -> new Object[0]);
        add(out, Segment.RAIL_SCOPE, 0, 2, () -> new Object[]{format(pct(RailConfig.WEAK_LENS.get()))});
        add(out, Segment.RAIL_SCOPE, 0, 3, () -> new Object[]{format(pct(RailConfig.LENS_RANGE.get())),
                format(Math.round(range(0) * (1 + RailConfig.LENS_RANGE.get()))), format(range(0))});
        add(out, Segment.RAIL_SCOPE, 1, 1, () -> new Object[]{format(RailConfig.SCAN_RADIUS.get())});
        add(out, Segment.RAIL_SCOPE, 1, 2, () -> new Object[]{format(RailConfig.SCAN_WALLS.get())});
        add(out, Segment.RAIL_SCOPE, 1, 3, () -> new Object[0]);
        apex(out, Segment.RAIL_SCOPE, () -> new Object[]{format(seconds(RailConfig.MARK_TICKS.get())), format(pct(RailConfig.MARK_DAMAGE.get())), format(apex())});
        return out;
    }

    private static void add(List<Step> out, Segment segment, int path, int step, Supplier<Object[]> args) {
        out.add(new Step(segment.key(path), step, args));
    }

    private static void apex(List<Step> out, Segment segment, Supplier<Object[]> args) {
        out.add(new Step(segment.apexKey(), 1, args));
    }
}
