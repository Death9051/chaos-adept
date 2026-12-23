package ru.adept.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.FastColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import ru.adept.core.artifact.BladeFoci;
import ru.adept.core.artifact.EnergyBladeItem;
import ru.adept.core.artifact.GaussLook;
import ru.adept.core.artifact.GaussLook.Segment;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;

/**
 * Рендер энергоклинка: к общему облику по сегментам — кристаллы в гнёздах фокуса. Кости {@code focus_crystal0..3},
 * у каждой вид {@code _ok} и {@code _cracked}; видна, когда в гнезде стоит фокус, оттенок — по кристаллу.
 * Гнёзда 0–2 — работающая цепочка, четвёртое («Слоты» III) показывает первый фокус второй цепочки.
 * Треснувший фокус расколот и не светится: он погас и не работает.
 */
public class EnergyBladeRenderer extends ArtifactItemRenderer<EnergyBladeItem> {
    private static final int SOCKETS = 4;
    private static final String BONE = "focus_crystal";

    /** Оттенки кристаллов текущей отрисовки; 0 — гнездо пустое. */
    private final int[] tints = new int[SOCKETS];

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
        for (int i = 0; i < SOCKETS; i++) {
            ListTag foci = tag.getList("foci" + (i == 3 ? 1 - chain : chain), Tag.TAG_COMPOUND);
            int slot = i == 3 ? 0 : i;
            CompoundTag focus = i <= open && slot < foci.size() ? foci.getCompound(slot) : new CompoundTag();
            boolean set = focus.contains("cut");
            boolean cracked = focus.getBoolean("cracked");
            tints[i] = set ? FocusModel.tint(focus.getString("crystal")) : 0;
            show(model, BONE + i + "_ok", set && !cracked);
            show(model, BONE + i + "_cracked", set && cracked);
        }
    }

    private static void show(BakedGeoModel model, String bone, boolean visible) {
        model.getBone(bone).ifPresent(b -> b.setHidden(!visible));
    }

    @Override
    protected int tint(GeoBone bone, int colour, boolean glow) {
        String name = bone.getName();
        if (!name.startsWith(BONE)) {
            return colour;
        }
        if (glow && name.endsWith("_cracked")) {
            return 0xFF000000;
        }
        return FastColor.ARGB32.multiply(colour, tints[name.charAt(BONE.length()) - '0']);
    }
}
