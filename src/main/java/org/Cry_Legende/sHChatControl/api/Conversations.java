package org.Cry_Legende.sHChatControl.api;

import io.papermc.paper.event.player.AsyncChatEvent;

import java.lang.ref.WeakReference;
import java.util.UUID;
import java.util.function.Function;

/**
 * Les lignes du chat qui partent en privé, pendant une conversation (« /mp joueur » sans message). Un plugin qui lit le chat avant
 * celui-ci (un filtre) demande {@link #enCours} ; un plugin qui le lit après demande {@link #destinataire}, car l'évènement est alors
 * annulé et ressemble à un message public bloqué.
 */
public final class Conversations {

    private record Prise(WeakReference<AsyncChatEvent> evenement, String destinataire) {
    }

    /** Un évènement du chat passe d'un écouteur à l'autre sur le même fil : la dernière prise de ce fil suffit. */
    private static final ThreadLocal<Prise> DERNIERE = new ThreadLocal<>();

    private static volatile Function<UUID, String> conversations = joueur -> null;

    private Conversations() {
    }

    /**
     * Le pseudo du joueur à qui partirait une ligne écrite maintenant par celui-ci, null s'il parle à tout le monde. À demander pendant
     * l'évènement du chat, sur son fil : une phrase qu'un plugin fait dire au joueur est toujours publique.
     */
    public static String enCours(UUID joueur) {
        return conversations.apply(joueur);
    }

    /** Réservé à SHChatControl : où lire les conversations ; null quand il s'arrête. */
    public static void source(Function<UUID, String> source) {
        conversations = source == null ? joueur -> null : source;
    }

    /** Le pseudo du joueur à qui ce message est parti, null s'il était pour tout le monde. À demander en MONITOR, pendant l'évènement. */
    public static String destinataire(AsyncChatEvent e) {
        Prise p = DERNIERE.get();
        return p != null && p.evenement.refersTo(e) ? p.destinataire : null;
    }

    /** Réservé à SHChatControl : ce message part en privé, ou il est retenu parce que la conversation vient de se fermer. */
    public static void prise(AsyncChatEvent e, String destinataire) {
        DERNIERE.set(new Prise(new WeakReference<>(e), destinataire));
    }
}
