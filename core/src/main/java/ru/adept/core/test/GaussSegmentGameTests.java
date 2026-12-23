package ru.adept.core.test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ru.adept.core.AdeptCore;
import ru.adept.core.api.event.AdeptEvents;
import ru.adept.core.api.event.ArtifactEvent;
import ru.adept.core.artifact.GaussGunItem;
import ru.adept.core.artifact.GaussLook;
import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.artifact.GaussStats;
import ru.adept.core.artifact.StepTexts;
import ru.adept.core.base.Molten;
import ru.adept.core.config.BalanceConfig;
import ru.adept.core.config.GaussConfig;
import ru.adept.core.data.ArtifactProgress;
import ru.adept.core.mana.AccumulatorItem;
import ru.adept.core.mana.ArtifactPower;
import ru.adept.core.registry.ModItems;
import ru.adept.core.registry.ModRegistries;

import java.util.ArrayList;
import java.util.List;

/** Автотесты среза 4, часть 1: действие ступеней и вершин гаусс-пушки. */
@GameTestHolder(AdeptCore.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GaussSegmentGameTests {
    private GaussSegmentGameTests() {
    }

    private static Player player(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().clearContent();
        return player;
    }

    /** Открыть у игрока ступени сегмента. */
    private static void open(Player player, Segment s, int base, int add, boolean apex) {
        ArtifactProgress p = player.getData(ModRegistries.ARTIFACT_PROGRESS);
        player.setData(ModRegistries.ARTIFACT_PROGRESS,
                p.withStep(s.key(0), base).withStep(s.key(1), add).withStep(s.apexKey(), apex ? 1 : 0));
    }

    /** Заряженная пушка с полным магазином железных игл в основной руке. */
    private static ItemStack gun(Player player) {
        ItemStack gun = new ItemStack(ModItems.GAUSS_GUN.get());
        GaussGunItem.setLook(gun, GaussStats.of(player).look());
        GaussGunItem.setCharge(gun, GaussGunItem.capacity(gun));
        player.setItemInHand(InteractionHand.MAIN_HAND, gun);
        player.getInventory().add(new ItemStack(Molten.IRON.needle(), 64));
        player.getInventory().add(new ItemStack(Molten.IRON.needle(), 64));
        GaussGunItem.finishReload(player, gun);
        return gun;
    }

    private static void put(ItemStack gun, CompoundTag tag) {
        gun.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    private static void shots(GameTestHelper helper, Player player, ItemStack gun, long from, int count, int gap) {
        for (int i = 0; i < count; i++) {
            helper.assertTrue(GaussGunItem.fire(helper.getLevel(), player, gun, from + (long) i * gap), "Выстрел " + (i + 1) + " не прошёл");
        }
    }

    @GameTest(template = "empty")
    public static void gaussStatsFollowSteps(GameTestHelper helper) {
        GaussStats zero = new GaussStats(0);
        helper.assertTrue(zero.fireRate() == BalanceConfig.GAUSS_FIRE_RATE.get() && zero.range() == BalanceConfig.GAUSS_RANGE.get()
                && zero.shotCost() == BalanceConfig.GAUSS_SHOT_COST.get() && zero.capacity() == BalanceConfig.GAUSS_CHARGE_CAPACITY.get()
                && zero.magazineSize() == BalanceConfig.GAUSS_MAGAZINE.get() && !zero.autoFire() && zero.zoom(100) == 1.0, "Прототип отличается от базы");
        double apex = 1.0 + GaussConfig.APEX_BONUS.get();
        GaussStats full = new GaussStats(GaussLook.uniform(3, 3, true));
        helper.assertTrue(full.capacity() == Math.round(1000 * apex) && full.magazineSize() == Math.round(80 * apex), "Запас и магазин полной прокачки");
        helper.assertTrue(full.autoRate(GaussConfig.SPIN_TICKS.get()) > full.autoRate(0) && full.autoFire(), "Раскрутка не ускоряет");
        helper.assertTrue(full.recoil() < zero.recoil() && full.spread(true) == full.spread(false) && zero.spread(true) > zero.spread(false),
                "Подброс и разброс на бегу");
        helper.assertTrue(full.heatPerShot() < zero.heatPerShot() && full.coolPerSecond() > zero.coolPerSecond(), "Теплоотвод");
        helper.assertTrue(full.zoom(1) == 2.0 && full.zoom(40) == 4.0, "Приближение");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gaussEconomyCountsFractionsAndFreeShots(GameTestHelper helper) {
        long now = helper.getLevel().getGameTime() + 1000;
        Player two = player(helper);
        open(two, Segment.COILS, 0, 2, false);
        ItemStack gun = gun(two);
        int full = GaussGunItem.charge(gun);
        shots(helper, two, gun, now, 5, 100);
        helper.assertTrue(full - GaussGunItem.charge(gun) == 14, "Пять выстрелов по 2,8 стоят " + (full - GaussGunItem.charge(gun)));
        Player three = player(helper);
        open(three, Segment.COILS, 0, 3, false);
        gun = gun(three);
        shots(helper, three, gun, now, 5, 100);
        helper.assertTrue(full - GaussGunItem.charge(gun) == 11, "Пятый выстрел не бесплатный: " + (full - GaussGunItem.charge(gun)));
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gaussBurstPurgeAndManaOverheat(GameTestHelper helper) {
        long now = helper.getLevel().getGameTime() + 1000;
        Player player = player(helper);
        open(player, Segment.COOLER, 3, 1, false);
        ItemStack gun = gun(player);
        int burst = GaussConfig.SINK_BURST.get();
        shots(helper, player, gun, now, burst, 10);
        helper.assertTrue(GaussGunItem.data(gun).getDouble("heat") == 0, "Короткая очередь греет");
        now += burst * 10L;
        shots(helper, player, gun, now, 1, 10);
        helper.assertTrue(GaussGunItem.data(gun).getDouble("heat") > 0, "Длинная очередь не греет");
        GaussStats stats = GaussStats.of(player);
        helper.assertTrue(GaussGunItem.purge(helper.getLevel(), player, gun, now, stats), "Сброс не сработал");
        helper.assertTrue(GaussGunItem.heat(GaussGunItem.data(gun), now) == 0, "После сброса остался жар");
        helper.assertTrue(!GaussGunItem.purge(helper.getLevel(), player, gun, now + 1, stats), "Сброс без отката");

        CompoundTag tag = GaussGunItem.data(gun);
        tag.putLong("overheat_until", now + 500);
        put(gun, tag);
        helper.assertTrue(!GaussGunItem.fire(helper.getLevel(), player, gun, now + 50), "Перегретая пушка стреляет без «Контура маны»");
        open(player, Segment.COOLER, 3, 1, true);
        ItemStack acc = new ItemStack(ModItems.ACCUMULATOR.get());
        AccumulatorItem.setStored(acc, ArtifactPower.Resource.MANA, 100);
        player.getInventory().add(acc);
        shots(helper, player, gun, now + 50, 1, 10);
        int mana = AccumulatorItem.stored(AccumulatorItem.find(player), ArtifactPower.Resource.MANA);
        helper.assertTrue(mana == 100 - GaussConfig.OVERHEAT_MANA.get(), "Выстрел при перегреве: маны осталось " + mana);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gaussConverterTakesAllOrNothing(GameTestHelper helper) {
        long now = helper.getLevel().getGameTime() + 1000;
        Player player = player(helper);
        ItemStack gun = gun(player);
        GaussGunItem.setCharge(gun, 0);
        helper.assertTrue(!GaussGunItem.fire(helper.getLevel(), player, gun, now), "Выстрел без заряда и маны");
        ItemStack acc = new ItemStack(ModItems.ACCUMULATOR.get());
        int need = (int) Math.ceil(BalanceConfig.GAUSS_SHOT_COST.get() / (1 - GaussConfig.CONVERTER_LOSS.get()));
        AccumulatorItem.setStored(acc, ArtifactPower.Resource.MANA, need * 2 - 1);
        player.getInventory().add(acc);
        shots(helper, player, gun, now, 1, 10);
        helper.assertTrue(!GaussGunItem.fire(helper.getLevel(), player, gun, now + 100), "Выстрел при нехватке маны");
        int mana = AccumulatorItem.stored(AccumulatorItem.find(player), ArtifactPower.Resource.MANA);
        helper.assertTrue(mana == need - 1, "Сорванный выстрел потратил ману: осталось " + mana);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gaussTemplateShortageRules(GameTestHelper helper) {
        Player player = player(helper);
        open(player, Segment.MAGAZINE, 1, 2, false);
        ItemStack gun = new ItemStack(ModItems.GAUSS_GUN.get());
        player.getInventory().add(new ItemStack(Molten.STEEL.needle(), 10));
        player.getInventory().add(new ItemStack(Molten.IRON.needle(), 64));
        CompoundTag tag = new CompoundTag();
        tag.putString("template", Molten.STEEL.id());
        tag.putInt("short0", GaussGunItem.Shortage.STOP.ordinal());
        put(gun, tag);
        GaussGunItem.finishReload(player, gun);
        helper.assertTrue(GaussGunItem.magazine(gun).isEmpty(), "Правило «не заряжать» зарядило магазин");
        tag = GaussGunItem.data(gun);
        tag.putInt("short0", GaussGunItem.Shortage.SKIP.ordinal());
        put(gun, tag);
        GaussGunItem.finishReload(player, gun);
        helper.assertTrue(GaussGunItem.magazine(gun).size() == 10, "Правило «неполный»: " + GaussGunItem.magazine(gun).size());
        tag = GaussGunItem.data(gun);
        tag.putInt("short0", GaussGunItem.Shortage.ANY.ordinal());
        put(gun, tag);
        GaussGunItem.finishReload(player, gun);
        helper.assertTrue(GaussGunItem.magazine(gun).size() == 45, "Правило «любыми»: " + GaussGunItem.magazine(gun).size());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gaussPierceHitsSecondTarget(GameTestHelper helper) {
        Player player = player(helper);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 0.5));
        player.setPos(at.x, at.y, at.z);
        player.setYRot(0);
        player.setXRot(0);
        Zombie near = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 2, 2));
        Zombie far = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 2, 4));
        long now = helper.getLevel().getGameTime() + 1000;
        // Поворот структуры неизвестен: целимся в ближнего, дальний стоит на той же линии.
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, near.getEyePosition());
        ItemStack gun = gun(player);
        shots(helper, player, gun, now, 1, 10);
        helper.assertTrue(near.getHealth() < near.getMaxHealth() && far.getHealth() == far.getMaxHealth(), "Без «Разгона» III игла прошла насквозь");
        open(player, Segment.BARREL, 3, 0, false);
        shots(helper, player, gun, now + 100, 1, 10);
        helper.assertTrue(far.getHealth() < far.getMaxHealth(), "«Разгон» III не пробил первую цель");
        near.discard();
        far.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gaussKillRefundSurvivesShot(GameTestHelper helper) {
        Player player = player(helper);
        open(player, Segment.BATTERY, 0, 1, false);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 0.5));
        player.setPos(at.x, at.y, at.z);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 2, 2));
        zombie.setHealth(0.5f);
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, zombie.getEyePosition());
        ItemStack gun = gun(player);
        GaussGunItem.setCharge(gun, 100);
        shots(helper, player, gun, helper.getLevel().getGameTime() + 1000, 1, 10);
        int expected = 100 - BalanceConfig.GAUSS_SHOT_COST.get() + GaussConfig.RECUP_KILL.get();
        helper.assertTrue(!zombie.isAlive() && GaussGunItem.charge(gun) == expected, "Заряд после убийства " + GaussGunItem.charge(gun) + " вместо " + expected);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gaussShockNeedsApexAndCharge(GameTestHelper helper) {
        Player player = player(helper);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 1.5));
        player.setPos(at.x, at.y, at.z);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(2, 2, 3));
        ItemStack gun = gun(player);
        helper.assertTrue(!GaussGunItem.shock(helper.getLevel(), player, gun), "Разряд без вершины");
        open(player, Segment.BATTERY, 3, 0, true);
        gun = gun(player);
        int full = GaussGunItem.charge(gun);
        helper.assertTrue(GaussGunItem.shock(helper.getLevel(), player, gun), "Разряд с вершиной и полным зарядом");
        helper.assertTrue(GaussGunItem.charge(gun) == full - GaussConfig.SHOCK_COST.get(), "Цена разряда");
        helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "Разряд не ранил врага рядом");
        helper.assertTrue(!GaussGunItem.shock(helper.getLevel(), player, gun), "Разряд ниже 90% заряда");
        zombie.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gaussApexEventMarksFirst(GameTestHelper helper) {
        Player player = player(helper);
        List<ArtifactEvent.ApexUnlocked> got = new ArrayList<>();
        Object listener = new Object() {
            @SubscribeEvent
            public void apex(ArtifactEvent.ApexUnlocked e) {
                if (e.getPlayer() == player) {
                    got.add(e);
                }
            }
        };
        NeoForge.EVENT_BUS.register(listener);
        try {
            AdeptEvents.post(new ArtifactEvent.StepUnlocked(player, Segment.BARREL.key(0), 1));
            helper.assertTrue(got.isEmpty(), "Событие вершины на обычной ступени");
            AdeptEvents.post(new ArtifactEvent.StepUnlocked(player, Segment.BARREL.apexKey(), 1));
            AdeptEvents.post(new ArtifactEvent.StepUnlocked(player, Segment.COILS.apexKey(), 1));
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
        helper.assertTrue(got.size() == 2 && got.get(0).isFirst() && got.get(0).isFirstOfArtifact() && got.get(0).getSegment().equals("barrel")
                && !got.get(1).isFirst(), "События вершин: " + got.size());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gaussEveryNodeHasDescription(GameTestHelper helper) {
        for (Segment s : GaussLook.SEGMENTS) {
            for (int path = 0; path < 2; path++) {
                for (int step = 1; step <= 3; step++) {
                    check(helper, s.key(path), step);
                }
            }
            check(helper, s.apexKey(), 1);
        }
        helper.succeed();
    }

    private static void check(GameTestHelper helper, String key, int step) {
        var text = StepTexts.find(key, step);
        helper.assertTrue(text.isPresent(), "Нет описания " + key + " " + step);
        String shown = text.get().description().getString();
        helper.assertTrue(!shown.startsWith("adept_core.") && !shown.contains("$s"), "Описание " + key + " " + step + ": " + shown);
    }
}
