package ru.adept.core.artifact;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import ru.adept.core.AdeptCore;
import ru.adept.core.config.BladeConfig;
import ru.adept.core.config.WeaponFocusConfig;
import ru.adept.core.focus.FocusCrystal;
import ru.adept.core.focus.FocusCut;
import ru.adept.core.focus.FocusItem;
import ru.adept.core.focus.Focuses;
import ru.adept.core.focus.Resonance;
import ru.adept.core.focus.WeaponFocuses;
import ru.adept.core.mana.AccumulatorItem;
import ru.adept.core.mana.ArtifactPower;
import ru.adept.core.mana.SoulStrength;
import ru.adept.core.rune.RuneScheduler;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * Бой энергоклинком: цена удара, серии, рассечение и кровотечение, взмах, волна поля, рывок, перегрузка, возврат
 * заряда и маны. Полный удар (шкала атаки от 90%) продолжает серию; слабые торопливые удары только тратят заряд.
 */
@EventBusSubscriber(modid = AdeptCore.MOD_ID)
public final class BladeCombat {
    private static final String BLEED = "adept_blade_bleed";
    /** Замах игрока, начатый в этом тике: был ли удар полным (к моменту урона шкала атаки уже сброшена). */
    private static final Map<Player, Boolean> SWINGS = new WeakHashMap<>();
    /** Идёт дополнительный удар клинка (взмах, волна, рывок): серию и цену он не считает. */
    private static boolean extra;

    private BladeCombat() {
    }

    private static boolean holds(Player player) {
        return player.getMainHandItem().getItem() instanceof EnergyBladeItem;
    }

    private static boolean bladeHit(DamageSource source) {
        return source.is(DamageTypes.PLAYER_ATTACK) && source.getDirectEntity() instanceof Player player && holds(player);
    }

    /** Удар клинка, который не держит щит («Форма» III). Для ванильного щита и щита героев. */
    public static boolean ignoresShield(DamageSource source) {
        return bladeHit(source) && BladeStats.of((Player) source.getDirectEntity()).ignoresShield();
    }

    // ---- питание ----

    /** Хватает ли на удар: заряд, преобразователь маны накопителя или «Перелив». */
    public static boolean powered(Player player, CompoundTag tag, BladeStats stats) {
        return pay(player, tag, stats, BladeConfig.HIT_COST.get(), false);
    }

    /**
     * Заплатить {@code cost} электричества. На пустом заряде — ману накопителя через преобразователь с потерями,
     * потом, с вершиной «Перелив», ману самого клинка. {@code spend} = false — только проверить.
     */
    static boolean pay(Player player, CompoundTag tag, BladeStats stats, int cost, boolean spend) {
        double charge = tag.getDouble("charge");
        if (player.isCreative() || cost <= 0) {
            return true;
        }
        if (charge >= cost) {
            if (spend) {
                tag.putDouble("charge", charge - cost);
            }
            return true;
        }
        int mana = (int) Math.ceil(cost / (1.0 - stats.converterLoss()));
        ItemStack acc = AccumulatorItem.find(player);
        int stored = acc.isEmpty() ? 0 : AccumulatorItem.stored(acc, ArtifactPower.Resource.MANA);
        if (stored >= mana) {
            if (spend) {
                AccumulatorItem.setStored(acc, ArtifactPower.Resource.MANA, stored - mana);
            }
            return true;
        }
        double own = cost / (1.0 - BladeConfig.OVERFLOW_LOSS.get());
        if (stats.overflow() && tag.getDouble("mana") >= own) {
            if (spend) {
                tag.putDouble("mana", tag.getDouble("mana") - own);
            }
            return true;
        }
        return false;
    }

