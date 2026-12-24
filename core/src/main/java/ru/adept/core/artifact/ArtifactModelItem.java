package ru.adept.core.artifact;

import net.minecraft.world.item.Item;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.function.Consumer;

/**
 * Одиночный артефакт с 3D-моделью в слоте, в руке и на земле: ключ, резонатор, накопитель, котёл душ, лагерь.
 * Облик пока один, без сегментов. Модели делает {@code tools/models/ArtifactModels.java}.
 */
public abstract class ArtifactModelItem extends Item implements GeoItem {
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final String model;

    /** @param model имя модели в {@code geo/item/} и текстуры в {@code textures/artifact/} */
    protected ArtifactModelItem(String model, Properties properties) {
        super(properties);
        this.model = model;
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer renderer;

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (renderer == null) {
                    // Анимаций у модели нет, но путь к файлу нужен: берётся общий.
                    renderer = new ru.adept.core.client.ArtifactItemRenderer<ArtifactModelItem>(
                            "item/" + model, model, "gauss_gun", new GaussLook.Segment[0]);
                }
                return renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
