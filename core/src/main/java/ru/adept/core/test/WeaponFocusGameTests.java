package ru.adept.core.test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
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
import ru.adept.core.api.event.FocusEvent;
import ru.adept.core.api.event.ResonanceEvent;
import ru.adept.core.artifact.BladeFoci;
import ru.adept.core.artifact.BladeStats;
import ru.adept.core.artifact.EnergyBladeItem;
import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.artifact.StepTexts;
import ru.adept.core.config.WeaponFocusConfig;
import ru.adept.core.data.ArtifactProgress;
import ru.adept.core.focus.FocusCrystal;
import ru.adept.core.focus.FocusCut;
import ru.adept.core.focus.FocusItem;
import ru.adept.core.focus.Resonance;
import ru.adept.core.focus.WeaponFocuses;
import ru.adept.core.registry.ModItems;
import ru.adept.core.registry.ModRegistries;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Автотесты среза 4, часть 3: гнёзда фокусов клинка, фокусы оружия и резонансы. */
@GameTestHolder(AdeptCore.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WeaponFocusGameTests {
    private WeaponFocusGameTests() {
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

    private static ItemStack focus(FocusCut cut) {
        return FocusItem.create(cut, FocusCrystal.byId(FocusCrystal.QUARTZ).orElseThrow());
    }

    /** Полный клинок в руке с фокусами из кварца в первой цепочке. */
    private static ItemStack blade(Player player, FocusCut... cuts) {
        ItemStack blade = new ItemStack(ModItems.ENERGY_BLADE.get());
        EnergyBladeItem.setLook(blade, BladeStats.of(player).look());
        EnergyBladeItem.fill(blade);
        CompoundTag tag = EnergyBladeItem.data(blade);
        List<ItemStack> foci = new ArrayList<>();
        for (FocusCut cut : cuts) {
            foci.add(focus(cut));
        }
        BladeFoci.put(tag, 0, foci);
        blade.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        player.setItemInHand(InteractionHand.MAIN_HAND, blade);
        return blade;
    }

    private static void hit(Player player, LivingEntity target, float damage) {
        target.invulnerableTime = 0;
        target.hurt(target.damageSources().playerAttack(player), damage);
    }

    private static Zombie zombie(GameTestHelper helper, int x, int z) {
        return helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new BlockPos(x, 2, z));
    }

    @GameTest(template = "empty")
    public static void resonancesMatchAnyOrderAndTriplesAbsorbPairs(GameTestHelper helper) {
        for (Resonance r : Resonance.values()) {
            helper.assertTrue(Resonance.of(r.cuts()).contains(r), "Резонанс " + r + " не находится");
        }
        List<Resonance> slaughter = Resonance.of(EnumSet.of(FocusCut.PULL, FocusCut.FEAR, FocusCut.EXECUTE));
        helper.assertTrue(slaughter.equals(List.of(Resonance.SLAUGHTER)), "«Бойня» не вобрала «Кару»: " + slaughter);
        List<Resonance> two = Resonance.of(EnumSet.of(FocusCut.MARK, FocusCut.EXECUTE, FocusCut.STEAL));
        helper.assertTrue(two.contains(Resonance.VERDICT) && two.contains(Resonance.FEAST) && two.size() == 2, "Два двойных резонанса: " + two);
        helper.assertTrue(Resonance.of(EnumSet.of(FocusCut.MARK)).isEmpty(), "Резонанс из одного фокуса");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bladeSocketsFollowStepsAndPostEvents(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack blade = blade(player);
        AtomicInteger installed = new AtomicInteger();
        List<ResonanceEvent> resonances = new ArrayList<>();
        Object listener = new Object() {
            @SubscribeEvent
            public void focus(FocusEvent.Installed e) {
                if (e.getPlayer() == player && e.isFirst()) {
                    installed.incrementAndGet();
                }
            }

            @SubscribeEvent
            public void resonance(ResonanceEvent e) {
                if (e.getPlayer() == player) {
                    resonances.add(e);
                }
            }
        };
        NeoForge.EVENT_BUS.register(listener);
        try {
            helper.assertTrue(!BladeFoci.install(player, blade, focus(FocusCut.FLASH)), "Фокус брони встал в клинок");
            helper.assertTrue(BladeFoci.install(player, blade, focus(FocusCut.MARK)), "Первый фокус не встал");
            helper.assertTrue(!BladeFoci.install(player, blade, focus(FocusCut.MARK)), "Две одинаковые огранки в цепочке");
            BladeFoci.install(player, blade, focus(FocusCut.STEAL));
            helper.assertTrue(BladeFoci.foci(EnergyBladeItem.data(blade), 0).size() == 1
                    && player.getInventory().countItem(ModItems.FOCUS.get()) == 1, "Без «Слотов» новый фокус должен вытеснить старый");
            open(player, Segment.BLADE_FOCUS, 1, 0, false);
            BladeFoci.install(player, blade, focus(FocusCut.EXECUTE));
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
        helper.assertTrue(installed.get() == 1, "Событие первого фокуса: " + installed.get());
        helper.assertTrue(resonances.size() == 1 && resonances.get(0).isFirst() && resonances.get(0).getResonance().equals("feast"), "Событие резонанса: " + resonances.size());
        helper.assertTrue(!BladeFoci.switchChain(player, blade, 0), "Вторая цепочка без «Слотов» III");
        open(player, Segment.BLADE_FOCUS, 3, 0, false);
        helper.assertTrue(BladeFoci.switchChain(player, blade, 0) && BladeFoci.foci(EnergyBladeItem.data(blade), 1).isEmpty()
                && BladeFoci.foci(EnergyBladeItem.data(blade), 0).size() == 2, "Переключение цепочки");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tableInstallsAndRemovesFoci(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack blade = blade(player);
        player.getInventory().setItem(20, focus(FocusCut.STUN));
        var menu = new ru.adept.core.table.ArtifactTableMenu(0, player.getInventory());
        menu.clickMenuButton(player, ru.adept.core.table.ArtifactTableMenu.BTN_BLADE_FOCUS_PUT + 20);
        helper.assertTrue(BladeFoci.foci(EnergyBladeItem.data(blade), 0).size() == 1 && player.getInventory().getItem(20).isEmpty(), "Стол не поставил фокус");
        menu.clickMenuButton(player, ru.adept.core.table.ArtifactTableMenu.BTN_BLADE_FOCUS_REMOVE + 1);
        helper.assertTrue(BladeFoci.foci(EnergyBladeItem.data(blade), 0).size() == 1, "Снят фокус из пустого гнезда");
        menu.clickMenuButton(player, ru.adept.core.table.ArtifactTableMenu.BTN_BLADE_FOCUS_REMOVE);
        helper.assertTrue(BladeFoci.foci(EnergyBladeItem.data(blade), 0).isEmpty()
                && player.getInventory().countItem(ModItems.FOCUS.get()) == 1, "Стол не снял фокус");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void focusSpendsManaWearsAndMarks(GameTestHelper helper) {
        Player player = player(helper);
        ItemStack blade = blade(player, FocusCut.MARK, FocusCut.STEAL);
        Zombie zombie = zombie(helper, 1, 2);
        player.setHealth(5);
        int mana = EnergyBladeItem.mana(blade);
        hit(player, zombie, 6);
        helper.assertTrue(EnergyBladeItem.mana(blade) == mana - 2 * WeaponFocusConfig.MANA.get(), "Мана за два фокуса: " + EnergyBladeItem.mana(blade));
        helper.assertTrue(WeaponFocuses.marked(zombie) && player.getHealth() > 5, "Метка или похищение не сработали");
        ItemStack first = BladeFoci.foci(EnergyBladeItem.data(blade), 0).get(0);
        helper.assertTrue(FocusItem.durability(first) == FocusItem.max(first) - 1, "Фокус не изнашивается");
        open(player, Segment.BLADE_CONTOUR, 0, 0, true);
        EnergyBladeItem.setLook(blade, BladeStats.of(player).look());
        EnergyBladeItem.fill(blade);
        hit(player, zombie, 1);
        first = BladeFoci.foci(EnergyBladeItem.data(blade), 0).get(0);
        helper.assertTrue(FocusItem.durability(first) == FocusItem.max(first) - 1, "«Запас прочности» не бережёт фокус");
        EnergyBladeItem.setMana(blade, 0);
        zombie.getPersistentData().remove("adept_mark_until");
        hit(player, zombie, 1);
        helper.assertTrue(!WeaponFocuses.marked(zombie), "Фокус сработал без маны");
        zombie.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void executionFinishesOnceAndFeasts(GameTestHelper helper) {
        Player player = player(helper);
        blade(player, FocusCut.STEAL, FocusCut.EXECUTE);
        Zombie weak = zombie(helper, 1, 2);
        Zombie healthy = zombie(helper, 3, 3);
        weak.setHealth(3);
        player.setHealth(4);
        AtomicInteger deaths = new AtomicInteger();
        Object listener = new Object() {
            @SubscribeEvent
            public void death(net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) {
                if (e.getEntity() == weak) {
                    deaths.incrementAndGet();
                }
            }
        };
        NeoForge.EVENT_BUS.register(listener);
        hit(player, weak, 1);
        hit(player, healthy, 1);
        helper.runAfterDelay(5, () -> {
            NeoForge.EVENT_BUS.unregister(listener);
            helper.assertTrue(!weak.isAlive() && deaths.get() == 1, "Казнь: смертей " + deaths.get());
            helper.assertTrue(healthy.isAlive(), "Казнь добила здоровую цель");
            helper.assertTrue(player.getHealth() >= 4 + WeaponFocusConfig.FEAST_HEAL.get(), "«Пир» не вылечил: " + player.getHealth());
            healthy.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void stunHasCooldownAndSpillReachesNeighbours(GameTestHelper helper) {
        Player player = player(helper);
        open(player, Segment.BLADE_FOCUS, 0, 0, true);
        blade(player, FocusCut.STUN);
        Zombie target = zombie(helper, 1, 2);
        Zombie near = zombie(helper, 2, 3);
        LivingEntity cow = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(1, 2, 3));
        hit(player, target, 1);
        helper.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && !near.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Оглушение цели с первого удара");
        target.removeAllEffects();
        hit(player, target, 1);
        helper.assertTrue(!target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Оглушение без перезарядки");
        helper.assertTrue(near.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "«Перехлёст» не дошёл до соседа");
        helper.assertTrue(!cow.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "«Перехлёст» задел мирного моба");
        cow.discard();
        target.discard();
        near.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void fociAndResonancesHaveTexts(GameTestHelper helper) {
        for (int step = 1; step <= 3; step++) {
            helper.assertTrue(StepTexts.find(Segment.BLADE_FOCUS.key(0), step).isPresent() && StepTexts.find(Segment.BLADE_FOCUS.key(1), step).isPresent(), "Гнездо фокуса, ступень " + step);
        }
        helper.assertTrue(StepTexts.find(Segment.BLADE_FOCUS.apexKey(), 1).isPresent() && StepTexts.find(Segment.BLADE_CONTOUR.apexKey(), 1).isPresent(), "Описания вершин");
        for (Resonance r : Resonance.values()) {
            String key = "adept_core.resonance." + r.id() + ".desc";
            String desc = net.minecraft.network.chat.Component.translatable(key, r.descArgs()).getString();
            helper.assertTrue(!desc.equals(key) && !desc.contains("$s"), "Описание резонанса " + r.id() + ": " + desc);
        }
        for (FocusCut cut : FocusCut.values()) {
            String text = net.minecraft.network.chat.Component.translatable("adept_core.focus.effect." + cut.id(), FocusItem.effectArgs(cut, 1.0)).getString();
            helper.assertTrue(!text.startsWith("adept_core.") && !text.contains("$s"), "Описание огранки " + cut.id() + ": " + text);
        }
        helper.succeed();
    }
}
