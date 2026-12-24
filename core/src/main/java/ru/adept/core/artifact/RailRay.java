package ru.adept.core.artifact;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Луч рельсы: мгновенная линия от глаз до блока или до предела дальности и все, кто на ней стоит, от ближнего
 * к дальнему. Один расчёт для выстрела на сервере и для линии «Сканера» на клиенте.
 */
public record RailRay(Vec3 from, Vec3 dir, Vec3 end, boolean block, List<LivingEntity> hits) {
    /** На столько блоков луч «толще» точки. */
    private static final double WIDTH = 0.3;

    public static RailRay trace(Level level, Player player, Vec3 dir, double range) {
        Vec3 from = player.getEyePosition();
        Vec3 end = from.add(dir.scale(loaded(level, from, dir, range)));
        HitResult hit = level.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        boolean block = hit.getType() != HitResult.Type.MISS;
        Vec3 stop = block ? hit.getLocation() : end;
        List<LivingEntity> hits = new java.util.ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, new AABB(from, stop).inflate(1.0),
                e -> e != player && e.isAlive() && !e.isSpectator() && touches(e, from, stop)));
        hits.sort(Comparator.comparingDouble(e -> e.distanceToSqr(from)));
        return new RailRay(from, dir, stop, block, hits);
    }

    /** Луч не идёт в незагруженные чанки: иначе дальний выстрел заставил бы сервер их грузить. */
    private static double loaded(Level level, Vec3 from, Vec3 dir, double range) {
        for (double d = 8; d < range + 8; d += 8) {
            double at = Math.min(d, range);
            if (!level.hasChunkAt(BlockPos.containing(from.add(dir.scale(at))))) {
                return Math.max(0, at - 8);
            }
        }
        return range;
    }

    static boolean touches(LivingEntity e, Vec3 from, Vec3 to) {
        AABB box = e.getBoundingBox().inflate(WIDTH);
        return box.contains(from) || box.clip(from, to).isPresent();
    }

    /** Точка входа луча в цель. */
    public Optional<Vec3> entry(LivingEntity e) {
        return e.getBoundingBox().inflate(WIDTH).clip(from, end);
    }
}
