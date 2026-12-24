package ru.adept.core.artifact;

import net.minecraft.world.entity.player.Player;
import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.base.Molten;
import ru.adept.core.config.GaussConfig;
import ru.adept.core.config.RailConfig;
import ru.adept.core.config.RuneConfig;
import ru.adept.core.table.TableActions;

/**
 * Свойства рельсы по прокачке («Артефакты», «Прокачка: числа»). Как и {@link GaussStats}, считаются из облика:
 * одинаково годятся серверу (выстрел) и клиенту (шкалы, прицел, линия выстрела).
 * Пути: ствол — «Разгон» (основа) и «Пробой»; конденсатор — «Разгон заряда» и «Буфер»; аккумулятор — «Ёмкость»
 * и «Рекуперация»; казённик — «Барабан» и «Подача»; стабилизатор — «Упор» и «Подвижность»; прицел — «Линза» и «Сканер».
 */
public record RailStats(int look) {
    public static RailStats of(Player player) {
        return new RailStats(GaussLook.pack(GaussLook.RAIL, TableActions.progress(player)));
    }

    public int base(Segment s) {
        return GaussLook.base(look, s);
    }

    public int add(Segment s) {
        return GaussLook.add(look, s);
    }

    public boolean apex(Segment s) {
        return GaussLook.apex(look, s);
    }

    private double apexMul(Segment s) {
        return apex(s) ? 1.0 + RailConfig.APEX_BONUS.get() : 1.0;
    }

    // ---- ствол: «Разгон», «Пробой», вершина «Ионный след» ----

    public int pierce() {
        return add(Segment.RAIL_BARREL);
    }

    /** Множитель урона: «Пробой» I и вершина ствола. */
    public double damageMul() {
        return (pierce() >= 1 ? 1.0 + RuneConfig.PIERCE_DAMAGE.get() : 1.0) * apexMul(Segment.RAIL_BARREL);
    }

    /** Сколько целей пробивает болт: «Пробой» II, сталь — на одну больше. */
    public int targets(Molten material) {
        return RuneConfig.RAIL_PIERCE.get() + (material == Molten.STEEL ? 1 : 0) + (pierce() >= 2 ? RuneConfig.PIERCE_TARGETS.get() : 0);
    }

    /** Доля урона мимо брони: «Пробой» III, вершина ствола усиливает. */
    public double armorThrough() {
        return pierce() >= 3 ? Math.min(1.0, RuneConfig.PIERCE_ARMOR.get() * apexMul(Segment.RAIL_BARREL)) : 0.0;
    }

    /** Дальность луча: «Разгон» I и II, «Линза» III. */
    public double range() {
        int step = Math.min(2, base(Segment.RAIL_BARREL));
        double r = step == 0 ? RuneConfig.RAIL_RANGE.get() : GaussConfig.stepValue(RailConfig.RANGE_STEPS.get(), step, RuneConfig.RAIL_RANGE.get().intValue());
        return base(Segment.RAIL_SCOPE) >= 3 ? r * (1.0 + RailConfig.LENS_RANGE.get() * apexMul(Segment.RAIL_SCOPE)) : r;
    }

    /** Потеря урона с каждой пробитой целью; «Разгон» III убирает её. */
    public double falloff() {
        return base(Segment.RAIL_BARREL) >= 3 ? 0.0 : RuneConfig.RAIL_FALLOFF.get();
    }

    public boolean trail() {
        return apex(Segment.RAIL_BARREL);
    }

    // ---- конденсатор: «Разгон заряда», «Буфер», вершина «Отдача поля» ----

    /** Заряд выстрела, тики (дробные). */
    public double chargeTicks() {
        int step = Math.min(2, base(Segment.RAIL_CAPACITOR));
        return GaussConfig.stepValue(RailConfig.CHARGE_STEPS.get(), step, RuneConfig.RAIL_CHARGE_TICKS.get()) / apexMul(Segment.RAIL_CAPACITOR);
    }

    /** Готовый заряд держится без расхода («Разгон заряда» III). */
    public boolean holdFree() {
        return base(Segment.RAIL_CAPACITOR) >= 3;
    }

    /** Запасных зарядов сверх того, что набирается удержанием: «Буфер» I — один, III — два. */
    public int spares() {
        int buffer = add(Segment.RAIL_CAPACITOR);
        return buffer >= 3 ? 2 : buffer >= 1 ? 1 : 0;
    }

    public int spareTicks() {
        double t = RailConfig.SPARE_TICKS.get() / (add(Segment.RAIL_CAPACITOR) >= 2 ? 1.0 + RailConfig.SPARE_BOOST.get() : 1.0);
        return Math.max(1, (int) Math.round(t / apexMul(Segment.RAIL_CAPACITOR)));
    }

    public boolean field() {
        return apex(Segment.RAIL_CAPACITOR);
    }

