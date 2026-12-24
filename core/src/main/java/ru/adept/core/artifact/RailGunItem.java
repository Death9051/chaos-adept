package ru.adept.core.artifact;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import ru.adept.core.AdeptCore;
import ru.adept.core.base.Molten;
import ru.adept.core.config.RailConfig;
import ru.adept.core.config.RuneConfig;
import ru.adept.core.mana.AccumulatorItem;
import ru.adept.core.mana.ArtifactPower;
import ru.adept.core.mana.SoulStrength;
import ru.adept.core.rune.RuneEffects;
import ru.adept.core.rune.RuneSet;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Рельса. Стреляет цельными болтами из литейной: удержание ПКМ заряжает конденсатор, отпускание готового заряда —
 * выстрел. Болт летит мгновенным лучом и пробивает несколько целей (каждая следующая получает меньше), материал
 * болта задаёт урон и шанс поломки. Уцелевший болт падает на месте попадания, его можно подобрать (руны при подборе
 * могут стереться). Питание — электричество рельсы (накопитель, база). Свойства по прокачке — {@link RailStats}.
 *
 * Управление: ПКМ удерживать — заряд, отпустить — выстрел; с «Буфером» отпустить раньше — выстрел запасным зарядом.
 * Shift + колесо — тип болтов ({@link RailTypePayload}). Присесть — приближение («Линза») и сошки.
 *
 * Заряд, вскидывание и сошки живут в {@link RailCharge} на обеих сторонах; подача, запасные заряды, барабан
 * и электричество — в данных предмета. Модель — GeckoLib, облик по прокачке — {@link GaussLook}.
 */
