package org.Cry_Legende.sHChatControl.api;

import io.papermc.paper.event.player.AsyncChatEvent;

import java.lang.ref.WeakReference;

/**
 * Dit à qui était destiné un message du chat pris par une conversation privée (« /mp joueur » sans message). L'évènement est alors
 * annulé : sans cette réponse, un plugin qui lit le chat après celui-ci croirait à un message public bloqué.
 */
public final class Conversations {

    private record Prise(WeakReference<AsyncChatEvent> evenement, String destinataire) {
    }

    /** Un évènement du chat passe d'un écouteur à l'autre sur le même fil : la dernière prise de ce fil suffit. */
    private static final ThreadLocal<Prise> DERNIERE = new ThreadLocal<>();

    private Conversations() {
    }

    /** Le pseudo du joueur à qui ce message était destiné, null s'il était pour tout le monde. À demander pendant l'évènement. */
    public static String destinataire(AsyncChatEvent e) {
        Prise p = DERNIERE.get();
        return p != null && p.evenement.refersTo(e) ? p.destinataire : null;
    }

    /** Réservé à SHChatControl : ce message part en privé, ou il est retenu parce que la conversation vient de se fermer. */
    public static void prise(AsyncChatEvent e, String destinataire) {
        DERNIERE.set(new Prise(new WeakReference<>(e), destinataire));
    }
}
