package ru.adept.core.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import ru.adept.core.AdeptCore;
import ru.adept.core.artifact.BladeFoci;
import ru.adept.core.artifact.BladeStats;
import ru.adept.core.artifact.EnergyBladeItem;
import ru.adept.core.focus.FocusItem;

import java.util.List;
import java.util.Locale;

/**
 * Экран игрока, энергоклинок в руке («Артефакты», «Интерфейсы»): электричество и мана с отметкой порога синхрона,
 * ниже — синхрон или перегрузка, затем серия и рывок. Место и вид — как у шкал гаусс-пушки ({@link GaussHud}):
 * значок, число и слово рядом со шкалой, чтобы смысл не держался на одном цвете.
 */
@EventBusSubscriber(modid = AdeptCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class BladeHud {
    private static final int BACK = 0xC0101018;
    private static final int FRAME = 0xFFB08D57;
    private static final int CHARGE = 0xFFF03A2C;
    private static final int MANA = 0xFF2F8CFF;
    private static final int TEXT = 0xFFE8E0D0;
    private static final int DIM = 0xFF9A9080;
    private static final int WARN = 0xFFFF7060;
    private static final int SYNC = 0xFF7CE0D0;
    private static final int GOLD = 0xFFF2C94C;
    private static final int W = 92;
    private static final int H = 56;

    private BladeHud() {
    }

    @SubscribeEvent
    public static void register(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(AdeptCore.MOD_ID, "energy_blade"), BladeHud::render);
    }

    private static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.player.isSpectator()) {
            return;
        }
        ItemStack stack = mc.player.getMainHandItem();
        if (!(stack.getItem() instanceof EnergyBladeItem)) {
            return;
        }
        CompoundTag tag = EnergyBladeItem.data(stack);
        BladeStats stats = EnergyBladeItem.stats(stack);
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

        int charge = (int) tag.getDouble("charge");
        int mana = (int) tag.getDouble("mana");
        double mark = stats.syncThreshold();
        GaussHud.bolt(g, x + 4, y + 4, CHARGE);
        GaussHud.bar(g, x + 12, y + 4, 42, charge / (double) Math.max(1, stats.capacity()), CHARGE, mark);
        number(g, mc, x, y + 3, charge);
        drop(g, x + 4, y + 13);
        GaussHud.bar(g, x + 12, y + 13, 42, mana / (double) Math.max(1, stats.manaCapacity()), MANA, mark);
        number(g, mc, x, y + 12, mana);

        Component state;
        int color;
        if (EnergyBladeItem.overloaded(tag, now)) {
            state = Component.translatable("adept_core.blade.hud.overload", seconds(tag.getLong("overload_until") - now));
            color = GOLD;
        } else if (EnergyBladeItem.synced(tag, stats, now)) {
            state = Component.translatable("adept_core.blade.hud.sync");
            color = SYNC;
        } else {
            state = Component.translatable(charge <= 0 ? "adept_core.blade.hud.empty" : "adept_core.blade.hud.no_sync");
            color = charge <= 0 ? WARN : DIM;
        }
        g.drawString(mc.font, state, x + 4, y + 22, color, true);

        MutableComponent line = Component.translatable("adept_core.blade.hud.series", EnergyBladeItem.series(tag, now));
        if (stats.dash()) {
            long left = tag.getLong("dash_until") - now;
            line.append("  ").append(left > 0 ? Component.translatable("adept_core.blade.hud.dash_wait", seconds(left))
                    : Component.translatable("adept_core.blade.hud.dash"));
        }
        g.drawString(mc.font, line, x + 4, y + 32, TEXT, true);
        foci(g, mc, x, y + 42, tag, stats, now);
    }

    /** Гнёзда работающей цепочки: первые буквы огранки и полоска прочности; треснувший фокус отмечен «!» и красным. */
    private static void foci(GuiGraphics g, Minecraft mc, int x, int y, CompoundTag tag, BladeStats stats, long now) {
        int chain = BladeFoci.chain(tag);
        List<ItemStack> foci = BladeFoci.foci(tag, chain);
        long wait = tag.getLong("chain_ready") - now;
        if (wait > 0) {
            g.drawString(mc.font, Component.translatable("adept_core.blade.hud.chain", chain + 1, seconds(wait)), x + 4, y, DIM, true);
            return;
        }
        for (int i = 0; i < stats.sockets(); i++) {
            int cx = x + 4 + i * 29;
            if (i >= foci.size()) {
                g.fill(cx, y + 9, cx + 25, y + 11, 0xFF2A2C34);
                g.drawString(mc.font, "–", cx, y, DIM, true);
                continue;
            }
            ItemStack focus = foci.get(i);
            boolean broken = FocusItem.cracked(focus);
            String name = Component.translatable("adept_core.focus.cut." + FocusItem.cut(focus).id()).getString();
            g.drawString(mc.font, (broken ? "!" : "") + name.substring(0, Math.min(broken ? 2 : 3, name.length())), cx, y, broken ? WARN : TEXT, true);
            g.fill(cx, y + 9, cx + 25, y + 11, 0xFF2A2C34);
            g.fill(cx, y + 9, cx + Math.round(25f * FocusItem.durability(focus) / FocusItem.max(focus)), y + 11, broken ? WARN : SYNC);
        }
    }

    private static String seconds(long ticks) {
        return String.format(Locale.ROOT, "%.1f", ticks / 20.0);
    }

    private static void number(GuiGraphics g, Minecraft mc, int x, int y, int value) {
        String text = Integer.toString(value);
        g.drawString(mc.font, text, x + W - 3 - mc.font.width(text), y, value > 0 ? TEXT : WARN, true);
    }

    /** Капля — мана. */
    private static void drop(GuiGraphics g, int x, int y) {
        g.fill(x + 2, y, x + 3, y + 1, MANA);
        g.fill(x + 1, y + 1, x + 4, y + 3, MANA);
        g.fill(x, y + 3, x + 5, y + 5, MANA);
        g.fill(x + 1, y + 5, x + 4, y + 6, MANA);
    }
}