    // ---- удар ----

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAttack(AttackEntityEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !holds(player)) {
            return;
        }
        boolean full = player.getAttackStrengthScale(0.5f) >= 0.9f;
        SWINGS.put(player, full);
        // Быстрая серия бьёт чаще ванильной неуязвимости после удара: без сброса часть полных ударов пропадала бы.
        if (full && event.getTarget() instanceof LivingEntity target) {
            target.invulnerableTime = 0;
        }
    }

    /** Множитель урона сейчас: пустой клинок слабее, синхрон («Отдача» II) и перегрузка сильнее. */
    private static double damageMultiplier(Player player, CompoundTag tag, BladeStats stats, long now) {
        double m = powered(player, tag, stats) ? 1.0 : BladeConfig.EMPTY_DAMAGE.get();
        if (EnergyBladeItem.synced(tag, stats, now)) {
            m *= 1.0 + stats.syncDamage();
        }
        if (EnergyBladeItem.overloaded(tag, now)) {
            m *= 1.0 + BladeConfig.OVERLOAD_DAMAGE.get();
        }
        return m;
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide || !bladeHit(event.getSource())) {
            return;
        }
        Player player = (Player) event.getSource().getDirectEntity();
        BladeStats stats = BladeStats.of(player);
        CompoundTag tag = EnergyBladeItem.data(player.getMainHandItem());
        if (stats.armorIgnore() > 0) {
            event.addReductionModifier(DamageContainer.Reduction.ARMOR, (container, reduction) -> (float) (reduction * (1.0 - stats.armorIgnore())));
        }
        if (!extra) {
            double harpoon = 1.0 + WeaponFocuses.takeHarpoon(event.getEntity());
            event.setAmount((float) (event.getAmount() * harpoon * damageMultiplier(player, tag, stats, player.level().getGameTime())));
        }
    }

    @SubscribeEvent
    public static void onShield(LivingShieldBlockEvent event) {
        if (ignoresShield(event.getDamageSource())) {
            event.setBlocked(false);
        }
    }

    @SubscribeEvent
    public static void onDamaged(LivingDamageEvent.Post event) {
        if (extra || !(event.getEntity().level() instanceof ServerLevel level) || !bladeHit(event.getSource())) {
            return;
        }
        Player player = (Player) event.getSource().getDirectEntity();
        Boolean full = SWINGS.remove(player);
        afterHit(level, player, player.getMainHandItem(), event.getEntity(), full == null || full, event.getNewDamage());
    }

    /** Последствия удара: цена, серия, возврат, кровотечение, взмах и волна. */
    static void afterHit(ServerLevel level, Player player, ItemStack stack, LivingEntity target, boolean full, float dealt) {
        BladeStats stats = BladeStats.of(player);
        CompoundTag tag = EnergyBladeItem.data(stack);
        long now = level.getGameTime();
        boolean powered = powered(player, tag, stats);
        double damage = stats.damage() * damageMultiplier(player, tag, stats, now);
        if (powered) {
            pay(player, tag, stats, BladeConfig.HIT_COST.get(), true);
        }
        if (!full) {
            EnergyBladeItem.save(stack, tag);
            return;
        }
        // Серия: без «Танца» III смена цели начинает её заново.
        int series = EnergyBladeItem.series(tag, now);
        boolean same = tag.hasUUID("series_target") && tag.getUUID("series_target").equals(target.getUUID());
        series = series > 0 && !same && !stats.keepsSeries() ? 1 : series + 1;
        tag.putInt("series", series);
        tag.putUUID("series_target", target.getUUID());
        tag.putLong("last_hit", now);
        tag.putDouble("charge", Math.min(stats.capacity(), tag.getDouble("charge") + stats.hitRefund()));
        tag.putDouble("mana", Math.min(stats.manaCapacity(), tag.getDouble("mana") + stats.absorb(series, tier(target))));
        // Сохранить до дополнительных ударов: убийство взмахом или волной само дописывает возврат в данные клинка.
        EnergyBladeItem.save(stack, tag);
        EnergyBladeItem.animate(player, stack, BladeAnimController.strike(series, BladeConfig.SERIES_LENGTH.get(), powered && stats.wave()));
        // Фокусы питает мана: без электричества удар слабый, но эффекты работают.
        focus(level, player, stack, stats, target, series, dealt);
        if (!powered) {
            return;
        }
        if (stats.bleed() && target.isAlive()) {
            bleed(level, player, target);
        }
        if (stats.sweep()) {
            sweep(level, player, target, damage * BladeConfig.SWEEP_DAMAGE.get());
        }
        if (stats.wave() && series % BladeConfig.SERIES_LENGTH.get() == 0) {
            wave(level, player, target, damage * BladeConfig.WAVE_DAMAGE.get());
        }
    }

    /**
     * Фокусы работающей цепочки по очереди: каждому своя мана и износ. Резонансы — по огранкам целых фокусов;
     * «Перехлёст» в серии передаёт эффекты соседям цели.
     */
    private static void focus(ServerLevel level, Player player, ItemStack stack, BladeStats stats, LivingEntity target, int series, float dealt) {
        CompoundTag tag = EnergyBladeItem.data(stack);
        long now = level.getGameTime();
        int chain = BladeFoci.chain(tag);
        List<ItemStack> foci = BladeFoci.foci(tag, chain);
        if (foci.isEmpty() || tag.getLong("chain_ready") > now) {
            return;
        }
        Set<Resonance> resonances = Set.copyOf(Resonance.of(BladeFoci.cuts(foci)));
        boolean node = foci.stream().anyMatch(f -> Focuses.active(f) && FocusCrystal.NODE.equals(FocusItem.crystalId(f)));
        double resonance = node ? 1.0 + WeaponFocusConfig.NODE_BONUS.get() : 1.0;
        boolean wasMarked = WeaponFocuses.marked(target);
        List<LivingEntity> near = stats.spill() && series >= 2
                ? enemies(level, player, target.getBoundingBox().inflate(WeaponFocusConfig.SPILL_RADIUS.get())).stream().filter(e -> e != target && WeaponFocuses.hostile(e, player)).toList()
                : List.of();
        boolean fired = false;
        for (int i = 0; i < foci.size(); i++) {
            ItemStack focus = foci.get(i);
            if (!Focuses.active(focus)) {
                continue;
            }
            boolean spared = stats.sparesFoci(tag.getDouble("mana"));
            if (!payMana(player, tag, stats, WeaponFocusConfig.MANA.get() * stats.focusMana() * Focuses.manaFactor(focus))) {
                break;
            }
            fired = true;
            FocusCut cut = FocusItem.cut(focus);
            double power = FocusItem.power(focus);
            if (target.isAlive() || cut == FocusCut.STEAL || cut == FocusCut.PULL) {
                WeaponFocuses.apply(level, player, target, cut, power, dealt, resonances, resonance);
            }
            if (cut != FocusCut.STEAL && cut != FocusCut.PULL) {
                for (LivingEntity e : near) {
                    WeaponFocuses.apply(level, player, e, cut, power * WeaponFocusConfig.SPILL_POWER.get(), 0, resonances, resonance);
                }
            }
            if (!spared && player.getRandom().nextDouble() < stats.focusWear()
                    && Focuses.wear(player, focus, player.getRandom(), stats.focusCrack()) == Focuses.Wear.BROKEN) {
                foci.set(i, ItemStack.EMPTY);
            }
        }
        if (!fired) {
            return;
        }
        if (resonances.contains(Resonance.HUNT)) {
            WeaponFocuses.hunt(level, player, target, resonances.contains(Resonance.HARPOON), resonance);
        }
        if (wasMarked && !target.isAlive() && resonances.contains(Resonance.PREDATOR)) {
            WeaponFocuses.predator(player, resonance);
        }
        BladeFoci.put(tag, chain, foci);
        EnergyBladeItem.save(stack, tag);
    }

    /** Мана клинка на фокус; кончилась — с «Переливом» электричество с потерями. */
    private static boolean payMana(Player player, CompoundTag tag, BladeStats stats, double cost) {
        if (player.isCreative()) {
            return true;
        }
        if (tag.getDouble("mana") >= cost) {
            tag.putDouble("mana", tag.getDouble("mana") - cost);
            return true;
        }
        double other = cost / (1.0 - BladeConfig.OVERFLOW_LOSS.get());
        if (stats.overflow() && tag.getDouble("charge") >= other) {
            tag.putDouble("charge", tag.getDouble("charge") - other);
            return true;
        }
        return false;
    }

    /** Казнь: смертельный удар клинка мимо серии. Вызывать не внутри обработки урона той же цели. */
    public static void execute(ServerLevel level, Player player, LivingEntity target) {
        strike(level, player, target, target.getMaxHealth() * 20 + 100);
    }

    /** Сила цели для «Впитывания» III: 0 — обычная, 1 — герой или элита, 2 — страж. */
    private static int tier(LivingEntity target) {
        SoulStrength s = SoulStrength.of(target);
        return s == SoulStrength.GUARDIAN ? 2 : s == SoulStrength.STRONG ? 1 : 0;
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide || !(event.getSource().getEntity() instanceof Player player)
                || player == event.getEntity() || !holds(player)) {
            return;
        }
        ItemStack stack = player.getMainHandItem();
        BladeStats stats = BladeStats.of(player);
        CompoundTag tag = EnergyBladeItem.data(stack);
        tag.putDouble("charge", Math.min(stats.capacity(), tag.getDouble("charge") + stats.killRefund()));
        if (stats.dashResets()) {
            tag.remove("dash_until");
        }
        EnergyBladeItem.save(stack, tag);
    }

    // ---- дополнительные удары ----

    public static List<LivingEntity> enemies(ServerLevel level, Player player, AABB box) {
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> e != player && e.isAlive() && !(e instanceof Player)
                && !(e instanceof ArmorStand) && !(e instanceof TamableAnimal t && t.isTame()) && !e.isAlliedTo(player));
    }

    /** Удар клинка вне серии. Неуязвимость цели после него прежняя: следующий обычный удар не должен пропасть. */
    static void strike(ServerLevel level, Player player, LivingEntity target, double damage) {
        int before = target.invulnerableTime;
        extra = true;
        try {
            target.invulnerableTime = 0;
            target.hurt(level.damageSources().playerAttack(player), (float) damage);
        } finally {
            extra = false;
            target.invulnerableTime = before;
        }
    }

    /** Кровотечение («Кромка» III): урон раз в секунду; новый удар продлевает, а не складывает. */
    private static void bleed(ServerLevel level, Player player, LivingEntity target) {
        CompoundTag d = target.getPersistentData();
        boolean running = d.getInt(BLEED) > 0;
        d.putInt(BLEED, BladeConfig.BLEED_SECONDS.get());
        if (!running) {
            RuneScheduler.later(level, 20, () -> bleedPulse(level, player, target));
        }
    }

    private static void bleedPulse(ServerLevel level, Player player, LivingEntity target) {
        CompoundTag d = target.getPersistentData();
        int left = d.getInt(BLEED);
        if (left <= 0 || !target.isAlive() || target.isRemoved()) {
            d.remove(BLEED);
            return;
        }
        d.putInt(BLEED, left - 1);
        int before = target.invulnerableTime;
        target.invulnerableTime = 0;
        target.hurt(level.damageSources().indirectMagic(player, player), BladeConfig.BLEED_DAMAGE.get().floatValue());
        target.invulnerableTime = before;
        level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, target.getX(), target.getY(0.5), target.getZ(), 3, 0.2, 0.2, 0.2, 0.05);
        if (left > 1) {
            RuneScheduler.later(level, 20, () -> bleedPulse(level, player, target));
        }
    }

    /** Широкий взмах («Форма» II): враги рядом с целью и перед игроком. */
    private static void sweep(ServerLevel level, Player player, LivingEntity target, double damage) {
        Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
        double r = BladeConfig.SWEEP_RADIUS.get();
        List<LivingEntity> near = enemies(level, player, target.getBoundingBox().inflate(r, 0.5, r)).stream()
                .filter(e -> e != target && e.position().subtract(player.position()).dot(look) > 0)
                .sorted(Comparator.comparingDouble(e -> e.distanceToSqr(target)))
                .limit(BladeConfig.SWEEP_TARGETS.get()).toList();
        for (LivingEntity e : near) {
            strike(level, player, e, damage);
        }
        if (!near.isEmpty()) {
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, target.getX(), target.getY(0.6), target.getZ(), 1, 0, 0, 0, 0);
        }
    }

    /** «Волна поля» (вершина эмиттера): режущая волна вперёд до стены. */
    private static void wave(ServerLevel level, Player player, LivingEntity first, double damage) {
        Vec3 from = player.position().add(0, player.getBbHeight() * 0.6, 0);
        Vec3 look = player.getLookAngle();
        Vec3 to = from.add(look.scale(BladeConfig.WAVE_RANGE.get()));
        to = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getLocation();
        final Vec3 end = to;
        for (LivingEntity e : enemies(level, player, new AABB(from, end).inflate(1.5))) {
            // Цель самого удара уже получила своё.
            if (e != first && e.getBoundingBox().inflate(0.75).clip(from, end).isPresent()) {
                strike(level, player, e, damage);
            }
        }
        double length = from.distanceTo(end);
        for (double d = 1; d <= length; d += 1) {
            Vec3 p = from.add(look.scale(d));
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.0f, 0.7f);
    }

    // ---- рывок и перегрузка ----

    /**
     * Рывок вперёд по земле за 4 тика. С «Рывком» II в конце — удар по ближайшему врагу; вершина «Сквозной рывок»
     * бьёт каждого на пути, без неё рывок останавливается перед первым врагом.
     */
    public static boolean dash(ServerLevel level, Player player, ItemStack stack) {
        BladeStats stats = BladeStats.of(player);
        CompoundTag tag = EnergyBladeItem.data(stack);
        long now = level.getGameTime();
        if (!stats.dash() || tag.getLong("dash_until") > now) {
            return false;
        }
        if (!pay(player, tag, stats, BladeConfig.DASH_COST.get(), true)) {
            level.playSound(null, player.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.6f, 1.2f);
            return false;
        }
        double damage = stats.damage() * damageMultiplier(player, tag, stats, now) * BladeConfig.DASH_DAMAGE.get();
        tag.putLong("dash_until", now + BladeConfig.DASH_COOLDOWN.get());
        EnergyBladeItem.save(stack, tag);

        Vec3 dir = Vec3.directionFromRotation(0, player.getYRot());
        double range = stats.dashRange();
        if (!stats.dashThrough()) {
            Vec3 from = player.position().add(0, player.getBbHeight() * 0.5, 0);
            Vec3 to = from.add(dir.scale(range));
            for (LivingEntity e : enemies(level, player, new AABB(from, to).inflate(1.0))) {
                if (e.getBoundingBox().inflate(0.3).clip(from, to).isPresent()) {
                    range = Math.min(range, Math.max(0, e.distanceTo(player) - 1.0));
                }
            }
        }
        int ticks = 4;
        Vec3 step = dir.scale(range / ticks);
        Set<UUID> hit = new HashSet<>();
        RuneScheduler.repeat(level, 1, ticks, () -> {
            if (!player.isAlive()) {
                return;
            }
            player.setDeltaMovement(step.x, Math.max(0, player.getDeltaMovement().y), step.z);
            player.hurtMarked = true;
            player.fallDistance = 0;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY(0.5), player.getZ(), 6, 0.2, 0.4, 0.2, 0.02);
            if (stats.dashThrough()) {
                for (LivingEntity e : enemies(level, player, player.getBoundingBox().inflate(1.0, 0.3, 1.0).expandTowards(step))) {
                    if (hit.add(e.getUUID())) {
                        strike(level, player, e, damage);
                    }
                }
            }
        });
        RuneScheduler.later(level, ticks, () -> {
            player.setDeltaMovement(step.x * 0.2, player.getDeltaMovement().y, step.z * 0.2);
            player.hurtMarked = true;
            if (stats.dashHits() && holds(player)) {
                enemies(level, player, player.getBoundingBox().inflate(3.0 + stats.reach(false), 1.0, 3.0 + stats.reach(false))).stream()
                        .filter(e -> !hit.contains(e.getUUID()) && e.position().subtract(player.position()).dot(dir) > 0)
                        .min(Comparator.comparingDouble(e -> e.distanceToSqr(player)))
                        .ifPresent(e -> strike(level, player, e, damage));
            }
        });
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.8f, 1.6f);
        return true;
    }

    /** «Перегрузка» (вершина аккумулятора): заряд уходит в лезвие, несколько секунд оно длиннее и сильнее. */
    public static boolean overload(ServerLevel level, Player player, ItemStack stack) {
        BladeStats stats = BladeStats.of(player);
        CompoundTag tag = EnergyBladeItem.data(stack);
        long now = level.getGameTime();
        if (!stats.overload() || tag.getDouble("charge") < stats.capacity() * 0.9 || EnergyBladeItem.overloaded(tag, now)) {
            return false;
        }
        tag.putDouble("charge", Math.max(0, tag.getDouble("charge") - BladeConfig.OVERLOAD_COST.get()));
        tag.putLong("overload_until", now + BladeConfig.OVERLOAD_TICKS.get());
        EnergyBladeItem.save(stack, tag);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY(0.7), player.getZ(), 30, 0.5, 0.6, 0.5, 0.1);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.8f);
        return true;
    }
}
