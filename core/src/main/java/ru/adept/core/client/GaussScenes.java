package ru.adept.core.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import ru.adept.core.artifact.BladeAnimController;
import ru.adept.core.artifact.EnergyBladeItem;
import ru.adept.core.artifact.GaussLook;
import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.artifact.RailAnimController;
import ru.adept.core.table.GaussUpgrades;

import java.util.Locale;

/**
 * Сцены гаусс-пушки, рельсы, энергоклинка и тяжёлой брони для клиентского автотеста ({@link ClientSmokeTest}): модель в трёх состояниях прокачки,
 * вид от первого и третьего лица со шкалами на экране игрока, экран прокачки на столе.
 * Своя площадка в стороне от остальных сцен, тёмная стена позади — чтобы модель читалась на снимке.
 */
final class GaussScenes {
    /** Частичная прокачка: ствол в финале с одной деталью и вершиной, катушки и прицел в переходе, остальное — прототип. */
    static final int PARTIAL = GaussLook.with(GaussLook.with(GaussLook.with(GaussLook.with(0,
            Segment.BARREL, 3, 1, true), Segment.COILS, 1, 3, false), Segment.SCOPE, 2, 2, false), Segment.MAGAZINE, 1, 0, false);
    static final int FINAL = GaussLook.uniform(3, 3, true);
    /** Рельса в середине прокачки: ствол и сошки в финале, остальное в переходе. */
    static final int RAIL_PARTIAL = GaussLook.with(GaussLook.with(GaussLook.with(GaussLook.with(0,
            Segment.RAIL_BARREL, 3, 1, true), Segment.RAIL_CAPACITOR, 1, 3, false), Segment.RAIL_STABILIZER, 2, 0, true), Segment.RAIL_SCOPE, 2, 2, false);
    /** Почти всё открыто, вершины прицела нет: на экране стола она доступна. */
    static final int ALMOST = GaussLook.with(FINAL, Segment.SCOPE, 3, 2, false);

    private static final String[] ARMOR = {"heavy_helmet", "heavy_chestplate", "heavy_leggings"};
    private static final String[] ARMOR_SLOTS = {"armor.head", "armor.chest", "armor.legs"};

    private static final String[] ARTIFACTS = {"key", "resonator", "accumulator", "soul_cauldron", "camp"};
    private static final String HAND = "artifact_hand_";

    private GaussScenes() {
    }

    /** Площадка: пол, тёмная стена позади модели. Координаты сцен в {@link ClientSmokeTest} — относительно той же точки. */
    static void build(MinecraftServer server, BlockPos o) {
        int x = o.getX();
        int y = o.getY();
        int z = o.getZ();
        run(server, "fill " + (x + 16) + " " + (y - 1) + " " + (z - 1) + " " + (x + 29) + " " + (y - 1) + " " + (z + 9) + " minecraft:smooth_stone");
        run(server, "fill " + (x + 16) + " " + y + " " + (z - 1) + " " + (x + 29) + " " + (y + 7) + " " + (z + 9) + " minecraft:air");
        run(server, "fill " + (x + 16) + " " + y + " " + (z + 9) + " " + (x + 29) + " " + (y + 7) + " " + (z + 9) + " minecraft:black_concrete");
    }

