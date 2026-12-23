package ru.adept.core.api.event;

import net.minecraft.world.entity.player.Player;

/**
 * В цепочке фокусов оружия сложился резонанс (срез 4): {@code verdict}, {@code leech}, {@code panic}, {@code harpoon},
 * {@code hunt}, {@code retribution}, {@code feast}, {@code impotence}, {@code slaughter}, {@code predator}.
 * Приходит, когда игрок ставит недостающий фокус. {@code first} — первый резонанс этого игрока.
 */
public final class ResonanceEvent extends AdeptEvent {
    private final Player player;
    private final String resonance;
    private final boolean first;

    public ResonanceEvent(Player player, String resonance, boolean first) {
        super(player.getServer());
        this.player = player;
        this.resonance = resonance;
        this.first = first;
    }

    public Player getPlayer() {
        return player;
    }

    public String getResonance() {
        return resonance;
    }

    public boolean isFirst() {
        return first;
    }
}
