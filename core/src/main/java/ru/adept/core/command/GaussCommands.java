package ru.adept.core.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import ru.adept.core.api.event.AdeptEvents;
import ru.adept.core.api.event.ArtifactEvent;
import ru.adept.core.artifact.GaussGunItem;
import ru.adept.core.artifact.GaussLook;
import ru.adept.core.artifact.GaussStats;
import ru.adept.core.data.ArtifactProgress;
import ru.adept.core.registry.ModRegistries;
import ru.adept.core.table.TableActions;

import java.util.Locale;

/**
 * Отладочные команды гаусс-пушки (срез 4):
 * {@code /adept gauss} — свойства по прокачке у пушки в руке;
 * {@code /adept gauss step <сегмент> <base|add|apex> <0–3>} — ступень пути или вершина (с событиями, как со стола);
 * {@code /adept gauss heat <0–100>} и {@code /adept gauss charge <число>} — нагрев и заряд пушки в руке.
 * Облик целиком (все сегменты разом) — {@code /adept artifact gauss}.
 */
final class GaussCommands {
    private GaussCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> gauss() {
        LiteralArgumentBuilder<CommandSourceStack> step = Commands.literal("step");
        for (GaussLook.Segment s : GaussLook.SEGMENTS) {
            LiteralArgumentBuilder<CommandSourceStack> seg = Commands.literal(s.id());
            for (String path : new String[]{"base", "add", "apex"}) {
                seg.then(Commands.literal(path).then(Commands.argument("value", IntegerArgumentType.integer(0, 3))
                        .executes(ctx -> setStep(ctx, s, path, IntegerArgumentType.getInteger(ctx, "value")))));
            }
            step.then(seg);
        }
        return Commands.literal("gauss")
                .executes(GaussCommands::show)
                .then(step)
                .then(Commands.literal("heat").then(Commands.argument("percent", IntegerArgumentType.integer(0, 100)).executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    ItemStack gun = player.getMainHandItem();
                    if (!(gun.getItem() instanceof GaussGunItem)) {
                        return reply(ctx, "Гаусс-пушки в руке нет");
                    }
                    var tag = GaussGunItem.data(gun);
                    tag.putDouble("heat", IntegerArgumentType.getInteger(ctx, "percent") / 100.0);
                    tag.putLong("heat_time", player.level().getGameTime());
                    tag.remove("overheat_until");
                    gun.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
                    return reply(ctx, "Нагрев: " + IntegerArgumentType.getInteger(ctx, "percent") + "%");
                })))
                .then(Commands.literal("charge").then(Commands.argument("value", IntegerArgumentType.integer(0, 100000)).executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    ItemStack gun = player.getMainHandItem();
                    if (!(gun.getItem() instanceof GaussGunItem)) {
                        return reply(ctx, "Гаусс-пушки в руке нет");
                    }
                    GaussGunItem.setLook(gun, GaussStats.of(player).look());
                    GaussGunItem.setCharge(gun, IntegerArgumentType.getInteger(ctx, "value"));
                    return reply(ctx, "Заряд: " + GaussGunItem.charge(gun) + " из " + GaussGunItem.capacity(gun));
                })));
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        GaussStats s = GaussStats.of(player);
        StringBuilder steps = new StringBuilder();
        for (GaussLook.Segment seg : GaussLook.SEGMENTS) {
            steps.append(seg.id()).append(' ').append(s.base(seg)).append('/').append(s.add(seg)).append(s.apex(seg) ? "+" : "").append("  ");
        }
        return reply(ctx, String.format(Locale.ROOT,
                "Гаусс: %s%nтемп %.1f/с, дальность %.0f, разброс %.2f°, подброс %.2f°, выстрел %.2f эл., нагрев %.3f, остывание %.3f/с, запас %d, магазин %d, слабая точка +%.0f%%",
                steps.toString().trim(), s.fireRate(), s.range(), s.spread(false), s.recoil(), s.shotCost(), s.heatPerShot(),
                s.coolPerSecond(), s.capacity(), s.magazineSize(), 100 * s.weakBonus()));
    }

    private static int setStep(CommandContext<CommandSourceStack> ctx, GaussLook.Segment s, String path, int value)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String key = switch (path) {
            case "base" -> s.key(0);
            case "add" -> s.key(1);
            default -> s.apexKey();
        };
        int v = "apex".equals(path) ? Math.min(1, value) : value;
        ArtifactProgress p = player.getData(ModRegistries.ARTIFACT_PROGRESS).withStep(TableActions.GAUSS_BUILT, 1);
        boolean up = v > p.step(key);
        player.setData(ModRegistries.ARTIFACT_PROGRESS, p.withStep(key, v));
        if (up) {
            AdeptEvents.post(new ArtifactEvent.StepUnlocked(player, key, v));
        }
        return reply(ctx, "Ступень " + key + " = " + v);
    }

    private static int reply(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
