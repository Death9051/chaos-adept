package ru.adept.core.artifact;

import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.artifact.StepTexts.Step;
import ru.adept.core.config.BalanceConfig;
import ru.adept.core.config.GaussConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static ru.adept.core.artifact.StepTexts.format;

/**
 * Описания всех ступеней и вершин гаусс-пушки: числа берутся из конфига в момент показа.
 * Тексты — {@code adept_core.step.gauss.<сегмент>.<путь>.<ступень>.name/.desc} в языковых файлах.
 */
final class GaussTexts {
    private GaussTexts() {
    }

    private static double pct(double v) {
        return 100 * v;
    }

    private static double range() {
        return BalanceConfig.GAUSS_RANGE.get();
    }

    private static double cost() {
        return BalanceConfig.GAUSS_SHOT_COST.get();
    }

    private static double apex() {
        return pct(GaussConfig.APEX_BONUS.get());
    }

    static List<Step> steps() {
        List<Step> out = new ArrayList<>();
        // Ствол: «Разгон» (основа), «Темп» (детали), вершина «Разрядная дуга».
        add(out, Segment.BARREL, 0, 1, () -> new Object[]{format(range() * (1 + GaussConfig.BOOST_RANGE.get())), format(range())});
        add(out, Segment.BARREL, 0, 2, () -> new Object[]{format(pct(GaussConfig.BOOST_ARMOR.get()))});
        add(out, Segment.BARREL, 0, 3, () -> new Object[]{format(pct(GaussConfig.BOOST_PIERCE.get()))});
        add(out, Segment.BARREL, 1, 1, () -> new Object[]{
                format(BalanceConfig.GAUSS_FIRE_RATE.get() * (1 + BalanceConfig.GAUSS_TEMPO_PER_STEP.get())), format(BalanceConfig.GAUSS_FIRE_RATE.get())});
        add(out, Segment.BARREL, 1, 2, () -> new Object[]{format(GaussConfig.AUTO_RATE.get())});
        add(out, Segment.BARREL, 1, 3, () -> new Object[]{format(pct(GaussConfig.SPIN_MAX.get())), format(GaussConfig.SPIN_TICKS.get() / 20.0)});
        apex(out, Segment.BARREL, () -> new Object[]{format(pct(GaussConfig.ARC_CHANCE.get())), format(GaussConfig.ARC_RADIUS.get()),
                format(pct(GaussConfig.ARC_DAMAGE.get())), format(apex())});
        // Катушки: «Стабильность», «Экономия», вершина «Импульс».
        add(out, Segment.COILS, 0, 1, () -> new Object[]{format(GaussConfig.STABLE_SPREAD.get()), format(BalanceConfig.GAUSS_SPREAD.get())});
        add(out, Segment.COILS, 0, 2, () -> new Object[]{format(pct(GaussConfig.STABLE_RECOIL.get()))});
        add(out, Segment.COILS, 0, 3, () -> new Object[]{format(GaussConfig.MOVING_SPREAD.get())});
        add(out, Segment.COILS, 1, 1, () -> new Object[]{format(pct(GaussConfig.ECONOMY_STEP.get())),
                format(cost() * (1 - GaussConfig.ECONOMY_STEP.get())), format(cost())});
        add(out, Segment.COILS, 1, 2, () -> new Object[]{format(pct(GaussConfig.ECONOMY_STEP.get())),
                format(cost() * (1 - 2 * GaussConfig.ECONOMY_STEP.get()))});
        add(out, Segment.COILS, 1, 3, () -> new Object[]{format(GaussConfig.FREE_EVERY.get())});
        apex(out, Segment.COILS, () -> new Object[]{format(GaussConfig.IMPULSE_EVERY.get()), format(apex())});
        // Охладитель: «Теплоотвод», «Сброс», вершина «Контур маны».
        add(out, Segment.COOLER, 0, 1, () -> new Object[]{format(pct(GaussConfig.SINK_HEAT.get()))});
        add(out, Segment.COOLER, 0, 2, () -> new Object[]{format(pct(GaussConfig.SINK_COOL.get())),
                format(pct(BalanceConfig.GAUSS_COOL_PER_SECOND.get() * (1 + GaussConfig.SINK_COOL.get())))});
        add(out, Segment.COOLER, 0, 3, () -> new Object[]{format(GaussConfig.SINK_BURST.get())});
        add(out, Segment.COOLER, 1, 1, () -> new Object[]{format(pct(GaussGunItem.HOT)), format(GaussConfig.PURGE_COOLDOWN.get() / 20.0)});
        add(out, Segment.COOLER, 1, 2, () -> new Object[]{format(GaussConfig.PURGE_DAMAGE.get()), format(GaussConfig.PURGE_RADIUS.get())});
        add(out, Segment.COOLER, 1, 3, () -> new Object[]{format(GaussConfig.PURGE_COOLDOWN_SHORT.get() / 20.0),
                format(GaussConfig.PURGE_COOLDOWN.get() / 20.0)});
        apex(out, Segment.COOLER, () -> new Object[]{format(GaussConfig.OVERHEAT_MANA.get()), format(apex())});
        // Аккумулятор: «Ёмкость», «Рекуперация», вершина «Шоковый разряд».
        for (int step = 1; step <= 3; step++) {
            int s = step;
            add(out, Segment.BATTERY, 0, s, () -> new Object[]{
                    format(GaussConfig.stepValue(GaussConfig.CAPACITY_STEPS.get(), s, BalanceConfig.GAUSS_CHARGE_CAPACITY.get())),
                    format(GaussConfig.stepValue(GaussConfig.CAPACITY_STEPS.get(), s - 1, BalanceConfig.GAUSS_CHARGE_CAPACITY.get()))});
        }
        add(out, Segment.BATTERY, 1, 1, () -> new Object[]{format(GaussConfig.RECUP_KILL.get())});
        add(out, Segment.BATTERY, 1, 2, () -> new Object[]{format(GaussConfig.RECUP_ELITE.get())});
        add(out, Segment.BATTERY, 1, 3, () -> new Object[]{format(pct(GaussConfig.CONVERTER_LOSS_LOW.get())),
                format(pct(GaussConfig.CONVERTER_LOSS.get()))});
        apex(out, Segment.BATTERY, () -> new Object[]{format(GaussConfig.SHOCK_COST.get()), format(GaussConfig.SHOCK_RADIUS.get()),
                format(GaussConfig.SHOCK_DAMAGE.get()), format(GaussConfig.SHOCK_STUN.get() / 20.0), format(apex())});
        // Магазин: «Объём», «Шаблон», вершина «Быстрая смена».
        for (int step = 1; step <= 3; step++) {
            int s = step;
            add(out, Segment.MAGAZINE, 0, s, () -> new Object[]{
                    format(GaussConfig.stepValue(GaussConfig.VOLUME_STEPS.get(), s, BalanceConfig.GAUSS_MAGAZINE.get())),
                    format(GaussConfig.stepValue(GaussConfig.VOLUME_STEPS.get(), s - 1, BalanceConfig.GAUSS_MAGAZINE.get()))});
        }
        add(out, Segment.MAGAZINE, 1, 1, () -> new Object[]{});
        add(out, Segment.MAGAZINE, 1, 2, () -> new Object[]{});
        add(out, Segment.MAGAZINE, 1, 3, () -> new Object[]{format(pct(GaussConfig.SAVE_NEEDLE.get()))});
        apex(out, Segment.MAGAZINE, () -> new Object[]{format(GaussConfig.QUICK_SWAP_COOLDOWN.get() / 20.0), format(apex()),
                format(GaussConfig.APEX_RELOAD_TICKS.get() / 20.0), format(BalanceConfig.GAUSS_RELOAD_TICKS.get() / 20.0)});
        // Прицел: «Линза», «Сканер», вершина «Метка».
        add(out, Segment.SCOPE, 0, 1, () -> new Object[]{});
        add(out, Segment.SCOPE, 0, 2, () -> new Object[]{format(pct(GaussConfig.WEAK_LENS.get()))});
        add(out, Segment.SCOPE, 0, 3, () -> new Object[]{format(pct(GaussConfig.LENS_RANGE.get()))});
        add(out, Segment.SCOPE, 1, 1, () -> new Object[]{format(GaussConfig.SCAN_RADIUS.get())});
        add(out, Segment.SCOPE, 1, 2, () -> new Object[]{format(GaussConfig.SCAN_WALLS.get())});
        add(out, Segment.SCOPE, 1, 3, () -> new Object[]{format(pct(GaussConfig.WEAK_SCANNER.get()))});
        apex(out, Segment.SCOPE, () -> new Object[]{format(GaussConfig.MARK_RADIUS.get()), format(apex())});
        return out;
    }

    private static void add(List<Step> out, Segment s, int path, int step, Supplier<Object[]> args) {
        out.add(new Step(s.key(path), step, args));
    }

    private static void apex(List<Step> out, Segment s, Supplier<Object[]> args) {
        out.add(new Step(s.apexKey(), 1, args));
    }
}
