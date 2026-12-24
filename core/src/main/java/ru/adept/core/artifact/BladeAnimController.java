package ru.adept.core.artifact;

import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;

/**
 * Действия энергоклинка — анимации, которые запускает сервер: доставание, удары серии, рывок, волна поля, перегрузка.
 * Файл анимаций пишет {@code tools/models/BladeAnimations.java}.
 *
 * {@link #hold} — только для снимков автотеста: анимация доходит до этого тика и замирает. Удар длится треть секунды,
 * иначе внешний снимок экрана попадал бы в покой. В игре отрицателен и ни на что не влияет.
 */
public final class BladeAnimController extends AnimationController<EnergyBladeItem> {
    static final String NAME = "draw";
    static final String IGNITE = "ignite";
    static final String SWING_1 = "swing1";
    static final String SWING_2 = "swing2";
    static final String FINISH = "finish";
    static final String WAVE = "wave";
    static final String DASH = "dash";
    static final String OVERLOAD = "overload";
    /** Все запускаемые анимации; тест сверяет список с файлом. */
    public static final String[] ALL = {IGNITE, SWING_1, SWING_2, FINISH, WAVE, DASH, OVERLOAD};

    /** Тик, на котором анимация замирает; меньше нуля — не замирает. */
    public static volatile double hold = -1;

    BladeAnimController(EnergyBladeItem blade) {
        super(blade, NAME, 0, state -> PlayState.STOP);
        for (String name : ALL) {
            triggerableAnim(name, RawAnimation.begin().thenPlay(name));
        }
    }

    @Override
    protected double adjustTick(double tick) {
        double time = super.adjustTick(tick);
        return hold >= 0 ? Math.min(time, hold) : time;
    }

    /** Анимация удара: в серии чередуются два взмаха, последний — свой, с «Волной поля» — волна. */
    public static String strike(int series, int length, boolean wave) {
        int place = Math.floorMod(series - 1, Math.max(1, length));
        if (place == Math.max(1, length) - 1) {
            return wave ? WAVE : FINISH;
        }
        return place % 2 == 0 ? SWING_1 : SWING_2;
    }
}
