package ru.adept.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Числа гаусс-пушки целиком (срез 4): все ступени шести сегментов и вершины («Артефакты», «Прокачка: числа»,
 * «Гаусс-пушка»). База (урон игл, темп, запас, нагрев, разброс) — в разделе {@code gauss} {@link BalanceConfig}.
 * Файл тот же — {@code config/adept_core-common.toml}.
 */
public final class GaussConfig {
    // Общее
    public static ModConfigSpec.DoubleValue RECOIL;
    public static ModConfigSpec.DoubleValue MOVING_SPREAD;
    public static ModConfigSpec.IntValue STREAK_GAP;
    public static ModConfigSpec.DoubleValue APEX_BONUS;

    // Ствол
    public static ModConfigSpec.DoubleValue TEMPO_RATE;
    public static ModConfigSpec.DoubleValue AUTO_RATE;
    public static ModConfigSpec.DoubleValue SPIN_MAX;
    public static ModConfigSpec.IntValue SPIN_TICKS;
    public static ModConfigSpec.DoubleValue BOOST_RANGE;
    public static ModConfigSpec.DoubleValue BOOST_ARMOR;
    public static ModConfigSpec.DoubleValue BOOST_PIERCE;
    public static ModConfigSpec.DoubleValue ARC_CHANCE;
    public static ModConfigSpec.DoubleValue ARC_RADIUS;
    public static ModConfigSpec.DoubleValue ARC_DAMAGE;

    // Катушки
    public static ModConfigSpec.DoubleValue STABLE_SPREAD;
    public static ModConfigSpec.DoubleValue STABLE_RECOIL;
    public static ModConfigSpec.DoubleValue ECONOMY_STEP;
    public static ModConfigSpec.IntValue FREE_EVERY;
    public static ModConfigSpec.IntValue IMPULSE_EVERY;

    // Охладитель
    public static ModConfigSpec.DoubleValue SINK_HEAT;
    public static ModConfigSpec.DoubleValue SINK_COOL;
    public static ModConfigSpec.IntValue SINK_BURST;
    public static ModConfigSpec.IntValue PURGE_COOLDOWN;
    public static ModConfigSpec.IntValue PURGE_COOLDOWN_SHORT;
    public static ModConfigSpec.DoubleValue PURGE_DAMAGE;
    public static ModConfigSpec.DoubleValue PURGE_RADIUS;
    public static ModConfigSpec.IntValue OVERHEAT_MANA;

    // Аккумулятор
    public static ModConfigSpec.ConfigValue<String> CAPACITY_STEPS;
    public static ModConfigSpec.IntValue RECUP_KILL;
    public static ModConfigSpec.IntValue RECUP_ELITE;
    public static ModConfigSpec.DoubleValue CONVERTER_LOSS;
    public static ModConfigSpec.DoubleValue CONVERTER_LOSS_LOW;
    public static ModConfigSpec.IntValue SHOCK_COST;
    public static ModConfigSpec.DoubleValue SHOCK_RADIUS;
    public static ModConfigSpec.DoubleValue SHOCK_DAMAGE;
    public static ModConfigSpec.IntValue SHOCK_STUN;

    // Магазин
    public static ModConfigSpec.ConfigValue<String> VOLUME_STEPS;
    public static ModConfigSpec.DoubleValue SAVE_NEEDLE;
    public static ModConfigSpec.IntValue QUICK_SWAP_COOLDOWN;
    public static ModConfigSpec.IntValue APEX_RELOAD_TICKS;

    // Прицел
    public static ModConfigSpec.DoubleValue SCAN_RADIUS;
    public static ModConfigSpec.DoubleValue SCAN_WALLS;
    public static ModConfigSpec.DoubleValue WEAK_SCANNER;
    public static ModConfigSpec.DoubleValue WEAK_LENS;
    public static ModConfigSpec.DoubleValue LENS_RANGE;
    public static ModConfigSpec.DoubleValue MARK_RADIUS;

    private GaussConfig() {
    }

