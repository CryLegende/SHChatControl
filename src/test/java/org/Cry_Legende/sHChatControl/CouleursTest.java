package org.Cry_Legende.sHChatControl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CouleursTest {

    @Test
    void prefixesDuServeur() {
        assertEquals("&c", Couleurs.derniere("&4&lꜰᴏɴᴅᴀ &c"));
        assertEquals("&f", Couleurs.derniere("&fMini&cYTB &f"));
        assertEquals("&7", Couleurs.derniere("&7ᴊᴏᴜᴇᴜʀ &7"));
        assertEquals("&2", Couleurs.derniere("§2Modératrice"));
    }

    @Test
    void stylesIgnoresEtRemiseAZero() {
        assertEquals("&c", Couleurs.derniere("&c&lADMIN"));
        assertEquals("&b", Couleurs.derniere("&B&OVIP"));
        assertEquals("&r", Couleurs.derniere("&cAdmin&r"));
    }

    @Test
    void couleursHexa() {
        assertEquals("&#ffaa00", Couleurs.derniere("&#FFAA00Rang"));
        assertEquals("&#ffaa00", Couleurs.derniere("&x&F&F&A&A&0&0Rang"));
        assertEquals("&#f48854", Couleurs.derniere("<#F48854>Opale"));
        assertEquals("&c", Couleurs.derniere("<#F48854>Opale &c"));
    }

    @Test
    void sansCouleur() {
        assertEquals("", Couleurs.derniere(""));
        assertEquals("", Couleurs.derniere("Rock & Roll &"));
        assertEquals("", Couleurs.derniere("&#12"));
        assertEquals("&f", Couleurs.derniere("&x&F&F"));
    }
}
