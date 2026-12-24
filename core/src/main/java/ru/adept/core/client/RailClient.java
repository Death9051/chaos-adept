package ru.adept.core.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import ru.adept.core.AdeptCore;
import ru.adept.core.artifact.RailCharge;
import ru.adept.core.artifact.RailGunItem;
import ru.adept.core.artifact.RailRay;
import ru.adept.core.artifact.RailStats;
import ru.adept.core.artifact.RailTypePayload;
import ru.adept.core.config.RailConfig;

import java.util.List;

/**
 * Клиентская часть рельсы: подброс прицела, сбитый уроном прицел, приближение «Линзы», скорость шага во время заряда,
 * неподвижность на сошках, Shift + колесо и линия выстрела «Сканера».
 * Линия — ванильный {@code RenderType.lines()}, без своих шейдеров (совместимо с Iris).
 */
@EventBusSubscriber(modid = AdeptCore.MOD_ID, value = Dist.CLIENT)
public final class RailClient {
    private static int sneakTicks;
    private static int lastShots = -1;
    private static int lastSlot = -1;
    private static int lastHurt;
    /** Луч «Сканера» на этот тик и сколько целей болт пробьёт; {@code null} — линии нет. */
    private static RailRay aim;
    private static int aimTargets;

    private RailClient() {
    }

    private static boolean holds(LocalPlayer player) {
        return player != null && player.getMainHandItem().getItem() instanceof RailGunItem;
    }

    /** Сколько врагов заденет выстрел сейчас; −1 — линии нет. */
    static int aimed() {
        return aim == null ? -1 : aimTargets;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        LocalPlayer player = Minecraft.getInstance().player;
        aim = null;
        if (!holds(player)) {
            sneakTicks = 0;
            lastShots = -1;
            return;
        }
        ItemStack stack = player.getMainHandItem();
        RailStats stats = RailGunItem.stats(stack);
        sneakTicks = player.isShiftKeyDown() ? sneakTicks + 1 : 0;
        int shots = RailGunItem.shots(stack);
        int slot = player.getInventory().selected;
        // Подброс — по счётчику из данных предмета: ровно один раз на каждый выстрел, который подтвердил сервер.
        if (lastShots >= 0 && slot == lastSlot && shots > lastShots) {
            player.setXRot(Math.max(-90f, player.getXRot() - (float) stats.recoil()));
        }
        lastShots = shots;
        lastSlot = slot;
        boolean using = player.isUsingItem() && player.getUseItem() == stack;
        if (using && player.hurtTime > lastHurt && !stats.steadyAim()) {
            double kick = RailConfig.AIM_KICK.get();
            player.setYRot(player.getYRot() + (float) ((player.getRandom().nextDouble() * 2 - 1) * kick));
            player.setXRot((float) Math.clamp(player.getXRot() + (player.getRandom().nextDouble() * 2 - 1) * kick, -90, 90));
        }
        lastHurt = player.hurtTime;
        if (using && stats.aimLine()) {
            aim = RailRay.trace(player.level(), player, player.getLookAngle(), stats.range());
            int limit = stats.targets(RailGunItem.nextMaterial(player, stack, stats))
                    + (RailCharge.of(player).deployed() ? RailConfig.BIPOD_TARGETS.get() : 0);
            aimTargets = Math.min(limit, aim.hits().size());
        }
    }

    /** Shift + колесо меняет тип болтов вместо слота панели. */
    @SubscribeEvent
    public static void onScroll(InputEvent.MouseScrollingEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!holds(player) || !player.isShiftKeyDown() || player.isSpectator() || event.getScrollDeltaY() == 0) {
            return;
        }
        PacketDistributor.sendToServer(new RailTypePayload(event.getScrollDeltaY() < 0));
        event.setCanceled(true);
    }

    /** Заряд — «использование предмета», оно впятеро замедляет шаг; «Подвижность» III это снимает. На сошках шага нет. */
    @SubscribeEvent
    public static void onMove(MovementInputUpdateEvent event) {
        var player = event.getEntity();
        if (!player.isUsingItem() || !(player.getUseItem().getItem() instanceof RailGunItem)) {
            return;
        }
        var input = event.getInput();
        if (RailCharge.of(player).deployed()) {
            input.leftImpulse = 0;
            input.forwardImpulse = 0;
            input.jumping = false;
        } else if (RailGunItem.stats(player.getUseItem()).fullSpeed() && !player.isPassenger()) {
            input.leftImpulse *= 5.0f;
            input.forwardImpulse *= 5.0f;
        }
    }

    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent event) {
        ItemStack stack = event.getPlayer().getMainHandItem();
        if (sneakTicks <= 0 || !(stack.getItem() instanceof RailGunItem)) {
            return;
        }
        double zoom = RailGunItem.stats(stack).zoom(sneakTicks);
        if (zoom > 1.0) {
            event.setNewFovModifier((float) (event.getNewFovModifier() / zoom));
        }
    }

    /** Линия выстрела («Сканер» III): до препятствия и рамка вокруг каждого, кого болт пробьёт. */
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || aim == null) {
            return;
        }
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        // Начало чуть ниже глаз: иначе от первого лица линия сжалась бы в точку.
        Vec3 from = aim.from().add(0, -0.25, 0).add(aim.dir().scale(0.8));
        Vec3 to = aim.end();
        Vec3 n = to.subtract(from).normalize();
        boolean hit = aimTargets > 0;
        int color = hit ? 0xC0FF5030 : 0x907CE0D0;
        PoseStack.Pose last = pose.last();
        lines.addVertex(last, (float) from.x, (float) from.y, (float) from.z).setColor(color).setNormal(last, (float) n.x, (float) n.y, (float) n.z);
        lines.addVertex(last, (float) to.x, (float) to.y, (float) to.z).setColor(color).setNormal(last, (float) n.x, (float) n.y, (float) n.z);
        List<LivingEntity> hits = aim.hits();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (int i = 0; i < aimTargets; i++) {
            LivingEntity e = hits.get(i);
            Vec3 shift = e.getPosition(partial).subtract(e.position());
            AABB box = e.getBoundingBox().move(shift).inflate(0.05);
            LevelRenderer.renderLineBox(pose, lines, box, 1.0f, 0.31f, 0.19f, 0.9f);
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }
}
