package ru.adept.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import ru.adept.core.artifact.BladeFoci;
import ru.adept.core.artifact.EnergyBladeItem;
import ru.adept.core.artifact.GaussLook;
import ru.adept.core.artifact.GaussLook.Segment;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * Рендер энергоклинка: к общему облику по сегментам — кристаллы в гнёздах фокуса. На каждый камень своя
 * кость {@code focus_crystal<гнездо>_<кристалл>} и вид {@code _cracked}; видна одна — по фокусу в гнезде. Цвет запечён
 * в текстуру: шейдерпаки в слое {@code RenderType.eyes} цвет вершин не учитывают, подкрашенный камень светился бы серым.
 * Гнёзда 0–2 — работающая цепочка, четвёртое («Слоты» III) показывает первый фокус второй цепочки.
 * Треснувший фокус расколот и не светится (в маске свечения его нет): он погас и не работает.
 */
public class EnergyBladeRenderer extends ArtifactItemRenderer<EnergyBladeItem> {
    private static final int SOCKETS = 4;
    private static final String BONE = "focus_crystal";

    public EnergyBladeRenderer() {
        super("item/energy_blade", "energy_blade", "energy_blade", GaussLook.BLADE);
    }

    @Override
    public void preRender(PoseStack poseStack, EnergyBladeItem animatable, BakedGeoModel model, MultiBufferSource bufferSource,
                          VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight, int packedOverlay, int colour) {
        super.preRender(poseStack, animatable, model, bufferSource, buffer, isReRender, partialTick, packedLight, packedOverlay, colour);
        if (isReRender) {
            return;
        }
        ItemStack stack = getCurrentItemStack();
        CompoundTag tag = stack == null ? new CompoundTag() : stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe();
        int open = GaussLook.base(tag.getInt(GaussLook.TAG), Segment.BLADE_FOCUS);
        int chain = BladeFoci.chain(tag);
        String[] shown = new String[SOCKETS];
        for (int i = 0; i < SOCKETS; i++) {
            ListTag foci = tag.getList("foci" + (i == 3 ? 1 - chain : chain), Tag.TAG_COMPOUND);
            int slot = i == 3 ? 0 : i;
            CompoundTag focus = i <= open && slot < foci.size() ? foci.getCompound(slot) : new CompoundTag();
            shown[i] = !focus.contains("cut") ? "" : BONE + i + "_" + FocusModel.known(focus.getString("crystal"))
                    + (focus.getBoolean("cracked") ? "_cracked" : "");
        }
        model.getBone("focus").ifPresent(segment -> {
            for (GeoBone bone : segment.getChildBones()) {
                String name = bone.getName();
                if (name.startsWith(BONE)) {
                    bone.setHidden(!name.equals(shown[name.charAt(BONE.length()) - '0']));
                }
            }
        });
    }
}
