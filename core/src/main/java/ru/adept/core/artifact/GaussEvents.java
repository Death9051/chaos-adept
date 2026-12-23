package ru.adept.core.artifact;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import ru.adept.core.AdeptCore;
import ru.adept.core.api.event.AdeptEvents;
import ru.adept.core.api.event.ArtifactEvent;
import ru.adept.core.data.ArtifactProgress;
import ru.adept.core.registry.ModRegistries;

/**
 * Обработчики гаусс-пушки и прокачки артефактов вне самого предмета: «Рекуперация» за убийство и событие
 * «вершина сегмента» для сюжета (после открытия любой вершины, по ключу {@code <артефакт>/<сегмент>/apex}).
 */
@EventBusSubscriber(modid = AdeptCore.MOD_ID)
public final class GaussEvents {
    /** Отметки «впервые» в прогрессе игрока: первая вершина вообще и первая вершина артефакта. */
    public static final String FIRST_APEX = "apex/first";

    private GaussEvents() {
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (!dead.level().isClientSide && event.getSource().getEntity() instanceof Player player && player != dead) {
            GaussGunItem.onKill(player, dead);
        }
    }

    @SubscribeEvent
    public static void onStep(ArtifactEvent.StepUnlocked event) {
        String key = event.getKey();
        if (!key.endsWith("/apex")) {
            return;
        }
        String[] parts = key.split("/");
        if (parts.length != 3) {
            return;
        }
        Player player = event.getPlayer();
        ArtifactProgress p = player.getData(ModRegistries.ARTIFACT_PROGRESS);
        String artifactKey = FIRST_APEX + "/" + parts[0];
        boolean first = p.step(FIRST_APEX) == 0;
        boolean firstOfArtifact = p.step(artifactKey) == 0;
        player.setData(ModRegistries.ARTIFACT_PROGRESS, p.withStep(FIRST_APEX, 1).withStep(artifactKey, 1));
        AdeptEvents.post(new ArtifactEvent.ApexUnlocked(player, parts[0], parts[1], firstOfArtifact, first));
    }
}
