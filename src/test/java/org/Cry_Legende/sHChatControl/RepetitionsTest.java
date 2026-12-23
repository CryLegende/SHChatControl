package org.Cry_Legende.sHChatControl;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RepetitionsTest {

    private static final long MS = 1_000_000L;
    private static final Repetitions.Reglage SELL = new Repetitions.Reglage(500 * MS, Set.of("sell", "vendre"));

    @Test
    void toucheMaintenueUneCommandeParDelai() {
        Repetitions r = new Repetitions(() -> SELL);
        int passees = 0;
        for (int i = 0; i < 70; i++) { // 14 par seconde pendant 5 secondes
            passees += r.aIgnorer("sell", i * 71 * MS) ? 0 : 1;
        }
        assertTrue(passees >= 9 && passees <= 10, "passées : " + passees);
    }

    @Test
    void autreCommandeJamaisIgnoree() {
        Repetitions r = new Repetitions(() -> SELL);
        assertFalse(r.aIgnorer("spawn", 0));
        assertFalse(r.aIgnorer("spawn", 1));
        assertFalse(r.aIgnorer("sell", 2));
        assertFalse(r.aIgnorer("sell hand", 3), "autre commande : elle passe");
        assertTrue(r.aIgnorer("sell hand", 4));
    }

    @Test
    void espaceDeNomsEtMajuscules() {
        assertTrue(SELL.concerne("shshop:sell"));
        assertTrue(SELL.concerne("SELL"));
        assertFalse(SELL.concerne("sellall"));
    }

    @Test
    void delaiZeroOuListeVideNeCoupentRien() {
        for (Repetitions.Reglage g : new Repetitions.Reglage[]{new Repetitions.Reglage(0, Set.of("sell")), new Repetitions.Reglage(500 * MS, Set.of())}) {
            Repetitions r = new Repetitions(() -> g);
            int passees = 0;
            for (int i = 0; i < 5; i++) {
                passees += r.aIgnorer("sell", i) ? 0 : 1;
            }
            assertEquals(5, passees);
        }
    }
}
