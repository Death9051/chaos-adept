package ru.adept.core.test;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ru.adept.core.AdeptCore;
import ru.adept.core.artifact.GaussGunItem;
import ru.adept.core.artifact.GaussLook;
import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.component.ComponentFamily;
import ru.adept.core.component.ComponentItem;
import ru.adept.core.data.ArtifactProgress;
import ru.adept.core.registry.ModItems;
import ru.adept.core.registry.ModRegistries;
import ru.adept.core.table.CostList;
import ru.adept.core.table.GaussUpgrades;
import ru.adept.core.table.GaussUpgrades.Node;
import ru.adept.core.table.TableActions;

/** Автотесты прокачки гаусс-пушки по сегментам: облик из прогресса, видимость костей, порядок ступеней, цена, вершина. */
@GameTestHolder(AdeptCore.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GaussUpgradeGameTests {
    private GaussUpgradeGameTests() {
    }

    @GameTest(template = "empty")
    public static void gaussLookFollowsProgressAndHidesBones(GameTestHelper helper) {
        ArtifactProgress p = ArtifactProgress.EMPTY
                .withStep(Segment.BARREL.key(0), 3)
                .withStep(Segment.BARREL.key(1), 1)
                .withStep(Segment.BARREL.apexKey(), 1)
                .withStep(Segment.SCOPE.key(1), 2);
        int look = GaussLook.pack(p);
        helper.assertTrue(GaussLook.base(look, Segment.BARREL) == 3 && GaussLook.add(look, Segment.BARREL) == 1
                && GaussLook.apex(look, Segment.BARREL), "Облик ствола не совпал с прогрессом");
        helper.assertTrue(GaussLook.base(look, Segment.SCOPE) == 0 && GaussLook.add(look, Segment.SCOPE) == 2
                && !GaussLook.apex(look, Segment.SCOPE), "Облик прицела не совпал с прогрессом");
        helper.assertTrue(GaussLook.visible(look, "frame") && GaussLook.visible(look, "barrel"), "Рама и кость сегмента видны всегда");
        helper.assertTrue(GaussLook.visible(look, "barrel_base3") && !GaussLook.visible(look, "barrel_base0"), "Основа ствола: виден один вариант");
        helper.assertTrue(GaussLook.visible(look, "barrel_add1") && !GaussLook.visible(look, "barrel_add2"), "Детали ствола: до текущей ступени");
        helper.assertTrue(GaussLook.visible(look, "barrel_apex") && !GaussLook.visible(look, "coils_apex"), "Вершина видна только открытая");
        helper.assertTrue(GaussLook.visible(look, "coils_base0") && !GaussLook.visible(look, "coils_add1"), "Нетронутый сегмент — прототип без деталей");
        helper.assertTrue(GaussLook.visible(look, "scope_add2") && !GaussLook.visible(look, "scope_add3"), "Детали прицела");
        helper.assertTrue(GaussLook.uniform(3, 3, true) == GaussLook.pack(full()), "Полная прокачка и uniform(3,3,да) расходятся");
        ItemStack gun = new ItemStack(ModItems.GAUSS_GUN.get());
        GaussGunItem.setCharge(gun, 100);
        GaussGunItem.setLook(gun, look);
        helper.assertTrue(GaussGunItem.look(gun) == look && GaussGunItem.charge(gun) == 100, "Облик в данных предмета");
        helper.succeed();
    }

    private static ArtifactProgress full() {
        ArtifactProgress p = ArtifactProgress.EMPTY;
        for (Segment s : GaussLook.SEGMENTS) {
            p = p.withStep(s.key(0), 3).withStep(s.key(1), 3).withStep(s.apexKey(), 1);
        }
        return p;
    }

    @GameTest(template = "empty")
    public static void gaussButtonsCoverAllNodes(GameTestHelper helper) {
        int count = GaussLook.TREES.length * GaussUpgrades.PER_ARTIFACT;
        for (int id = GaussUpgrades.BTN_FIRST; id < GaussUpgrades.BTN_FIRST + count; id++) {
            helper.assertTrue(GaussUpgrades.isButton(id) && GaussUpgrades.node(id).button() == id, "Кнопка " + id + " не возвращается в себя");
            helper.assertTrue(!GaussUpgrades.cost(GaussUpgrades.node(id)).items().isEmpty(), "У узла " + id + " пустая цена");
        }
        helper.assertTrue(!GaussUpgrades.isButton(GaussUpgrades.BTN_FIRST - 1) && !GaussUpgrades.isButton(GaussUpgrades.BTN_FIRST + count),
                "Границы кнопок");
        helper.assertTrue(new Node(Segment.BARREL, 1, 1).key().equals(TableActions.GAUSS_TEMPO), "Ключ «Темпа» разошёлся со старым");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gaussStepsGoInOrderAndCostComponents(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Node first = new Node(Segment.COILS, 0, 1);
        Node second = new Node(Segment.COILS, 0, 2);
        helper.assertTrue(GaussUpgrades.unlock(player, first) == TableActions.Result.NOT_CHOSEN, "Ступень без собранной пушки");
        player.setData(ModRegistries.ARTIFACT_PROGRESS, TableActions.progress(player).withStep(TableActions.GAUSS_BUILT, 1));
        helper.assertTrue(GaussUpgrades.unlock(player, second) == TableActions.Result.NOT_AVAILABLE, "Ступень II раньше I");
        helper.assertTrue(GaussUpgrades.unlock(player, first) == TableActions.Result.NOT_ENOUGH, "Ступень без компонентов");
        CostList cost = GaussUpgrades.cost(first);
        int total = 0;
        for (ItemStack stack : cost.items()) {
            total += stack.getCount();
            player.getInventory().add(stack.copy());
        }
        helper.assertTrue(total == 4, "Ступень I стоит " + total + " компонентов вместо 4");
        helper.assertTrue(GaussUpgrades.unlock(player, first) == TableActions.Result.OK, "Ступень I с компонентами");
        helper.assertTrue(TableActions.progress(player).step(Segment.COILS.key(0)) == 1, "Ступень не записана");
        helper.assertTrue(player.getInventory().isEmpty(), "Компоненты не списаны");
        helper.assertTrue(GaussUpgrades.unlock(player, first) == TableActions.Result.ALREADY_DONE, "Ступень открыта дважды");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gaussApexNeedsOneFullPath(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Node apex = GaussUpgrades.apex(Segment.SCOPE);
        player.setData(ModRegistries.ARTIFACT_PROGRESS, TableActions.progress(player)
                .withStep(TableActions.GAUSS_BUILT, 1).withStep(Segment.SCOPE.key(0), 2).withStep(Segment.SCOPE.key(1), 2));
        helper.assertTrue(GaussUpgrades.unlock(player, apex) == TableActions.Result.NOT_AVAILABLE, "Вершина без закрытого пути");
        player.setData(ModRegistries.ARTIFACT_PROGRESS, TableActions.progress(player).withStep(Segment.SCOPE.key(1), 3));
        boolean cluster = false;
        for (ItemStack stack : GaussUpgrades.cost(apex).items()) {
            cluster |= stack.is(ModItems.cluster(3));
            player.getInventory().add(stack.copy());
        }
        helper.assertTrue(cluster, "В цене вершины нет сгустка узла");
        helper.assertTrue(GaussUpgrades.unlock(player, apex) == TableActions.Result.OK, "Вершина с закрытым путём деталей");
        helper.assertTrue(GaussLook.apex(GaussLook.pack(TableActions.progress(player)), Segment.SCOPE), "Вершина не попала в облик");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bladeAndHeavyLooksFollowProgress(GameTestHelper helper) {
        ArtifactProgress p = ArtifactProgress.EMPTY
                .withStep(Segment.BLADE_EMITTER.key(0), 2)
                .withStep(Segment.BLADE_EMITTER.key(1), 1)
                .withStep(Segment.HEAVY_ARMS.key(0), 1)
                .withStep(Segment.HEAVY_ARMS.apexKey(), 1);
        int blade = GaussLook.pack(GaussLook.BLADE, p);
        int heavy = GaussLook.pack(GaussLook.HEAVY, p);
        helper.assertTrue(GaussLook.pack(p) == 0, "Прогресс клинка и брони не должен менять облик гаусса");
        helper.assertTrue(GaussLook.visible(GaussLook.BLADE, blade, "emitter_base2")
                && GaussLook.visible(GaussLook.BLADE, blade, "emitter_base2_field")
                && !GaussLook.visible(GaussLook.BLADE, blade, "emitter_base0_field"), "Поле лезвия видно вместе со своей основой");
        helper.assertTrue(GaussLook.visible(GaussLook.BLADE, blade, "emitter_add1")
                && !GaussLook.visible(GaussLook.BLADE, blade, "emitter_add2"), "Детали эмиттера");
        helper.assertTrue(GaussLook.visible(GaussLook.BLADE, blade, "frame") && GaussLook.visible(GaussLook.BLADE, blade, "drive_base0"),
                "Рама и нетронутый сегмент клинка");
        helper.assertTrue(GaussLook.visible(GaussLook.HEAVY, heavy, "arms_base1_l") && GaussLook.visible(GaussLook.HEAVY, heavy, "arms_base1_r")
                && !GaussLook.visible(GaussLook.HEAVY, heavy, "arms_base0_l"), "Основа рук брони на обеих руках");
        helper.assertTrue(GaussLook.visible(GaussLook.HEAVY, heavy, "arms_apex_r") && !GaussLook.visible(GaussLook.HEAVY, heavy, "legs_apex_l"),
                "Вершина рук брони");
        helper.assertTrue(GaussLook.visible(GaussLook.HEAVY, heavy, "armorHead") && GaussLook.visible(GaussLook.HEAVY, heavy, "helmet_base0"),
                "Кости частей тела и прототип шлема");
        helper.assertTrue(Segment.BLADE_EMITTER.key(1).equals(TableActions.BLADE_EDGE), "Ключ «Кромки» разошёлся со старым");
        helper.assertTrue(Segment.HEAVY_CHEST.key(0).equals(TableActions.HEAVY_BASTION), "Ключ «Бастиона» разошёлся со старым");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bladeStepNeedsBuiltBladeAndPaysComponents(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Node first = new Node(Segment.BLADE_DRIVE, 0, 1);
        helper.assertTrue(GaussUpgrades.node(first.button()).equals(first), "Кнопка узла клинка не возвращается в узел");
        player.setData(ModRegistries.ARTIFACT_PROGRESS, TableActions.progress(player).withStep(TableActions.GAUSS_BUILT, 1));
        helper.assertTrue(GaussUpgrades.unlock(player, first) == TableActions.Result.NOT_CHOSEN, "Ступень клинка без собранного клинка");
        player.setData(ModRegistries.ARTIFACT_PROGRESS, TableActions.progress(player).withStep(TableActions.BLADE_BUILT, 1));
        for (ItemStack stack : GaussUpgrades.cost(first).items()) {
            player.getInventory().add(stack.copy());
        }
        helper.assertTrue(GaussUpgrades.unlock(player, first) == TableActions.Result.OK, "Ступень клинка с компонентами");
        helper.assertTrue(TableActions.progress(player).step(Segment.BLADE_DRIVE.key(0)) == 1, "Ступень клинка не записана");
        helper.assertTrue(player.getInventory().isEmpty(), "Компоненты не списаны");
        helper.succeed();
    }

    /** Количество предметов компонента в цене узла. */
    private static int inCost(Node node, ComponentFamily family, int rank) {
        int count = 0;
        for (ItemStack stack : GaussUpgrades.cost(node).items()) {
            if (stack.getItem() instanceof ComponentItem item && item.family() == family && item.rank() == rank) {
                count += stack.getCount();
            }
        }
        return count;
    }

    @GameTest(template = "empty")
    public static void heavyArmorCostsArmorPanels(GameTestHelper helper) {
        Node helmet = new Node(Segment.HEAVY_HELMET, 0, 1);
        helper.assertTrue(inCost(helmet, ComponentFamily.ARMOR_PANEL, 1) == 3 && inCost(helmet, ComponentFamily.SENSOR, 1) == 1,
                "Шлем I: ожидалось 3 бронепанели и 1 датчик");
        Node chest = new Node(Segment.HEAVY_CHEST, 0, 3);
        helper.assertTrue(inCost(chest, ComponentFamily.ARMOR_PANEL, 3) == 6 && inCost(chest, ComponentFamily.FRAME, 3) == 2,
                "Нагрудник III: ожидалось 6 бронепанелей и 2 рамы");
        Node arms = new Node(Segment.HEAVY_ARMS, 1, 3);
        helper.assertTrue(inCost(arms, ComponentFamily.ARMOR_PANEL, 3) == 6 && inCost(arms, ComponentFamily.ACTUATOR, 3) == 2,
                "Руки III: ожидалось 6 бронепанелей и 2 шестерни");
        Node apex = GaussUpgrades.apex(Segment.HEAVY_CHEST);
        helper.assertTrue(inCost(apex, ComponentFamily.ARMOR_PANEL, 3) == inCost(apex, ComponentFamily.FRAME, 3)
                && inCost(apex, ComponentFamily.ARMOR_PANEL, 3) > 0, "Вершина нагрудника: бронепанели и рамы поровну");
        for (int path = 0; path < 2; path++) {
            for (int step = 1; step <= 3; step++) {
                helper.assertTrue(inCost(new Node(Segment.HEAVY_HELMET, path, step), ComponentFamily.FRAME, step) == 0
                        && inCost(new Node(Segment.HEAVY_ARMS, path, step), ComponentFamily.FRAME, step) == 0,
                        "В цене шлема или рук осталась рама вместо бронепанели");
            }
        }

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setData(ModRegistries.ARTIFACT_PROGRESS, TableActions.progress(player).withStep(TableActions.HEAVY_BUILT, 1));
        helper.assertTrue(GaussUpgrades.unlock(player, helmet) == TableActions.Result.NOT_ENOUGH, "Шлем I без компонентов");
        for (ItemStack stack : GaussUpgrades.cost(helmet).items()) {
            player.getInventory().add(stack.copy());
        }
        helper.assertTrue(GaussUpgrades.unlock(player, helmet) == TableActions.Result.OK, "Шлем I с бронепанелями");
        helper.assertTrue(player.getInventory().isEmpty(), "Бронепанели не списаны");
        helper.succeed();
    }
}
