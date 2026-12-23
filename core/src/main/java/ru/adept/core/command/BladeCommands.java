package ru.adept.core.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import ru.adept.core.api.event.AdeptEvents;
import ru.adept.core.api.event.ArtifactEvent;
import ru.adept.core.artifact.BladeFoci;
import ru.adept.core.artifact.BladeStats;
import ru.adept.core.artifact.EnergyBladeItem;
import ru.adept.core.artifact.GaussLook;
import ru.adept.core.data.ArtifactProgress;
import ru.adept.core.focus.FocusCrystal;
import ru.adept.core.focus.FocusItem;
import ru.adept.core.focus.Resonance;
import ru.adept.core.registry.ModRegistries;
import ru.adept.core.table.TableActions;

import java.util.Locale;

/**
 * Отладочные команды энергоклинка (срез 4): {@code /adept blade} — свойства по прокачке;
 * {@code /adept blade step <сегмент> <base|add|apex> <0–3>} — ступень или вершина (с событиями, как со стола);
 * {@code /adept blade power <электричество> <мана>} — запасы клинка в руке;
 * {@code /adept blade foci <резонанс>} — фокусы резонанса в гнёзда клинка в руке.
 */
final class BladeCommands {
    private BladeCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> blade() {
        LiteralArgumentBuilder<CommandSourceStack> step = Commands.literal("step");
        for (GaussLook.Segment s : GaussLook.BLADE) {
            LiteralArgumentBuilder<CommandSourceStack> seg = Commands.literal(s.id());
            for (String path : new String[]{"base", "add", "apex"}) {
                String key = "base".equals(path) ? s.key(0) : "add".equals(path) ? s.key(1) : s.apexKey();
                seg.then(Commands.literal(path).then(Commands.argument("value", IntegerArgumentType.integer(0, "apex".equals(path) ? 1 : 3))
                        .executes(ctx -> setStep(ctx, key, IntegerArgumentType.getInteger(ctx, "value")))));
            }
            step.then(seg);
        }
        LiteralArgumentBuilder<CommandSourceStack> foci = Commands.literal("foci");
        for (Resonance r : Resonance.values()) {
            // Собрать резонанс целиком: фокусы из кварца сразу в гнёздах, без учёта их числа.
            foci.then(Commands.literal(r.id()).executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                ItemStack blade = player.getMainHandItem();
                if (!(blade.getItem() instanceof EnergyBladeItem)) {
                    return reply(ctx, "Энергоклинка в руке нет");
                }
                var crystal = FocusCrystal.byId(FocusCrystal.QUARTZ);
                if (crystal.isEmpty()) {
                    return reply(ctx, "Кварца нет в списке кристаллов конфига");
                }
                var tag = EnergyBladeItem.data(blade);
                BladeFoci.put(tag, BladeFoci.chain(tag), r.cuts().stream().map(c -> FocusItem.create(c, crystal.get())).toList());
                blade.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA, net.minecraft.world.item.component.CustomData.of(tag));
                return reply(ctx, "В гнёздах резонанс " + r.id());
            }));
        }
        return Commands.literal("blade")
                .then(foci)
                .executes(BladeCommands::show)
                .then(step)
                .then(Commands.literal("power").then(Commands.argument("charge", IntegerArgumentType.integer(0, 100000))
                        .then(Commands.argument("mana", IntegerArgumentType.integer(0, 100000)).executes(ctx -> {
                            ServerPlayer player = ctx.getSource().getPlayerOrException();
                            ItemStack blade = player.getMainHandItem();
                            if (!(blade.getItem() instanceof EnergyBladeItem)) {
                                return reply(ctx, "Энергоклинка в руке нет");
                            }
                            EnergyBladeItem.setLook(blade, BladeStats.of(player).look());
                            EnergyBladeItem.setCharge(blade, IntegerArgumentType.getInteger(ctx, "charge"));
                            EnergyBladeItem.setMana(blade, IntegerArgumentType.getInteger(ctx, "mana"));
                            return reply(ctx, "Клинок: электричество " + EnergyBladeItem.charge(blade) + ", мана " + EnergyBladeItem.mana(blade));
                        }))));
    }

    private static int show(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BladeStats s = BladeStats.of(ctx.getSource().getPlayerOrException());
        StringBuilder steps = new StringBuilder();
        for (GaussLook.Segment seg : GaussLook.BLADE) {
            steps.append(seg.id()).append(' ').append(s.base(seg)).append('/').append(s.add(seg)).append(s.apex(seg) ? "+" : "").append("  ");
        }
        return reply(ctx, String.format(Locale.ROOT, "Клинок: %s%nурон %.2f, скорость ×%.2f, досягаемость +%.2f, запас %d / %d, синхрон от %.0f%% (+%.0f%% скорости, +%.0f%% урона)",
                steps.toString().trim(), s.damage(), s.speed(), s.reach(false), s.capacity(), s.manaCapacity(),
                100 * s.syncThreshold(), 100 * s.syncSpeed(), 100 * s.syncDamage()));
    }

    private static int setStep(CommandContext<CommandSourceStack> ctx, String key, int value) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ArtifactProgress p = player.getData(ModRegistries.ARTIFACT_PROGRESS).withStep(TableActions.BLADE_BUILT, 1);
        boolean up = value > p.step(key);
        player.setData(ModRegistries.ARTIFACT_PROGRESS, p.withStep(key, value));
        if (up) {
            AdeptEvents.post(new ArtifactEvent.StepUnlocked(player, key, value));
        }
        return reply(ctx, "Ступень " + key + " = " + value);
    }

    private static int reply(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
