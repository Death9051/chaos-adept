package ru.adept.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Числа рельсы целиком (срез 5): ступени шести сегментов и вершины («Артефакты», «Прокачка: числа», «Рельса»).
 * База (урон болтов, заряд, запас, дальность, пробивание) и «Пробой» — в разделе {@code rail} {@link RuneConfig}.
 */
public final class RailConfig {
    // Общее
    public static ModConfigSpec.DoubleValue APEX_BONUS;
    public static ModConfigSpec.DoubleValue RECOIL;
    public static ModConfigSpec.DoubleValue AIM_KICK;
    public static ModConfigSpec.DoubleValue MOVING_SPREAD;
    public static ModConfigSpec.DoubleValue HOLD_DRAIN;
    public static ModConfigSpec.IntValue FEED_TICKS;
    public static ModConfigSpec.IntValue DRAW_TICKS;

    // Ствол
    public static ModConfigSpec.ConfigValue<String> RANGE_STEPS;
    public static ModConfigSpec.IntValue TRAIL_TICKS;
    public static ModConfigSpec.DoubleValue TRAIL_DAMAGE;
    public static ModConfigSpec.IntValue TRAIL_PERIOD;

    // Конденсатор
    public static ModConfigSpec.ConfigValue<String> CHARGE_STEPS;
    public static ModConfigSpec.IntValue SPARE_TICKS;
    public static ModConfigSpec.DoubleValue SPARE_BOOST;
    public static ModConfigSpec.DoubleValue FIELD_RADIUS;
    public static ModConfigSpec.DoubleValue FIELD_PUSH;

    // Аккумулятор
    public static ModConfigSpec.ConfigValue<String> CAPACITY_STEPS;
    public static ModConfigSpec.IntValue RECUP_TARGET;
    public static ModConfigSpec.IntValue RECUP_ELITE;
    public static ModConfigSpec.IntValue CONVERTER_RATE;
    public static ModConfigSpec.DoubleValue CONVERTER_LOSS;
    public static ModConfigSpec.DoubleValue CONVERTER_LOSS_LOW;
    public static ModConfigSpec.IntValue MANA_SHOT;

    // Казённик
    public static ModConfigSpec.IntValue FEED_TICKS_FAST;
    public static ModConfigSpec.DoubleValue RETURN_CHANCE;
    public static ModConfigSpec.DoubleValue BLANK_DAMAGE;

    // Стабилизатор
    public static ModConfigSpec.DoubleValue BRACE_RECOIL;
    public static ModConfigSpec.DoubleValue BRACE_STILL;
    public static ModConfigSpec.IntValue DRAW_TICKS_FAST;
    public static ModConfigSpec.IntValue BIPOD_TICKS;
    public static ModConfigSpec.IntValue BIPOD_TARGETS;

    // Прицел
    public static ModConfigSpec.DoubleValue SCAN_RADIUS;
    public static ModConfigSpec.DoubleValue SCAN_WALLS;
    public static ModConfigSpec.DoubleValue WEAK_LENS;
    public static ModConfigSpec.DoubleValue LENS_RANGE;
    public static ModConfigSpec.IntValue MARK_TICKS;
    public static ModConfigSpec.DoubleValue MARK_DAMAGE;

    private RailConfig() {
    }

