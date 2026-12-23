package ru.adept.core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import ru.adept.core.AdeptCore;
import ru.adept.core.artifact.GaussGunItem;

/**
 * Клиентская часть гаусс-пушки: подброс прицела, приближение («Линза» I: присев ×2, дольше секунды ×4),
 * один выстрел на нажатие без автоогня и обычная скорость ходьбы при автоогне.
 * Только поворот камеры и множитель поля зрения, без своих шейдеров (совместимо с Iris).
 */
@EventBusSubscriber(modid = AdeptCore.MOD_ID, value = Dist.CLIENT)
public final class GaussClient {
    private static int sneakTicks;
    /** Счётчик выстрелов пушки в руке и её слот на прошлом тике: рост счётчика — был выстрел. */
    private static int lastShots = -1;
    private static int lastSlot = -1;
    /** Кнопку отпускали после прошлого выстрела. */
    private static boolean released = true;

    private GaussClient() {
    }

    private static boolean holds(LocalPlayer player) {
        return player != null && player.getMainHandItem().getItem() instanceof GaussGunItem;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (!mc.options.keyUse.isDown()) {
            released = true;
        }
        if (!holds(player)) {
            sneakTicks = 0;
            lastShots = -1;
            return;
        }
        sneakTicks = player.isShiftKeyDown() ? sneakTicks + 1 : 0;
        ItemStack stack = player.getMainHandItem();
        int shots = GaussGunItem.shots(stack);
        int slot = player.getInventory().selected;
        // Подброс — по счётчику из данных предмета: ровно один раз на каждый выстрел, который подтвердил сервер.
        if (lastShots >= 0 && slot == lastSlot && shots > lastShots) {
            player.setXRot(Math.max(-90f, player.getXRot() - (float) GaussGunItem.stats(stack).recoil()));
        }
        lastShots = shots;
        lastSlot = slot;
    }

    /** Без «Темпа» II зажатая кнопка не стреляет сама: ванильный повтор использования гасится до отпускания. */
    @SubscribeEvent
    public static void onUseKey(InputEvent.InteractionKeyMappingTriggered event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND || !holds(player) || player.isShiftKeyDown()
                || GaussGunItem.stats(player.getMainHandItem()).autoFire()) {
            return;
        }
        if (released) {
            released = false;
        } else {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    /** Автоогонь — это «использование предмета», а оно впятеро замедляет ходьбу: возвращаем обычную скорость. */
    @SubscribeEvent
    public static void onMove(MovementInputUpdateEvent event) {
        if (event.getEntity().isUsingItem() && !event.getEntity().isPassenger()
                && event.getEntity().getUseItem().getItem() instanceof GaussGunItem) {
            event.getInput().leftImpulse *= 5.0f;
            event.getInput().forwardImpulse *= 5.0f;
        }
    }

    @SubscribeEvent
    public static void onFov(ComputeFovModifierEvent event) {
        ItemStack stack = event.getPlayer().getMainHandItem();
        if (sneakTicks <= 0 || !(stack.getItem() instanceof GaussGunItem)) {
            return;
        }
        double zoom = GaussGunItem.stats(stack).zoom(sneakTicks);
        if (zoom > 1.0) {
            event.setNewFovModifier((float) (event.getNewFovModifier() / zoom));
        }
    }
}
