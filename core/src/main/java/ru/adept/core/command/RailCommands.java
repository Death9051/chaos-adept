package ru.adept.core.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import ru.adept.core.api.event.AdeptEvents;
import ru.adept.core.api.event.ArtifactEvent;
import ru.adept.core.artifact.GaussLook;
import ru.adept.core.artifact.RailEvents;
import ru.adept.core.artifact.RailGunItem;
import ru.adept.core.artifact.RailStats;
import ru.adept.core.base.Molten;
import ru.adept.core.data.ArtifactProgress;
import ru.adept.core.registry.ModRegistries;
import ru.adept.core.table.TableActions;

import java.util.Locale;

/**
 * Отладочные команды рельсы:
 * {@code /adept rail} — свойства по прокачке и состояние рельсы в руке;
 * {@code /adept rail step <сегмент> <base|add|apex> <0–3>} — ступень пути или вершина (с событиями, как со стола);
 * {@code /adept rail charge <число>} — электричество; {@code /adept rail type <next|prev>} — тип болтов, как Shift + колесо;
 * {@code /adept rail fire} — выстрел без заряда конденсатора.
 * Облик целиком (все сегменты разом) — {@code /adept artifact rail}.
 */
final class RailCommands {
    private RailCommands() {
    }

    private interface Action {
        int run(ServerPlayer player, ItemStack gun);
    }

    static LiteralArgumentBuilder<CommandSourceStack> rail() {
        LiteralArgumentBuilder<CommandSourceStack> step = Commands.literal("step");
        for (GaussLook.Segment s : GaussLook.RAIL) {
            LiteralArgumentBuilder<CommandSourceStack> seg = Commands.literal(s.id());
            for (String path : new String[]{"base", "add", "apex"}) {
                seg.then(Commands.literal(path).then(Commands.argument("value", IntegerArgumentType.integer(0, 3))
                        .executes(ctx -> setStep(ctx, s, path, IntegerArgumentType.getInteger(ctx, "value")))));
            }
            step.then(seg);
        }
        return Commands.literal("rail")
                .executes(RailCommands::show)
                .then(step)
                .then(Commands.literal("charge").then(Commands.argument("value", IntegerArgumentType.integer(0, 100000))
                        .executes(ctx -> held(ctx, (player, gun) -> {
                            RailGunItem.setCharge(gun, IntegerArgumentType.getInteger(ctx, "value"));
                            return reply(ctx, "Заряд рельсы: " + RailGunItem.charge(gun) + " из " + RailGunItem.capacity(gun));
                        }))))
                .then(Commands.literal("type")
                        .then(Commands.literal("next").executes(ctx -> type(ctx, 1)))
                        .then(Commands.literal("prev").executes(ctx -> type(ctx, -1))))
                .then(Commands.literal("fire").executes(ctx -> held(ctx, (player, gun) ->
                        reply(ctx, RailGunItem.fire((ServerLevel) player.level(), player, gun) ? "Выстрел" : "Выстрела нет: болты или электричество"))));
    }

    /** Действие с рельсой в руке; её облик сначала сверяется с прогрессом игрока. */
    private static int held(CommandContext<CommandSourceStack> ctx, Action action) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ItemStack gun = player.getMainHandItem();
        if (!(gun.getItem() instanceof RailGunItem)) {
            return reply(ctx, "Рельсы в руке нет");
        }
        RailGunItem.setLook(gun, RailStats.of(player).look());
        return action.run(player, gun);
    }

    private static int type(CommandContext<CommandSourceStack> ctx, int direction) throws CommandSyntaxException {
        return held(ctx, (player, gun) -> {
            RailGunItem.switchType(player, gun, direction);
            String type = RailGunItem.template(gun);
            return reply(ctx, "Тип болтов: " + (type.isEmpty() ? "любые" : type) + ", барабан " + RailGunItem.drum(gun));
        });
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return held(ctx, (player, gun) -> {
            RailStats s = RailStats.of(player);
            StringBuilder steps = new StringBuilder();
            for (GaussLook.Segment seg : GaussLook.RAIL) {
                steps.append(seg.id()).append(' ').append(s.base(seg)).append('/').append(s.add(seg)).append(s.apex(seg) ? "+" : "").append("  ");
            }
            long now = player.level().getGameTime();
            return reply(ctx, String.format(Locale.ROOT,
                    "Рельса: %s%nурон ×%.2f, целей %d, потеря %.0f%%, мимо брони %.0f%%, дальность %.0f, заряд %.1f т., подача %d т., вскидывание %d т.%n"
                            + "электричество %d из %d, запасных зарядов %d из %d, барабан %s (мест %d), следов %d",
                    steps.toString().trim(), s.damageMul(), s.targets(Molten.IRON), 100 * s.falloff(), 100 * s.armorThrough(), s.range(),
                    s.chargeTicks(), s.feedTicks(), s.drawTicks(), RailGunItem.charge(gun), s.capacity(),
                    RailGunItem.spares(gun, s, now), s.spares(), RailGunItem.drum(gun), s.drumSize(), RailEvents.trails(player)));
        });
    }

    private static int setStep(CommandContext<CommandSourceStack> ctx, GaussLook.Segment s, String path, int value) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        String key = switch (path) {
            case "base" -> s.key(0);
            case "add" -> s.key(1);
            default -> s.apexKey();
        };
        int v = "apex".equals(path) ? Math.min(1, value) : value;
        ArtifactProgress p = player.getData(ModRegistries.ARTIFACT_PROGRESS).withStep(TableActions.RAIL_BUILT, 1);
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
