package org.Cry_Legende.sHChatControl;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReglesTest {

    private static List<String[]> entrees(String... lignes) {
        List<String[]> l = new ArrayList<>();
        for (String ligne : lignes) {
            l.add(ligne.split(" "));
        }
        return l;
    }

    @Test
    void uneExceptionPasseEtLeResteEstRefuse() {
        Reglages.Regle r = new Reglages.Regle("revent", entrees("is", "warp"), entrees("is tc", "is teamchat"), null, "", List.of());
        assertFalse(r.vise("is tc".split(" ")));
        assertFalse(r.vise("is teamchat salut".split(" ")));
        assertTrue(r.vise("is".split(" ")));
        assertTrue(r.vise("is go".split(" ")));
        assertTrue(r.vise("is tcx".split(" ")));
        assertTrue(r.vise("warp tc".split(" ")));
        assertFalse(r.vise("msg Bob".split(" ")));
    }
}
