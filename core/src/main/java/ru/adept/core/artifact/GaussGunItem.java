package ru.adept.core.artifact;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ru.adept.core.AdeptCore;
import ru.adept.core.base.Molten;
import ru.adept.core.config.BalanceConfig;
import ru.adept.core.config.GaussConfig;
import ru.adept.core.mana.AccumulatorItem;
import ru.adept.core.mana.ArtifactPower;
import ru.adept.core.rune.RuneEffects;
import ru.adept.core.rune.RuneSet;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Гаусс-пушка. Стреляет иглами из магазина (выстрел — мгновенный луч с разбросом), материал иглы задаёт урон
 * и бонус, руны — эффект. Магазин заряжается по шаблону: выбранный материал или «любые» иглы из инвентаря.
 * Каждый выстрел тратит электричество и греет ствол; при 100% нагрева пушка молчит. Иглы не подбираются.
 * Свойства по прокачке шести сегментов — {@link GaussStats}.
 *
 * Управление: ПКМ — выстрел (с «Темпом» II удержание — автоогонь). Shift+ПКМ — сменить материал шаблона
 * и перезарядить; взгляд вверх — второй шаблон («Шаблон» I); взгляд вниз — «Шоковый разряд» (вершина
 * аккумулятора, от 90% заряда) или поведение шаблона при нехватке игл («Шаблон» II); при нагреве от 50% —
 * аварийный сброс жара («Сброс» I).
 *
 * Модель — GeckoLib (генератор tools/models/GaussModel.java): облик по прокачке лежит в данных предмета
 * ({@link GaussLook}), сервер обновляет его из прогресса игрока; выстрел, перезарядка, нагрев, перегрев
 * и сброс жара запускают анимации.
 */
