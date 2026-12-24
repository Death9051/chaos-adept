package ru.adept.core.artifact;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import ru.adept.core.AdeptCore;

/** Shift + колесо с рельсой в руке: клиент просит сервер взять следующий (+1) или предыдущий (−1) тип болтов. */
public record RailTypePayload(boolean forward) implements CustomPacketPayload {
    public static final Type<RailTypePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(AdeptCore.MOD_ID, "rail_type"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RailTypePayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, RailTypePayload::forward, RailTypePayload::new);

    @Override
    public Type<RailTypePayload> type() {
        return TYPE;
    }

    @EventBusSubscriber(modid = AdeptCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        private Registration() {
        }

        @SubscribeEvent
        public static void register(RegisterPayloadHandlersEvent event) {
            event.registrar("1").playToServer(TYPE, CODEC, (payload, context) ->
                    RailGunItem.switchType(context.player(), context.player().getMainHandItem(), payload.forward() ? 1 : -1));
        }
    }
}
