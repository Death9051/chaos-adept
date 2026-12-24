package ru.adept.core.mana;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import ru.adept.core.artifact.GaussGunItem;
import ru.adept.core.artifact.HeavyArmorItem;
import ru.adept.core.config.BalanceConfig;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Артефакты игрока, которые питаются от накопителя: какой ресурс берут, сколько в них сейчас и сколько влезает.
 * Новый артефакт на мане или электричестве добавляет сюда свою строку.
 */
public final class ArtifactPower {
    public enum Resource {
        MANA("mana"),
        ELECTRICITY("electricity");

        private final String id;

        Resource(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }
    }

    /** Потребитель: запас артефакта и его предел. */
    public record Consumer(ItemStack stack, Resource resource, IntSupplier charge, IntConsumer setCharge, int capacity) {
        public int missing() {
            return Math.max(0, capacity - charge.getAsInt());
        }
    }

    private ArtifactPower() {
    }

    public static List<Consumer> consumers(Player player) {
        List<Consumer> out = new ArrayList<>();
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.getItem() instanceof HeavyArmorItem) {
            out.add(new Consumer(chest, Resource.ELECTRICITY, () -> HeavyArmorItem.charge(chest),
                    v -> HeavyArmorItem.setCharge(chest, v), BalanceConfig.HEAVY_CHARGE_CAPACITY.get()));
        }
        if (chest.getItem() instanceof ru.adept.core.artifact.LightArmorItem) {
            out.add(new Consumer(chest, Resource.MANA, () -> ru.adept.core.artifact.LightArmorItem.mana(chest),
                    v -> ru.adept.core.artifact.LightArmorItem.setMana(chest, v), ru.adept.core.config.FocusConfig.LIGHT_MANA_CAPACITY.get()));
        }
        for (ItemStack stack : player.getInventory().items) {
            if (stack.getItem() instanceof GaussGunItem) {
                out.add(new Consumer(stack, Resource.ELECTRICITY, () -> GaussGunItem.charge(stack),
                        v -> GaussGunItem.setCharge(stack, v), GaussGunItem.capacity(stack)));
            }
            if (stack.getItem() instanceof ru.adept.core.artifact.EnergyBladeItem) {
                // Клинок гибридный: берёт из накопителя оба ресурса.
                ru.adept.core.artifact.BladeStats stats = ru.adept.core.artifact.EnergyBladeItem.stats(stack);
                out.add(new Consumer(stack, Resource.ELECTRICITY, () -> ru.adept.core.artifact.EnergyBladeItem.charge(stack),
                        v -> ru.adept.core.artifact.EnergyBladeItem.setCharge(stack, v), stats.capacity()));
                out.add(new Consumer(stack, Resource.MANA, () -> ru.adept.core.artifact.EnergyBladeItem.mana(stack),
                        v -> ru.adept.core.artifact.EnergyBladeItem.setMana(stack, v), stats.manaCapacity()));
            }
            if (stack.getItem() instanceof ru.adept.core.artifact.RailGunItem) {
                out.add(new Consumer(stack, Resource.ELECTRICITY, () -> ru.adept.core.artifact.RailGunItem.charge(stack),
                        v -> ru.adept.core.artifact.RailGunItem.setCharge(stack, v), ru.adept.core.artifact.RailGunItem.capacity(stack)));
            }
        }
        return out;
    }
}
