package ru.adept.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Числа энергоклинка целиком (срез 4): питание, серии, ступени сегментов и вершины («Артефакты», «Прокачка: числа»,
 * «Энергоклинок»). Урон и скорость прототипа — в разделе {@code blade} {@link BalanceConfig}. Файл тот же.
 */
public final class BladeConfig {
    // Питание
    public static ModConfigSpec.IntValue CHARGE;
    public static ModConfigSpec.IntValue MANA;
    public static ModConfigSpec.IntValue HIT_COST;
    public static ModConfigSpec.DoubleValue EMPTY_DAMAGE;
    public static ModConfigSpec.DoubleValue EMPTY_SPEED;
    public static ModConfigSpec.DoubleValue APEX_BONUS;

    // Серия
    public static ModConfigSpec.IntValue SERIES_TIMEOUT;
    public static ModConfigSpec.IntValue SERIES_LENGTH;

    // Эмиттер
    public static ModConfigSpec.DoubleValue EDGE_ARMOR;
    public static ModConfigSpec.DoubleValue BLEED_DAMAGE;
    public static ModConfigSpec.IntValue BLEED_SECONDS;
    public static ModConfigSpec.DoubleValue FORM_REACH;
    public static ModConfigSpec.IntValue SWEEP_TARGETS;
    public static ModConfigSpec.DoubleValue SWEEP_DAMAGE;
    public static ModConfigSpec.DoubleValue SWEEP_RADIUS;
    public static ModConfigSpec.DoubleValue WAVE_RANGE;
    public static ModConfigSpec.DoubleValue WAVE_DAMAGE;

    // Привод
    public static ModConfigSpec.DoubleValue DANCE_SPEED;
    public static ModConfigSpec.DoubleValue DANCE_STEP;
    public static ModConfigSpec.DoubleValue DANCE_MAX;
    public static ModConfigSpec.DoubleValue DASH_RANGE;
    public static ModConfigSpec.IntValue DASH_COOLDOWN;
    public static ModConfigSpec.IntValue DASH_COST;
    public static ModConfigSpec.DoubleValue DASH_DAMAGE;

    // Аккумулятор
    public static ModConfigSpec.ConfigValue<String> CAPACITY_STEPS;
    public static ModConfigSpec.IntValue RECUP_HIT;
    public static ModConfigSpec.IntValue RECUP_KILL;
    public static ModConfigSpec.DoubleValue CONVERTER_LOSS;
    public static ModConfigSpec.DoubleValue CONVERTER_LOSS_LOW;
    public static ModConfigSpec.IntValue OVERLOAD_COST;
    public static ModConfigSpec.IntValue OVERLOAD_TICKS;
    public static ModConfigSpec.DoubleValue OVERLOAD_DAMAGE;
    public static ModConfigSpec.DoubleValue OVERLOAD_REACH;

    // Мана-контур
    public static ModConfigSpec.ConfigValue<String> RESERVE_STEPS;
    public static ModConfigSpec.DoubleValue ABSORB_HIT;
    public static ModConfigSpec.DoubleValue ABSORB_STEP;
    public static ModConfigSpec.DoubleValue ABSORB_MAX;
    public static ModConfigSpec.DoubleValue ABSORB_ELITE;
    public static ModConfigSpec.DoubleValue ABSORB_BOSS;

    // Синхронизатор
    public static ModConfigSpec.IntValue SYNC_THRESHOLD;
    public static ModConfigSpec.ConfigValue<String> SYNC_STEPS;
    public static ModConfigSpec.DoubleValue SYNC_SPEED;
    public static ModConfigSpec.DoubleValue SYNC_SPEED_HIGH;
    public static ModConfigSpec.DoubleValue SYNC_DAMAGE;
    public static ModConfigSpec.IntValue SYNC_HOLD;
    public static ModConfigSpec.DoubleValue OVERFLOW_LOSS;

    private BladeConfig() {
    }

