package ru.adept.core.focus;

/**
 * Огранка — тип фокуса («Материалы», «Фокусы»). Нагрудник лёгкой брони (ответ щита на удар): отталкивание,
 * ослепляющая вспышка, быстрый перезаряд щита, замедление вокруг. Оружие (каждый полный удар клинка): похищение, казнь,
 * разоружение, страх, метка, оглушение, притягивание. Новые огранки — только в конец: номер хранит ограночная машина.
 */
public enum FocusCut {
    KNOCKBACK("knockback", "light/chest"),
    FLASH("flash", "light/chest"),
    RECHARGE("recharge", "light/chest"),
    SLOW("slow", "light/chest"),
    STEAL("steal", "blade/focus"),
    EXECUTE("execute", "blade/focus"),
    DISARM("disarm", "blade/focus"),
    FEAR("fear", "blade/focus"),
    MARK("mark", "blade/focus"),
    STUN("stun", "blade/focus"),
    PULL("pull", "blade/focus");

    private final String id;
    private final String segment;

    FocusCut(String id, String segment) {
        this.id = id;
        this.segment = segment;
    }

    public String id() {
        return id;
    }

    /** Сегмент, в гнездо которого встаёт фокус. */
    public String segment() {
        return segment;
    }

    public static FocusCut byId(String id) {
        for (FocusCut c : values()) {
            if (c.id.equals(id)) {
                return c;
            }
        }
        return null;
    }

    public static FocusCut byIndex(int index) {
        FocusCut[] all = values();
        return all[Math.floorMod(index, all.length)];
    }
}