    /** Подготовка сцены; вызывается в её первый тик. */
    static void start(Minecraft mc, String scene, BlockPos o) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (scene.startsWith(ANIM)) {
            startAnimation(mc, server, scene, o);
            return;
        }
        if (scene.startsWith("artifact_")) {
            startArtifacts(mc, server, scene, o);
            return;
        }
        switch (scene) {
            case "gauss_proto" -> show(server, o, "gauss_gun", 0, 0.8, 110, 1.8);
            case "gauss_partial" -> show(server, o, "gauss_gun", PARTIAL, 0.8, 110, 1.8);
            case "gauss_final" -> show(server, o, "gauss_gun", FINAL, 0.8, 110, 1.8);
            case "rail_proto" -> show(server, o, "rail_gun", 0, 0.7, 110, 1.6);
            case "rail_partial" -> show(server, o, "rail_gun", RAIL_PARTIAL, 0.7, 110, 1.6);
            case "rail_final" -> show(server, o, "rail_gun", FINAL, 0.7, 110, 1.6);
            case "rail_third", "rail_bipod" -> {
                holdRail(mc, server);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            case "rail_charge", "rail_shot" -> {
                holdRail(mc, server);
                // Мишени в ряд на линии выстрела: видно рамки «Сканера», а после выстрела — «Ионный след».
                for (int i = 0; i < 2; i++) {
                    run(server, String.format(Locale.ROOT, "summon minecraft:cow %.1f %.1f %.1f {NoAI:1b,Silent:1b,Tags:[\"gauss_show\"],Health:1000f,"
                            + "attributes:[{id:\"minecraft:generic.max_health\",base:1000}]}", o.getX() + 22.5 + i * 0.4, (double) o.getY(), o.getZ() + 5.5 + i * 1.5));
                }
            }
            case "rail_table" -> {
                run(server, "gamemode survival @p");
                run(server, "give @p adept_core:coil_2_tech 2");
                run(server, "give @p adept_core:frame_2 3");
                mc.setScreen(new GaussUpgradeScreen(GaussUpgradeScreen.Subject.RAIL, null, () -> RAIL_PARTIAL, id -> {
                }).select(Segment.RAIL_BARREL, 1, 2).tryOn());
            }
            case "rail_table_whole" -> mc.setScreen(new GaussUpgradeScreen(GaussUpgradeScreen.Subject.RAIL, null, () -> FINAL, id -> {
            }));
            case "blade_proto" -> show(server, o, "energy_blade", 0, 0.65, 200, 0.3);
            case "blade_final" -> show(server, o, "energy_blade", FINAL, 0.65, 200, 0.3);
            case "blade_foci" -> showBladeFoci(server, o);
            case "blade_crystals" -> showBladeCrystals(server, o);
            case "armor_proto" -> show(server, o, "heavy_armor_display", 0, 1.1, 205, 0.1);
            case "armor_partial" -> show(server, o, "heavy_armor_display", PARTIAL, 1.1, 205, 0.1);
            case "armor_final" -> show(server, o, "heavy_armor_display", FINAL, 1.1, 205, 0.1);
            case "armor_back" -> show(server, o, "heavy_armor_display", FINAL, 1.1, 25, 0.1);
            case "armor_worn" -> {
                run(server, "kill @e[tag=gauss_show]");
                run(server, "adept artifact heavy @p 3 3 1");
                // Клинок в руке — тоже финал: видно то же лезвие, что на витрине.
                run(server, "adept artifact blade @p 3 3 1");
                run(server, "item replace entity @p armor.head with adept_core:heavy_helmet");
                run(server, "item replace entity @p armor.chest with adept_core:heavy_chestplate");
                run(server, "item replace entity @p armor.legs with adept_core:heavy_leggings");
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            // Части брони предметами: те же надеты на игроке — видно, что слот и игрок не мешают друг другу.
            case "armor_slots_proto", "armor_slots_final" -> {
                run(server, "clear @p");
                run(server, "gamemode survival @p");
                run(server, "adept artifact heavy @p " + (scene.endsWith("proto") ? "0 0 0" : "3 3 1"));
                for (int i = 0; i < ARMOR.length; i++) {
                    run(server, "item replace entity @p " + ARMOR_SLOTS[i] + " with adept_core:" + ARMOR[i]);
                    run(server, "item replace entity @p inventory." + (i + 9) + " with adept_core:" + ARMOR[i]);
                    run(server, "item replace entity @p hotbar." + (i + 3) + " with adept_core:" + ARMOR[i]);
                }
            }
            // Части брони в руке и на земле.
            case "armor_items_first", "armor_items_third" -> {
                run(server, "kill @e[tag=gauss_show]");
                run(server, "clear @p");
                run(server, "adept artifact heavy @p 3 3 1");
                boolean third = scene.endsWith("third");
                run(server, "item replace entity @p hotbar.0 with adept_core:" + (third ? "heavy_chestplate" : "heavy_helmet"));
                for (int i = 0; i < ARMOR.length; i++) {
                    run(server, String.format(Locale.ROOT, "summon minecraft:item %.1f %.1f %.1f {NoGravity:1b,PickupDelay:32767,Age:-32768,"
                                    + "Tags:[\"gauss_show\"],Item:{id:\"adept_core:%s\",count:1,components:{\"minecraft:custom_data\":{look:%d}}}}",
                            o.getX() + 23.5 - i, o.getY() + 0.9, o.getZ() + (third ? 1.5 : 4.5), ARMOR[i], FINAL));
                }
                if (mc.player != null) {
                    mc.player.getInventory().selected = 0;
                }
                mc.options.setCameraType(third ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
            }
            case "blade_table" -> {
                // Два фокуса в гнёздах (один треснул) и два в инвентаре — чтобы была видна полоса гнёзд.
                String focus = "{cut:\"%s\",crystal:\"%s\",durability:%d,max:200%s}";
                run(server, "item replace entity @p hotbar.0 with adept_core:energy_blade[minecraft:custom_data={charge:200,mana:80,foci0:["
                        + focus.formatted("mark", "emerald", 150, "") + "," + focus.formatted("execute", "diamond", 0, ",cracked:1b") + "]}]");
                run(server, "give @p adept_core:focus[minecraft:custom_data=" + focus.formatted("steal", "node", 200, "") + "]");
                run(server, "give @p adept_core:focus[minecraft:custom_data=" + focus.formatted("stun", "amethyst", 60, "") + "]");
                mc.setScreen(new GaussUpgradeScreen(GaussUpgradeScreen.Subject.BLADE, null, () -> PARTIAL, id -> {
                }).select(Segment.BLADE_DRIVE, 1, 3).tryOn());
            }
            case "armor_table" -> mc.setScreen(new GaussUpgradeScreen(GaussUpgradeScreen.Subject.HEAVY, null, () -> PARTIAL, id -> {
            }).select(Segment.HEAVY_CHEST, 0, 2).tryOn());
            case "armor_table_whole" -> mc.setScreen(new GaussUpgradeScreen(GaussUpgradeScreen.Subject.HEAVY, null, () -> FINAL, id -> {
            }));
            case "gauss_hand" -> {
                run(server, "kill @e[tag=gauss_show]");
                hold(mc, server, 2, 2, 0, 0.62);
            }
            case "gauss_third" -> {
                hold(mc, server, 3, 3, 1, 0.2);
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            }
            case "gauss_table" -> {
                // Выживание: видно, каких компонентов хватает, а каких нет.
                run(server, "gamemode survival @p");
                run(server, "give @p adept_core:coil_2_tech 2");
                run(server, "give @p adept_core:frame_2 3");
                run(server, "item replace entity @p hotbar.8 with adept_core:gauss_gun"
                        + "[minecraft:custom_data={charge:260,magazine:[\"iron\",\"iron\",\"steel\",\"steel\",\"iron\"]}]");
                mc.setScreen(new GaussUpgradeScreen(null, () -> PARTIAL, id -> {
                }).select(Segment.BARREL, 1, 2).tryOn());
            }
            // Выбор пары: обе карточки с превью, отмечена гаусс-пушка. Меню без сервера — выбор пуст, как в начале игры.
            case "pair_choice" -> mc.setScreen(new ArtifactTableScreen(
                    new ru.adept.core.table.ArtifactTableMenu(0, mc.player.getInventory()), mc.player.getInventory(),
                    net.minecraft.network.chat.Component.translatable("container.adept_core.artifact_table"))
                    .preselect(2, ru.adept.core.table.ArtifactTableMenu.BTN_CHOOSE_GAUSS));
            case "gauss_table_apex" -> {
                run(server, "give @p adept_core:lens_3_magic 1");
                run(server, "give @p adept_core:lens_3_tech 1");
                run(server, "give @p adept_core:sensor_3_magic 1");
                run(server, "give @p adept_core:sensor_3_tech 1");
                run(server, "give @p adept_core:node_cluster_3 1");
                mc.setScreen(new GaussUpgradeScreen(null, () -> ALMOST, id -> {
                }).select(Segment.SCOPE, GaussUpgrades.APEX, 1));
            }
            default -> {
            }
        }
    }

    // ---- действия клинка в середине движения ----

    private static final String ANIM = "anim_";
    /** Тик после начала сцены, на котором бьёт клинок: к нему он уже достан, а шкала атаки полна. */
    private static final int ANIM_AT = 24;

    /** Середина движения в тиках — те же {@code hold}, что в tools/models/BladeAnimations.java. */
    private static double middle(String anim) {
        return switch (anim) {
            case "swing1", "swing2" -> 2.4;
            case "finish" -> 4.0;
            case "wave" -> 5.2;
            case "dash" -> 2.8;
            default -> 10.0;
        };
    }

    private static String animation(String scene) {
        return scene.substring(ANIM.length(), scene.lastIndexOf('_'));
    }

    /** Одиночные артефакты: в слотах инвентаря, в руке от первого и третьего лица, на земле. */
    private static void startArtifacts(Minecraft mc, MinecraftServer server, String scene, BlockPos o) {
        run(server, "kill @e[tag=gauss_show]");
        run(server, "clear @p");
        if (mc.player != null) {
            mc.player.getInventory().selected = 0;
        }
        if (scene.equals("artifact_slots")) {
            run(server, "gamemode survival @p");
            for (int i = 0; i < ARTIFACTS.length; i++) {
                run(server, "item replace entity @p inventory." + (i + 9) + " with adept_core:" + ARTIFACTS[i]);
                run(server, "item replace entity @p hotbar." + (i + 2) + " with adept_core:" + ARTIFACTS[i]);
            }
            return;
        }
        boolean third = scene.equals("artifact_third");
        run(server, "item replace entity @p hotbar.0 with adept_core:" + (third ? "resonator" : scene.substring(HAND.length())));
        if (third) {
            run(server, "item replace entity @p weapon.offhand with adept_core:soul_cauldron");
        }
        for (int i = 0; i < ARTIFACTS.length; i++) {
            run(server, String.format(Locale.ROOT, "summon minecraft:item %.1f %.1f %.1f {NoGravity:1b,PickupDelay:32767,Age:-32768,"
                            + "Tags:[\"gauss_show\"],Item:{id:\"adept_core:%s\",count:1}}",
                    o.getX() + 24.5 - i, o.getY() + 0.9, o.getZ() + (third ? 1.5 : 4.5), ARTIFACTS[i]));
        }
        mc.options.setCameraType(third ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
    }

    private static void startAnimation(Minecraft mc, MinecraftServer server, String scene, BlockPos o) {
        run(server, "kill @e[tag=gauss_show]");
        // Без вершин у пятого удара нет волны — виден он сам.
        run(server, "adept artifact blade @p 3 3 " + ("finish".equals(animation(scene)) ? 0 : 1));
        run(server, "item replace entity @p hotbar.0 with adept_core:energy_blade");
        // Мишень за спиной: бить нужно по-настоящему, а в кадре она лишняя.
        run(server, String.format(Locale.ROOT, "summon minecraft:cow %.1f %.1f %.1f {NoAI:1b,Silent:1b,Tags:[\"gauss_show\"],Health:1000f,"
                + "attributes:[{id:\"minecraft:generic.max_health\",base:1000}]}", o.getX() + 22.5, (double) o.getY(), o.getZ() + 0.5));
        if (mc.player != null) {
            mc.player.getInventory().selected = 0;
        }
        mc.options.setCameraType(scene.endsWith("_third") ? CameraType.THIRD_PERSON_FRONT : CameraType.FIRST_PERSON);
    }

    /**
     * Каждый тик сцены. Действие запускается так же, как в игре: удар по мишени, рывок и перегрузка — правой кнопкой;
     * анимация доходит до середины и замирает, ванильный взмах руки держится на своей середине — видно, как они складываются.
     */
    static void tick(Minecraft mc, String scene, int ticks) {
        tickRail(mc, scene, ticks);
        // Инвентарь открывается, когда клиент уже знает о режиме выживания: иначе откроется окно творческого.
        if ((scene.startsWith("armor_slots") || scene.equals("artifact_slots")) && ticks == 15 && mc.player != null) {
            mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        }
        if (!scene.startsWith(ANIM) || mc.player == null || mc.getSingleplayerServer() == null) {
            return;
        }
        String anim = animation(scene);
        boolean hit = !"dash".equals(anim) && !"overload".equals(anim);
        if (ticks == ANIM_AT) {
            BladeAnimController.hold = middle(anim);
            MinecraftServer server = mc.getSingleplayerServer();
            server.execute(() -> act(server, anim));
        }
        if (ticks >= ANIM_AT && hit) {
            mc.player.swinging = true;
            mc.player.swingingArm = InteractionHand.MAIN_HAND;
            mc.player.swingTime = 2;
        }
    }

    private static void act(MinecraftServer server, String anim) {
        ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
        ItemStack blade = player.getMainHandItem();
        if ("dash".equals(anim) || "overload".equals(anim)) {
            player.setShiftKeyDown("overload".equals(anim));
            blade.use(player.level(), player, InteractionHand.MAIN_HAND);
            player.setShiftKeyDown(false);
            return;
        }
        // Какой по счёту удар серии: столько уже нанесено.
        CompoundTag tag = EnergyBladeItem.data(blade);
        tag.putInt("series", "swing1".equals(anim) ? 0 : "swing2".equals(anim) ? 1 : 4);
        tag.putLong("last_hit", player.level().getGameTime());
        blade.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        player.level().getEntitiesOfClass(Cow.class, player.getBoundingBox().inflate(6), c -> c.getTags().contains("gauss_show"))
                .stream().findFirst().ifPresent(player::attack);
    }

    /** Рельса работает как в игре: клавиши зажаты по-настоящему, поэтому видны заряд, линия выстрела, сошки и отдача. */
    private static void tickRail(Minecraft mc, String scene, int ticks) {
        switch (scene) {
            case "rail_charge" -> mc.options.keyUse.setDown(ticks > 5);
            case "rail_shot" -> {
                mc.options.keyUse.setDown(ticks > 5 && ticks < 32);
                if (ticks == 32) {
                    RailAnimController.hold = 1;
                }
            }
            case "rail_bipod" -> mc.options.keyShift.setDown(ticks > 5);
            default -> {
            }
        }
    }

    /** Уборка после сцены. */
    static void end(Minecraft mc, String scene) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (scene.startsWith(ANIM)) {
            BladeAnimController.hold = -1;
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            run(server, "kill @e[tag=gauss_show]");
            run(server, "item replace entity @p hotbar.0 with adept_core:energy_blade");
            return;
        }
        if (scene.startsWith("artifact_")) {
            mc.setScreen(null);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            run(server, "kill @e[tag=gauss_show]");
            run(server, "clear @p");
            run(server, "gamemode creative @p");
            run(server, "item replace entity @p hotbar.0 with adept_core:energy_blade");
            return;
        }
        if (scene.startsWith("rail_")) {
            mc.options.keyUse.setDown(false);
            mc.options.keyShift.setDown(false);
            RailAnimController.hold = -1;
            mc.setScreen(null);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            if (mc.player != null) {
                mc.player.getInventory().selected = 0;
            }
            run(server, "kill @e[tag=gauss_show]");
            run(server, "clear @p");
            run(server, "gamemode creative @p");
            run(server, "item replace entity @p hotbar.0 with adept_core:energy_blade");
            return;
        }
        switch (scene) {
            case "gauss_third" -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                if (mc.player != null) {
                    mc.player.getInventory().selected = 0;
                }
                run(server, "item replace entity @p hotbar.1 with minecraft:air");
            }
            case "blade_crystals" -> run(server, "kill @e[tag=gauss_show]");
            case "blade_foci" -> {
                run(server, "clear @p");
                run(server, "item replace entity @p hotbar.0 with adept_core:energy_blade");
            }
            case "gauss_table", "pair_choice", "blade_table", "armor_table", "armor_table_whole" -> mc.setScreen(null);
            case "armor_worn" -> {
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                run(server, "item replace entity @p armor.head with minecraft:air");
                run(server, "item replace entity @p armor.chest with minecraft:air");
                run(server, "item replace entity @p armor.legs with minecraft:air");
            }
            case "armor_slots_proto", "armor_slots_final", "armor_items_first", "armor_items_third" -> {
                mc.setScreen(null);
                mc.options.setCameraType(CameraType.FIRST_PERSON);
                run(server, "kill @e[tag=gauss_show]");
                run(server, "clear @p");
                run(server, "gamemode creative @p");
                run(server, "item replace entity @p hotbar.0 with adept_core:energy_blade");
            }
            case "armor_back" -> run(server, "kill @e[tag=gauss_show]");
            case "gauss_table_apex" -> {
                mc.setScreen(null);
                run(server, "clear @p");
                run(server, "gamemode creative @p");
                run(server, "item replace entity @p hotbar.0 with adept_core:energy_blade");
            }
            default -> {
            }
        }
    }

    /**
     * Модель на площадке: предмет-витрина, облик задан данными предмета. scale — размер, yaw — поворот витрины (сама витрина
     * доворачивает предмет на 180°: лицом к камере модель стоит при yaw около 180),
     * dy — высота над полом. Свет — только дневной: вместе с факельным шейдерпак пересвечивает металл.
     */
    private static void show(MinecraftServer server, BlockPos o, String item, int look, double scale, int yaw, double dy) {
        show(server, o, item, look, scale, yaw, dy, "");
    }

    /** То же с добавкой к данным предмета ({@code data} начинается с запятой). */
    private static void show(MinecraftServer server, BlockPos o, String item, int look, double scale, int yaw, double dy, String data) {
        run(server, "kill @e[tag=gauss_show]");
        place(server, o, item, look, scale, yaw, dy, data);
    }

    /** Ещё одна витрина рядом с прежними. */
    private static void place(MinecraftServer server, BlockPos o, String item, int look, double scale, int yaw, double dy, String data) {
        run(server, String.format(Locale.ROOT,
                "summon minecraft:item_display %.1f %.1f %.1f {item:{id:\"adept_core:%s\",count:1,"
                        + "components:{\"minecraft:custom_data\":{look:%d%s}}},item_display:\"none\",Rotation:[%df,0f],"
                        + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],"
                        + "scale:[%.2ff,%.2ff,%.2ff]},brightness:{sky:15,block:0},Tags:[\"gauss_show\"]}",
                o.getX() + 22.5, o.getY() + dy, o.getZ() + 6.0, item, look, data, yaw, scale, scale, scale));
    }

