package ru.adept.core.artifact;

import net.minecraft.world.entity.player.Player;
import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.config.BalanceConfig;
import ru.adept.core.config.BladeConfig;
import ru.adept.core.config.GaussConfig;
import ru.adept.core.config.WeaponFocusConfig;
import ru.adept.core.table.TableActions;

/**
 * Свойства энергоклинка по прокачке («Артефакты», «Прокачка: числа»). Как и {@link GaussStats}, считаются из облика:
 * он повторяет прогресс и лежит в предмете, поэтому одинаков у сервера и клиента.
 * Пути: эмиттер — «Форма» (основа) и «Кромка»; привод — «Танец» и «Рывок»; аккумулятор — «Ёмкость» и «Рекуперация»;
 * мана-контур — «Запас» и «Впитывание»; синхронизатор — «Порог» и «Отдача»;
 * гнездо фокуса — «Слоты» и «Экономия».
 */
public record BladeStats(int look) {
    public static BladeStats of(Player player) {
        return new BladeStats(GaussLook.pack(GaussLook.BLADE, TableActions.progress(player)));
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
        return apex(s) ? 1.0 + BladeConfig.APEX_BONUS.get() : 1.0;
    }

    // ---- эмиттер ----

    /** Урон удара: «Кромка» I и вершина эмиттера. */
    public double damage() {
        double d = BalanceConfig.BLADE_BASE_DAMAGE.get() + (add(Segment.BLADE_EMITTER) >= 1 ? BalanceConfig.BLADE_EDGE_DAMAGE_PER_STEP.get() : 0);
        return d * apexMul(Segment.BLADE_EMITTER);
    }

    /** Прибавка к обычной досягаемости в 3 блока: «Форма» I, вершина эмиттера, перегрузка. */
    public double reach(boolean overload) {
        double r = 3.0 + (base(Segment.BLADE_EMITTER) >= 1 ? BladeConfig.FORM_REACH.get() : 0);
        return r * apexMul(Segment.BLADE_EMITTER) - 3.0 + (overload ? BladeConfig.OVERLOAD_REACH.get() : 0);
    }

    public double armorIgnore() {
        return add(Segment.BLADE_EMITTER) >= 2 ? BladeConfig.EDGE_ARMOR.get() : 0;
    }

    public boolean bleed() {
        return add(Segment.BLADE_EMITTER) >= 3;
    }

    public boolean sweep() {
        return base(Segment.BLADE_EMITTER) >= 2;
    }

    public boolean ignoresShield() {
        return base(Segment.BLADE_EMITTER) >= 3;
    }

    public boolean wave() {
        return apex(Segment.BLADE_EMITTER);
    }

    // ---- привод ----

    /** Постоянный множитель скорости атаки: «Танец» I и вершина привода. */
    public double speed() {
        return (base(Segment.BLADE_DRIVE) >= 1 ? 1.0 + BladeConfig.DANCE_SPEED.get() : 1.0) * apexMul(Segment.BLADE_DRIVE);
    }

    /** Ускорение от длины серии («Танец» II). */
    public double seriesSpeed(int series) {
        return base(Segment.BLADE_DRIVE) >= 2 ? Math.min(BladeConfig.DANCE_MAX.get(), series * BladeConfig.DANCE_STEP.get()) : 0;
    }

    public boolean keepsSeries() {
        return base(Segment.BLADE_DRIVE) >= 3;
    }

    /** Рывок есть с «Рывка» I; вершина привода без этого пути тоже его даёт, иначе ей нечего усиливать. */
    public boolean dash() {
        return add(Segment.BLADE_DRIVE) >= 1 || apex(Segment.BLADE_DRIVE);
    }

    public boolean dashHits() {
        return add(Segment.BLADE_DRIVE) >= 2;
    }

    public boolean dashResets() {
        return add(Segment.BLADE_DRIVE) >= 3;
    }

    public boolean dashThrough() {
        return apex(Segment.BLADE_DRIVE);
    }

    public double dashRange() {
        return BladeConfig.DASH_RANGE.get() * apexMul(Segment.BLADE_DRIVE);
    }

    // ---- аккумулятор ----

    public int capacity() {
        int c = GaussConfig.stepValue(BladeConfig.CAPACITY_STEPS.get(), base(Segment.BLADE_BATTERY), BladeConfig.CHARGE.get());
        return (int) Math.round(c * apexMul(Segment.BLADE_BATTERY));
    }

    public double hitRefund() {
        return add(Segment.BLADE_BATTERY) >= 1 ? BladeConfig.RECUP_HIT.get() * apexMul(Segment.BLADE_BATTERY) : 0;
    }

