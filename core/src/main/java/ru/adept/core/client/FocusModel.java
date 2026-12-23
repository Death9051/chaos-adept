package ru.adept.core.client;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import ru.adept.core.AdeptCore;
import ru.adept.core.focus.FocusCrystal;
import ru.adept.core.focus.FocusCut;
import ru.adept.core.registry.ModItems;

import java.util.List;

/**
 * Вид фокуса по данным предмета: огранка — силуэт, кристалл — палитра, трещина — осколки. Свойство модели
 * {@code adept_core:focus} — номер варианта из 1000; варианты и порядок задаёт {@code models/item/focus.json},
 * его пишет генератор {@code tools/sprites/FocusSprites.java}: порядок огранок — {@link FocusCut},
 * кристаллов — {@link #CRYSTALS}. Кристалл, которого в списке нет (добавлен в конфиг), рисуется кварцем.
 */
@EventBusSubscriber(modid = AdeptCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class FocusModel {
    static final List<String> CRYSTALS = List.of(FocusCrystal.QUARTZ, FocusCrystal.LAPIS, FocusCrystal.AMETHYST,
            FocusCrystal.EMERALD, FocusCrystal.DIAMOND, FocusCrystal.NODE);
    /** Оттенок кристалла в гнезде клинка — светлые тона тех же палитр, что у спрайтов. */
    private static final int[] TINTS = {0xFFF4E8E2, 0xFF5B78E6, 0xFFC48AF2, 0xFF4FDC84, 0xFF86EAE4, 0xFFA9D8FF};

    private FocusModel() {
    }

    @SubscribeEvent
    public static void register(FMLClientSetupEvent event) {
        event.enqueueWork(() -> ItemProperties.register(ModItems.FOCUS.get(),
                ResourceLocation.fromNamespaceAndPath(AdeptCore.MOD_ID, "focus"),
                (stack, level, entity, seed) -> variant(stack) / 1000.0f));
    }

    /** Номер варианта в focus.json с единицы; 0 — предмет без данных. */
    static int variant(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
        FocusCut cut = FocusCut.byId(tag.getString("cut"));
        if (cut == null) {
            return 0;
        }
        return cut.ordinal() * CRYSTALS.size() * 2 + crystal(tag.getString("crystal")) * 2 + (tag.getBoolean("cracked") ? 1 : 0) + 1;
    }

    private static int crystal(String id) {
        return Math.max(0, CRYSTALS.indexOf(id));
    }

    static int tint(String crystal) {
        return TINTS[crystal(crystal)];
    }
}
