package ru.adept.core.focus;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import ru.adept.core.AdeptCore;
import ru.adept.core.artifact.BladeCombat;
import ru.adept.core.config.WeaponFocusConfig;
import ru.adept.core.mana.SoulStrength;
import ru.adept.core.rune.RuneScheduler;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Действие фокусов оружия и резонансов на цель. Кто и когда их запускает, решает оружие (клинок — {@link BladeCombat});
 * здесь только эффекты, все из ванильных средств. Метки на цели лежат в её данных до времени {@code *_until}.
 */
@EventBusSubscriber(modid = AdeptCore.MOD_ID)
public final class WeaponFocuses {
    private static final String MARK = "adept_mark_until";
    private static final String MARK_POWER = "adept_mark_power";
    private static final String FEAR = "adept_fear_until";
    private static final String FEAR_NEXT = "adept_fear_next";
    private static final String STUN_NEXT = "adept_stun_next";
    private static final String HARPOON = "adept_harpoon_until";
    private static final String IMPOTENT = "adept_impotent_until";
    private static final String IMPOTENT_NEXT = "adept_impotent_next";

    private WeaponFocuses() {
    }

    // ---- состояние цели ----

    private static boolean active(LivingEntity e, String key) {
        return e.getPersistentData().getLong(key) > e.level().getGameTime();
    }

    private static void until(LivingEntity e, String key, double ticks) {
        e.getPersistentData().putLong(key, e.level().getGameTime() + Math.round(ticks));
    }

    public static boolean marked(LivingEntity e) {
        return active(e, MARK);
    }

    public static boolean feared(LivingEntity e) {
        return active(e, FEAR);
    }

    /** Подтянутая «Гарпуном» цель: прибавка урона следующего удара, 0 — нет. Снимается сразу. */
    public static double takeHarpoon(LivingEntity e) {
        if (!active(e, HARPOON)) {
            return 0;
        }
        e.getPersistentData().remove(HARPOON);
        return WeaponFocusConfig.HARPOON_CRIT.get();
    }

    // ---- фокусы ----