    public double killRefund() {
        return add(Segment.BLADE_BATTERY) >= 2 ? BladeConfig.RECUP_KILL.get() * apexMul(Segment.BLADE_BATTERY) : 0;
    }

    public double converterLoss() {
        return add(Segment.BLADE_BATTERY) >= 3 ? BladeConfig.CONVERTER_LOSS_LOW.get() : BladeConfig.CONVERTER_LOSS.get();
    }

    public boolean overload() {
        return apex(Segment.BLADE_BATTERY);
    }

    // ---- гнездо фокуса ----

    /** Гнёзд в цепочке: 1, со «Слотами» I и II — 2 и 3. */
    public int sockets() {
        return 1 + Math.min(2, base(Segment.BLADE_FOCUS));
    }

    public boolean secondChain() {
        return base(Segment.BLADE_FOCUS) >= 3;
    }

    /** Доля маны за срабатывание фокуса: «Экономия» I, вершина гнезда. */
    public double focusMana() {
        return (add(Segment.BLADE_FOCUS) >= 1 ? 1.0 - WeaponFocusConfig.ECONOMY_MANA.get() : 1.0)
                * (apex(Segment.BLADE_FOCUS) ? 1.0 - BladeConfig.APEX_BONUS.get() : 1.0);
    }

    /** Доля износа фокуса: «Экономия» II, вершина гнезда. */
    public double focusWear() {
        return (add(Segment.BLADE_FOCUS) >= 2 ? 1.0 - WeaponFocusConfig.ECONOMY_WEAR.get() : 1.0)
                * (apex(Segment.BLADE_FOCUS) ? 1.0 - BladeConfig.APEX_BONUS.get() : 1.0);
    }

    /** Шанс, что изношенный фокус треснет, а не сломается («Экономия» III). */
    public double focusCrack() {
        return add(Segment.BLADE_FOCUS) >= 3 ? WeaponFocusConfig.ECONOMY_CRACK.get() : ru.adept.core.config.FocusConfig.FOCUS_CRACK_CHANCE.get();
    }

    /** «Перехлёст»: в серии эффекты переходят на врагов рядом с целью. */
    public boolean spill() {
        return apex(Segment.BLADE_FOCUS);
    }

    // ---- мана-контур ----

    /** «Запас прочности» (вершина контура): от 90% маны фокусы не изнашиваются. */
    public boolean sparesFoci(double mana) {
        return apex(Segment.BLADE_CONTOUR) && mana >= manaCapacity() * 0.9;
    }

    public int manaCapacity() {
        int c = GaussConfig.stepValue(BladeConfig.RESERVE_STEPS.get(), base(Segment.BLADE_CONTOUR), BladeConfig.MANA.get());
        return (int) Math.round(c * apexMul(Segment.BLADE_CONTOUR));
    }

    /** Мана за попадание: «Впитывание» I, растёт с серией (II), {@code tier} цели 0 — обычная, 1 — элита, 2 — мини-босс (III). */
    public double absorb(int series, int tier) {
        int step = add(Segment.BLADE_CONTOUR);
        if (step < 1) {
            return 0;
        }
        double m = BladeConfig.ABSORB_HIT.get();
        if (step >= 2) {
            m += Math.min(BladeConfig.ABSORB_MAX.get(), Math.max(0, series - 1) * BladeConfig.ABSORB_STEP.get());
        }
        if (step >= 3 && tier > 0) {
            m *= tier == 1 ? BladeConfig.ABSORB_ELITE.get() : BladeConfig.ABSORB_BOSS.get();
        }
        return m * apexMul(Segment.BLADE_CONTOUR);
    }

    // ---- синхронизатор ----

    /** Порог синхрона, доля 0–1. */
    public double syncThreshold() {
        return GaussConfig.stepValue(BladeConfig.SYNC_STEPS.get(), base(Segment.BLADE_SYNC), BladeConfig.SYNC_THRESHOLD.get()) / 100.0;
    }

    public double syncSpeed() {
        return (add(Segment.BLADE_SYNC) >= 1 ? BladeConfig.SYNC_SPEED_HIGH.get() : BladeConfig.SYNC_SPEED.get()) * apexMul(Segment.BLADE_SYNC);
    }

    public double syncDamage() {
        return add(Segment.BLADE_SYNC) >= 2 ? BladeConfig.SYNC_DAMAGE.get() * apexMul(Segment.BLADE_SYNC) : 0;
    }

    public int syncHold() {
        return add(Segment.BLADE_SYNC) >= 3 ? BladeConfig.SYNC_HOLD.get() : 0;
    }

    public boolean overflow() {
        return apex(Segment.BLADE_SYNC);
    }
}
