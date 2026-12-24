package org.Cry_Legende.sHChatControl;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHChatControl.api.Conversations;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ConversationsTest {

    private static AsyncChatEvent message() {
        return new AsyncChatEvent(true, null, Set.of(), null, Component.text("salut"), Component.text("salut"), null);
    }

    @Test
    void seulLeMessagePrisEnPriveAUnDestinataire() {
        AsyncChatEvent prive = message(), autre = message();
        assertNull(Conversations.destinataire(prive));
        Conversations.prise(prive, "Steve");
        assertEquals("Steve", Conversations.destinataire(prive));
        assertNull(Conversations.destinataire(autre));
    }

    @Test
    void laConversationEnCoursSeLitAvantLeMessage() {
        UUID steve = new UUID(0, 1);
        assertNull(Conversations.enCours(steve), "plugin pas encore démarré");
        Conversations.source(joueur -> joueur.equals(steve) ? "Alex" : null);
        assertEquals("Alex", Conversations.enCours(steve));
        assertNull(Conversations.enCours(new UUID(0, 2)));
        Conversations.source(null);
        assertNull(Conversations.enCours(steve));
    }
}