public class RailGunItem extends Item implements GeoItem {
    public static final ResourceKey<DamageType> PIERCE_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(AdeptCore.MOD_ID, "rail_pierce"));
    /** Отметка болта, упавшего после выстрела: при подборе бросается стирание рун. */
    public static final String LANDED = "landed";
    /** Шаблон «любые болты». */
    public static final String ANY = "";
    /** Клиент и сервер считают заряд каждый сам: отпускание на тик раньше сервер принимает. */
    private static final double RELEASE = 0.9;

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    public RailGunItem(Properties properties) {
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
                    renderer = new ru.adept.core.client.RailGunRenderer();
                }
                return renderer;
            }
        });
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(RailAnimController.main(this), RailAnimController.bipod(this));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    /** Запустить анимацию у всех, кто видит игрока. Вне сервера и у тестовых игроков ничего не делает. */
    private static void animate(Player player, ItemStack stack, String controller, String animation) {
        if (player instanceof ServerPlayer && player.level() instanceof ServerLevel level && stack.getItem() instanceof RailGunItem gun) {
            gun.triggerAnim(player, GeoItem.getOrAssignId(stack, level), controller, animation);
        }
    }

    /** Заряд сброшен без выстрела: модель возвращается в покой. */
    private static void calm(Player player, ItemStack stack) {
        if (player instanceof ServerPlayer && player.level() instanceof ServerLevel level && stack.getItem() instanceof RailGunItem gun) {
            long id = GeoItem.getOrAssignId(stack, level);
            gun.stopTriggeredAnim(player, id, RailAnimController.MAIN, RailAnimController.CHARGE);
            gun.stopTriggeredAnim(player, id, RailAnimController.MAIN, RailAnimController.HOLD);
        }
    }

    public static int look(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getInt(GaussLook.TAG);
    }

    public static void setLook(ItemStack stack, int look) {
        CompoundTag tag = data(stack);
        tag.putInt(GaussLook.TAG, look);
        save(stack, tag);
    }

    /** Свойства по облику предмета (клиент и подсказка; на сервере облик обновляется каждый тик в инвентаре). */
    public static RailStats stats(ItemStack stack) {
        return new RailStats(look(stack));
    }

    /** Болт по материалу: урон и шанс поломки (из конфига). */
    public record Bolt(Molten material, double damage, double breakChance) {
    }

    public static Bolt bolt(Molten m) {
        for (String raw : RuneConfig.BOLTS.get()) {
            String[] p = raw.split("\\|");
            if (p.length == 3 && p[0].trim().equals(m.id())) {
                try {
                    return new Bolt(m, Double.parseDouble(p[1].trim()), Double.parseDouble(p[2].trim()));
                } catch (NumberFormatException ignored) {
                    break;
                }
            }
        }
        return new Bolt(m, 16, 0.3);
    }

    // ---- данные ----

    public static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    private static void save(ItemStack stack, CompoundTag tag) {
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    /** Запас этой рельсы по облику («Ёмкость», вершина аккумулятора). */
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

    public static String template(ItemStack stack) {
        return data(stack).getString("template");
    }

    /** Счётчик выстрелов: по его росту клиент подбрасывает прицел. */
    public static int shots(ItemStack stack) {
        return data(stack).getInt("shots");
    }

    /** До этого игрового тика казённик подаёт болт. */
    public static long feedUntil(ItemStack stack) {
        return data(stack).getLong("feed_until");
    }

    /**
     * Запасные заряды «Буфера» сейчас. В данных лежит тик, с которого буфер копится с нуля, поэтому запас растёт сам
     * и предмет не переписывается каждый тик.
     */
    public static int spares(ItemStack stack, RailStats stats, long now) {
        if (stats.spares() == 0) {
            return 0;
        }
        CompoundTag tag = data(stack);
        if (!tag.contains("spare_from")) {
            return stats.spares();
        }
        return (int) Mth.clamp((now - tag.getLong("spare_from")) / stats.spareTicks(), 0, stats.spares());
    }

    private static void takeSpare(ItemStack stack, RailStats stats, long now) {
        CompoundTag tag = data(stack);
        long full = now - (long) stats.spares() * stats.spareTicks();
        tag.putLong("spare_from", (tag.contains("spare_from") ? Math.max(tag.getLong("spare_from"), full) : full) + stats.spareTicks());
        save(stack, tag);
    }

    /** Типы болтов в барабане, последний выбранный — первым. */
    public static List<String> drum(ItemStack stack) {
        List<String> out = new ArrayList<>();
        for (Tag t : data(stack).getList("drum", Tag.TAG_STRING)) {
            out.add(t.getAsString());
        }
        return out;
    }

    public static int targets(Player player, Molten m) {
        return RailStats.of(player).targets(m);
    }

    public static double damage(Player player, Molten m) {
        return bolt(m).damage() * RailStats.of(player).damageMul();
    }

    // ---- использование ----

    /** Есть ли чем стрелять: болт или «Холостой разряд». */
    public static boolean loaded(Player player, ItemStack stack, RailStats stats) {
        return player.isCreative() || stats.blank() || nextBolt(player, template(stack), stats) >= 0;
    }

    /** Есть ли чем питать выстрел: электричество или «Контур маны». */
    public static boolean powered(Player player, ItemStack stack, RailStats stats) {
        return player.isCreative() || charge(stack) >= RuneConfig.RAIL_SHOT_COST.get()
                || stats.manaShot() && mana(player) >= RailConfig.MANA_SHOT.get();
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(stack);
        }
        RailStats stats = stats(stack);
        boolean loaded = loaded(player, stack, stats);
        if (!loaded || !powered(player, stack, stats)) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.translatable(loaded ? "adept_core.rail.no_charge" : "adept_core.rail.no_bolts"), true);
                level.playSound(null, player.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.6f, 1.2f);
            }
            return InteractionResultHolder.fail(stack);
        }
        RailCharge.of(player).reset();
        player.startUsingItem(hand);
        if (!level.isClientSide) {
            level.playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.4f, 1.8f);
            animate(player, stack, RailAnimController.MAIN, RailAnimController.CHARGE);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    /** Заряд растёт на обеих сторонах; удержание готового заряда тратит электричество, пока его больше, чем на выстрел. */
    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (!(entity instanceof Player player)) {
            return;
        }
        RailStats stats = stats(stack);
        RailCharge state = RailCharge.of(player);
        if (!state.ready()) {
            state.charge(stats, feedUntil(stack), level.getGameTime());
            if (state.ready() && !level.isClientSide) {
                level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.5f, 1.8f);
                animate(player, stack, RailAnimController.MAIN, RailAnimController.HOLD);
            }
            return;
        }
        if (level.isClientSide || stats.holdFree() || player.isCreative()) {
            return;
        }
        int spent = state.drain(RailConfig.HOLD_DRAIN.get() / 20.0);
        int spare = charge(stack) - RuneConfig.RAIL_SHOT_COST.get();
        if (spent > 0 && spare > 0) {
            setCharge(stack, charge(stack) - Math.min(spent, spare));
        }
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity entity, int timeLeft) {
        if (entity instanceof Player player && level instanceof ServerLevel server) {
            release(server, player, stack);
        }
    }

    /** Кнопку отпустили: готовый заряд стреляет, иначе — запасной из «Буфера». Возвращает, был ли выстрел. */
    public static boolean release(ServerLevel level, Player player, ItemStack stack) {
        RailStats stats = RailStats.of(player);
        RailCharge state = RailCharge.of(player);
        long now = level.getGameTime();
        boolean main = state.progress() >= RELEASE;
        boolean spare = !main && state.drawing(now) == 0 && feedUntil(stack) <= now && spares(stack, stats, now) > 0;
        if (!main && !spare || !fire(level, player, stack)) {
            return false;
        }
        if (spare) {
            takeSpare(stack, stats, now);
        }
        state.reset();
        return true;
    }

    /** Рельсу убрали, сменили или отпустили раньше времени: заряд пропадает. */
    @Override
    public void onStopUsing(ItemStack stack, LivingEntity entity, int count) {
        if (entity instanceof Player player) {
            RailCharge state = RailCharge.of(player);
            // После выстрела заряд уже нулевой, а модель играет отдачу — её не трогаем.
            if (state.progress() > 0) {
                calm(player, stack);
            }
            state.reset();
        }
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!(entity instanceof Player player)) {
            return;
        }
        if (!level.isClientSide) {
            int look = RailStats.of(player).look();
            if (look(stack) != look) {
                setLook(stack, look);
            }
        }
        // Слот брони и второй руки приходит с тем же номером, что и слот панели: важна именно основная рука.
        if (!selected || player.getMainHandItem() != stack) {
            return;
        }
        RailStats stats = stats(stack);
        RailCharge state = RailCharge.of(player);
        long now = level.getGameTime();
        boolean deployed = state.deployed();
        state.observe(player, stats, slot, now);
        if (!(level instanceof ServerLevel server)) {
            if (!player.isUsingItem()) {
                state.reset();
            }
            return;
        }
        if (state.deployed() != deployed) {
            animate(player, stack, RailAnimController.BIPOD, deployed ? RailAnimController.BIPOD_CLOSE : RailAnimController.BIPOD_OPEN);
            level.playSound(null, player.blockPosition(), SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.PLAYERS, 0.4f, 1.6f);
        }
        if (now % 20 == 0) {
            convert(player, stack, stats);
            if (stats.scanRadius() > 0) {
                scan(server, player, stats);
            }
        }
    }

    /** Преобразователь: не хватает на выстрел — раз в секунду добирает заряд из маны накопителя (с потерями). */
    public static void convert(Player player, ItemStack stack, RailStats stats) {
        int need = Math.min(RailConfig.CONVERTER_RATE.get(), RuneConfig.RAIL_SHOT_COST.get() - charge(stack));
        if (need > 0 && !player.isCreative() && payWithMana(player, (int) Math.ceil(need / (1.0 - stats.converterLoss())))) {
            setCharge(stack, charge(stack) + need);
        }
    }

    /** «Сканер»: подсветка целей в прямой видимости (I) и сквозь стены вблизи (II). */
    public static void scan(ServerLevel level, Player player, RailStats stats) {
        for (LivingEntity e : enemies(level, player, stats.scanRadius())) {
            if (e.distanceTo(player) <= stats.scanWalls() || player.hasLineOfSight(e)) {
                e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false), player);
            }
        }
    }

    // ---- болты ----

    /**
     * Другой тип болтов (Shift + колесо): по кругу «любые» и материалы, которые есть в инвентаре. Типы из барабана
     * встают сразу. Остальные казённик подаёт, и набранный заряд пропадает.
     */
    public static void switchType(Player player, ItemStack stack, int direction) {
        if (!(stack.getItem() instanceof RailGunItem) || player.level().isClientSide) {
            return;
        }
        List<String> options = new ArrayList<>();
        options.add(ANY);
        for (Molten m : Molten.values()) {
            if (player.getInventory().countItem(m.bolt()) > 0) {
                options.add(m.id());
            }
        }
        RailStats stats = RailStats.of(player);
        CompoundTag tag = data(stack);
        String current = tag.getString("template");
        // Выбранный тип кончился: его нет в списке, начинаем с начала.
        String next = options.get(Math.floorMod(options.indexOf(current) + direction, options.size()));
        if (next.equals(current)) {
            return;
        }
        List<String> drum = drum(stack);
        if (drum.isEmpty()) {
            drum.add(current);
        }
        boolean instant = stats.drumSize() > 1 && drum.contains(next);
        drum.remove(next);
        drum.add(0, next);
        ListTag list = new ListTag();
        drum.stream().limit(stats.drumSize()).forEach(t -> list.add(StringTag.valueOf(t)));
        tag.put("drum", list);
        tag.putString("template", next);
        long now = player.level().getGameTime();
        if (!instant) {
            tag.putLong("feed_until", Math.max(tag.getLong("feed_until"), now + stats.feedTicks()));
        }
        save(stack, tag);
        if (!instant) {
            if (player.isUsingItem()) {
                player.stopUsingItem();
            }
            RailCharge.of(player).reset();
            animate(player, stack, RailAnimController.MAIN, RailAnimController.FEED);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.4f, instant ? 1.8f : 1.2f);
        player.displayClientMessage(Component.translatable("adept_core.rail.template", typeName(next)), true);
    }

    public static Component typeName(String type) {
        return type.isEmpty() ? Component.translatable("adept_core.gauss.any") : Component.translatable("adept_core.molten." + type);
    }

    /** Слот первого подходящего болта или -1. */
    public static int findBolt(Player player, String template) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            var m = Molten.ofBolt(s);
            if (m.isPresent() && (template.isEmpty() || template.equals(m.get().id()))) {
                return i;
            }
        }
        return -1;
    }

    /** Слот болта для выстрела: выбранный тип, а с «Подачей» II — любой другой, когда этот кончился. */
    private static int nextBolt(Player player, String template, RailStats stats) {
        int slot = findBolt(player, template);
        return slot < 0 && stats.autoFeed() ? findBolt(player, ANY) : slot;
    }

    /** Материал болта, который уйдёт следующим выстрелом (нет болтов — железо: «Холостой разряд», творческий режим). */
    public static Molten nextMaterial(Player player, ItemStack stack, RailStats stats) {
        int slot = nextBolt(player, template(stack), stats);
        return slot < 0 ? Molten.IRON : Molten.ofBolt(player.getInventory().getItem(slot)).orElse(Molten.IRON);
    }

    /** Сколько болтов типа в инвентаре; «любые» — все. */
    public static int countBolts(Player player, String type) {
        int count = 0;
        for (Molten m : Molten.values()) {
            if (type.isEmpty() || type.equals(m.id())) {
                count += player.getInventory().countItem(m.bolt());
            }
        }
        return count;
    }

    // ---- выстрел ----

    private static int mana(Player player) {
        ItemStack acc = AccumulatorItem.find(player);
        return acc.isEmpty() ? 0 : AccumulatorItem.stored(acc, ArtifactPower.Resource.MANA);
    }

    private static boolean payWithMana(Player player, int mana) {
        int have = mana(player);
        if (have < mana) {
            return false;
        }
        if (mana > 0) {
            AccumulatorItem.setStored(AccumulatorItem.find(player), ArtifactPower.Resource.MANA, have - mana);
        }
        return true;
    }

    /** Выстрел готовым зарядом (вынесен для тестов). Вернёт, был ли он. */
    public static boolean fire(ServerLevel level, Player player, ItemStack gun) {
        RailStats stats = RailStats.of(player);
        int slot = nextBolt(player, template(gun), stats);
        boolean blank = slot < 0 && stats.blank();
        if (slot < 0 && !blank && !player.isCreative()) {
            return false;
        }
        CompoundTag tag = data(gun);
        if (!player.isCreative()) {
            int cost = RuneConfig.RAIL_SHOT_COST.get();
            if (tag.getInt("charge") >= cost) {
                tag.putInt("charge", tag.getInt("charge") - cost);
            } else if (!stats.manaShot() || !payWithMana(player, RailConfig.MANA_SHOT.get())) {
                level.playSound(null, player.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.6f, 1.2f);
                return false;
            }
        }
        ItemStack bolt = ItemStack.EMPTY;
        boolean returned = false;
        if (slot >= 0) {
            ItemStack source = player.getInventory().getItem(slot);
            // «Подача» III: болт остаётся в инвентаре, на месте попадания его уже не будет.
            returned = level.random.nextDouble() < stats.returnChance();
            bolt = returned ? source.copyWithCount(1) : source.split(1);
        } else if (!blank) {
            bolt = new ItemStack(Molten.IRON.bolt());
        }
        long now = level.getGameTime();
        tag.putInt("shots", tag.getInt("shots") + 1);
        tag.putLong("feed_until", now + stats.feedTicks());
        // Сначала сохранить выстрел: попадание может вернуть заряд («Рекуперация»), и запись после него затёрла бы возврат.
        save(gun, tag);
        shoot(level, player, gun, stats, bolt, returned);
        if (stats.field()) {
            field(level, player);
        }
        animate(player, gun, RailAnimController.MAIN, RailAnimController.FIRE);
        return true;
    }

    /**
     * Луч болта: разброс на ходу, цели по порядку с потерей урона, слабая точка, «Рекуперация», «Метка», «Ионный след».
     * Пустой {@code bolt} — «Холостой разряд»: доля урона железного болта, без рун.
     */
    private static void shoot(ServerLevel level, Player player, ItemStack gun, RailStats stats, ItemStack bolt, boolean returned) {
        Molten material = Molten.ofBolt(bolt).orElse(Molten.IRON);
        RuneSet runes = bolt.isEmpty() ? RuneSet.EMPTY : RuneSet.of(bolt);
        RailCharge state = RailCharge.of(player);
        double spread = Math.toRadians(stats.spread(state.moving())) * 0.5;
        var random = player.getRandom();
        Vec3 dir = player.getLookAngle();
        if (spread > 0) {
            dir = dir.add(random.nextGaussian() * spread, random.nextGaussian() * spread, random.nextGaussian() * spread);
        }
        dir = dir.normalize();
        RailRay ray = RailRay.trace(level, player, dir, stats.range());
        int limit = stats.targets(material) + (state.deployed() ? RailConfig.BIPOD_TARGETS.get() : 0);
        int targets = Math.min(limit, ray.hits().size());
        double base = bolt(material).damage() * stats.damageMul() * (bolt.isEmpty() ? RailConfig.BLANK_DAMAGE.get() : 1.0);
        // Уцелевший болт ложится у последней цели, а линия идёт дальше, если болт мог пробить ещё.
        Vec3 stop = ray.end();
        Vec3 tail = ray.end();
        int refund = 0;
        for (int i = 0; i < targets; i++) {
            LivingEntity target = ray.hits().get(i);
            double damage = base * Math.pow(1.0 - stats.falloff(), i);
            if (material == Molten.COPPER) {
                damage *= target.getArmorValue() > 0 ? 0.7 : 1.3;
            }
            Vec3 entry = ray.entry(target).orElse(null);
            if (stats.weakBonus() > 0 && entry != null && entry.y >= target.getEyeY() - 0.3) {
                damage *= 1.0 + stats.weakBonus();
                level.sendParticles(ParticleTypes.CRIT, entry.x, entry.y, entry.z, 6, 0.1, 0.1, 0.1, 0.1);
            }
            boolean enemy = enemy(target, player);
            if (enemy) {
                refund += stats.refund(SoulStrength.of(target) != SoulStrength.NORMAL);
            }
            hurt(level, player, target, damage, stats.armorThrough());
            if (enemy && stats.mark() && target.isAlive()) {
                RailEvents.mark(target, player);
            }
            Vec3 at = target.position().add(0, target.getBbHeight() / 2, 0);
            if (i == 0) {
                RuneEffects.onHit(level, player, target, at, dir, runes, damage);
            }
            if (i == targets - 1) {
                stop = at;
                tail = targets == limit ? at : tail;
            }
        }
        if (targets == 0 && ray.block()) {
            RuneEffects.onHit(level, player, null, ray.end(), dir, runes, base);
        }
        if (refund > 0) {
            setCharge(gun, charge(gun) + refund);
        }
        int steps = (int) Math.max(2, ray.from().distanceTo(tail) * 3);
        for (int s = 1; s <= steps; s++) {
            Vec3 p = ray.from().lerp(tail, s / (double) steps);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 1, 0, 0, 0, 0);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.5f, 1.8f);
        if (stats.trail()) {
            RailEvents.trail(level, player, ray.from(), tail);
        }
        if (bolt.isEmpty() || returned) {
            return;
        }
        if (level.random.nextDouble() >= bolt(material).breakChance()) {
            drop(level, stop.subtract(dir.scale(0.5)), bolt);
        } else {
            level.sendParticles(ParticleTypes.CRIT, stop.x, stop.y, stop.z, 8, 0.2, 0.2, 0.2, 0.1);
        }
    }

    /** «Отдача поля» (вершина конденсатора): выстрел отбрасывает врагов рядом со стрелком. */
    private static void field(ServerLevel level, Player player) {
        double r = RailConfig.FIELD_RADIUS.get();
        for (LivingEntity e : enemies(level, player, r)) {
            Vec3 away = e.position().subtract(player.position());
            // В полёте после толчка враг пролетает примерно в шесть раз больше начальной скорости.
            e.knockback(RailConfig.FIELD_PUSH.get() / 6.0, -away.x, -away.z);
            e.hurtMarked = true;
        }
        for (int i = 0; i < 24; i++) {
            double a = Math.PI * 2 * i / 24;
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX() + Math.cos(a) * r, player.getY() + 0.5,
                    player.getZ() + Math.sin(a) * r, 1, 0, 0.1, 0, 0.02);
        }
    }

    /** Враг для действий по площади: живой, не игрок и не стойка для брони. */
    static boolean enemy(LivingEntity e, Player player) {
        return e != player && e.isAlive() && !(e instanceof Player) && !(e instanceof ArmorStand);
    }

    private static List<LivingEntity> enemies(ServerLevel level, Player player, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(radius),
                e -> enemy(e, player) && e.distanceToSqr(player) <= radius * radius);
    }

    /** Урон болта: часть {@code ignoreArmor} — мимо брони («Пробой»), остальное — обычный удар игрока. */
    public static void hurt(ServerLevel level, Player player, LivingEntity target, double damage, double ignoreArmor) {
        double through = damage * ignoreArmor;
        target.invulnerableTime = 0;
        target.hurt(level.damageSources().playerAttack(player), (float) (damage - through));
        if (through > 0 && target.isAlive()) {
            target.invulnerableTime = 0;
            DamageSource pierce = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                    .getHolderOrThrow(PIERCE_DAMAGE), player);
            target.hurt(pierce, (float) through);
        }
    }

    /** Уцелевший болт ложится на месте попадания. */
    public static ItemEntity drop(ServerLevel level, Vec3 at, ItemStack bolt) {
        ItemStack copy = bolt.copyWithCount(1);
        CompoundTag tag = data(copy);
        tag.putBoolean(LANDED, true);
        save(copy, tag);
        ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, copy, 0, 0, 0);
        item.setPickUpDelay(10);
        level.addFreshEntity(item);
        return item;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        RailStats stats = stats(stack);
        tooltip.add(Component.translatable("adept_core.rail.bolts", typeName(template(stack))).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("adept_core.rail.charge", charge(stack), stats.capacity()).withStyle(ChatFormatting.RED));
        ru.adept.core.focus.FocusItem.wrapped(tooltip, Component.translatable("adept_core.rail.hint",
                StepTexts.format(stats.chargeTicks() / 20.0)), ChatFormatting.DARK_GRAY);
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
