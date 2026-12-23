package ru.adept.core.test;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ru.adept.core.AdeptCore;
import ru.adept.core.artifact.BladeAnimController;
import ru.adept.core.artifact.BladeCombat;
import ru.adept.core.artifact.BladeStats;
import ru.adept.core.artifact.EnergyBladeItem;
import ru.adept.core.artifact.GaussLook;
import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.artifact.StepTexts;
import ru.adept.core.config.BladeConfig;
import ru.adept.core.data.ArtifactProgress;
import ru.adept.core.hero.HeroClass;
import ru.adept.core.hero.HeroEntity;
import ru.adept.core.hero.HeroRank;
import ru.adept.core.hero.HeroSpawner;
import ru.adept.core.mana.ArtifactPower;
import ru.adept.core.registry.ModItems;
import ru.adept.core.registry.ModRegistries;

/** Автотесты среза 4, часть 2: питание, серии, ступени и вершины энергоклинка. */
@GameTestHolder(AdeptCore.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BladeGameTests {
    private BladeGameTests() {
    }

    private static Player player(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().clearContent();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 0.5));
        player.setPos(at.x, at.y, at.z);
        return player;
    }

    private static void open(Player player, Segment s, int base, int add, boolean apex) {
        ArtifactProgress p = player.getData(ModRegistries.ARTIFACT_PROGRESS);
        player.setData(ModRegistries.ARTIFACT_PROGRESS,
                p.withStep(s.key(0), base).withStep(s.key(1), add).withStep(s.apexKey(), apex ? 1 : 0));
    }

    private static ItemStack blade(Player player) {
        ItemStack blade = new ItemStack(ModItems.ENERGY_BLADE.get());
        EnergyBladeItem.setLook(blade, BladeStats.of(player).look());
        EnergyBladeItem.fill(blade);
        player.setItemInHand(InteractionHand.MAIN_HAND, blade);
        return blade;
    }

    private static Zombie zombie(GameTestHelper helper, int x, int z) {
        return helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(x, 2, z));
    }

    /** Удар клинком на {@code damage}; вернёт, сколько здоровья потеряла цель. */
    private static float hit(Player player, LivingEntity target, float damage) {
        float before = target.getHealth();
        target.invulnerableTime = 0;
        target.hurt(target.damageSources().playerAttack(player), damage);
        return before - target.getHealth();
    }

    private static int series(ItemStack blade, GameTestHelper helper) {
        return EnergyBladeItem.series(EnergyBladeItem.data(blade), helper.getLevel().getGameTime());
    }

    @GameTest(template = "empty")
    public static void bladeStatsFollowSteps(GameTestHelper helper) {
        BladeStats zero = new BladeStats(0);
        BladeStats full = new BladeStats(GaussLook.uniform(3, 3, true));
        helper.assertTrue(zero.damage() == 7 && zero.reach(false) == 0 && zero.speed() == 1 && zero.syncThreshold() == 0.4 && !zero.dash(), "Прототип отличается от базы");
        helper.assertTrue(Math.abs(full.damage() - 10.35) < 1e-6, "Урон закрытого эмиттера " + full.damage());
        helper.assertTrue(full.capacity() == 1150 && full.manaCapacity() == Math.round(750 * 1.15), "Запасы полной прокачки");
        helper.assertTrue(full.reach(true) > full.reach(false) && full.reach(false) > 0.5, "Досягаемость");
        helper.assertTrue(full.seriesSpeed(3) < full.seriesSpeed(5) && full.seriesSpeed(5) == full.seriesSpeed(50), "Предел ускорения серии");
        helper.assertTrue(full.syncThreshold() == 0.1 && full.syncSpeed() > zero.syncSpeed(), "Синхрон");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bladeHitPaysRefundsAndBuildsSeries(GameTestHelper helper) {
        Player player = player(helper);
        open(player, Segment.BLADE_BATTERY, 0, 1, false);
        open(player, Segment.BLADE_CONTOUR, 0, 2, false);
        ItemStack blade = blade(player);
        EnergyBladeItem.setMana(blade, 100);
        Zombie first = zombie(helper, 1, 2);
        Zombie second = zombie(helper, 3, 3);
        hit(player, first, 2);
        hit(player, first, 2);
        helper.assertTrue(EnergyBladeItem.charge(blade) == 400 - 2 * (BladeConfig.HIT_COST.get() - BladeConfig.RECUP_HIT.get()),
                "Заряд после двух ударов: " + EnergyBladeItem.charge(blade));
        double mana = EnergyBladeItem.data(blade).getDouble("mana");
        helper.assertTrue(Math.abs(mana - 102.5) < 1e-6, "«Впитывание» II за два удара: " + mana);
        helper.assertTrue(series(blade, helper) == 2, "Серия " + series(blade, helper));
        hit(player, second, 2);
        helper.assertTrue(series(blade, helper) == 1, "Смена цели не начала серию заново");
        open(player, Segment.BLADE_DRIVE, 3, 0, false);
        hit(player, first, 2);
        helper.assertTrue(series(blade, helper) == 2, "«Танец» III сбросил серию");
        helper.assertTrue(ArtifactPower.consumers(player).stream().filter(c -> c.stack() == blade).count() == 2, "Клинок берёт из накопителя не оба ресурса");
        first.discard();
        second.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bladeEmptyIsWeakAndOverflowHelps(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack blade = blade(player);
        Zombie zombie = zombie(helper, 1, 2);
        float full = hit(player, zombie, 6);
        EnergyBladeItem.setCharge(blade, 0);
        zombie.setHealth(zombie.getMaxHealth());
        float empty = hit(player, zombie, 6);
        helper.assertTrue(empty > 0 && empty < full * 0.7f, "Пустой клинок: " + empty + " против " + full);
        open(player, Segment.BLADE_SYNC, 0, 0, true);
        EnergyBladeItem.setMana(blade, 100);
        zombie.setHealth(zombie.getMaxHealth());
        float overflow = hit(player, zombie, 6);
        helper.assertTrue(Math.abs(overflow - full) < 1e-3 && EnergyBladeItem.mana(blade) == 80, "«Перелив»: урон " + overflow + ", мана " + EnergyBladeItem.mana(blade));
        zombie.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bladeEdgeCutsArmorAndFormSweeps(GameTestHelper helper) {
        Player player = player(helper);
        blade(player);
        Zombie target = zombie(helper, 1, 2);
        Zombie near = zombie(helper, 2, 3);
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(20);
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getEyePosition());
        float plain = hit(player, target, 6);
        helper.assertTrue(near.getHealth() == near.getMaxHealth(), "Взмах без «Формы» II");
        open(player, Segment.BLADE_EMITTER, 2, 2, false);
        target.setHealth(target.getMaxHealth());
        float cut = hit(player, target, 6);
        helper.assertTrue(cut > plain, "«Кромка» II не рассекла броню: " + cut + " и " + plain);
        helper.assertTrue(near.getHealth() < near.getMaxHealth(), "«Форма» II не задела соседа");
        target.discard();
        near.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bladeFormIgnoresHeroShield(GameTestHelper helper) {
        Player player = player(helper);
        blade(player);
        HeroEntity warrior = HeroSpawner.spawnHero(helper.getLevel(), helper.absolutePos(new BlockPos(1, 2, 3)), HeroClass.WARRIOR, HeroRank.APPRENTICE, null);
        warrior.setNoAi(true);
        Vec3 to = player.position().subtract(warrior.position());
        warrior.setYBodyRot((float) Math.toDegrees(Math.atan2(-to.x, to.z)));
        helper.assertTrue(hit(player, warrior, 6) == 0, "Щит не держит обычный клинок");
        open(player, Segment.BLADE_EMITTER, 3, 0, false);
        helper.assertTrue(hit(player, warrior, 6) > 0, "«Форма» III не прошла щит");
        warrior.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bladeOverloadAndDash(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack blade = blade(player);
        helper.assertTrue(!BladeCombat.overload(helper.getLevel(), player, blade) && !BladeCombat.dash(helper.getLevel(), player, blade), "Приёмы без ступеней");
        open(player, Segment.BLADE_BATTERY, 0, 0, true);
        open(player, Segment.BLADE_DRIVE, 0, 3, false);
        blade = blade(player);
        int full = EnergyBladeItem.charge(blade);
        helper.assertTrue(BladeCombat.overload(helper.getLevel(), player, blade), "Перегрузка с полным зарядом");
        helper.assertTrue(EnergyBladeItem.charge(blade) == full - BladeConfig.OVERLOAD_COST.get()
                && EnergyBladeItem.overloaded(EnergyBladeItem.data(blade), helper.getLevel().getGameTime()), "Цена и срок перегрузки");
        helper.assertTrue(BladeCombat.dash(helper.getLevel(), player, blade), "Рывок не сработал");
        helper.assertTrue(!BladeCombat.dash(helper.getLevel(), player, blade), "Рывок без отката");
        Zombie zombie = zombie(helper, 1, 3);
        zombie.setHealth(0.5f);
        hit(player, zombie, 6);
        helper.assertTrue(!zombie.isAlive() && !EnergyBladeItem.data(blade).contains("dash_until"), "Убийство не сбросило откат рывка");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bladeNodesHaveDescriptions(GameTestHelper helper) {
        for (Segment s : GaussLook.BLADE) {
            if (s == Segment.BLADE_FOCUS) {
                continue;
            }
            for (int path = 0; path < 2; path++) {
                for (int step = 1; step <= 3; step++) {
                    check(helper, s.key(path), step);
                }
            }
            if (s != Segment.BLADE_CONTOUR) {
                check(helper, s.apexKey(), 1);
            }
        }
        helper.succeed();
    }

    private static void check(GameTestHelper helper, String key, int step) {
        var text = StepTexts.find(key, step);
        helper.assertTrue(text.isPresent(), "Нет описания " + key + " " + step);
        String shown = text.get().description().getString();
        helper.assertTrue(!shown.startsWith("adept_core.") && !shown.contains("$s"), "Описание " + key + " " + step + ": " + shown);
    }

    /** Анимации удара: два взмаха чередуются, пятый свой, с «Волной поля» — волна; после пятого счёт начинается заново. */
    @GameTest(template = "empty")
    public static void bladeStrikeAnimationsFollowSeries(GameTestHelper helper) {
        String[] plain = {"swing1", "swing2", "swing1", "swing2", "finish", "swing1"};
        for (int i = 0; i < plain.length; i++) {
            String anim = BladeAnimController.strike(i + 1, 5, false);
            helper.assertTrue(anim.equals(plain[i]), "Удар " + (i + 1) + ": анимация " + anim + " вместо " + plain[i]);
        }
        helper.assertTrue(BladeAnimController.strike(5, 5, true).equals("wave") && BladeAnimController.strike(10, 5, true).equals("wave")
                && BladeAnimController.strike(4, 5, true).equals("swing2"), "Волна — только на последнем ударе серии");
        helper.assertTrue(BladeAnimController.strike(1, 1, false).equals("finish"), "Серия из одного удара");
        helper.assertTrue(BladeAnimController.hold < 0, "Остановка анимаций включена вне автотеста");
        helper.succeed();
    }

    /** У каждой анимации, которую запускает клинок, есть запись в файле GeckoLib. */
    @GameTest(template = "empty")
    public static void bladeAnimationsExistInFile(GameTestHelper helper) {
        String path = "/assets/adept_core/animations/item/energy_blade.animation.json";
        try (java.io.InputStream in = AdeptCore.class.getResourceAsStream(path)) {
            helper.assertTrue(in != null, "Нет файла " + path);
            var animations = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonObject("animations");
            for (String name : BladeAnimController.ALL) {
                helper.assertTrue(animations.has(name), "Нет анимации " + name);
            }
            helper.assertTrue(animations.has("idle") && animations.has("overdrive"), "Нет покоя или перегрузки");
        } catch (java.io.IOException e) {
            helper.fail("Файл анимаций не читается: " + e.getMessage());
        }
        helper.succeed();
    }
}
