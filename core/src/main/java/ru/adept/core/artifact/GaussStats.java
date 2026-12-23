package ru.adept.core.artifact;

import net.minecraft.world.entity.player.Player;
import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.config.BalanceConfig;
import ru.adept.core.config.GaussConfig;
import ru.adept.core.table.TableActions;

/**
 * Свойства гаусс-пушки по прокачке: все ступени шести сегментов и вершины («Артефакты», «Прокачка: числа»).
 * Считаются из облика ({@link GaussLook}) — он повторяет прогресс и лежит в предмете, поэтому одинаково годится
 * серверу (стрельба) и клиенту (подброс прицела, приближение, экран игрока).
 * Пути сегментов: ствол — «Разгон» (основа) и «Темп»; катушки — «Стабильность» и «Экономия»; охладитель —
 * «Теплоотвод» и «Сброс»; аккумулятор — «Ёмкость» и «Рекуперация»; магазин — «Объём» и «Шаблон»;
 * прицел — «Линза» и «Сканер». Вершина усиливает свойства своего сегмента на {@code apexBonus}.
 */
public record GaussStats(int look) {
    public static GaussStats of(Player player) {
        return new GaussStats(GaussLook.pack(TableActions.progress(player)));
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
        return apex(s) ? 1.0 + GaussConfig.APEX_BONUS.get() : 1.0;
    }

    // ---- ствол: «Разгон» (основа), «Темп» (детали), вершина «Разрядная дуга» ----

    public int boost() {
        return base(Segment.BARREL);
    }

    public int tempo() {
        return add(Segment.BARREL);
    }

    /** Выстрелов в секунду кликами: «Темп» I и вершина ствола. */
    public double fireRate() {
        double rate = BalanceConfig.GAUSS_FIRE_RATE.get() * (1.0 + (tempo() >= 1 ? BalanceConfig.GAUSS_TEMPO_PER_STEP.get() : 0));
        return rate * apexMul(Segment.BARREL);
    }

    /** Автоогонь при удержании («Темп» II); раскрутка («Темп» III) — сверху, по времени огня. */
    public boolean autoFire() {
        return tempo() >= 2;
    }

    public double autoRate(int heldTicks) {
        double rate = GaussConfig.AUTO_RATE.get() * apexMul(Segment.BARREL);
        if (tempo() >= 3) {
            rate *= 1.0 + GaussConfig.SPIN_MAX.get() * Math.min(1.0, heldTicks / (double) GaussConfig.SPIN_TICKS.get());
        }
        return rate;
    }

    /** Дальность: «Разгон» I, «Линза» III, вершина ствола. */
    public double range() {
        double r = BalanceConfig.GAUSS_RANGE.get();
        if (boost() >= 1) {
            r *= 1.0 + GaussConfig.BOOST_RANGE.get();
        }
        if (lens() >= 3) {
            r *= 1.0 + GaussConfig.LENS_RANGE.get();
        }
        return r * apexMul(Segment.BARREL);
    }

    /** Доля урона мимо брони («Разгон» II). */
    public double armorThrough() {
        return boost() >= 2 ? GaussConfig.BOOST_ARMOR.get() : 0.0;
    }

    /** Лишняя пробиваемая цель («Разгон» III), вторая получает {@code boostPierce}. */
    public int extraPierce() {
        return boost() >= 3 ? 1 : 0;
    }

    public boolean arc() {
        return apex(Segment.BARREL);
    }

    // ---- катушки: «Стабильность», «Экономия», вершина «Импульс» ----

    public int stability() {
        return base(Segment.COILS);
    }

    public int economy() {
        return add(Segment.COILS);
    }

    /** Разброс, градусы: «Стабильность» I уменьшает, на бегу — прибавка, которую снимает «Стабильность» III. */
    public double spread(boolean moving) {
        double s = stability() >= 1 ? GaussConfig.STABLE_SPREAD.get() : BalanceConfig.GAUSS_SPREAD.get();
        if (moving && stability() < 3) {
            s += GaussConfig.MOVING_SPREAD.get();
        }
        return s / apexMul(Segment.COILS);
    }

    /** Подброс прицела, градусы: «Стабильность» II вдвое меньше. */
    public double recoil() {
        double r = GaussConfig.RECOIL.get();
        if (stability() >= 2) {
            r *= 1.0 - GaussConfig.STABLE_RECOIL.get();
        }
        return r / apexMul(Segment.COILS);
    }

    /** Электричество на выстрел (дробное, копится): «Экономия» I и II, вершина катушек. */
    public double shotCost() {
        double c = BalanceConfig.GAUSS_SHOT_COST.get() * (1.0 - Math.min(2, economy()) * GaussConfig.ECONOMY_STEP.get());
        return c / apexMul(Segment.COILS);
    }

    /** Каждый N-й выстрел бесплатный («Экономия» III); 0 — нет. */
    public int freeEvery() {
        return economy() >= 3 ? GaussConfig.FREE_EVERY.get() : 0;
    }

