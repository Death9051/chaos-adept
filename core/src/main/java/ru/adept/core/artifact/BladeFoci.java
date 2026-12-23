package ru.adept.core.artifact;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import ru.adept.core.api.event.AdeptEvents;
import ru.adept.core.api.event.FocusEvent;
import ru.adept.core.api.event.ResonanceEvent;
import ru.adept.core.config.WeaponFocusConfig;
import ru.adept.core.data.ArtifactProgress;
import ru.adept.core.focus.FocusCut;
import ru.adept.core.focus.FocusItem;
import ru.adept.core.focus.Focuses;
import ru.adept.core.focus.Resonance;
import ru.adept.core.registry.ModRegistries;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Гнёзда фокусов энергоклинка: одна цепочка на 1–3 фокуса («Слоты» I и II), с «Слотами» III — вторая такая же,
 * работает только выбранная. Клинок хранит данные фокусов ({@code foci0}, {@code foci1}), номер цепочки
 * ({@code chain}) и время, с которого она готова ({@code chain_ready}).
 */
public final class BladeFoci {
    public static final String SEGMENT = "blade/focus";
    public static final String FIRST_FOCUS = "focus/first_weapon";
    public static final String FIRST_RESONANCE = "focus/first_resonance";

    private BladeFoci() {
    }

    public static int chain(CompoundTag tag) {
        return tag.getInt("chain") == 1 ? 1 : 0;
    }

    /** Фокусы цепочки по порядку гнёзд (копии: изменения вернуть через {@link #put}). */
    public static List<ItemStack> foci(CompoundTag tag, int chain) {
        List<ItemStack> out = new ArrayList<>();
        for (Tag t : tag.getList("foci" + chain, Tag.TAG_COMPOUND)) {
            ItemStack focus = FocusItem.fromData((CompoundTag) t);
            if (!focus.isEmpty()) {
                out.add(focus);
            }
        }
        return out;
    }

    public static void put(CompoundTag tag, int chain, List<ItemStack> foci) {
        ListTag list = new ListTag();
        for (ItemStack focus : foci) {
            if (!focus.isEmpty()) {
                list.add(FocusItem.data(focus));
            }
        }
        tag.put("foci" + chain, list);
    }

    /** Огранки работающих (не треснувших) фокусов. */
    public static Set<FocusCut> cuts(List<ItemStack> foci) {
        Set<FocusCut> out = EnumSet.noneOf(FocusCut.class);
        for (ItemStack focus : foci) {
            if (Focuses.active(focus)) {
                out.add(FocusItem.cut(focus));
            }
        }
        return out;
    }

    /**
     * Поставить фокус в работающую цепочку: в свободное гнездо, а если их нет — вместо первого (он вернётся игроку).
     * Две одинаковые огранки в одной цепочке не ставятся.
     */
    public static boolean install(Player player, ItemStack blade, ItemStack focus) {
        if (!FocusItem.is(focus) || !SEGMENT.equals(FocusItem.cut(focus).segment())) {
            return false;
        }
        CompoundTag tag = EnergyBladeItem.data(blade);
        int chain = chain(tag);
        List<ItemStack> foci = foci(tag, chain);
        FocusCut cut = FocusItem.cut(focus);
        if (foci.stream().anyMatch(f -> FocusItem.cut(f) == cut)) {
            player.displayClientMessage(Component.translatable("adept_core.blade.focus.same"), true);
            return false;
        }
        List<Resonance> before = Resonance.of(cuts(foci));
        ItemStack old = ItemStack.EMPTY;
        if (foci.size() >= BladeStats.of(player).sockets()) {
            old = foci.remove(0);
        }
        ItemStack put = focus.copyWithCount(1);
        focus.shrink(1);
        foci.add(put);
        put(tag, chain, foci);
        EnergyBladeItem.save(blade, tag);
        give(player, old);

        boolean server = player.getServer() != null;
        boolean first = markFirst(player, FIRST_FOCUS);
        if (server) {
            AdeptEvents.post(new FocusEvent.Installed(player, cut.id(), FocusItem.crystalId(put), SEGMENT, first));
        }
        for (Resonance r : Resonance.of(cuts(foci))) {
            if (!before.contains(r)) {
                player.displayClientMessage(Component.translatable("adept_core.resonance.formed",
                        Component.translatable("adept_core.resonance." + r.id())), true);
                boolean firstResonance = markFirst(player, FIRST_RESONANCE);
                if (server) {
                    AdeptEvents.post(new ResonanceEvent(player, r.id(), firstResonance));
                }
            }
        }
        return true;
    }

    /** Снять последний фокус работающей цепочки. */
    public static boolean remove(Player player, ItemStack blade) {
        CompoundTag tag = EnergyBladeItem.data(blade);
        return remove(player, blade, foci(tag, chain(tag)).size() - 1);
    }

    /** Снять фокус из гнезда {@code slot} работающей цепочки. */
    public static boolean remove(Player player, ItemStack blade, int slot) {
        CompoundTag tag = EnergyBladeItem.data(blade);
        int chain = chain(tag);
        List<ItemStack> foci = foci(tag, chain);
        if (slot < 0 || slot >= foci.size()) {
            return false;
        }
        ItemStack focus = foci.remove(slot);
        put(tag, chain, foci);
        EnergyBladeItem.save(blade, tag);
        give(player, focus);
        return true;
    }

    /** Клинок игрока для стола: в руке, иначе первый в инвентаре. */
    public static ItemStack find(Player player) {
        if (player.getMainHandItem().getItem() instanceof EnergyBladeItem) {
            return player.getMainHandItem();
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            if (player.getInventory().getItem(i).getItem() instanceof EnergyBladeItem) {
                return player.getInventory().getItem(i);
            }
        }
        return ItemStack.EMPTY;
    }

    /** Переключить цепочку («Слоты» III): новая заработает через пару секунд. */
    public static boolean switchChain(Player player, ItemStack blade, long now) {
        if (!BladeStats.of(player).secondChain()) {
            return false;
        }
        CompoundTag tag = EnergyBladeItem.data(blade);
        int next = 1 - chain(tag);
        tag.putInt("chain", next);
        tag.putLong("chain_ready", now + WeaponFocusConfig.CHAIN_SWITCH.get());
        EnergyBladeItem.save(blade, tag);
        player.displayClientMessage(Component.translatable("adept_core.blade.focus.chain", next + 1), true);
        return true;
    }

    /** «Рост» аметиста: фокусы обеих цепочек понемногу чинятся. Вернёт true, если данные изменились. */
    static boolean grow(CompoundTag tag, int seconds) {
        boolean changed = false;
        for (int chain = 0; chain < 2; chain++) {
            List<ItemStack> foci = foci(tag, chain);
            boolean grown = false;
            for (ItemStack focus : foci) {
                grown |= Focuses.grow(focus, seconds);
            }
            if (grown) {
                put(tag, chain, foci);
                changed = true;
            }
        }
        return changed;
    }

    private static void give(Player player, ItemStack stack) {
        if (!stack.isEmpty() && !player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }

    private static boolean markFirst(Player player, String key) {
        ArtifactProgress p = player.getData(ModRegistries.ARTIFACT_PROGRESS);
        if (p.step(key) > 0) {
            return false;
        }
        player.setData(ModRegistries.ARTIFACT_PROGRESS, p.withStep(key, 1));
        return true;
    }
}
