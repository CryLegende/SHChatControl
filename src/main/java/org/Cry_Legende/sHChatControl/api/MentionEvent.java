package org.Cry_Legende.sHChatControl.api;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * Un message du chat cite le pseudo d'un joueur, qui va le voir mis en avant et entendre le son de mention. Appelé
 * hors du fil principal. Annulé, le joueur reçoit le message sans mise en avant ni son.
 */
public final class MentionEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player auteur;
    private final Player mentionne;
    private boolean annule;

    public MentionEvent(Player auteur, Player mentionne) {
        super(true);
        this.auteur = auteur;
        this.mentionne = mentionne;
    }

    public Player getAuteur() {
        return auteur;
    }

    public Player getMentionne() {
        return mentionne;
    }

    @Override
    public boolean isCancelled() {
        return annule;
    }

    @Override
    public void setCancelled(boolean annule) {
        this.annule = annule;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