    static void define(ModConfigSpec.Builder b) {
        b.comment("Рельса целиком: ступени сегментов и вершины (срез 5)").push("railUpgrades");
        APEX_BONUS = b.comment("Вершина усиливает свойства своего сегмента на эту долю").defineInRange("apexBonus", 0.15, 0.0, 10.0);
        RECOIL = b.comment("Подброс прицела за выстрел, градусы").defineInRange("recoil", 4.0, 0.0, 45.0);
        AIM_KICK = b.comment("Урон во время заряда сбивает прицел до стольких градусов").defineInRange("aimKick", 6.0, 0.0, 90.0);
        MOVING_SPREAD = b.comment("Разброс выстрела на ходу, градусы (стоя разброса нет)").defineInRange("movingSpread", 3.0, 0.0, 45.0);
        HOLD_DRAIN = b.comment("Удержание готового заряда тратит электричества в секунду").defineInRange("holdDrain", 5.0, 0.0, 1000.0);
        FEED_TICKS = b.comment("Подача следующего болта после выстрела и смена типа, тики").defineInRange("feedTicks", 12, 0, 1200);
        DRAW_TICKS = b.comment("Вскидывание: сколько тиков рельса в руке не заряжается").defineInRange("drawTicks", 10, 0, 1200);

        RANGE_STEPS = b.comment("Ствол, «Разгон» I и II: дальность, блоки").define("rangeSteps", "80,96");
        TRAIL_TICKS = b.comment("Вершина «Ионный след»: сколько тиков линия выстрела заряжена").defineInRange("trailTicks", 60, 1, 12000);
        TRAIL_DAMAGE = b.defineInRange("trailDamage", 4.0, 0.0, 1000.0);
        TRAIL_PERIOD = b.comment("Раз в столько тиков след бьёт тех, кто на линии").defineInRange("trailPeriod", 10, 1, 1200);

        CHARGE_STEPS = b.comment("Конденсатор, «Разгон заряда» I и II: заряд выстрела, тики").define("chargeSteps", "16,12");
        SPARE_TICKS = b.comment("«Буфер»: один запасной заряд набирается сам за столько тиков").defineInRange("spareTicks", 40, 1, 12000);
        SPARE_BOOST = b.comment("«Буфер» II: запас восполняется быстрее на эту долю").defineInRange("spareBoost", 0.4, 0.0, 10.0);
        FIELD_RADIUS = b.comment("Вершина «Отдача поля»: радиус импульса, блоки").defineInRange("fieldRadius", 3.0, 0.5, 32.0);
        FIELD_PUSH = b.comment("Насколько импульс отбрасывает врагов, блоки (примерно)").defineInRange("fieldPush", 4.0, 0.0, 32.0);

        CAPACITY_STEPS = b.comment("Аккумулятор, «Ёмкость» I–III, через запятую").define("capacitySteps", "600,800,1000");
        RECUP_TARGET = b.comment("«Рекуперация» I: заряд за каждую пробитую цель").defineInRange("recupTarget", 8, 0, 10000);
        RECUP_ELITE = b.comment("«Рекуперация» II: заряд за сильного врага (герой, элита, страж)").defineInRange("recupElite", 30, 0, 10000);
        CONVERTER_RATE = b.comment("Преобразователь: когда заряда не хватает на выстрел, добирает его из маны накопителя, электричества в секунду")
                .defineInRange("converterRate", 10, 0, 10000);
        CONVERTER_LOSS = b.comment("Потери преобразователя").defineInRange("converterLoss", 0.5, 0.0, 0.95);
        CONVERTER_LOSS_LOW = b.comment("«Рекуперация» III: потери преобразователя").defineInRange("converterLossLow", 0.25, 0.0, 0.95);
        MANA_SHOT = b.comment("Вершина «Контур маны»: выстрел без заряда стоит столько маны").defineInRange("manaShot", 40, 0, 10000);

        FEED_TICKS_FAST = b.comment("Казённик, «Подача» I: подача и смена болта, тики").defineInRange("feedTicksFast", 8, 0, 1200);
        RETURN_CHANCE = b.comment("«Подача» III: шанс, что болт вернётся сразу при выстреле").defineInRange("returnChance", 0.15, 0.0, 1.0);
        BLANK_DAMAGE = b.comment("Вершина «Холостой разряд»: доля урона железного болта").defineInRange("blankDamage", 0.6, 0.0, 10.0);

        BRACE_RECOIL = b.comment("Стабилизатор, «Упор» I: подброс меньше на эту долю").defineInRange("braceRecoil", 0.5, 0.0, 1.0);
        BRACE_STILL = b.comment("«Упор» III: стоя на месте, заряд быстрее на эту долю").defineInRange("braceStill", 0.3, 0.0, 0.95);
        DRAW_TICKS_FAST = b.comment("«Подвижность» I: вскидывание, тики").defineInRange("drawTicksFast", 6, 0, 1200);
        BIPOD_TICKS = b.comment("Вершина «Сошки»: столько тиков неподвижно присев, чтобы их разложить").defineInRange("bipodTicks", 6, 1, 1200);
        BIPOD_TARGETS = b.comment("Сошки разложены: на столько целей больше").defineInRange("bipodTargets", 1, 0, 64);

        SCAN_RADIUS = b.comment("Прицел, «Сканер» I: подсветка целей в прямой видимости, блоки").defineInRange("scanRadius", 32.0, 1.0, 128.0);
        SCAN_WALLS = b.comment("«Сканер» II: подсветка сквозь стены, блоки").defineInRange("scanWalls", 12.0, 1.0, 128.0);
        WEAK_LENS = b.comment("«Линза» II: попадание в голову (слабая точка) сильнее на эту долю").defineInRange("weakLens", 0.3, 0.0, 10.0);
        LENS_RANGE = b.comment("«Линза» III: дальность больше на эту долю").defineInRange("lensRange", 0.4, 0.0, 10.0);
        MARK_TICKS = b.comment("Вершина «Метка»: сколько тиков помечена пробитая цель").defineInRange("markTicks", 200, 1, 12000);
        MARK_DAMAGE = b.comment("Помеченная цель получает от хозяина рельсы больше урона на эту долю").defineInRange("markDamage", 0.2, 0.0, 10.0);
        b.pop();
    }
}
