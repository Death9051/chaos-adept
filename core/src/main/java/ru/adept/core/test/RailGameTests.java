package ru.adept.core.test;

import net.minecraft.commands.arguments.EntityAnchorArgument;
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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ru.adept.core.AdeptCore;
import ru.adept.core.api.event.AdeptEvents;
import ru.adept.core.api.event.ArtifactEvent;
import ru.adept.core.artifact.GaussLook;
import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.artifact.RailAnimController;
import ru.adept.core.artifact.RailCharge;
import ru.adept.core.artifact.RailEvents;
import ru.adept.core.artifact.RailGunItem;
import ru.adept.core.artifact.RailRay;
import ru.adept.core.artifact.RailStats;
import ru.adept.core.artifact.StepTexts;
import ru.adept.core.base.Molten;
import ru.adept.core.config.RailConfig;
import ru.adept.core.config.RuneConfig;
import ru.adept.core.data.ArtifactProgress;
import ru.adept.core.mana.AccumulatorItem;
import ru.adept.core.mana.ArtifactPower;
import ru.adept.core.registry.ModItems;
import ru.adept.core.registry.ModRegistries;
import ru.adept.core.table.TableActions;

import java.util.ArrayList;
import java.util.List;

/** Автотесты среза 5: действие ступеней и вершин рельсы, по сегментам. */
@GameTestHolder(AdeptCore.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RailGameTests {
    private RailGameTests() {
    }

    // ---- подготовка ----

    /** Игрок у края площадки; за мишенями стена, чтобы дальний луч не достал до соседних тестов. */
    private static Player player(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().clearContent();
        // Болты ложатся в первые слоты, рельса — в последний слот панели.
        player.getInventory().selected = 8;
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 0.5));
        player.setPos(at.x, at.y, at.z);
        for (int x = 0; x <= 3; x++) {
            for (int y = 1; y <= 5; y++) {
                helper.setBlock(new BlockPos(x, y, 6), Blocks.STONE);
            }
        }
        return player;
    }

    private static void open(Player player, Segment s, int base, int add, boolean apex) {
        ArtifactProgress p = player.getData(ModRegistries.ARTIFACT_PROGRESS);
        player.setData(ModRegistries.ARTIFACT_PROGRESS,
                p.withStep(s.key(0), base).withStep(s.key(1), add).withStep(s.apexKey(), apex ? 1 : 0));
    }

    /** Полностью заряженная рельса по прокачке игрока в основной руке. */
    private static ItemStack gun(Player player) {
        ItemStack gun = new ItemStack(ModItems.RAIL_GUN.get());
        RailGunItem.setLook(gun, RailStats.of(player).look());
        RailGunItem.setCharge(gun, RailGunItem.capacity(gun));
        player.setItemInHand(InteractionHand.MAIN_HAND, gun);
        return gun;
    }

    private static void bolts(Player player, Molten material, int count) {
        player.getInventory().add(new ItemStack(material.bolt(), count));
    }

    /** Живучая мишень на линии выстрела. */
    private static Zombie zombie(GameTestHelper helper, int z) {
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(1, 2, z));
        zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(200);
        zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR).setBaseValue(0);
        zombie.setHealth(200);
        return zombie;
    }

    private static float lost(LivingEntity e) {
        return e.getMaxHealth() - e.getHealth();
    }

    private static void aim(Player player, LivingEntity target, boolean head) {
        player.lookAt(EntityAnchorArgument.Anchor.EYES, head ? target.getEyePosition() : target.position().add(0, 0.9, 0));
    }

    private static boolean near(double a, double b) {
        return Math.abs(a - b) < 0.05;
    }

    /** Довести конденсатор до готовности; возвращает, сколько тиков ушло. */
    private static int charge(Player player, RailStats stats, long now) {
        RailCharge state = RailCharge.of(player);
        state.reset();
        int ticks = 0;
        while (!state.ready() && ticks < 200) {
            state.charge(stats, 0, now);
            ticks++;
        }
        return ticks;
    }

    // ---- свойства ----

    @GameTest(template = "empty")
    public static void railStatsFollowSteps(GameTestHelper helper) {
        RailStats zero = new RailStats(0);
        helper.assertTrue(zero.targets(Molten.IRON) == 2 && zero.range() == 64 && zero.chargeTicks() == 20 && zero.capacity() == 400
                && zero.feedTicks() == 12 && zero.drawTicks() == 10 && zero.drumSize() == 1 && zero.damageMul() == 1.0
                && zero.spares() == 0 && zero.zoom(100) == 1.0, "Прототип отличается от базы");
        RailStats full = new RailStats(GaussLook.uniform(3, 3, true));
        helper.assertTrue(full.capacity() == 1150 && full.targets(Molten.STEEL) == 5 && full.falloff() == 0 && full.drumSize() == 4
                && full.spares() == 2 && near(full.damageMul(), 1.15 * 1.15) && near(full.armorThrough(), 0.46), "Полная прокачка");
        helper.assertTrue(near(full.range(), 96 * (1 + 0.4 * 1.15)) && near(full.chargeTicks(), 12 / 1.15), "Дальность и заряд полной прокачки");
        helper.assertTrue(full.recoil() < zero.recoil() && full.spread(true) == 0 && zero.spread(true) > 0 && zero.spread(false) == 0
                && full.steadyAim() && full.fullSpeed() && full.zoom(1) == 2.0 && full.zoom(40) == 4.0, "Подброс, разброс, приближение");
        helper.succeed();
    }

    /** Прогресс среза 3 хранил «Пробой» I под тем же ключом: он остаётся открытым и виден в облике. */
    @GameTest(template = "empty")
    public static void railKeepsSavedPierce(GameTestHelper helper) {
        helper.assertTrue(TableActions.RAIL_PIERCE.equals(Segment.RAIL_BARREL.key(1)), "Ключ «Пробоя» разошёлся со старым");
        Player player = player(helper);
        player.setData(ModRegistries.ARTIFACT_PROGRESS, player.getData(ModRegistries.ARTIFACT_PROGRESS).withStep("rail/barrel/pierce", 1));
        helper.assertTrue(RailStats.of(player).pierce() == 1 && GaussLook.visible(GaussLook.RAIL, RailStats.of(player).look(), "barrel_add1"),
                "«Пробой» I из сохранения потерян");
        helper.succeed();
    }

    // ---- ствол ----

    @GameTest(template = "empty")
    public static void railBarrelPierceFalloffAndTrail(GameTestHelper helper) {
        Player player = player(helper);
        Zombie[] row = {zombie(helper, 2), zombie(helper, 3), zombie(helper, 4)};
        aim(player, row[0], true);
        bolts(player, Molten.IRON, 10);
        ItemStack gun = gun(player);
        helper.assertTrue(RailGunItem.fire(helper.getLevel(), player, gun), "Выстрел не прошёл");
        helper.assertTrue(near(lost(row[0]), 16) && near(lost(row[1]), 12) && lost(row[2]) == 0,
                "Прототип: " + lost(row[0]) + ", " + lost(row[1]) + ", " + lost(row[2]));
        open(player, Segment.RAIL_BARREL, 3, 2, true);
        for (Zombie z : row) {
            z.setHealth(200);
        }
        helper.assertTrue(RailGunItem.fire(helper.getLevel(), player, gun), "Второй выстрел не прошёл");
        double damage = 16 * 1.15 * 1.15;
        helper.assertTrue(near(lost(row[0]), damage) && near(lost(row[1]), damage) && near(lost(row[2]), damage),
                "«Разгон» III и «Пробой» II: " + lost(row[0]) + ", " + lost(row[1]) + ", " + lost(row[2]));
        helper.assertTrue(RailEvents.trails(player) == 1, "Ионный след не остался");
        row[0].setHealth(200);
        Vec3 from = player.getEyePosition();
        RailEvents.burn(helper.getLevel(), player, from, from.add(player.getLookAngle().scale(5)));
        helper.assertTrue(near(lost(row[0]), RailConfig.TRAIL_DAMAGE.get()), "Урон следа " + lost(row[0]));
        helper.succeed();
    }

    // ---- конденсатор ----

    @GameTest(template = "empty")
    public static void railCapacitorChargesAndKeepsSpares(GameTestHelper helper) {
        long now = helper.getLevel().getGameTime();
        Player player = player(helper);
        helper.assertTrue(charge(player, RailStats.of(player), now) == 20, "Заряд прототипа не 20 тиков");
        open(player, Segment.RAIL_CAPACITOR, 2, 3, false);
        RailStats stats = RailStats.of(player);
        helper.assertTrue(charge(player, stats, now) == 12, "«Разгон заряда» II не 12 тиков");
        bolts(player, Molten.IRON, 10);
        ItemStack gun = gun(player);
        RailCharge.of(player).reset();
        helper.assertTrue(RailGunItem.spares(gun, stats, now) == 2, "Запасных зарядов " + RailGunItem.spares(gun, stats, now));
        helper.assertTrue(RailGunItem.release(helper.getLevel(), player, gun), "Запасной заряд не выстрелил");
        helper.assertTrue(RailGunItem.spares(gun, stats, now) == 1, "Запасной заряд не потрачен");
        helper.assertTrue(!RailGunItem.release(helper.getLevel(), player, gun), "Запасной заряд выстрелил во время подачи болта");
        helper.assertTrue(RailGunItem.spares(gun, stats, now + stats.spareTicks()) == 2, "Запасной заряд не восполнился");
        open(player, Segment.RAIL_CAPACITOR, 0, 0, false);
        RailGunItem.setLook(gun, 0);
        helper.assertTrue(!RailGunItem.release(helper.getLevel(), player, gun(player)), "Без «Буфера» незаряженная рельса выстрелила");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void railFieldPushesEnemiesNearby(GameTestHelper helper) {
        Player player = player(helper);
        Zombie zombie = zombie(helper, 2);
        player.setXRot(-90);
        bolts(player, Molten.IRON, 4);
        ItemStack gun = gun(player);
        RailGunItem.fire(helper.getLevel(), player, gun);
        helper.assertTrue(zombie.getDeltaMovement().horizontalDistance() < 0.01, "Без вершины выстрел толкает");
        open(player, Segment.RAIL_CAPACITOR, 3, 0, true);
        RailGunItem.fire(helper.getLevel(), player, gun);
        Vec3 away = zombie.position().subtract(player.position());
        helper.assertTrue(zombie.getDeltaMovement().dot(away) > 0.1 && lost(zombie) == 0, "«Отдача поля» не оттолкнула врага");
        helper.succeed();
    }

    // ---- аккумулятор ----

    @GameTest(template = "empty")
    public static void railBatteryRefundConverterAndMana(GameTestHelper helper) {
        Player player = player(helper);
        open(player, Segment.RAIL_BATTERY, 1, 1, false);
        Zombie first = zombie(helper, 2);
        first.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(20);
        aim(player, first, true);
        bolts(player, Molten.IRON, 10);
        ItemStack gun = gun(player);
        helper.assertTrue(RailGunItem.charge(gun) == 600, "«Ёмкость» I: " + RailGunItem.charge(gun));
        RailGunItem.fire(helper.getLevel(), player, gun);
        int expected = 600 - RuneConfig.RAIL_SHOT_COST.get() + RailConfig.RECUP_TARGET.get();
        helper.assertTrue(RailGunItem.charge(gun) == expected, "Возврат за цель: " + RailGunItem.charge(gun) + " вместо " + expected);

        RailGunItem.setCharge(gun, 0);
        helper.assertTrue(!RailGunItem.fire(helper.getLevel(), player, gun), "Выстрел без электричества");
        ItemStack acc = new ItemStack(ModItems.ACCUMULATOR.get());
        AccumulatorItem.setStored(acc, ArtifactPower.Resource.MANA, 100);
        player.getInventory().add(acc);
        RailGunItem.convert(player, gun, RailStats.of(player));
        int spent = 100 - AccumulatorItem.stored(AccumulatorItem.find(player), ArtifactPower.Resource.MANA);
        helper.assertTrue(RailGunItem.charge(gun) == 10 && spent == 20, "Преобразователь: заряд " + RailGunItem.charge(gun) + ", мана " + spent);
        helper.assertTrue(!RailGunItem.fire(helper.getLevel(), player, gun), "Выстрел за ману без вершины");
        open(player, Segment.RAIL_BATTERY, 1, 3, true);
        helper.assertTrue(RailGunItem.fire(helper.getLevel(), player, gun), "«Контур маны» не выстрелил");
        int left = AccumulatorItem.stored(AccumulatorItem.find(player), ArtifactPower.Resource.MANA);
        helper.assertTrue(left == 80 - RailConfig.MANA_SHOT.get(), "Маны осталось " + left);
        helper.succeed();
    }

    // ---- казённик ----

    @GameTest(template = "empty")
    public static void railBreechDrumFeedAndBlank(GameTestHelper helper) {
        long now = helper.getLevel().getGameTime();
        Player player = player(helper);
        bolts(player, Molten.IRON, 2);
        bolts(player, Molten.STEEL, 1);
        ItemStack gun = gun(player);
        RailGunItem.switchType(player, gun, 1);
        helper.assertTrue(RailGunItem.template(gun).equals("iron") && RailGunItem.feedUntil(gun) == now + 12, "Лоток: смена типа без подачи");
        RailGunItem.switchType(player, gun, -1);
        helper.assertTrue(RailGunItem.template(gun).isEmpty(), "Колесо назад");

        open(player, Segment.RAIL_BREECH, 1, 1, false);
        gun = gun(player);
        RailGunItem.switchType(player, gun, 1);
        RailGunItem.switchType(player, gun, 1);
        helper.assertTrue(RailGunItem.template(gun).equals("steel") && RailGunItem.drum(gun).equals(List.of("steel", "iron")), "Барабан: " + RailGunItem.drum(gun));
        long feed = RailGunItem.feedUntil(gun);
        helper.assertTrue(feed == now + 8, "«Подача» I: " + (feed - now));
        RailCharge.of(player).reset();
        RailCharge.of(player).charge(RailStats.of(player), 0, now);
        RailGunItem.switchType(player, gun, -1);
        helper.assertTrue(RailGunItem.template(gun).equals("iron") && RailCharge.of(player).progress() > 0, "Тип из барабана сбросил заряд");

        // Железо кончилось: без автоподачи выстрела нет, с ней уходит сталь, с вершиной — холостой разряд.
        player.getInventory().clearContent();
        bolts(player, Molten.STEEL, 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, gun);
        player.setXRot(90);
        helper.assertTrue(!RailGunItem.fire(helper.getLevel(), player, gun), "Выстрел без болтов выбранного типа");
        open(player, Segment.RAIL_BREECH, 1, 2, false);
        helper.assertTrue(RailGunItem.fire(helper.getLevel(), player, gun) && RailGunItem.countBolts(player, "steel") == 0, "Автоподача не взяла сталь");
        helper.assertTrue(!RailGunItem.fire(helper.getLevel(), player, gun), "Выстрел совсем без болтов");
        open(player, Segment.RAIL_BREECH, 1, 3, true);
        Zombie zombie = zombie(helper, 2);
        aim(player, zombie, true);
        helper.assertTrue(RailGunItem.fire(helper.getLevel(), player, gun), "«Холостой разряд» не выстрелил");
        helper.assertTrue(near(lost(zombie), 16 * RailConfig.BLANK_DAMAGE.get()), "Урон холостого разряда " + lost(zombie));
        helper.succeed();
    }

    // ---- стабилизатор ----

    @GameTest(template = "empty")
    public static void railStabilizerBipodDeploysWhenStill(GameTestHelper helper) {
        long now = helper.getLevel().getGameTime();
        Player player = player(helper);
        open(player, Segment.RAIL_STABILIZER, 3, 1, false);
        RailStats stats = RailStats.of(player);
        helper.assertTrue(charge(player, stats, now) == 14, "«Упор» III: заряд стоя не 14 тиков");
        RailCharge state = RailCharge.of(player);
        state.observe(player, stats, 0, now);
        helper.assertTrue(state.drawing(now) == 6, "«Подвижность» I: вскидывание " + state.drawing(now));
        state.charge(stats, 0, now);
        helper.assertTrue(state.progress() == 0, "Заряд пошёл до конца вскидывания");

        state.crouch(stats, true);
        helper.assertTrue(!state.deployed(), "Сошки без вершины");
        open(player, Segment.RAIL_STABILIZER, 3, 1, true);
        stats = RailStats.of(player);
        state.crouch(stats, true);
        helper.assertTrue(state.deployed() && charge(player, stats, now + 100) == 1, "На сошках заряд не мгновенный");
        Zombie[] row = {zombie(helper, 2), zombie(helper, 3), zombie(helper, 4)};
        aim(player, row[0], true);
        bolts(player, Molten.IRON, 2);
        RailGunItem.fire(helper.getLevel(), player, gun(player));
        helper.assertTrue(lost(row[2]) > 0, "Сошки не добавили цель");
        player.setPos(player.getX() + 0.5, player.getY(), player.getZ());
        state.observe(player, stats, 0, now + 1);
        helper.assertTrue(!state.deployed() && state.moving(), "Сдвинулся, а сошки стоят");
        helper.succeed();
    }

    // ---- прицел ----

    @GameTest(template = "empty")
    public static void railScopeWeakSpotScanAndMark(GameTestHelper helper) {
        Player player = player(helper);
        Zombie zombie = zombie(helper, 3);
        bolts(player, Molten.IRON, 4);
        ItemStack gun = gun(player);
        open(player, Segment.RAIL_SCOPE, 2, 3, true);
        aim(player, zombie, true);
        RailRay ray = RailRay.trace(helper.getLevel(), player, player.getLookAngle(), RailStats.of(player).range());
        helper.assertTrue(ray.hits().contains(zombie) && ray.block(), "Линия выстрела не видит цель или стену");
        RailGunItem.fire(helper.getLevel(), player, gun);
        double head = 16 * (1 + RailConfig.WEAK_LENS.get() * (1 + RailConfig.APEX_BONUS.get()));
        helper.assertTrue(near(lost(zombie), head), "Урон в голову " + lost(zombie) + " вместо " + head);
        helper.assertTrue(RailEvents.marked(zombie, player), "«Метка» не встала");
        zombie.setHealth(200);
        zombie.invulnerableTime = 0;
        zombie.hurt(helper.getLevel().damageSources().playerAttack(player), 10);
        helper.assertTrue(near(lost(zombie), 10 * (1 + RailConfig.MARK_DAMAGE.get())), "Урон по помеченному " + lost(zombie));
        zombie.removeAllEffects();
        RailGunItem.scan(helper.getLevel(), player, RailStats.of(player));
        helper.assertTrue(zombie.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING), "«Сканер» не подсветил цель");
        helper.succeed();
    }

    // ---- события, тексты, файлы ----

    @GameTest(template = "empty")
    public static void railApexEventNamesArtifact(GameTestHelper helper) {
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
            AdeptEvents.post(new ArtifactEvent.StepUnlocked(player, Segment.RAIL_SCOPE.apexKey(), 1));
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
        helper.assertTrue(got.size() == 1 && got.getFirst().getArtifact().equals("rail") && got.getFirst().getSegment().equals("scope")
                && got.getFirst().isFirstOfArtifact(), "Событие вершины рельсы: " + got.size());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void railEveryNodeHasDescription(GameTestHelper helper) {
        for (Segment s : GaussLook.RAIL) {
            for (int step = 1; step <= 3; step++) {
                check(helper, s.key(0), step);
                check(helper, s.key(1), step);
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

    /** Все части модели и анимации, на которые рассчитывает код, есть в файлах GeckoLib. */
    @GameTest(template = "empty")
    public static void railModelAndAnimationsMatchCode(GameTestHelper helper) {
        var animations = json(helper, "/assets/adept_core/animations/item/rail_gun.animation.json").getAsJsonObject("animations");
        for (String name : RailAnimController.ALL) {
            helper.assertTrue(animations.has(name), "Нет анимации " + name);
        }
        List<String> bones = new ArrayList<>();
        json(helper, "/assets/adept_core/geo/item/rail_gun.geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject()
                .getAsJsonArray("bones").forEach(b -> bones.add(b.getAsJsonObject().get("name").getAsString()));
        for (Segment s : GaussLook.RAIL) {
            for (String part : new String[]{"base0", "base1", "base2", "base3", "add1", "add2", "add3", "apex"}) {
                helper.assertTrue(bones.stream().anyMatch(b -> b.startsWith(s.id() + "_" + part)), "Нет кости " + s.id() + "_" + part);
            }
        }
        helper.assertTrue(RailAnimController.hold < 0, "Остановка анимаций включена вне автотеста");
        helper.succeed();
    }

    private static com.google.gson.JsonObject json(GameTestHelper helper, String path) {
        try (java.io.InputStream in = AdeptCore.class.getResourceAsStream(path)) {
            helper.assertTrue(in != null, "Нет файла " + path);
            return com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Файл не читается: " + path, e);
        }
    }
}
