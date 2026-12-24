package ru.adept.core.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import ru.adept.core.AdeptCore;
import ru.adept.core.artifact.RailCharge;
import ru.adept.core.artifact.RailGunItem;
import ru.adept.core.artifact.RailStats;
import ru.adept.core.base.Molten;
import ru.adept.core.config.RuneConfig;

import java.util.Locale;

/**
 * Экран игрока, рельса в руке — справа от панели быстрого доступа, строками сверху вниз:
 * электричество (шкала и число выстрелов, на которые его хватит), заряд конденсатора (шкала, процент, запасные заряды
 * точками), тип болтов со значком и количеством, состояние словами. Смысл продублирован значком и текстом, не только цветом.
 */
@EventBusSubscriber(modid = AdeptCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class RailHud {
    private static final int BACK = 0xC0101018;
    private static final int FRAME = 0xFFB08D57;
    private static final int CHARGE = 0xFFF03A2C;
    private static final int CHARGE_LOW = 0xFF8E1418;
    private static final int FIELD = 0xFF7CE0D0;
    private static final int READY = 0xFFF2C94C;
    private static final int TEXT = 0xFFE8E0D0;
    private static final int DIM = 0xFF9A9080;
    private static final int WARN = 0xFFFF7060;
    private static final int W = 96;
    private static final int H = 48;

    private RailHud() {
    }

    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(AdeptCore.MOD_ID, "rail_gun"), RailHud::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.options.hideGui || player.isSpectator()) {
            return;
        }
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof RailGunItem)) {
            return;
        }
        RailStats stats = RailGunItem.stats(stack);
        RailCharge state = RailCharge.of(player);
        long now = mc.level.getGameTime();
        int x = g.guiWidth() / 2 + 91 + 34;
        int y = g.guiHeight() - H - 2;
        // На узком экране справа от панели места нет: прижимаем к правому краю над полосами здоровья и голода.
        if (x + W > g.guiWidth() - 2) {
            x = Math.max(2, g.guiWidth() - W - 2);
            y = g.guiHeight() - H - 52;
        }
        g.fill(x, y, x + W, y + H, BACK);
        g.renderOutline(x, y, W, H, FRAME);

        // Электричество: значок молнии, шкала, на сколько выстрелов хватит.
        int capacity = Math.max(1, stats.capacity());
        int charge = RailGunItem.charge(stack);
        int cost = Math.max(1, RuneConfig.RAIL_SHOT_COST.get());
        boolean low = charge < cost;
        GaussHud.bolt(g, x + 4, y + 4, low ? CHARGE_LOW : CHARGE);
        GaussHud.bar(g, x + 12, y + 4, 44, charge / (double) capacity, charge * 4 < capacity ? CHARGE_LOW : CHARGE, -1);
        right(g, mc, Component.translatable("adept_core.rail.hud.shots", charge / cost), x, y + 3, low ? WARN : TEXT);

        // Заряд конденсатора: значок обкладок, шкала, процент; под шкалой — запасные заряды «Буфера».
        double progress = state.progress();
        boolean ready = state.ready();
        capacitor(g, x + 4, y + 14, ready ? READY : FIELD);
        GaussHud.bar(g, x + 12, y + 14, 44, progress, ready ? READY : FIELD, -1);
        right(g, mc, Component.literal((int) Math.floor(progress * 100) + "%"), x, y + 13, ready ? READY : TEXT);
        int have = RailGunItem.spares(stack, stats, now);
        for (int i = 0; i < stats.spares(); i++) {
            int px = x + 12 + i * 8;
            g.renderOutline(px, y + 21, 6, 3, FIELD);
            if (i < have) {
                g.fill(px, y + 21, px + 6, y + 24, FIELD);
            }
        }

        // Тип болтов: значок болта, который уйдёт в ствол, название шаблона и сколько таких болтов.
        String type = RailGunItem.template(stack);
        Molten next = RailGunItem.nextMaterial(player, stack, stats);
        int count = RailGunItem.countBolts(player, type);
        g.pose().pushPose();
        g.pose().translate(x + 2, y + 24, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.renderItem(new ItemStack(next.bolt()), 0, 0);
        g.pose().popPose();
        boolean empty = count == 0 && !player.isCreative();
        String amount = "×" + count;
        g.drawString(mc.font, mc.font.plainSubstrByWidth(RailGunItem.typeName(type).getString(), W - 24 - mc.font.width(amount)),
                x + 16, y + 26, empty ? WARN : TEXT, true);
        right(g, mc, Component.literal(amount), x, y + 26, empty ? WARN : TEXT);

        // Состояние словами: чего ждать или что сейчас даёт выстрел.
        long feed = RailGunItem.feedUntil(stack) - now;
        long draw = state.drawing(now);
        int color = DIM;
        Component status;
        if (feed > 0) {
            status = Component.translatable("adept_core.rail.hud.feed", seconds(feed));
        } else if (draw > 0) {
            status = Component.translatable("adept_core.rail.hud.draw", seconds(draw));
        } else if (!RailGunItem.loaded(player, stack, stats)) {
            status = Component.translatable("adept_core.rail.no_bolts");
            color = WARN;
        } else if (!RailGunItem.powered(player, stack, stats)) {
            status = Component.translatable("adept_core.rail.no_charge");
            color = WARN;
        } else if (RailClient.aimed() >= 0) {
            status = Component.translatable("adept_core.rail.hud.targets", RailClient.aimed());
            color = RailClient.aimed() > 0 ? READY : DIM;
        } else if (ready) {
            status = Component.translatable("adept_core.rail.hud.ready");
            color = READY;
        } else if (state.deployed()) {
            status = Component.translatable("adept_core.rail.hud.bipod");
            color = FIELD;
        } else {
            status = Component.translatable("adept_core.rail.hud.hold");
        }
        g.drawString(mc.font, status, x + 4, y + 37, color, true);
    }

    private static void right(GuiGraphics g, Minecraft mc, Component text, int x, int y, int color) {
        g.drawString(mc.font, text, x + W - 3 - mc.font.width(text), y, color, true);
    }

    private static String seconds(long ticks) {
        return String.format(Locale.ROOT, "%.1f", ticks / 20.0);
    }

    private static void capacitor(GuiGraphics g, int x, int y, int color) {
        g.fill(x + 1, y, x + 2, y + 6, color);
        g.fill(x + 4, y, x + 5, y + 6, color);
        g.fill(x - 1, y + 2, x + 1, y + 4, color);
        g.fill(x + 5, y + 2, x + 7, y + 4, color);
    }
}
