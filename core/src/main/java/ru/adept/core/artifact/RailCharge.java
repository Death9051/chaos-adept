package ru.adept.core.artifact;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import ru.adept.core.config.RailConfig;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Состояние рельсы в руке игрока, которое не сохраняется: заряд конденсатора, вскидывание, сошки, стоит ли игрок.
 * Считается одинаково на сервере и на клиенте каждый тик, поэтому шкалы не ждут сеть. У игрока клиента и игрока
 * сервера — свои записи (это разные объекты).
 */
public final class RailCharge {
    /** Сколько тиков без движения считается «стоит на месте»: между пакетами движения бывают пустые тики. */
    private static final int STILL = 4;
    private static final Map<Player, RailCharge> STATES = Collections.synchronizedMap(new WeakHashMap<>());

    private double progress;
    private boolean deployed;
    private Vec3 lastPosition;
    private int still = 100;
    private long lastSeen = Long.MIN_VALUE / 2;
    private int lastSlot = -1;
    private long drawUntil;
    private double drain;

    private RailCharge() {
    }

    public static RailCharge of(Player player) {
        return STATES.computeIfAbsent(player, p -> new RailCharge());
    }

    /** Заряд конденсатора 0–1. */
    public double progress() {
        return progress;
    }

    public boolean ready() {
        return progress >= 1.0;
    }

    public boolean deployed() {
        return deployed;
    }

    public boolean moving() {
        return still < STILL;
    }

    /** Тиков до конца вскидывания. */
    public long drawing(long now) {
        return Math.max(0, drawUntil - now);
    }

    /** Копит дробный расход удержания; возвращает, сколько целых единиц списать. */
    int drain(double amount) {
        drain += amount;
        int whole = (int) drain;
        drain -= whole;
        return whole;
    }

    public void reset() {
        progress = 0;
        drain = 0;
    }

    /** Каждый тик, пока рельса в основной руке. */
    public void observe(Player player, RailStats stats, int slot, long now) {
        if (now - lastSeen > 2 || slot != lastSlot) {
            drawUntil = now + stats.drawTicks();
            deployed = false;
            reset();
        }
        lastSeen = now;
        lastSlot = slot;
        Vec3 at = player.position();
        boolean moved = lastPosition != null && at.distanceToSqr(lastPosition) > 1e-4;
        lastPosition = at;
        still = moved ? 0 : Math.min(100, still + 1);
        crouch(stats, player.isShiftKeyDown() && player.onGround());
    }

    /** Сошки: раскладываются, если присевший игрок замер; встал или сдвинулся — складываются. */
    public void crouch(RailStats stats, boolean crouching) {
        if (!stats.bipod() || !crouching || still == 0) {
            deployed = false;
        } else if (still >= RailConfig.BIPOD_TICKS.get()) {
            deployed = true;
        }
    }

    /** Тик удержания ПКМ. До конца вскидывания и подачи болта конденсатор ждёт. */
    public void charge(RailStats stats, long feedUntil, long now) {
        if (ready() || now < drawUntil || now < feedUntil) {
            return;
        }
        double need = deployed ? 1.0 : stats.chargeTicks() * (moving() ? 1.0 : 1.0 - stats.stillBonus());
        progress += 1.0 / Math.max(1.0, need);
        if (progress > 1.0 - 1e-6) {
            progress = 1.0;
        }
    }
}
