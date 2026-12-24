package ru.adept.core.artifact;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import ru.adept.core.AdeptCore;
import ru.adept.core.config.BalanceConfig;
import ru.adept.core.config.BladeConfig;
import ru.adept.core.focus.FocusItem;
import ru.adept.core.table.TableActions;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.List;
import java.util.function.Consumer;

/**
 * Энергоклинок. Гибридное питание: электричество держит лезвие и привод (без него удары слабые и медленные),
 * мана — для фокусов; пока обоих ресурсов хватает, клинок в синхроне и серии быстрее. Свойства по прокачке —
 * {@link BladeStats}, удары, серии и вершины — {@link BladeCombat}. Не ломается, не зачаровывается.
 *
 * Управление: удар — ЛКМ; ПКМ — рывок («Рывок» I); Shift+ПКМ — перегрузка (вершина аккумулятора, от 90% заряда).
 * Фокусы ({@link BladeFoci}): фокус во второй руке и ПКМ — поставить; Shift+ПКМ взглядом вниз с пустой второй рукой — снять
 * последний; Shift+ПКМ взглядом вверх — другая цепочка («Слоты» III).
 *
 * Данные предмета: {@code charge}, {@code mana}, {@code series}, {@code series_target}, {@code last_hit},
 * {@code sync_until}, {@code overload_until}, {@code dash_until}; {@code spd} и {@code over} — текущий множитель скорости
 * и длинное лезвие перегрузки: из них считаются атрибуты.
 */
