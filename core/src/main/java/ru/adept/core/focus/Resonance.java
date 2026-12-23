package ru.adept.core.focus;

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
