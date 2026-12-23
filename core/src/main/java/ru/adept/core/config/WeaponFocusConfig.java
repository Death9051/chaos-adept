package ru.adept.core.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Числа фокусов оружия, резонансов и гнезда фокуса клинка (срез 4; «Материалы», «Фокусы»; «Артефакты», «Прокачка: числа»). */
public final class WeaponFocusConfig {
    // Гнездо фокуса клинка
    public static ModConfigSpec.IntValue MANA;
    public static ModConfigSpec.IntValue CHAIN_SWITCH;
    public static ModConfigSpec.DoubleValue ECONOMY_MANA;
    public static ModConfigSpec.DoubleValue ECONOMY_WEAR;
    public static ModConfigSpec.DoubleValue ECONOMY_CRACK;
    public static ModConfigSpec.DoubleValue SPILL_RADIUS;
    public static ModConfigSpec.DoubleValue SPILL_POWER;

    // Фокусы (сила кристалла умножает долю или длительность)
    public static ModConfigSpec.DoubleValue STEAL_SHARE;
    public static ModConfigSpec.DoubleValue EXECUTE_BELOW;
    public static ModConfigSpec.IntValue DISARM_TICKS;
    public static ModConfigSpec.IntValue FEAR_TICKS;
    public static ModConfigSpec.IntValue FEAR_COOLDOWN;
    public static ModConfigSpec.DoubleValue MARK_DAMAGE;
    public static ModConfigSpec.IntValue MARK_TICKS;
    public static ModConfigSpec.IntValue STUN_TICKS;
    public static ModConfigSpec.IntValue STUN_COOLDOWN;
    public static ModConfigSpec.DoubleValue PULL_RADIUS;

    // Резонансы
    public static ModConfigSpec.DoubleValue NODE_BONUS;
    public static ModConfigSpec.DoubleValue VERDICT_BELOW;
    public static ModConfigSpec.IntValue LEECH_TICKS;
    public static ModConfigSpec.DoubleValue PANIC_RADIUS;
    public static ModConfigSpec.DoubleValue HARPOON_CRIT;
    public static ModConfigSpec.DoubleValue HUNT_RADIUS;
    public static ModConfigSpec.DoubleValue RETRIBUTION_RADIUS;
    public static ModConfigSpec.DoubleValue FEAST_HEAL;
    public static ModConfigSpec.IntValue IMPOTENCE_TICKS;
    public static ModConfigSpec.IntValue IMPOTENCE_COOLDOWN;
    public static ModConfigSpec.IntValue PREDATOR_TICKS;

    private WeaponFocusConfig() {
    }

    static void define(ModConfigSpec.Builder b) {
        b.comment("Гнездо фокуса энергоклинка").push("bladeFocus");
        MANA = b.comment("Маны клинка за срабатывание одного фокуса").defineInRange("mana", 15, 0, 10000);
        CHAIN_SWITCH = b.comment("«Слоты» III: переключение цепочки, тики").defineInRange("chainSwitch", 40, 0, 12000);
        ECONOMY_MANA = b.comment("«Экономия» I: расход маны меньше на эту долю").defineInRange("economyMana", 0.2, 0.0, 1.0);
        ECONOMY_WEAR = b.comment("«Экономия» II: износ меньше на эту долю").defineInRange("economyWear", 0.25, 0.0, 1.0);
        ECONOMY_CRACK = b.comment("«Экономия» III: шанс, что фокус треснет, а не сломается").defineInRange("economyCrack", 0.8, 0.0, 1.0);
        SPILL_RADIUS = b.comment("Вершина «Перехлёст»: эффекты переходят на врагов в этом радиусе от цели").defineInRange("spillRadius", 3.0, 0.5, 32.0);
        SPILL_POWER = b.comment("Вершина «Перехлёст»: с такой силой").defineInRange("spillPower", 0.5, 0.0, 10.0);
        b.pop();

        b.comment("Фокусы оружия: срабатывают от каждого полного удара").push("weaponFocus");
        STEAL_SHARE = b.comment("Похищение: доля урона уходит в лечение").defineInRange("stealShare", 0.15, 0.0, 10.0);
        EXECUTE_BELOW = b.comment("Казнь: добивает цель ниже этой доли здоровья (стражей узлов — нет)").defineInRange("executeBelow", 0.15, 0.0, 1.0);
        DISARM_TICKS = b.comment("Разоружение: цель бьёт слабее, тики").defineInRange("disarmTicks", 60, 0, 12000);
        FEAR_TICKS = b.comment("Страх: цель убегает, тики").defineInRange("fearTicks", 60, 0, 12000);
        FEAR_COOLDOWN = b.comment("Страх: на ту же цель не чаще, тики").defineInRange("fearCooldown", 160, 0, 12000);
        MARK_DAMAGE = b.comment("Метка: помеченная цель получает больше урона на эту долю").defineInRange("markDamage", 0.2, 0.0, 10.0);
        MARK_TICKS = b.comment("Метка держится, тики").defineInRange("markTicks", 120, 0, 12000);
        STUN_TICKS = b.comment("Оглушение, тики").defineInRange("stunTicks", 10, 0, 12000);
        STUN_COOLDOWN = b.comment("Оглушение: на ту же цель не чаще, тики").defineInRange("stunCooldown", 60, 0, 12000);
        PULL_RADIUS = b.comment("Притягивание: ближайший другой враг в этом радиусе").defineInRange("pullRadius", 6.0, 0.5, 64.0);
        b.pop();

        b.comment("Резонансы оружия").push("resonance");
        NODE_BONUS = b.comment("«Созвучие» кристалла узла: резонансы с ним сильнее на эту долю").defineInRange("nodeBonus", 0.25, 0.0, 10.0);
        VERDICT_BELOW = b.comment("«Приговор»: помеченную цель добивает ниже этой доли здоровья").defineInRange("verdictBelow", 0.5, 0.0, 1.0);
        LEECH_TICKS = b.comment("«Пиявка»: сила игроку, тики").defineInRange("leechTicks", 100, 0, 12000);
        PANIC_RADIUS = b.comment("«Паника»: очнувшаяся цель пугает соседей в радиусе").defineInRange("panicRadius", 4.0, 0.5, 64.0);
        HARPOON_CRIT = b.comment("«Гарпун»: прибавка урона следующего удара по подтянутой цели").defineInRange("harpoonCrit", 0.5, 0.0, 10.0);
        HUNT_RADIUS = b.comment("«Охота»: помеченная цель притягивается с этого расстояния").defineInRange("huntRadius", 16.0, 0.5, 64.0);
        RETRIBUTION_RADIUS = b.comment("«Кара»: добивание пугает врагов в радиусе").defineInRange("retributionRadius", 6.0, 0.5, 64.0);
        FEAST_HEAL = b.comment("«Пир»: здоровья за добивание").defineInRange("feastHeal", 6.0, 0.0, 1000.0);
        IMPOTENCE_TICKS = b.comment("«Бессилие»: помеченная цель не может ранить, тики").defineInRange("impotenceTicks", 60, 0, 12000);
        IMPOTENCE_COOLDOWN = b.comment("«Бессилие»: на ту же цель не чаще, тики").defineInRange("impotenceCooldown", 200, 0, 12000);
        PREDATOR_TICKS = b.comment("«Хищник»: скорость и сила игроку за поверженную помеченную цель, тики").defineInRange("predatorTicks", 160, 0, 12000);
        b.pop();
    }
}