public class GaussGunItem extends Item implements GeoItem {
    public static final String ANY = "";
    public static final String CONTROLLER = "main";
    public static final String ANIM_FIRE = "fire";
    public static final String ANIM_RELOAD = "reload";
    public static final String ANIM_OVERHEAT = "overheat";
    public static final String ANIM_HEAT = "heat";
    public static final String ANIM_PURGE = "purge";
    /** Нагрев, с которого играет анимация нагрева и доступен аварийный сброс. */
    public static final double HOT = 0.5;
    public static final ResourceKey<DamageType> PIERCE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AdeptCore.MOD_ID, "gauss_pierce"));

    /** Поведение шаблона, когда игл нужного материала не хватает («Шаблон» II). */
    public enum Shortage { SKIP, ANY, STOP }

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    public GaussGunItem(Properties properties) {
        super(properties);
        SingletonGeoAnimatable.registerSyncedAnimatable(this);
    }

    // ---- модель и анимации ----

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer renderer;

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (renderer == null) {
                    renderer = new ru.adept.core.client.GaussGunRenderer();
                }
                return renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, CONTROLLER, 0, state -> PlayState.STOP)
                .triggerableAnim(ANIM_FIRE, RawAnimation.begin().thenPlay(ANIM_FIRE))
                .triggerableAnim(ANIM_RELOAD, RawAnimation.begin().thenPlay(ANIM_RELOAD))
                .triggerableAnim(ANIM_OVERHEAT, RawAnimation.begin().thenPlay(ANIM_OVERHEAT))
                .triggerableAnim(ANIM_HEAT, RawAnimation.begin().thenPlay(ANIM_HEAT))
                .triggerableAnim(ANIM_PURGE, RawAnimation.begin().thenPlay(ANIM_PURGE)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    /** Запустить анимацию у всех, кто видит игрока. Вне сервера и у тестовых игроков ничего не делает. */
    private static void animate(Player player, ItemStack stack, String animation) {
        if (player instanceof ServerPlayer && player.level() instanceof ServerLevel level && stack.getItem() instanceof GaussGunItem gun) {
            gun.triggerAnim(player, GeoItem.getOrAssignId(stack, level), CONTROLLER, animation);
        }
    }

    /** Облик по прокачке ({@link GaussLook}), записанный в предмет. */
    public static int look(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getInt(GaussLook.TAG);
    }

    public static void setLook(ItemStack stack, int look) {
        CompoundTag tag = data(stack);
        tag.putInt(GaussLook.TAG, look);
        save(stack, tag);
    }

    /** Свойства по облику предмета (клиент и подсказка; на сервере облик обновляется каждый тик в инвентаре). */
    public static GaussStats stats(ItemStack stack) {
        return new GaussStats(look(stack));
    }

    // ---- данные ----

    public static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static void save(ItemStack stack, CompoundTag tag) {
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** Запас без «Ёмкости». */
    public static int capacity() {
        return BalanceConfig.GAUSS_CHARGE_CAPACITY.get();
    }

    /** Запас этой пушки по облику («Ёмкость», вершина аккумулятора). */
    public static int capacity(ItemStack stack) {
        return stats(stack).capacity();
    }

    public static int charge(ItemStack stack) {
        return data(stack).getInt("charge");
    }

    public static void setCharge(ItemStack stack, int value) {
        CompoundTag tag = data(stack);
        tag.putInt("charge", Mth.clamp(value, 0, capacity(stack)));
        save(stack, tag);
    }

    public static int magazineSize(ItemStack stack) {
        return stats(stack).magazineSize();
    }

    public static List<String> magazine(ItemStack stack) {
        List<String> out = new ArrayList<>();
        for (Tag t : data(stack).getList("magazine", Tag.TAG_STRING)) {
            out.add(t.getAsString());
        }
        return out;
    }

    private static void putMagazine(CompoundTag tag, List<String> mag) {
        ListTag list = new ListTag();
        mag.forEach(m -> list.add(StringTag.valueOf(m)));
        tag.put("magazine", list);
    }

    /** Активный шаблон (0 — первый, 1 — второй, «Шаблон» I). */
    public static int activeTemplate(ItemStack stack) {
        return data(stack).getInt("active");
    }

    private static String templateKey(int index) {
        return index == 0 ? "template" : "template2";
    }

    public static String template(ItemStack stack) {
        return data(stack).getString(templateKey(activeTemplate(stack)));
    }

    public static Shortage shortage(ItemStack stack) {
        int i = data(stack).getInt("short" + activeTemplate(stack));
        return Shortage.values()[Math.floorMod(i, Shortage.values().length)];
    }

    /** Нагрев 0–1 на момент {@code now} (остывание считается лениво со скоростью, записанной при выстреле). */
    public static double heat(CompoundTag tag, long now) {
        double rate = tag.contains("cool") ? tag.getDouble("cool") : BalanceConfig.GAUSS_COOL_PER_SECOND.get();
        double cooled = rate * Math.max(0, now - tag.getLong("heat_time")) / 20.0;
        return Math.max(0.0, tag.getDouble("heat") - cooled);
    }

    /** Выстрелов в секунду кликами с учётом «Темпа» I и вершины ствола. */
    public static double fireRate(Player player) {
        return GaussStats.of(player).fireRate();
    }

    public static double needleDamage(Molten m) {
        return switch (m) {
            case IRON -> BalanceConfig.NEEDLE_DAMAGE_IRON.get();
            case COPPER -> BalanceConfig.NEEDLE_DAMAGE_COPPER.get();
            case GOLD -> BalanceConfig.NEEDLE_DAMAGE_GOLD.get();
            case STEEL -> BalanceConfig.NEEDLE_DAMAGE_STEEL.get();
            case RED_GOLD -> BalanceConfig.NEEDLE_DAMAGE_RED_GOLD.get();
        };
    }

    // ---- использование ----

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        GaussStats stats = stats(stack);
        if (level.isClientSide) {
            // Подброс прицела — на клиенте, по тем же условиям, что и выстрел на сервере.
            if (!player.isShiftKeyDown() && canFireNow(stack, level.getGameTime())) {
                player.setXRot(player.getXRot() - (float) stats.recoil());
            }
            if (!player.isShiftKeyDown() && stats.autoFire()) {
                player.startUsingItem(hand);
            }
            return InteractionResultHolder.consume(stack);
        }
        long now = level.getGameTime();
        if (player.isShiftKeyDown()) {
            special((ServerLevel) level, player, stack, now);
            return InteractionResultHolder.consume(stack);
        }
        fire((ServerLevel) level, player, stack, now);
        if (GaussStats.of(player).autoFire()) {
            player.startUsingItem(hand);
        }
        return InteractionResultHolder.consume(stack);
    }

    /** Грубая проверка «сейчас выстрелит» по данным предмета (для подброса прицела на клиенте). */
    private static boolean canFireNow(ItemStack stack, long now) {
        CompoundTag tag = data(stack);
        return tag.getLong("reload_until") <= now && tag.getLong("overheat_until") <= now
                && tag.getDouble("next_shot") <= now && !tag.getList("magazine", Tag.TAG_STRING).isEmpty();
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    /** Автоогонь при удержании («Темп» II), с раскруткой («Темп» III). */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!(entity instanceof Player player)) {
            return;
        }
        if (level.isClientSide) {
            if (canFireNow(stack, level.getGameTime())) {
                player.setXRot(player.getXRot() - (float) stats(stack).recoil());
            }
            return;
        }
        if (GaussStats.of(player).autoFire()) {
            fire((ServerLevel) level, player, stack, level.getGameTime());
        } else {
            player.stopUsingItem();
        }
    }

    /** Shift+ПКМ: по направлению взгляда и прокачке — шоковый разряд, шаблоны или сброс жара. */
    private static void special(ServerLevel level, Player player, ItemStack stack, long now) {
        GaussStats stats = GaussStats.of(player);
        CompoundTag tag = data(stack);
        float pitch = player.getXRot();
        if (pitch > 60) {
            if (stats.shock() && tag.getInt("charge") >= stats.capacity() * 0.9) {
                shock(level, player, stack);
                return;
            }
            if (stats.pattern() >= 2) {
                int i = activeTemplate(stack);
                Shortage next = Shortage.values()[(shortage(stack).ordinal() + 1) % Shortage.values().length];
                tag.putInt("short" + i, next.ordinal());
                save(stack, tag);
                player.displayClientMessage(Component.translatable("adept_core.gauss.shortage",
                        Component.translatable("adept_core.gauss.shortage." + next.name().toLowerCase(java.util.Locale.ROOT))), true);
                return;
            }
        }
        if (pitch < -60 && stats.pattern() >= 1) {
            switchTemplate(level, player, stack, now, stats);
            return;
        }
        if (stats.purge() >= 1 && (heat(tag, now) >= HOT || tag.getLong("overheat_until") > now)) {
            purge(level, player, stack, now, stats);
            return;
        }
        cycleTemplate(player, stack);
        startReload(stack, now, stats.reloadTicks());
        animate(player, stack, ANIM_RELOAD);
    }

    /** Следующий материал активного шаблона среди игл в инвентаре; «любые» — первым. */
    private static void cycleTemplate(Player player, ItemStack stack) {
        List<String> options = new ArrayList<>();
        options.add(ANY);
        for (Molten m : Molten.values()) {
            if (player.getInventory().countItem(m.needle()) > 0) {
                options.add(m.id());
            }
        }
        CompoundTag tag = data(stack);
        String key = templateKey(tag.getInt("active"));
        int i = options.indexOf(tag.getString(key));
        String next = options.get((i + 1) % options.size());
        tag.putString(key, next);
        save(stack, tag);
        player.displayClientMessage(Component.translatable("adept_core.gauss.template",
                next.isEmpty() ? Component.translatable("adept_core.gauss.any") : Component.translatable("adept_core.molten." + next)), true);
    }

    /** Второй шаблон («Шаблон» I): срабатывает при следующей перезарядке; с «Быстрой сменой» — перезаряжает сразу. */
    private static void switchTemplate(ServerLevel level, Player player, ItemStack stack, long now, GaussStats stats) {
        CompoundTag tag = data(stack);
        int next = 1 - tag.getInt("active");
        tag.putInt("active", next);
        String material = tag.getString(templateKey(next));
        Component name = material.isEmpty() ? Component.translatable("adept_core.gauss.any") : Component.translatable("adept_core.molten." + material);
        if (stats.quickSwap() && tag.getLong("swap_until") <= now) {
            tag.putLong("swap_until", now + GaussConfig.QUICK_SWAP_COOLDOWN.get());
            for (String entry : magazine(stack)) {
                returnNeedle(player, entry);
            }
            putMagazine(tag, List.of());
            save(stack, tag);
            finishReload(player, stack);
            animate(player, stack, ANIM_RELOAD);
            player.displayClientMessage(Component.translatable("adept_core.gauss.template_swap", next + 1, name), true);
            return;
        }
        save(stack, tag);
        player.displayClientMessage(Component.translatable("adept_core.gauss.template_next", next + 1, name), true);
    }

    /** Игла из магазина обратно в инвентарь (с гравировкой). */
    private static void returnNeedle(Player player, String entry) {
        int hash = entry.indexOf('#');
        Molten m = Molten.byId(hash < 0 ? entry : entry.substring(0, hash)).orElse(Molten.IRON);
        ItemStack needle = new ItemStack(m.needle());
        if (hash >= 0) {
            RuneSet.decode(entry.substring(hash + 1)).applyTo(needle);
        }
        if (!player.getInventory().add(needle)) {
            player.drop(needle, false);
        }
    }

    /** Аварийный сброс жара («Сброс»): нагрев в ноль, II — пар обжигает врагов рядом, откат короче с III. */
    public static boolean purge(ServerLevel level, Player player, ItemStack stack, long now, GaussStats stats) {
        CompoundTag tag = data(stack);
        if (stats.purge() < 1 || tag.getLong("purge_until") > now) {
            return false;
        }
        tag.putDouble("heat", 0);
        tag.putLong("heat_time", now);
        tag.remove("overheat_until");
        tag.putLong("purge_until", now + stats.purgeCooldown());
        save(stack, tag);
        level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 1, player.getZ(), 30, 0.6, 0.4, 0.6, 0.05);
        level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1.0f, 0.8f);
        if (stats.purge() >= 2) {
            double r = GaussConfig.PURGE_RADIUS.get();
            for (LivingEntity e : enemies(level, player, player.position(), r)) {
                e.hurt(level.damageSources().inFire(), GaussConfig.PURGE_DAMAGE.get().floatValue());
            }
        }
        animate(player, stack, ANIM_PURGE);
        return true;
    }

    /** «Шоковый разряд» (вершина аккумулятора): кольцо вокруг игрока отталкивает, ранит и оглушает. */
    public static boolean shock(ServerLevel level, Player player, ItemStack stack) {
        GaussStats stats = GaussStats.of(player);
        CompoundTag tag = data(stack);
        if (!stats.shock() || tag.getInt("charge") < stats.capacity() * 0.9) {
            return false;
        }
        tag.putInt("charge", tag.getInt("charge") - GaussConfig.SHOCK_COST.get());
        save(stack, tag);
        double r = GaussConfig.SHOCK_RADIUS.get();
        int stun = GaussConfig.SHOCK_STUN.get();
        for (LivingEntity e : enemies(level, player, player.position(), r)) {
            e.invulnerableTime = 0;
            e.hurt(level.damageSources().playerAttack(player), GaussConfig.SHOCK_DAMAGE.get().floatValue());
            Vec3 away = e.position().subtract(player.position()).normalize();
            e.knockback(1.2, -away.x, -away.z);
            e.hurtMarked = true;
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stun, 9), player);
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, stun, 4), player);
        }
        for (int i = 0; i < 36; i++) {
            double a = Math.PI * 2 * i / 36;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX() + Math.cos(a) * r, player.getY() + 0.5,
                    player.getZ() + Math.sin(a) * r, 2, 0, 0.1, 0, 0.02);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.6f, 1.6f);
        return true;
    }

    private static void startReload(ItemStack stack, long now, int ticks) {
        CompoundTag tag = data(stack);
        tag.putLong("reload_until", now + ticks);
        save(stack, tag);
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof Player player)) {
            return;
        }
        CompoundTag tag = data(stack);
        GaussStats stats = GaussStats.of(player);
        if (tag.getInt(GaussLook.TAG) != stats.look()) {
            setLook(stack, stats.look());
            tag = data(stack);
        }
        long now = level.getGameTime();
        long until = tag.getLong("reload_until");
        if (until > 0 && now >= until) {
            finishReload(player, stack);
        }
        if (selected && now % 20 == 0 && stats.scanner() >= 1 && level instanceof ServerLevel server) {
            scan(server, player, stats);
        }
    }

    /** «Сканер»: подсветка целей в прямой видимости (I) и сквозь стены вблизи (II). */
    private static void scan(ServerLevel level, Player player, GaussStats stats) {
        double r = stats.scanRadius();
        double walls = stats.scanWalls();
        for (LivingEntity e : enemies(level, player, player.position(), r)) {
            boolean see = player.hasLineOfSight(e);
            if (see || e.distanceTo(player) <= walls) {
                e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false), player);
            }
        }
    }

    /**
     * Заполнить магазин по активному шаблону из инвентаря. При нехватке игл материала шаблона: пропустить
     * (магазин неполный), заменить любой иглой или остановить заряжание («Шаблон» II).
     */
    public static void finishReload(Player player, ItemStack stack) {
        GaussStats stats = GaussStats.of(player);
        CompoundTag tag = data(stack);
        tag.remove("reload_until");
        List<String> mag = new ArrayList<>(magazine(stack));
        int size = stats.magazineSize();
        int active = tag.getInt("active");
        String template = tag.getString(templateKey(active));
        Shortage shortage = stats.pattern() >= 2 ? Shortage.values()[Math.floorMod(tag.getInt("short" + active), 3)] : Shortage.SKIP;
        var inv = player.getInventory();
        if (shortage == Shortage.STOP && !template.isEmpty()) {
            Molten m = Molten.byId(template).orElse(null);
            if (m != null && inv.countItem(m.needle()) < size - mag.size()) {
                save(stack, tag);
                player.displayClientMessage(Component.translatable("adept_core.gauss.shortage_stop"), true);
                return;
            }
        }
        fill(inv, mag, size, template);
        if (shortage == Shortage.ANY && !template.isEmpty()) {
            fill(inv, mag, size, ANY);
        }
        putMagazine(tag, mag);
        save(stack, tag);
    }

    private static void fill(net.minecraft.world.entity.player.Inventory inv, List<String> mag, int size, String template) {
        while (mag.size() < size) {
            Molten found = null;
            int slotIndex = -1;
            for (Molten m : Molten.values()) {
                if (!template.isEmpty() && !template.equals(m.id())) {
                    continue;
                }
                for (int i = 0; i < inv.getContainerSize(); i++) {
                    if (inv.getItem(i).is(m.needle())) {
                        found = m;
                        slotIndex = i;
                        break;
                    }
                }
                if (found != null) {
                    break;
                }
            }
            if (found == null) {
                break;
            }
            ItemStack s = inv.getItem(slotIndex);
            int take = Math.min(size - mag.size(), s.getCount());
            String runes = RuneSet.of(s).encode();
            String entry = runes.isEmpty() ? found.id() : found.id() + "#" + runes;
            s.shrink(take);
            for (int i = 0; i < take; i++) {
                mag.add(entry);
            }
        }
    }

    /** Выстрел; возвращает, был ли он. */
    public static boolean fire(ServerLevel level, Player player, ItemStack stack, long now) {
        GaussStats stats = GaussStats.of(player);
        CompoundTag tag = data(stack);
        if (tag.getLong("reload_until") > now) {
            return false;
        }
        boolean overheated = tag.getLong("overheat_until") > now;
        if (overheated && !stats.manaOverheat()) {
            level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5f, 1.6f);
            return false;
        }
        if (tag.getDouble("next_shot") > now) {
            return false;
        }
        List<String> mag = new ArrayList<>(magazine(stack));
        if (mag.isEmpty()) {
            startReload(stack, now, stats.reloadTicks());
            animate(player, stack, ANIM_RELOAD);
            return false;
        }
        // Непрерывный огонь: раскрутка, «Импульс», короткие очереди без нагрева.
        int streak = now - tag.getLong("last_shot") <= GaussConfig.STREAK_GAP.get() ? tag.getInt("streak") + 1 : 1;
        long spinStart = streak == 1 ? now : tag.getLong("spin_start");
        int shots = tag.getInt("shots") + 1;
        // Электричество: дробная цена копится; «Экономия» III — каждый N-й бесплатно; на пустом заряде — преобразователь маны.
        double debt = tag.getDouble("debt");
        boolean free = stats.freeEvery() > 0 && shots % stats.freeEvery() == 0;
        if (!free) {
            debt += stats.shotCost();
        }
        int pay = (int) Math.floor(debt + 1e-9);
        if (!player.isCreative()) {
            if (tag.getInt("charge") >= pay) {
                tag.putInt("charge", tag.getInt("charge") - pay);
            } else if (!payWithMana(player, (int) Math.ceil(pay / (1.0 - stats.converterLoss())))) {
                level.playSound(null, player.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.6f, 1.4f);
                return false;
            }
            if (overheated && !payWithMana(player, GaussConfig.OVERHEAT_MANA.get())) {
                return false;
            }
        }
        debt -= pay;
        String entry = mag.get(0);
        if (!(stats.pattern() >= 3 && level.random.nextDouble() < GaussConfig.SAVE_NEEDLE.get())) {
            mag.remove(0);
        }
        int hash = entry.indexOf('#');
        Molten material = Molten.byId(hash < 0 ? entry : entry.substring(0, hash)).orElse(Molten.IRON);
        RuneSet runes = hash < 0 ? RuneSet.EMPTY : RuneSet.decode(entry.substring(hash + 1));
        putMagazine(tag, mag);
        double before = heat(tag, now);
        double heat = before;
        if (stats.coolBurst() == 0 || streak > stats.coolBurst()) {
            heat += stats.heatPerShot();
        }
        if (heat >= 1.0) {
            heat = 1.0;
            if (!overheated) {
                tag.putLong("overheat_until", now + BalanceConfig.GAUSS_OVERHEAT_TICKS.get());
            }
        }
        tag.putDouble("heat", heat);
        tag.putDouble("cool", stats.coolPerSecond());
        tag.putLong("heat_time", now);
        tag.putDouble("debt", debt);
        tag.putInt("shots", shots);
        tag.putInt("streak", streak);
        tag.putLong("spin_start", spinStart);
        tag.putLong("last_shot", now);
        double rate = player.isUsingItem() && stats.autoFire() ? stats.autoRate((int) (now - spinStart)) : stats.fireRate();
        tag.putDouble("next_shot", Math.max(tag.getDouble("next_shot"), now) + 20.0 / rate);
        boolean impulse = stats.impulse() && streak % GaussConfig.IMPULSE_EVERY.get() == 0;
        shoot(level, player, stats, material, tag, runes, impulse);
        save(stack, tag);
        if (heat >= 1.0 && before < 1.0) {
            animate(player, stack, ANIM_OVERHEAT);
        } else if (heat >= HOT && before < HOT) {
            animate(player, stack, ANIM_HEAT);
        } else {
            animate(player, stack, ANIM_FIRE);
        }
        return true;
    }

    /** Взять ману из накопителя (преобразователь, «Контур маны»). */
    private static boolean payWithMana(Player player, int mana) {
        if (mana <= 0) {
            return true;
        }
        ItemStack acc = AccumulatorItem.find(player);
        int have = acc.isEmpty() ? 0 : AccumulatorItem.stored(acc, ArtifactPower.Resource.MANA);
        if (have < mana) {
            return false;
        }
        AccumulatorItem.setStored(acc, ArtifactPower.Resource.MANA, have - mana);
        return true;
    }

    /**
     * Луч иглы: разброс (на бегу больше), урон по материалу, пробивание («Разгон» III, сталь, «Импульс»),
     * часть урона мимо брони («Разгон» II), слабая точка (голова), «Метка» притягивает промах, «Разрядная дуга».
     */
    private static void shoot(ServerLevel level, Player player, GaussStats stats, Molten material, CompoundTag tag,
                              RuneSet runes, boolean impulse) {
        double range = stats.range();
        boolean moving = player.getDeltaMovement().horizontalDistanceSqr() > 0.003;
        double spread = Math.toRadians(stats.spread(moving));
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 dir = look.add(player.getRandom().nextGaussian() * spread * 0.5, player.getRandom().nextGaussian() * spread * 0.5,
                player.getRandom().nextGaussian() * spread * 0.5).normalize();
        Vec3 end = eye.add(dir.scale(range));
        HitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (block.getType() != HitResult.Type.MISS) {
            end = block.getLocation();
        }
        final Vec3 from = eye;
        final Vec3 rayEnd = end;
        Vec3 to = end;
        List<LivingEntity> hits = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, new AABB(from, rayEnd).inflate(1.0),
                e -> e != player && e.isAlive() && e.getBoundingBox().inflate(0.3).clip(from, rayEnd).isPresent()));
        hits.sort(Comparator.comparingDouble(e -> e.distanceToSqr(eye)));
        if (hits.isEmpty() && stats.mark()) {
            LivingEntity marked = marked(level, tag, from, rayEnd);
            if (marked != null) {
                hits.add(marked);
            }
        }
        int targets = 1 + (material == Molten.STEEL ? 1 : 0) + stats.extraPierce() + (impulse ? 1 : 0);
        for (int i = 0; i < Math.min(targets, hits.size()); i++) {
            LivingEntity target = hits.get(i);
            double damage = needleDamage(material);
            if (i > 0 && stats.extraPierce() > 0) {
                damage *= GaussConfig.BOOST_PIERCE.get();
            }
            if (impulse) {
                damage *= 2.0;
            }
            if (material == Molten.COPPER) {
                damage *= target.getArmorValue() > 0 ? 0.7 : 1.3;
            }
            if (material == Molten.RED_GOLD) {
                String id = target.getStringUUID();
                int stacks = id.equals(tag.getString("last_target")) ? Math.min(3, tag.getInt("stacks") + 1) : 0;
                tag.putString("last_target", id);
                tag.putInt("stacks", stacks);
                damage *= 1.0 + 0.15 * stacks;
            }
            Optional<Vec3> at = target.getBoundingBox().inflate(0.3).clip(from, rayEnd);
            if (stats.weakBonus() > 0 && at.isPresent() && at.get().y >= target.getEyeY() - 0.3) {
                damage *= 1.0 + stats.weakBonus();
                level.sendParticles(ParticleTypes.CRIT, at.get().x, at.get().y, at.get().z, 6, 0.1, 0.1, 0.1, 0.1);
            }
            hurt(level, player, target, damage, stats.armorThrough());
            if (i == 0) {
                to = target.position().add(0, target.getBbHeight() / 2, 0);
                tag.putUUID("mark", target.getUUID());
                RuneEffects.onHit(level, player, target, to, dir, runes, damage);
                if (stats.arc() && level.random.nextDouble() < GaussConfig.ARC_CHANCE.get()) {
                    arc(level, player, target, runes, damage, dir);
                }
            }
        }
        if (hits.isEmpty() && block.getType() != HitResult.Type.MISS) {
            RuneEffects.onHit(level, player, null, rayEnd, dir, runes, needleDamage(material));
        }
        line(level, from, to, impulse ? ParticleTypes.END_ROD : ParticleTypes.ELECTRIC_SPARK);
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.CROSSBOW_SHOOT, SoundSource.PLAYERS, 0.8f, 1.8f);
    }

    /** «Метка»: промах тянется к последней поражённой цели, если луч прошёл рядом с ней. */
    private static LivingEntity marked(ServerLevel level, CompoundTag tag, Vec3 from, Vec3 to) {
        if (!tag.hasUUID("mark") || !(level.getEntity(tag.getUUID("mark")) instanceof LivingEntity e) || !e.isAlive()) {
            return null;
        }
        Vec3 center = e.position().add(0, e.getBbHeight() / 2, 0);
        Vec3 seg = to.subtract(from);
        double t = Mth.clamp(center.subtract(from).dot(seg) / Math.max(1e-6, seg.lengthSqr()), 0.0, 1.0);
        double dist = from.add(seg.scale(t)).distanceTo(center);
        return dist <= GaussConfig.MARK_RADIUS.get() + e.getBbWidth() / 2 ? e : null;
    }

    /** «Разрядная дуга»: молния в ближайшего врага рядом с целью — часть урона и эффект руны. */
    private static void arc(ServerLevel level, Player player, LivingEntity target, RuneSet runes, double damage, Vec3 dir) {
        LivingEntity next = null;
        double best = Double.MAX_VALUE;
        for (LivingEntity e : enemies(level, player, target.position(), GaussConfig.ARC_RADIUS.get())) {
            double d = e.distanceToSqr(target);
            if (e != target && d < best) {
                best = d;
                next = e;
            }
        }
        if (next == null) {
            return;
        }
        double arcDamage = damage * GaussConfig.ARC_DAMAGE.get();
        line(level, target.position().add(0, target.getBbHeight() / 2, 0), next.position().add(0, next.getBbHeight() / 2, 0), ParticleTypes.ELECTRIC_SPARK);
        next.invulnerableTime = 0;
        next.hurt(level.damageSources().playerAttack(player), (float) arcDamage);
        RuneEffects.onHit(level, player, next, next.position().add(0, next.getBbHeight() / 2, 0), dir, runes, arcDamage);
    }

    /** Урон иглы: доля {@code through} — мимо брони (свой тип урона, в теге bypasses_armor). */
    public static void hurt(ServerLevel level, Player player, LivingEntity target, double damage, double through) {
        double pierce = damage * through;
        target.invulnerableTime = 0;
        target.hurt(level.damageSources().playerAttack(player), (float) (damage - pierce));
        if (pierce > 0 && target.isAlive()) {
            target.invulnerableTime = 0;
            target.hurt(new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(PIERCE_DAMAGE), player),
                    (float) pierce);
        }
    }

    private static List<LivingEntity> enemies(ServerLevel level, Player player, Vec3 at, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius),
                e -> e != player && e.isAlive() && !(e instanceof Player) && !(e instanceof ArmorStand) && e.distanceToSqr(at) <= radius * radius);
    }

    private static void line(ServerLevel level, Vec3 from, Vec3 to, ParticleOptions particle) {
        int steps = (int) Math.max(2, from.distanceTo(to) * 2);
        for (int s = 1; s <= steps; s += 2) {
            Vec3 p = from.lerp(to, s / (double) steps);
            level.sendParticles(particle, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
    }

    /** «Рекуперация»: убийство из пушки в руке возвращает заряд (сильный враг — больше). */
    public static void onKill(Player player, LivingEntity dead) {
        ItemStack stack = player.getMainHandItem();
        if (!(stack.getItem() instanceof GaussGunItem)) {
            return;
        }
        GaussStats stats = GaussStats.of(player);
        boolean strong = ru.adept.core.mana.SoulStrength.of(dead) != ru.adept.core.mana.SoulStrength.NORMAL;
        int refund = stats.killRefund(strong);
        if (refund > 0) {
            setCharge(stack, charge(stack) + refund);
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String t = template(stack);
        GaussStats stats = stats(stack);
        tooltip.add(Component.translatable("adept_core.gauss.magazine", magazine(stack).size(), stats.magazineSize(),
                t.isEmpty() ? Component.translatable("adept_core.gauss.any") : Component.translatable("adept_core.molten." + t))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("adept_core.gauss.charge", charge(stack), stats.capacity()).withStyle(ChatFormatting.RED));
        ru.adept.core.focus.FocusItem.wrapped(tooltip, Component.translatable("adept_core.gauss.hint"), ChatFormatting.DARK_GRAY);
        if (stats.pattern() >= 1 || stats.purge() >= 1 || stats.shock()) {
            ru.adept.core.focus.FocusItem.wrapped(tooltip, Component.translatable("adept_core.gauss.hint_more"), ChatFormatting.DARK_GRAY);
        }
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    @Override
    public boolean supportsEnchantment(ItemStack stack, Holder<Enchantment> enchantment) {
        return false;
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged;
    }
}