    /** Все шесть кристаллов слева направо, как в списке: спереди целый, сбоку такой же треснувший. */
    private static void showBladeCrystals(MinecraftServer server, BlockPos o) {
        run(server, "kill @e[tag=gauss_show]");
        int look = GaussLook.with(0, Segment.BLADE_FOCUS, 3, 0, false);
        for (int i = 0; i < FocusModel.CRYSTALS.size(); i++) {
            String id = FocusModel.CRYSTALS.get(i);
            String data = ",foci0:[{cut:\"mark\",crystal:\"" + id + "\"},{cut:\"steal\",crystal:\"" + id + "\"},{cut:\"stun\",crystal:\"" + id + "\",cracked:1b}]";
            // Камера смотрит на юг: слева направо — с востока на запад.
            place(server, o.offset(2 - i, 0, 0), "energy_blade", look, 0.8, 215, 0.84, data);
        }
    }

    /** Клинок с фокусами крупно: изумруд спереди, лазурит сзади, треснувший аметист и алмаз второй цепочки по бокам. */
    private static void showBladeFoci(MinecraftServer server, BlockPos o) {
        String focus = "{cut:\"%s\",crystal:\"%s\",durability:%d,max:35%s}";
        // Без стоек «Экономии», чтобы они не закрывали гнёзда.
        int look = GaussLook.with(FINAL, Segment.BLADE_FOCUS, 3, 0, false);
        show(server, o, "energy_blade", look, 1.5, 215, -0.9, ",foci0:[" + focus.formatted("mark", "emerald", 30, "") + ","
                + focus.formatted("steal", "lapis", 20, "") + "," + focus.formatted("stun", "amethyst", 0, ",cracked:1b") + "],foci1:["
                + focus.formatted("fear", "diamond", 35, "") + "]");
        // Те же камни и иглы предметами — видно спрайты.
        run(server, "clear @p");
        String[] cuts = {"steal", "execute", "disarm", "fear", "mark", "stun", "pull"};
        String[] crystals = {"quartz", "lapis", "amethyst", "emerald", "diamond", "node"};
        for (int i = 0; i < cuts.length; i++) {
            run(server, "item replace entity @p hotbar." + i + " with adept_core:focus[minecraft:custom_data="
                    + focus.formatted(cuts[i], crystals[i % crystals.length], i == 5 ? 0 : 35, i == 5 ? ",cracked:1b" : "") + "]");
        }
        run(server, "item replace entity @p hotbar.7 with adept_core:steel_needle");
        run(server, "item replace entity @p hotbar.8 with adept_core:red_gold_needle");
    }

