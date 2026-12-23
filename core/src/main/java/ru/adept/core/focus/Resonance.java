package ru.adept.core.focus;

import ru.adept.core.config.WeaponFocusConfig;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Резонансы оружия («Материалы», «Фокусы»): сочетание фокусов одной цепочки, порядок не важен. */
public enum Resonance {
    VERDICT(FocusCut.MARK, FocusCut.EXECUTE),                       // «Приговор»
    LEECH(FocusCut.STEAL, FocusCut.DISARM),                         // «Пиявка»
    PANIC(FocusCut.FEAR, FocusCut.STUN),                            // «Паника»
    HARPOON(FocusCut.PULL, FocusCut.STUN),                          // «Гарпун»
    HUNT(FocusCut.MARK, FocusCut.PULL),                             // «Охота»
    RETRIBUTION(FocusCut.EXECUTE, FocusCut.FEAR),                   // «Кара»
    FEAST(FocusCut.STEAL, FocusCut.EXECUTE),                        // «Пир»
    IMPOTENCE(FocusCut.DISARM, FocusCut.MARK),                      // «Бессилие»
    SLAUGHTER(FocusCut.EXECUTE, FocusCut.FEAR, FocusCut.PULL),      // «Бойня»
    PREDATOR(FocusCut.STEAL, FocusCut.MARK, FocusCut.STUN);         // «Хищник»

    private final Set<FocusCut> cuts;

    Resonance(FocusCut first, FocusCut... rest) {
        cuts = EnumSet.of(first, rest);
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Set<FocusCut> cuts() {
        return cuts;
    }

    /** Числа для описания, при обычных кристаллах (кристалл узла усиливает резонанс). */
    public Object[] descArgs() {
        return switch (this) {
            case VERDICT -> new Object[]{format(100 * WeaponFocusConfig.VERDICT_BELOW.get())};
            case LEECH -> new Object[]{format(WeaponFocusConfig.LEECH_TICKS.get() / 20.0)};
            case PANIC -> new Object[]{format(WeaponFocusConfig.PANIC_RADIUS.get())};
            case HARPOON -> new Object[]{format(100 * WeaponFocusConfig.HARPOON_CRIT.get())};
            case HUNT -> new Object[]{format(WeaponFocusConfig.HUNT_RADIUS.get())};
            case RETRIBUTION -> new Object[]{format(WeaponFocusConfig.RETRIBUTION_RADIUS.get())};
            case FEAST -> new Object[]{format(WeaponFocusConfig.FEAST_HEAL.get())};
            case IMPOTENCE -> new Object[]{format(WeaponFocusConfig.IMPOTENCE_TICKS.get() / 20.0),
                    format(WeaponFocusConfig.IMPOTENCE_COOLDOWN.get() / 20.0)};
            case SLAUGHTER -> new Object[]{format(WeaponFocusConfig.RETRIBUTION_RADIUS.get()), format(WeaponFocusConfig.PULL_RADIUS.get())};
            case PREDATOR -> new Object[]{format(WeaponFocusConfig.PREDATOR_TICKS.get() / 20.0)};
        };
    }

    private static String format(double value) {
        return ru.adept.core.artifact.StepTexts.format(value);
    }

    /** Резонансы набора огранок. Тройной вбирает двойные из своих же фокусов: «Бойня» — это и «Кара». */
    public static List<Resonance> of(Set<FocusCut> chain) {
        List<Resonance> out = new ArrayList<>();
        for (Resonance r : values()) {
            if (chain.containsAll(r.cuts)) {
                out.add(r);
            }
        }
        List<Resonance> all = List.copyOf(out);
        out.removeIf(r -> all.stream().anyMatch(o -> o != r && o.cuts.containsAll(r.cuts)));
        return out;
    }
}
