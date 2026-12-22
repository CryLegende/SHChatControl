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
        Reglages.Regle r = new Reglages.Regle("revent", entrees("is", "warp"), entrees("is tc", "is teamchat"), java.util.Set.of(), null, "", List.of());
        assertFalse(r.vise("is tc".split(" "), null));
        assertFalse(r.vise("is teamchat salut".split(" "), null));
        assertTrue(r.vise("is".split(" "), null));
        assertTrue(r.vise("is go".split(" "), null));
        assertTrue(r.vise("is tcx".split(" "), null));
        assertTrue(r.vise("warp tc".split(" "), null));
        assertFalse(r.vise("msg Bob".split(" "), null));
    }

    @Test
    void unEspaceDeNomsEstRefuseEnBlocSaufLesExceptions() {
        Reglages.Regle r = new Reglages.Regle("essentials", entrees(), entrees("kit", "kits", "ekit", "ekits"),
                java.util.Set.of("essentials"), null, "", List.of());
        assertTrue(r.vise("back".split(" "), "essentials"));
        assertTrue(r.vise("".split(" "), "essentials"));
        assertFalse(r.vise("kit".split(" "), "essentials"));
        assertFalse(r.vise("ekits".split(" "), "essentials"));
        assertFalse(r.vise("back".split(" "), null));
        assertFalse(r.vise("back".split(" "), "bukkit"));
    }

    @Test
    void uneEntreeAvecSonEspaceDeNomsNeVisePasLaCommandeSimple() {
        Reglages.Regle r = new Reglages.Regle("msg", entrees("minecraft:msg"), entrees(), java.util.Set.of(), null, "", List.of());
        assertTrue(r.vise("msg bob".split(" "), "minecraft"));
        assertFalse(r.vise("msg bob".split(" "), null));
        assertFalse(r.vise("msg bob".split(" "), "essentials"));
    }

    @Test
    void uneEtoileVisePimporteQuelEspaceDeNoms() {
        Reglages.Regle r = new Reglages.Regle("tous", entrees(), entrees("kit"), java.util.Set.of("*"), null, "", List.of());
        assertTrue(r.vise("ver".split(" "), "bukkit"));
        assertTrue(r.vise("is".split(" "), "superiorskyblock2"));
        assertFalse(r.vise("is".split(" "), null));
        assertFalse(r.vise("kit".split(" "), "essentials"));
    }
}
