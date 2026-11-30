package org.Cry_Legende.sHChatControl.api;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

import java.util.Set;

/**
 * Un message du chat va partir. Appelé hors du fil principal. Retirer un joueur des destinataires lui cache le
 * message ; annuler l'évènement le cache à tout le monde.
 */
public final class ChatAvantEnvoiEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player auteur;
    private final Set<Player> destinataires;
    private Component message;
    private boolean annule;

    public ChatAvantEnvoiEvent(Player auteur, Component message, Set<Player> destinataires) {
        super(true);
        this.auteur = auteur;
        this.message = message;
        this.destinataires = destinataires;
    }

    public Player getAuteur() {
        return auteur;
    }

    /** Le texte du message, sans la mise en forme de la ligne de chat. */
    public Component getMessage() {
        return message;
    }

    public void setMessage(Component message) {
        this.message = message;
    }

    /** Les joueurs qui vont recevoir le message, modifiable. */
    public Set<Player> getDestinataires() {
        return destinataires;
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