    static void define(ModConfigSpec.Builder b) {
        b.comment("Энергоклинок целиком: питание, серии, ступени сегментов и вершины (срез 4)").push("bladeUpgrades");
        CHARGE = b.comment("Запас электричества без «Ёмкости»").defineInRange("charge", 400, 1, 100000);
        MANA = b.comment("Запас маны без «Запаса»").defineInRange("mana", 300, 1, 100000);
        HIT_COST = b.comment("Электричества за удар").defineInRange("hitCost", 10, 0, 10000);
        EMPTY_DAMAGE = b.comment("Без электричества: доля урона").defineInRange("emptyDamage", 0.5, 0.0, 1.0);
        EMPTY_SPEED = b.comment("Без электричества: доля скорости атаки").defineInRange("emptySpeed", 0.6, 0.1, 1.0);
        APEX_BONUS = b.comment("Вершина усиливает свойства своего сегмента на эту долю").defineInRange("apexBonus", 0.15, 0.0, 10.0);

        SERIES_TIMEOUT = b.comment("Серия: следующий полный удар не позже, тики").defineInRange("seriesTimeout", 40, 1, 1200);
        SERIES_LENGTH = b.comment("Длина серии: каждый N-й удар — последний («Волна поля»)").defineInRange("seriesLength", 5, 1, 100);

        EDGE_ARMOR = b.comment("Эмиттер, «Кромка» II: доля брони цели, которую удар не замечает").defineInRange("edgeArmor", 0.3, 0.0, 1.0);
        BLEED_DAMAGE = b.comment("«Кромка» III: кровотечение, урона в секунду").defineInRange("bleedDamage", 1.5, 0.0, 1000.0);
        BLEED_SECONDS = b.defineInRange("bleedSeconds", 4, 1, 600);
        FORM_REACH = b.comment("«Форма» I: прибавка досягаемости, блоки").defineInRange("formReach", 0.5, 0.0, 16.0);
        SWEEP_TARGETS = b.comment("«Форма» II: сколько ещё врагов задевает взмах").defineInRange("sweepTargets", 3, 0, 64);
        SWEEP_DAMAGE = b.comment("«Форма» II: доля урона по ним").defineInRange("sweepDamage", 0.6, 0.0, 10.0);
        SWEEP_RADIUS = b.comment("«Форма» II: не дальше от цели, блоки").defineInRange("sweepRadius", 2.5, 0.5, 16.0);
        WAVE_RANGE = b.comment("Вершина «Волна поля»: дальность, блоки").defineInRange("waveRange", 6.0, 1.0, 64.0);
        WAVE_DAMAGE = b.comment("Доля урона удара").defineInRange("waveDamage", 1.0, 0.0, 10.0);

        DANCE_SPEED = b.comment("Привод, «Танец» I: скорость атаки").defineInRange("danceSpeed", 0.15, 0.0, 10.0);
        DANCE_STEP = b.comment("«Танец» II: каждый удар серии быстрее на эту долю").defineInRange("danceStep", 0.05, 0.0, 10.0);
        DANCE_MAX = b.comment("«Танец» II: но не больше").defineInRange("danceMax", 0.25, 0.0, 10.0);
        DASH_RANGE = b.comment("«Рывок» I: дальность, блоки").defineInRange("dashRange", 4.0, 0.5, 32.0);
        DASH_COOLDOWN = b.comment("«Рывок» I: перезарядка, тики").defineInRange("dashCooldown", 120, 1, 72000);
        DASH_COST = b.comment("Электричества на рывок").defineInRange("dashCost", 10, 0, 10000);
        DASH_DAMAGE = b.comment("«Рывок» II и вершина «Сквозной рывок»: доля урона удара").defineInRange("dashDamage", 1.0, 0.0, 10.0);

        CAPACITY_STEPS = b.comment("Аккумулятор, «Ёмкость» I–III, через запятую").define("capacitySteps", "600,800,1000");
        RECUP_HIT = b.comment("«Рекуперация» I: заряд за удар").defineInRange("recupHit", 2, 0, 10000);
        RECUP_KILL = b.comment("«Рекуперация» II: заряд за убийство").defineInRange("recupKill", 30, 0, 10000);
        CONVERTER_LOSS = b.comment("Преобразователь: на пустом заряде удар берёт ману накопителя с этими потерями").defineInRange("converterLoss", 0.5, 0.0, 0.95);
        CONVERTER_LOSS_LOW = b.comment("«Рекуперация» III: потери преобразователя").defineInRange("converterLossLow", 0.25, 0.0, 0.95);
        OVERLOAD_COST = b.comment("Вершина «Перегрузка»: сброс электричества в лезвие (нужно от 90% заряда)").defineInRange("overloadCost", 300, 0, 100000);
        OVERLOAD_TICKS = b.comment("Перегрузка держится, тики").defineInRange("overloadTicks", 120, 1, 72000);
        OVERLOAD_DAMAGE = b.comment("Перегрузка: прибавка урона").defineInRange("overloadDamage", 0.5, 0.0, 10.0);
        OVERLOAD_REACH = b.comment("Перегрузка: прибавка досягаемости, блоки (лезвие вдвое длиннее)").defineInRange("overloadReach", 3.0, 0.0, 32.0);

        RESERVE_STEPS = b.comment("Мана-контур, «Запас» I–III, через запятую").define("reserveSteps", "450,600,750");
        ABSORB_HIT = b.comment("«Впитывание» I: маны за попадание").defineInRange("absorbHit", 1.0, 0.0, 1000.0);
        ABSORB_STEP = b.comment("«Впитывание» II: прибавка за каждый удар серии").defineInRange("absorbStep", 0.5, 0.0, 1000.0);
        ABSORB_MAX = b.comment("«Впитывание» II: прибавка не больше").defineInRange("absorbMax", 3.0, 0.0, 1000.0);
        ABSORB_ELITE = b.comment("«Впитывание» III: множитель по элите и героям").defineInRange("absorbElite", 2.0, 1.0, 100.0);
        ABSORB_BOSS = b.comment("«Впитывание» III: множитель по мини-боссам и стражам").defineInRange("absorbBoss", 3.0, 1.0, 100.0);

        SYNC_THRESHOLD = b.comment("Синхрон включается, когда обоих ресурсов не меньше, проценты").defineInRange("syncThreshold", 40, 0, 100);
        SYNC_STEPS = b.comment("Синхронизатор, «Порог» I–III, проценты через запятую").define("syncSteps", "30,20,10");
        SYNC_SPEED = b.comment("Синхрон: прибавка к скорости серий").defineInRange("syncSpeed", 0.2, 0.0, 10.0);
        SYNC_SPEED_HIGH = b.comment("«Отдача» I: прибавка к скорости серий").defineInRange("syncSpeedHigh", 0.3, 0.0, 10.0);
        SYNC_DAMAGE = b.comment("«Отдача» II: синхрон даёт урон").defineInRange("syncDamage", 0.15, 0.0, 10.0);
        SYNC_HOLD = b.comment("«Отдача» III: синхрон держится после падения ниже порога, тики").defineInRange("syncHold", 80, 0, 72000);
        OVERFLOW_LOSS = b.comment("Вершина «Перелив»: потери при подмене кончившегося ресурса вторым").defineInRange("overflowLoss", 0.5, 0.0, 0.95);
        b.pop();
    }
}
