package ru.adept.core.artifact;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ru.adept.core.AdeptCore;
import ru.adept.core.config.RailConfig;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * То, что остаётся после выстрела рельсы: «Ионный след» (вершина ствола) — заряженная линия, которая бьёт пересекающих
 * её врагов, и «Метка» (вершина прицела) — пробитая цель получает больше урона от хозяина рельсы.
 */
@EventBusSubscriber(modid = AdeptCore.MOD_ID)
public final class RailEvents {
    private static final String MARK = "adept_rail_mark";
    private static final String MARK_UNTIL = "adept_rail_mark_until";
    private static final List<Trail> TRAILS = new ArrayList<>();

    private record Trail(ResourceKey<Level> level, UUID owner, Vec3 from, Vec3 to, long start, long until) {
    }

    private RailEvents() {
    }

    // ---- «Метка» ----

    static void mark(LivingEntity target, Player player) {
        CompoundTag d = target.getPersistentData();
        int ticks = RailConfig.MARK_TICKS.get();
        d.putUUID(MARK, player.getUUID());
        d.putLong(MARK_UNTIL, target.level().getGameTime() + ticks);
        target.addEffect(new MobEffectInstance(MobEffects.GLOWING, ticks, 0, false, false), player);
    }

    /** Помечена ли цель этим игроком. */
    public static boolean marked(LivingEntity target, Player player) {
        CompoundTag d = target.getPersistentData();
        return d.hasUUID(MARK) && d.getUUID(MARK).equals(player.getUUID()) && d.getLong(MARK_UNTIL) > target.level().getGameTime();
    }

    @SubscribeEvent
    public static void onDamage(LivingIncomingDamageEvent event) {
        if (!event.getEntity().level().isClientSide && event.getSource().getEntity() instanceof Player player
                && marked(event.getEntity(), player)) {
            event.setAmount((float) (event.getAmount() * (1.0 + RailConfig.MARK_DAMAGE.get())));
        }
    }

    // ---- «Ионный след» ----

    static void trail(ServerLevel level, Player player, Vec3 from, Vec3 to) {
        long now = level.getGameTime();
        TRAILS.add(new Trail(level.dimension(), player.getUUID(), from, to, now, now + RailConfig.TRAIL_TICKS.get()));
    }

    /** Сколько следов сейчас держит игрок (для команды и тестов). */
    public static int trails(Player player) {
        return (int) TRAILS.stream().filter(t -> t.owner.equals(player.getUUID())).count();
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (TRAILS.isEmpty()) {
            return;
        }
        MinecraftServer server = event.getServer();
        for (Iterator<Trail> it = TRAILS.iterator(); it.hasNext(); ) {
            Trail t = it.next();
            ServerLevel level = server.getLevel(t.level);
            if (level == null || level.getGameTime() > t.until) {
                it.remove();
                continue;
            }
            long age = level.getGameTime() - t.start;
            if (age > 0 && age % RailConfig.TRAIL_PERIOD.get() == 0) {
                // Хозяин вышел или сменил измерение: след догорает без урона.
                burn(level, level.getPlayerByUUID(t.owner), t.from, t.to);
            }
        }
    }

    /** Один удар следа по всем врагам на линии (вынесен для тестов). */
    public static void burn(ServerLevel level, Player owner, Vec3 from, Vec3 to) {
        int steps = (int) Math.max(2, from.distanceTo(to));
        for (int s = 1; s <= steps; s++) {
            Vec3 p = from.lerp(to, s / (double) steps);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0.05, 0.05, 0.05, 0.0);
        }
        if (owner == null) {
            return;
        }
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(1.0),
                e -> RailGunItem.enemy(e, owner) && RailRay.touches(e, from, to))) {
            e.invulnerableTime = 0;
            e.hurt(level.damageSources().playerAttack(owner), RailConfig.TRAIL_DAMAGE.get().floatValue());
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        TRAILS.clear();
    }
}
