package ru.adept.core.client;

import ru.adept.core.artifact.GaussLook;
import ru.adept.core.artifact.RailGunItem;

/** Рендер рельсы: общий рендер артефакта по сегментам с её моделью, текстурой и анимациями. */
public class RailGunRenderer extends ArtifactItemRenderer<RailGunItem> {
    public RailGunRenderer() {
        super("item/rail_gun", "rail_gun", "rail_gun", GaussLook.RAIL);
    }
}
