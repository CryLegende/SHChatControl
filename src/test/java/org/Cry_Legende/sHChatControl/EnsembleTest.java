package org.Cry_Legende.sHChatControl;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnsembleTest {

    @Test
    void unJoueurSeulSAnnonceToutDeSuite() {
        Ensemble<String> e = new Ensemble<>();
        assertTrue(e.seul("Alice", 100, 30));
        assertTrue(e.vide());
        assertTrue(e.seul("Bob", 131, 30), "assez longtemps après");
    }

    @Test
    void ceuxQuiArriventEnsembleSontRetenusJusquAuDernier() {
        Ensemble<String> e = new Ensemble<>();
        assertTrue(e.seul("Alice", 100, 30));
        assertFalse(e.seul("Bob", 101, 30));
        assertFalse(e.seul("Chloé", 125, 30));
        assertEquals(List.of(), e.finis(140, 30), "ça arrive encore");
        assertFalse(e.seul("David", 150, 30));
        assertEquals(List.of(), e.finis(170, 30));
        assertEquals(List.of("Bob", "Chloé", "David"), e.finis(180, 30));
        assertTrue(e.vide());
        assertTrue(e.seul("Emma", 200, 30));
    }
}
