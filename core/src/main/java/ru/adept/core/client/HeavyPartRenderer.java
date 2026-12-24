package ru.adept.core.client;

import net.minecraft.world.item.ArmorItem;
import ru.adept.core.artifact.GaussLook;
import ru.adept.core.artifact.GaussLook.Segment;
import ru.adept.core.artifact.HeavyArmorItem;

import java.util.List;

/**
 * Часть тяжёлой брони предметом: в слоте, в руке и на земле видна модель самой брони, но только сегменты этого предмета.
 * Размер и ракурс — в моделях предметов {@code heavy_*.json}, их считает {@code tools/models/ArmorIcons.java}.
 */
public class HeavyPartRenderer extends ArtifactItemRenderer<HeavyArmorItem> {
    private final List<Segment> own;

    public HeavyPartRenderer(ArmorItem.Type type) {
        super("armor/heavy_armor", "heavy_armor", "gauss_gun", GaussLook.HEAVY);
        own = switch (type) {
            case HELMET -> List.of(Segment.HEAVY_HELMET);
            case CHESTPLATE -> List.of(Segment.HEAVY_CHEST, Segment.HEAVY_ARMS, Segment.HEAVY_REACTOR, Segment.HEAVY_RUNE);
            default -> List.of(Segment.HEAVY_LEGS);
        };
    }

    @Override
    protected boolean visible(int look, String bone) {
        Segment segment = GaussLook.segmentOf(GaussLook.HEAVY, bone);
        // Кости тела (armorHead и другие) сегмента не имеют: по ним идёт обход.
        return segment == null || own.contains(segment) && GaussLook.visible(GaussLook.HEAVY, look, bone);
    }
}
