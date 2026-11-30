package org.Cry_Legende.sHChatControl.api;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/**
 * Un message privé va partir. Appelé hors du fil principal. Annulé, il n'arrive pas et l'émetteur ne reçoit aucun
 * message de ce plugin : celui qui annule prévient l'émetteur lui-même.
 */
public final class MessagePriveEvent extends Event implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final CommandSender emetteur;
    private final Player destinataire;
    private String message;
    private boolean annule;

    public MessagePriveEvent(CommandSender emetteur, Player destinataire, String message) {
        super(true);
        this.emetteur = emetteur;
        this.destinataire = destinataire;
        this.message = message;
    }

    /** Le joueur qui écrit, ou la console. */
    public CommandSender getEmetteur() {
        return emetteur;
    }

    public Player getDestinataire() {
        return destinataire;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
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