    // ---- аккумулятор: «Ёмкость», «Рекуперация», вершина «Контур маны» ----

    public int capacity() {
        int c = GaussConfig.stepValue(RailConfig.CAPACITY_STEPS.get(), base(Segment.RAIL_BATTERY), RuneConfig.RAIL_CAPACITY.get());
        return (int) Math.round(c * apexMul(Segment.RAIL_BATTERY));
    }

    /** Заряд за пробитую цель: «Рекуперация» I, сильный враг — II. */
    public int refund(boolean strong) {
        int step = add(Segment.RAIL_BATTERY);
        int r = step >= 2 && strong ? RailConfig.RECUP_ELITE.get() : step >= 1 ? RailConfig.RECUP_TARGET.get() : 0;
        return (int) Math.round(r * apexMul(Segment.RAIL_BATTERY));
    }

    public double converterLoss() {
        return add(Segment.RAIL_BATTERY) >= 3 ? RailConfig.CONVERTER_LOSS_LOW.get() : RailConfig.CONVERTER_LOSS.get();
    }

    /** Без заряда можно стрелять сразу за ману. */
    public boolean manaShot() {
        return apex(Segment.RAIL_BATTERY);
    }

    // ---- казённик: «Барабан», «Подача», вершина «Холостой разряд» ----

    /** Сколько типов болтов в барабане: 1 — открытый лоток. */
    public int drumSize() {
        return 1 + base(Segment.RAIL_BREECH);
    }

    public int feedTicks() {
        int t = add(Segment.RAIL_BREECH) >= 1 ? RailConfig.FEED_TICKS_FAST.get() : RailConfig.FEED_TICKS.get();
        return (int) Math.round(t / apexMul(Segment.RAIL_BREECH));
    }

    /** Кончился выбранный тип — казённик сам берёт следующий («Подача» II). */
    public boolean autoFeed() {
        return add(Segment.RAIL_BREECH) >= 2;
    }

    public double returnChance() {
        return add(Segment.RAIL_BREECH) >= 3 ? RailConfig.RETURN_CHANCE.get() : 0.0;
    }

    public boolean blank() {
        return apex(Segment.RAIL_BREECH);
    }

    // ---- стабилизатор: «Упор», «Подвижность», вершина «Сошки» ----

    public double recoil() {
        return RailConfig.RECOIL.get() * (base(Segment.RAIL_STABILIZER) >= 1 ? 1.0 - RailConfig.BRACE_RECOIL.get() : 1.0);
    }

    /** Полученный урон не сбивает прицел («Упор» II). */
    public boolean steadyAim() {
        return base(Segment.RAIL_STABILIZER) >= 2;
    }

    /** Насколько быстрее заряд стоя на месте («Упор» III). */
    public double stillBonus() {
        return base(Segment.RAIL_STABILIZER) >= 3 ? RailConfig.BRACE_STILL.get() : 0.0;
    }

    public int drawTicks() {
        int t = add(Segment.RAIL_STABILIZER) >= 1 ? RailConfig.DRAW_TICKS_FAST.get() : RailConfig.DRAW_TICKS.get();
        return (int) Math.round(t / apexMul(Segment.RAIL_STABILIZER));
    }

    /** Разброс, градусы: только на ходу, «Подвижность» II его убирает. */
    public double spread(boolean moving) {
        return moving && add(Segment.RAIL_STABILIZER) < 2 ? RailConfig.MOVING_SPREAD.get() : 0.0;
    }

    /** Заряд не замедляет шаг («Подвижность» III). */
    public boolean fullSpeed() {
        return add(Segment.RAIL_STABILIZER) >= 3;
    }

    public boolean bipod() {
        return apex(Segment.RAIL_STABILIZER);
    }

    // ---- прицел: «Линза», «Сканер», вершина «Метка» ----

    /** Приближение («Линза» I): ×2 присев, ×4 — присев дольше секунды. */
    public double zoom(int sneakTicks) {
        return base(Segment.RAIL_SCOPE) < 1 ? 1.0 : sneakTicks >= 20 ? 4.0 : 2.0;
    }

    public double weakBonus() {
        return base(Segment.RAIL_SCOPE) >= 2 ? RailConfig.WEAK_LENS.get() * apexMul(Segment.RAIL_SCOPE) : 0.0;
    }

    public double scanRadius() {
        return add(Segment.RAIL_SCOPE) >= 1 ? RailConfig.SCAN_RADIUS.get() : 0.0;
    }

    public double scanWalls() {
        return add(Segment.RAIL_SCOPE) >= 2 ? RailConfig.SCAN_WALLS.get() : 0.0;
    }

    /** Линия выстрела показывает, кого заденет («Сканер» III). */
    public boolean aimLine() {
        return add(Segment.RAIL_SCOPE) >= 3;
    }

    public boolean mark() {
        return apex(Segment.RAIL_SCOPE);
    }
}