    static void define(ModConfigSpec.Builder b) {
        b.comment("Гаусс-пушка целиком: ступени сегментов и вершины (срез 4)").push("gaussUpgrades");
        RECOIL = b.comment("Подброс прицела за выстрел, градусы").defineInRange("recoil", 1.5, 0.0, 30.0);
        MOVING_SPREAD = b.comment("Прибавка разброса на бегу, градусы").defineInRange("movingSpread", 1.5, 0.0, 30.0);
        STREAK_GAP = b.comment("Непрерывный огонь: выстрелы не реже, тики (раскрутка, «Импульс», короткие очереди)")
                .defineInRange("streakGap", 12, 1, 200);
        APEX_BONUS = b.comment("Вершина усиливает свойства своего сегмента на эту долю").defineInRange("apexBonus", 0.15, 0.0, 10.0);

        TEMPO_RATE = b.comment("Ствол, «Темп» I: прибавка скорострельности").defineInRange("tempoRate", 0.2, 0.0, 10.0);
        AUTO_RATE = b.comment("«Темп» II: автоогонь при удержании, выстрелов в секунду").defineInRange("autoRate", 5.0, 0.1, 40.0);
        SPIN_MAX = b.comment("«Темп» III: раскрутка до этой прибавки").defineInRange("spinMax", 0.5, 0.0, 10.0);
        SPIN_TICKS = b.comment("«Темп» III: за столько тиков огня").defineInRange("spinTicks", 40, 1, 1200);
        BOOST_RANGE = b.comment("«Разгон» I: дальность больше на эту долю").defineInRange("boostRange", 0.3, 0.0, 10.0);
        BOOST_ARMOR = b.comment("«Разгон» II: доля урона мимо брони").defineInRange("boostArmor", 0.3, 0.0, 1.0);
        BOOST_PIERCE = b.comment("«Разгон» III: вторая цель на линии получает эту долю").defineInRange("boostPierce", 0.7, 0.0, 1.0);
        ARC_CHANCE = b.comment("Вершина «Разрядная дуга»: шанс молнии").defineInRange("arcChance", 0.25, 0.0, 1.0);
        ARC_RADIUS = b.defineInRange("arcRadius", 6.0, 1.0, 32.0);
        ARC_DAMAGE = b.comment("Доля урона иглы у молнии").defineInRange("arcDamage", 0.5, 0.0, 10.0);

        STABLE_SPREAD = b.comment("Катушки, «Стабильность» I: разброс, градусы").defineInRange("stableSpread", 1.4, 0.0, 45.0);
        STABLE_RECOIL = b.comment("«Стабильность» II: подброс меньше на эту долю").defineInRange("stableRecoil", 0.5, 0.0, 1.0);
        ECONOMY_STEP = b.comment("«Экономия» I и II: электричества меньше на эту долю за ступень").defineInRange("economyStep", 0.15, 0.0, 0.5);
        FREE_EVERY = b.comment("«Экономия» III: каждый N-й выстрел бесплатный").defineInRange("freeEvery", 5, 2, 100);
        IMPULSE_EVERY = b.comment("Вершина «Импульс»: каждая N-я игла непрерывного огня с двойным уроном и пробоем двух целей")
                .defineInRange("impulseEvery", 10, 2, 100);

        SINK_HEAT = b.comment("Охладитель, «Теплоотвод» I: нагрев меньше на эту долю").defineInRange("sinkHeat", 0.2, 0.0, 1.0);
        SINK_COOL = b.comment("«Теплоотвод» II: остывание быстрее на эту долю").defineInRange("sinkCool", 0.3, 0.0, 10.0);
        SINK_BURST = b.comment("«Теплоотвод» III: очередь до стольких выстрелов не греет").defineInRange("sinkBurst", 5, 1, 100);
        PURGE_COOLDOWN = b.comment("«Сброс» I: аварийный сброс жара, откат, тики").defineInRange("purgeCooldown", 400, 1, 72000);
        PURGE_COOLDOWN_SHORT = b.comment("«Сброс» III: короче откат, тики").defineInRange("purgeCooldownShort", 240, 1, 72000);
        PURGE_DAMAGE = b.comment("«Сброс» II: пар обжигает врагов рядом").defineInRange("purgeDamage", 4.0, 0.0, 100.0);
        PURGE_RADIUS = b.defineInRange("purgeRadius", 3.0, 0.5, 32.0);
        OVERHEAT_MANA = b.comment("Вершина «Контур маны»: при перегреве выстрел за столько маны из накопителя").defineInRange("overheatMana", 6, 0, 1000);

        CAPACITY_STEPS = b.comment("Аккумулятор, «Ёмкость» I–III, через запятую").define("capacitySteps", "600,800,1000");
        RECUP_KILL = b.comment("«Рекуперация» I: заряд за убийство").defineInRange("recupKill", 20, 0, 10000);
        RECUP_ELITE = b.comment("«Рекуперация» II: заряд за сильного врага (герой, элита, страж)").defineInRange("recupElite", 60, 0, 10000);
        CONVERTER_LOSS = b.comment("Преобразователь маны: на пустом заряде выстрел берёт ману с этими потерями").defineInRange("converterLoss", 0.5, 0.0, 0.95);
        CONVERTER_LOSS_LOW = b.comment("«Рекуперация» III: потери преобразователя").defineInRange("converterLossLow", 0.25, 0.0, 0.95);
        SHOCK_COST = b.comment("Вершина «Шоковый разряд»: сброс электричества (нужно от 90% заряда)").defineInRange("shockCost", 300, 0, 100000);
        SHOCK_RADIUS = b.defineInRange("shockRadius", 5.0, 1.0, 32.0);
        SHOCK_DAMAGE = b.defineInRange("shockDamage", 8.0, 0.0, 1000.0);
        SHOCK_STUN = b.comment("Оглушение, тики").defineInRange("shockStun", 40, 0, 1200);

        VOLUME_STEPS = b.comment("Магазин, «Объём» I–III, игл через запятую").define("volumeSteps", "45,60,80");
        SAVE_NEEDLE = b.comment("«Шаблон» III: шанс не потратить иглу").defineInRange("saveNeedle", 0.2, 0.0, 1.0);
        QUICK_SWAP_COOLDOWN = b.comment("Вершина «Быстрая смена»: откат, тики").defineInRange("quickSwapCooldown", 200, 0, 72000);
        APEX_RELOAD_TICKS = b.comment("Вершина «Быстрая смена»: перезарядка, тики").defineInRange("apexReloadTicks", 34, 0, 1200);

        SCAN_RADIUS = b.comment("Прицел, «Сканер» I: подсветка целей в прямой видимости, блоки").defineInRange("scanRadius", 24.0, 1.0, 128.0);
        SCAN_WALLS = b.comment("«Сканер» II: подсветка сквозь стены, блоки").defineInRange("scanWalls", 12.0, 1.0, 128.0);
        WEAK_SCANNER = b.comment("«Сканер» III: попадание в голову (слабая точка) сильнее на эту долю").defineInRange("weakScanner", 0.25, 0.0, 10.0);
        WEAK_LENS = b.comment("«Линза» II: по слабым точкам ещё на эту долю").defineInRange("weakLens", 0.3, 0.0, 10.0);
        LENS_RANGE = b.comment("«Линза» III: дальность огня больше на эту долю").defineInRange("lensRange", 0.4, 0.0, 10.0);
        MARK_RADIUS = b.comment("Вершина «Метка»: промах притягивается к последней поражённой цели в этом радиусе").defineInRange("markRadius", 2.0, 0.0, 16.0);
        b.pop();
    }

    /** Число из списка «a,b,c» по ступени 1–3; ступень 0 — {@code base}. */
    public static int stepValue(String list, int step, int base) {
        if (step <= 0) {
            return base;
        }
        String[] parts = list.split(",");
        try {
            return Integer.parseInt(parts[Math.min(step, parts.length) - 1].trim());
        } catch (NumberFormatException e) {
            return base;
        }
    }
}