    /** Один фокус по цели. {@code power} — сила кристалла (у «Перехлёста» — половина), {@code damage} — нанесённый урон. */
    public static void apply(ServerLevel level, Player player, LivingEntity target, FocusCut cut, double power, double damage,
                             Set<Resonance> resonances, double resonancePower) {
        switch (cut) {
            case STEAL -> player.heal((float) (damage * WeaponFocusConfig.STEAL_SHARE.get() * power));
            case EXECUTE -> {
                boolean verdict = resonances.contains(Resonance.VERDICT) && marked(target);
                double below = verdict ? Math.max(WeaponFocusConfig.VERDICT_BELOW.get(), WeaponFocusConfig.EXECUTE_BELOW.get() * power)
                        : WeaponFocusConfig.EXECUTE_BELOW.get() * power;
                if (target.isAlive() && SoulStrength.of(target) != SoulStrength.GUARDIAN && target.getHealth() < target.getMaxHealth() * below) {
                    // На следующем тике: сейчас ещё идёт обработка самого удара, и смерть внутри неё сработала бы дважды.
                    RuneScheduler.later(level, 1, () -> execute(level, player, target, resonances, resonancePower));
                }
            }
            case DISARM -> {
                int ticks = (int) Math.round(WeaponFocusConfig.DISARM_TICKS.get() * power);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, resonances.contains(Resonance.LEECH) ? 1 : 0), player);
                if (resonances.contains(Resonance.LEECH)) {
                    player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, (int) Math.round(WeaponFocusConfig.LEECH_TICKS.get() * resonancePower), 0));
                }
            }
            case FEAR -> {
                // С «Паникой» цель бежит, только очнувшись от оглушения.
                if (!resonances.contains(Resonance.PANIC)) {
                    fear(level, player, target, power, false);
                }
            }
            case MARK -> {
                until(target, MARK, WeaponFocusConfig.MARK_TICKS.get() * power);
                target.getPersistentData().putDouble(MARK_POWER, power);
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, (int) Math.round(WeaponFocusConfig.MARK_TICKS.get() * power), 0, false, false), player);
                if (resonances.contains(Resonance.IMPOTENCE) && !active(target, IMPOTENT_NEXT)) {
                    until(target, IMPOTENT, WeaponFocusConfig.IMPOTENCE_TICKS.get() * resonancePower);
                    until(target, IMPOTENT_NEXT, WeaponFocusConfig.IMPOTENCE_COOLDOWN.get());
                }
            }
            case STUN -> {
                if (stun(level, player, target, power) && resonances.contains(Resonance.PANIC)) {
                    int wake = (int) Math.round(WeaponFocusConfig.STUN_TICKS.get() * power);
                    RuneScheduler.later(level, wake + 1, () -> {
                        if (target.isAlive()) {
                            fear(level, player, target, resonancePower, true);
                            for (LivingEntity e : around(level, player, target, WeaponFocusConfig.PANIC_RADIUS.get())) {
                                fear(level, player, e, resonancePower, true);
                            }
                        }
                    });
                }
            }
            case PULL -> {
                around(level, player, target, WeaponFocusConfig.PULL_RADIUS.get()).stream()
                        .min(Comparator.comparingDouble(e -> e.distanceToSqr(player)))
                        .ifPresent(e -> pull(level, player, e, resonances.contains(Resonance.HARPOON), resonancePower));
            }
            default -> {
                // Огранки лёгкой брони в оружие не ставятся.
            }
        }
    }

    /** «Охота»: удар подтягивает помеченную цель, где бы она ни была в радиусе. */
    public static void hunt(ServerLevel level, Player player, LivingEntity except, boolean harpoon, double power) {
        for (LivingEntity e : around(level, player, player, WeaponFocusConfig.HUNT_RADIUS.get() * power)) {
            if (e != except && marked(e)) {
                pull(level, player, e, harpoon, power);
            }
        }
    }

    /** «Хищник»: поверженная помеченная цель отдаёт игроку скорость и силу. */
    public static void predator(Player player, double power) {
        int ticks = (int) Math.round(WeaponFocusConfig.PREDATOR_TICKS.get() * power);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 0));
        player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, ticks, 0));
    }

    private static void execute(ServerLevel level, Player player, LivingEntity target, Set<Resonance> resonances, double power) {
        if (!target.isAlive() || target.isRemoved()) {
            return;
        }
        boolean wasMarked = marked(target);
        BladeCombat.execute(level, player, target);
        if (target.isAlive()) {
            return;
        }
        level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.5), target.getZ(), 20, 0.3, 0.5, 0.3, 0.3);
        level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0f, 0.6f);
        if (resonances.contains(Resonance.FEAST)) {
            player.heal((float) (WeaponFocusConfig.FEAST_HEAL.get() * power));
        }
        boolean slaughter = resonances.contains(Resonance.SLAUGHTER);
        if (slaughter || resonances.contains(Resonance.RETRIBUTION)) {
            for (LivingEntity e : around(level, player, target, WeaponFocusConfig.RETRIBUTION_RADIUS.get())) {
                fear(level, player, e, power, true);
            }
        }
        if (slaughter) {
            around(level, player, target, WeaponFocusConfig.PULL_RADIUS.get() * power).stream()
                    .min(Comparator.comparingDouble(e -> e.distanceToSqr(player)))
                    .ifPresent(e -> pull(level, player, e, false, power));
        }
        if (wasMarked && resonances.contains(Resonance.PREDATOR)) {
            predator(player, power);
        }
    }

    // ---- эффекты ----

    /** Враг для эффектов, которые сами выбирают цель: монстр или моб, который сейчас нападает на игрока. Жители и скот — нет. */
    public static boolean hostile(LivingEntity e, Player player) {
        return e instanceof Enemy || e instanceof Mob mob && mob.getTarget() == player;
    }

    private static List<LivingEntity> around(ServerLevel level, Player player, LivingEntity center, double radius) {
        return BladeCombat.enemies(level, player, center.getBoundingBox().inflate(radius)).stream()
                .filter(e -> e != center && hostile(e, player) && e.distanceToSqr(center) <= radius * radius).toList();
    }

    /** Оглушение не чаще перезарядки на одну цель: иначе быстрый клинок держал бы её вечно. */
    private static boolean stun(ServerLevel level, Player player, LivingEntity target, double power) {
        if (active(target, STUN_NEXT)) {
            return false;
        }
        int ticks = (int) Math.round(WeaponFocusConfig.STUN_TICKS.get() * power);
        until(target, STUN_NEXT, WeaponFocusConfig.STUN_COOLDOWN.get());
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, ticks, 9), player);
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks, 9), player);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, target.getX(), target.getY(0.9), target.getZ(), 10, 0.3, 0.2, 0.3, 0.02);
        return true;
    }

    /** Страх: моб бросает цель и бежит от игрока. Стражи узлов и не-мобы не боятся. */
    private static void fear(ServerLevel level, Player player, LivingEntity target, double power, boolean force) {
        if (!(target instanceof Mob mob) || SoulStrength.of(target) == SoulStrength.GUARDIAN || !force && active(target, FEAR_NEXT)) {
            return;
        }
        int ticks = (int) Math.round(WeaponFocusConfig.FEAR_TICKS.get() * power);
        until(target, FEAR, ticks);
        until(target, FEAR_NEXT, WeaponFocusConfig.FEAR_COOLDOWN.get());
        mob.setTarget(null);
        RuneScheduler.repeat(level, 10, Math.max(1, ticks / 10), () -> {
            if (mob.isAlive() && feared(mob)) {
                Vec3 away = mob.position().subtract(player.position()).multiply(1, 0, 1);
                away = away.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : away.normalize();
                mob.getNavigation().moveTo(mob.getX() + away.x * 8, mob.getY(), mob.getZ() + away.z * 8, 1.4);
                level.sendParticles(ParticleTypes.SMOKE, mob.getX(), mob.getY(1.0), mob.getZ(), 3, 0.2, 0.1, 0.2, 0.01);
            }
        });
    }

    /** Подтянуть врага к игроку; с «Гарпуном» он ещё оглушён, а следующий удар по нему сильнее. */
    private static void pull(ServerLevel level, Player player, LivingEntity e, boolean harpoon, double power) {
        Vec3 to = player.position().subtract(e.position());
        double distance = to.length();
        if (distance > 1.5) {
            e.setDeltaMovement(to.normalize().scale(Math.min(1.8, distance * 0.25)).add(0, 0.2, 0));
            e.hurtMarked = true;
        }
        if (harpoon) {
            stun(level, player, e, power);
            until(e, HARPOON, 60 * power);
        }
        level.sendParticles(ParticleTypes.ENCHANT, e.getX(), e.getY(0.5), e.getZ(), 10, 0.3, 0.3, 0.3, 0.3);
    }

    // ---- события ----

    /** Метка усиливает урон из любых источников; «Бессилие» не даёт цели ранить. */
    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) {
            return;
        }
        if (event.getSource().getEntity() instanceof LivingEntity attacker && active(attacker, IMPOTENT)) {
            event.setCanceled(true);
            return;
        }
        if (marked(target)) {
            CompoundTag d = target.getPersistentData();
            event.setAmount((float) (event.getAmount() * (1.0 + WeaponFocusConfig.MARK_DAMAGE.get() * d.getDouble(MARK_POWER))));
        }
    }

    /** Напуганный моб не берёт новую цель. */
    @SubscribeEvent
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getNewAboutToBeSetTarget() != null && !event.getEntity().level().isClientSide && feared(event.getEntity())) {
            event.setCanceled(true);
        }
    }
}
