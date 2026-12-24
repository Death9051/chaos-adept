package ru.adept.core.artifact;

import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * Анимации рельсы, их запускает сервер. Главный контроллер: заряд (замирает на последнем кадре), удержание готового
 * заряда, выстрел (за ним сразу подача) и подача при смене болта. Второй контроллер — сошки, поэтому они
 * раскладываются поверх заряда.
 *
 * {@link #hold} — только для снимков автотеста: анимация доходит до этого тика и замирает.
 */
public final class RailAnimController extends AnimationController<RailGunItem> {
    static final String MAIN = "main";
    static final String BIPOD = "bipod";
    static final String CHARGE = "charge";
    static final String HOLD = "hold";
    static final String FIRE = "fire";
    static final String FEED = "feed";
    static final String BIPOD_OPEN = "bipod_open";
    static final String BIPOD_CLOSE = "bipod_close";
    /** Все анимации файла; тест сверяет список с ним. */
    public static final String[] ALL = {CHARGE, HOLD, FIRE, FEED, BIPOD_OPEN, BIPOD_CLOSE};

    /** Тик, на котором анимация замирает; меньше нуля — не замирает. */
    public static volatile double hold = -1;

    private RailAnimController(RailGunItem gun, String name) {
        super(gun, name, 0, state -> PlayState.STOP);
    }

    static RailAnimController main(RailGunItem gun) {
        RailAnimController c = new RailAnimController(gun, MAIN);
        c.triggerableAnim(CHARGE, RawAnimation.begin().thenPlayAndHold(CHARGE));
        c.triggerableAnim(HOLD, RawAnimation.begin().thenLoop(HOLD));
        c.triggerableAnim(FIRE, RawAnimation.begin().thenPlay(FIRE).thenPlay(FEED));
        c.triggerableAnim(FEED, RawAnimation.begin().thenPlay(FEED));
        return c;
    }

    static RailAnimController bipod(RailGunItem gun) {
        RailAnimController c = new RailAnimController(gun, BIPOD);
        c.triggerableAnim(BIPOD_OPEN, RawAnimation.begin().thenPlayAndHold(BIPOD_OPEN));
        c.triggerableAnim(BIPOD_CLOSE, RawAnimation.begin().thenPlay(BIPOD_CLOSE));
        return c;
    }

    @Override
    protected double adjustTick(double tick) {
        double time = super.adjustTick(tick);
        return hold >= 0 ? Math.min(time, hold) : time;
    }
}