public class EnergyBladeItem extends Item implements GeoItem {
    private static final ResourceLocation REACH_ID = ResourceLocation.fromNamespaceAndPath(AdeptCore.MOD_ID, "blade_reach");
    private static final RawAnimation IDLE = RawAnimation.begin().thenLoop("idle");
    private static final RawAnimation OVERDRIVE = RawAnimation.begin().thenLoop("overdrive");

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);

    public EnergyBladeItem(Properties properties) {
        super(properties);
        SingletonGeoAnimatable.registerSyncedAnimatable(this);
    }

    // ---- модель и анимации ----

    /** Модель клинка — GeckoLib; облик по сегментам лежит в данных предмета ({@link GaussLook}). */
    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        consumer.accept(new GeoRenderProvider() {
            private net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer renderer;

            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (renderer == null) {
                    renderer = new ru.adept.core.client.EnergyBladeRenderer();
                }
                return renderer;
            }
        });
    }

    /** Поле лезвия всё время слегка пульсирует (idle), в перегрузке — длинное (overdrive); действия — {@link BladeAnimController}. */
    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "main", 0, state -> {
            ItemStack stack = state.getData(software.bernie.geckolib.constant.DataTickets.ITEMSTACK);
            boolean over = stack != null && stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getBoolean("over");
            return state.setAndContinue(over ? OVERDRIVE : IDLE);
        }));
        controllers.add(new BladeAnimController(this));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }

    static void animate(Player player, ItemStack stack, String animation) {
        if (player instanceof ServerPlayer && player.level() instanceof ServerLevel level && stack.getItem() instanceof EnergyBladeItem blade) {
            blade.triggerAnim(player, GeoItem.getOrAssignId(stack, level), BladeAnimController.NAME, animation);
        }
    }

    // ---- данные ----

    public static CompoundTag data(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    static void save(ItemStack stack, CompoundTag tag) {
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
    }

    public static int look(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).getUnsafe().getInt(GaussLook.TAG);
    }

    public static void setLook(ItemStack stack, int look) {
        CompoundTag tag = data(stack);
        tag.putInt(GaussLook.TAG, look);
        save(stack, tag);
    }

    public static BladeStats stats(ItemStack stack) {
        return new BladeStats(look(stack));
    }

    public static int charge(ItemStack stack) {
        return (int) data(stack).getDouble("charge");
    }

    public static void setCharge(ItemStack stack, double value) {
        CompoundTag tag = data(stack);
        tag.putDouble("charge", Mth.clamp(value, 0, stats(stack).capacity()));
        save(stack, tag);
    }

    public static int mana(ItemStack stack) {
        return (int) data(stack).getDouble("mana");
    }

    public static void setMana(ItemStack stack, double value) {
        CompoundTag tag = data(stack);
        tag.putDouble("mana", Mth.clamp(value, 0, stats(stack).manaCapacity()));
        save(stack, tag);
    }

    /** Серия на момент {@code now}: 0, если последний удар был слишком давно. */
    public static int series(CompoundTag tag, long now) {
        return now - tag.getLong("last_hit") <= BladeConfig.SERIES_TIMEOUT.get() ? tag.getInt("series") : 0;
    }

    /** Синхрон: обоих ресурсов не меньше порога или ещё держится («Отдача» III). */
    public static boolean synced(CompoundTag tag, BladeStats stats, long now) {
        return bothAbove(tag, stats) || tag.getLong("sync_until") > now;
    }

    private static boolean bothAbove(CompoundTag tag, BladeStats stats) {
        double t = stats.syncThreshold();
        return tag.getDouble("charge") >= t * stats.capacity() && tag.getDouble("mana") >= t * stats.manaCapacity();
    }

    public static boolean overloaded(CompoundTag tag, long now) {
        return tag.getLong("overload_until") > now;
    }

    /** Множитель скорости атаки сейчас: пустой клинок медленнее, серия и синхрон быстрее. */
    public static double currentSpeed(Player player, CompoundTag tag, BladeStats stats, long now) {
        double speed = BladeCombat.powered(player, tag, stats) ? 1.0 : BladeConfig.EMPTY_SPEED.get();
        int series = series(tag, now);
        if (series > 0) {
            speed *= 1.0 + stats.seriesSpeed(series);
            if (synced(tag, stats, now)) {
                speed *= 1.0 + stats.syncSpeed();
            }
        }
        return speed;
    }

    /** Полный запас — новому клинку со стола и выданному командой. */
    public static void fill(ItemStack stack) {
        setCharge(stack, stats(stack).capacity());
        setMana(stack, stats(stack).manaCapacity());
    }

    // ---- использование ----

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND) {
            return InteractionResultHolder.pass(stack);
        }
        BladeStats stats = stats(stack);
        CompoundTag tag = data(stack);
        long now = level.getGameTime();
        ItemStack other = player.getOffhandItem();
        if (FocusItem.is(other) && BladeFoci.SEGMENT.equals(FocusItem.cut(other).segment())) {
            if (!level.isClientSide && BladeFoci.install(player, stack, other)) {
                level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_CHIME, player.getSoundSource(), 1.0f, 1.2f);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (player.isShiftKeyDown()) {
            if (player.getXRot() > 60 && other.isEmpty() && !BladeFoci.foci(tag, BladeFoci.chain(tag)).isEmpty()) {
                if (!level.isClientSide) {
                    BladeFoci.remove(player, stack);
                }
                return InteractionResultHolder.consume(stack);
            }
            if (player.getXRot() < -60 && stats.secondChain()) {
                if (!level.isClientSide) {
                    BladeFoci.switchChain(player, stack, now);
                }
                return InteractionResultHolder.consume(stack);
            }
            if (!stats.overload() || tag.getDouble("charge") < stats.capacity() * 0.9) {
                return InteractionResultHolder.pass(stack);
            }
            if (level instanceof ServerLevel server && BladeCombat.overload(server, player, stack)) {
                animate(player, stack, BladeAnimController.OVERLOAD);
            }
            return InteractionResultHolder.consume(stack);
        }
        // Рывка нет или он не готов — пропускаем нажатие: щит во второй руке должен работать.
        if (!stats.dash() || tag.getLong("dash_until") > now) {
            return InteractionResultHolder.pass(stack);
        }
        if (level instanceof ServerLevel server && BladeCombat.dash(server, player, stack)) {
            animate(player, stack, BladeAnimController.DASH);
        }
        return InteractionResultHolder.consume(stack);
    }

    /** Сервер держит в данных предмета облик, запасы и текущую скорость: по ним живут атрибуты, рендер и шкалы. */
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (level.isClientSide || !(entity instanceof Player player)) {
            return;
        }
        BladeStats stats = BladeStats.of(player);
        if (look(stack) != stats.look()) {
            setLook(stack, stats.look());
        }
        if (!data(stack).contains("charge")) {
            fill(stack);
        }
        CompoundTag tag = data(stack);
        long now = level.getGameTime();
        boolean changed = false;
        if (stats.syncHold() > 0 && now % 10 == 0 && bothAbove(tag, stats) && series(tag, now) > 0) {
            tag.putLong("sync_until", now + stats.syncHold());
            changed = true;
        }
        if (now % 20 == 0 && BladeFoci.grow(tag, 1)) {
            changed = true;
        }
        double speed = Math.round(currentSpeed(player, tag, stats, now) * 100) / 100.0;
        if (!tag.contains("spd") || Math.abs(tag.getDouble("spd") - speed) > 0.005) {
            tag.putDouble("spd", speed);
            changed = true;
        }
        boolean over = overloaded(tag, now);
        if (tag.getBoolean("over") != over) {
            tag.putBoolean("over", over);
            changed = true;
        }
        boolean drawn = tag.getBoolean("drawn");
        if (drawn != selected) {
            tag.putBoolean("drawn", selected);
            changed = true;
        }
        if (changed) {
            save(stack, tag);
        }
        if (selected && !drawn) {
            animate(player, stack, BladeAnimController.IGNITE);
        }
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        // Игрок без оружия бьёт на 1 и 4 удара в секунду — модификаторы считаются от этих значений.
        BladeStats stats = stats(stack);
        CompoundTag tag = data(stack);
        double speed = BalanceConfig.BLADE_ATTACK_SPEED.get() * stats.speed() * (tag.contains("spd") ? tag.getDouble("spd") : 1.0);
        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder()
                .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(BASE_ATTACK_DAMAGE_ID,
                        stats.damage() - 1.0, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                .add(Attributes.ATTACK_SPEED, new AttributeModifier(BASE_ATTACK_SPEED_ID,
                        speed - 4.0, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        double reach = stats.reach(tag.getBoolean("over"));
        if (reach > 0) {
            builder.add(Attributes.ENTITY_INTERACTION_RANGE, new AttributeModifier(REACH_ID,
                    reach, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
        }
        return builder.build();
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        BladeStats stats = stats(stack);
        tooltip.add(Component.translatable("adept_core.blade.charge", charge(stack), stats.capacity()).withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("adept_core.blade.mana", mana(stack), stats.manaCapacity()).withStyle(ChatFormatting.BLUE));
        for (int chain = 0; chain < (stats.secondChain() ? 2 : 1); chain++) {
            List<ItemStack> foci = BladeFoci.foci(data(stack), chain);
            for (ItemStack focus : foci) {
                Component name = Component.translatable("adept_core.focus.cut." + FocusItem.cut(focus).id());
                tooltip.add(FocusItem.cracked(focus) ? Component.translatable("adept_core.blade.focus.cracked", chain + 1, name).withStyle(ChatFormatting.RED)
                        : Component.translatable("adept_core.blade.focus.line", chain + 1, name, FocusItem.durability(focus), FocusItem.max(focus)).withStyle(ChatFormatting.AQUA));
            }
            for (ru.adept.core.focus.Resonance r : ru.adept.core.focus.Resonance.of(BladeFoci.cuts(foci))) {
                tooltip.add(Component.translatable("adept_core.resonance." + r.id()).withStyle(ChatFormatting.LIGHT_PURPLE));
                FocusItem.wrapped(tooltip, Component.translatable("adept_core.resonance." + r.id() + ".desc", r.descArgs()), ChatFormatting.GRAY);
            }
        }
        FocusItem.wrapped(tooltip, Component.translatable(stats.secondChain() ? "adept_core.blade.hint.foci_two" : "adept_core.blade.hint.foci"), ChatFormatting.DARK_GRAY);
        if (stats.dash()) {
            FocusItem.wrapped(tooltip, Component.translatable("adept_core.blade.hint.dash"), ChatFormatting.DARK_GRAY);
        }
        if (stats.overload()) {
            FocusItem.wrapped(tooltip, Component.translatable("adept_core.blade.hint.overload"), ChatFormatting.DARK_GRAY);
        }
        tooltip.add(Component.translatable("adept_core.blade.steps").withStyle(ChatFormatting.DARK_GRAY));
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
    public boolean canAttackBlock(BlockState state, Level level, BlockPos pos, Player player) {
        return !player.isCreative();
    }

    /** Данные клинка меняются с каждым ударом: без этого рука дёргалась бы, как при смене предмета. */
    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !newStack.is(oldStack.getItem());
    }
}