    /** Полностью прокачанная рельса в руке и болты двух типов. */
    private static void holdRail(Minecraft mc, MinecraftServer server) {
        run(server, "kill @e[tag=gauss_show]");
        run(server, "adept artifact rail @p 3 3 1");
        run(server, "item replace entity @p hotbar.1 with adept_core:rail_gun[minecraft:custom_data={charge:760,template:\"steel\",drum:[\"steel\",\"iron\"]}]");
        run(server, "item replace entity @p hotbar.2 with adept_core:steel_bolt 12");
        run(server, "item replace entity @p hotbar.3 with adept_core:iron_bolt 30");
        if (mc.player != null) {
            mc.player.getInventory().selected = 1;
        }
    }

    /** Пушка в руке игрока: прогресс задаёт облик, заряд и нагрев — данные предмета (нагрев не остывает). */
    private static void hold(Minecraft mc, MinecraftServer server, int base, int add, int apex, double heat) {
        run(server, "adept artifact gauss @p " + base + " " + add + " " + apex);
        run(server, String.format(Locale.ROOT, "item replace entity @p hotbar.1 with adept_core:gauss_gun"
                + "[minecraft:custom_data={charge:260,heat:%.2fd,heat_time:9000000000L,magazine:[\"iron\",\"iron\",\"steel\"]}]", heat));
        if (mc.player != null) {
            mc.player.getInventory().selected = 1;
        }
    }

    private static void run(MinecraftServer server, String command) {
        if (server == null) {
            return;
        }
        server.execute(() -> server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withPermission(4).withSuppressedOutput(), command));
    }
}
