package org.Cry_Legende.sHChatControl.api;

import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** Un message du chat est parti. Appelé hors du fil principal, pour relayer ou compter les messages. */
public final class ChatApresEnvoiEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player auteur;
    private final Component message;
    private final String texte;
    private final int destinataires;

    public ChatApresEnvoiEvent(Player auteur, Component message, String texte, int destinataires) {
        super(true);
        this.auteur = auteur;
        this.message = message;
        this.texte = texte;
        this.destinataires = destinataires;
    }

    public Player getAuteur() {
        return auteur;
    }

    /** Le message envoyé, sans la mise en forme de la ligne de chat. */
    public Component getMessage() {
        return message;
    }

    /** Le texte brut du message : un mot-clé ([item]…) y reste tel que tapé. */
    public String getTexte() {
        return texte;
    }

    /** Nombre de joueurs qui ont reçu le message. */
    public int getDestinataires() {
        return destinataires;
    }

    @Override
    public @NotNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