    public boolean impulse() {
        return apex(Segment.COILS);
    }

    // ---- охладитель: «Теплоотвод», «Сброс», вершина «Контур маны» ----

    public int heatsink() {
        return base(Segment.COOLER);
    }

    public int purge() {
        return add(Segment.COOLER);
    }

    public double heatPerShot() {
        double h = BalanceConfig.GAUSS_HEAT_PER_SHOT.get();
        if (heatsink() >= 1) {
            h *= 1.0 - GaussConfig.SINK_HEAT.get();
        }
        return h / apexMul(Segment.COOLER);
    }

    public double coolPerSecond() {
        double c = BalanceConfig.GAUSS_COOL_PER_SECOND.get();
        if (heatsink() >= 2) {
            c *= 1.0 + GaussConfig.SINK_COOL.get();
        }
        return c * apexMul(Segment.COOLER);
    }

    /** Сколько первых выстрелов очереди не греют («Теплоотвод» III); 0 — греют все. */
    public int coolBurst() {
        return heatsink() >= 3 ? GaussConfig.SINK_BURST.get() : 0;
    }

    public int purgeCooldown() {
        return purge() >= 3 ? GaussConfig.PURGE_COOLDOWN_SHORT.get() : GaussConfig.PURGE_COOLDOWN.get();
    }

    public boolean manaOverheat() {
        return apex(Segment.COOLER);
    }

    // ---- аккумулятор: «Ёмкость», «Рекуперация», вершина «Шоковый разряд» ----

    public int capacitySteps() {
        return base(Segment.BATTERY);
    }

    public int recuperation() {
        return add(Segment.BATTERY);
    }

    public int capacity() {
        int c = GaussConfig.stepValue(GaussConfig.CAPACITY_STEPS.get(), capacitySteps(), BalanceConfig.GAUSS_CHARGE_CAPACITY.get());
        return (int) Math.round(c * apexMul(Segment.BATTERY));
    }

    /** Заряд за убийство: «Рекуперация» I, сильный враг — II; вершина аккумулятора +15%. */
    public int killRefund(boolean strong) {
        int r = recuperation() >= 2 && strong ? GaussConfig.RECUP_ELITE.get() : recuperation() >= 1 ? GaussConfig.RECUP_KILL.get() : 0;
        return (int) Math.round(r * apexMul(Segment.BATTERY));
    }

    /** Потери преобразователя маны на пустом заряде («Рекуперация» III — меньше). */
    public double converterLoss() {
        return recuperation() >= 3 ? GaussConfig.CONVERTER_LOSS_LOW.get() : GaussConfig.CONVERTER_LOSS.get();
    }

    public boolean shock() {
        return apex(Segment.BATTERY);
    }

    // ---- магазин: «Объём», «Шаблон», вершина «Быстрая смена» ----

    public int volume() {
        return base(Segment.MAGAZINE);
    }

    public int pattern() {
        return add(Segment.MAGAZINE);
    }

    public int magazineSize() {
        int m = GaussConfig.stepValue(GaussConfig.VOLUME_STEPS.get(), volume(), BalanceConfig.GAUSS_MAGAZINE.get());
        return (int) Math.round(m * apexMul(Segment.MAGAZINE));
    }

    public int reloadTicks() {
        return apex(Segment.MAGAZINE) ? GaussConfig.APEX_RELOAD_TICKS.get() : BalanceConfig.GAUSS_RELOAD_TICKS.get();
    }

    public boolean quickSwap() {
        return apex(Segment.MAGAZINE);
    }

    // ---- прицел: «Линза», «Сканер», вершина «Метка» ----

    public int lens() {
        return base(Segment.SCOPE);
    }

    public int scanner() {
        return add(Segment.SCOPE);
    }

    /** Прибавка урона по слабой точке (голове): «Сканер» III и «Линза» II, вершина прицела +15%. */
    public double weakBonus() {
        double w = (scanner() >= 3 ? GaussConfig.WEAK_SCANNER.get() : 0) + (lens() >= 2 ? GaussConfig.WEAK_LENS.get() : 0);
        return w * apexMul(Segment.SCOPE);
    }

    public double scanRadius() {
        return scanner() >= 1 ? GaussConfig.SCAN_RADIUS.get() * apexMul(Segment.SCOPE) : 0;
    }

    public double scanWalls() {
        return scanner() >= 2 ? GaussConfig.SCAN_WALLS.get() * apexMul(Segment.SCOPE) : 0;
    }

    /** Приближение («Линза» I): ×2 присев, ×4 — присев дольше секунды. */
    public double zoom(int sneakTicks) {
        if (lens() < 1) {
            return 1.0;
        }
        return sneakTicks >= 20 ? 4.0 : 2.0;
    }

    public boolean mark() {
        return apex(Segment.SCOPE);
    }
}
