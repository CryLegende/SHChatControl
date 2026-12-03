package org.Cry_Legende.sHChatControl;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RapprochementTest {

    /** Liste Tab d'un joueur sans grade sur Opale (extrait). */
    private static final Set<String> TAB = Set.of("spawn", "island", "c", "quest", "chall", "is", "warps", "warp", "shop",
            "sell", "hdv", "duel", "mp", "pm", "r", "kits", "afkt", "coll", "codex", "m", "mess", "regles", "box", "lobby",
            "enchanter", "report", "tpa", "pay", "tpahere", "tpaccept", "tpdeny", "tpcancel", "calendrier", "noel",
            "sapin", "carte", "flocons", "cadeau", "place", "cut", "cheque", "xpbottle", "liaison", "discord", "grades",
            "daily", "vote", "fly", "skyhand", "event", "cargaison", "limites", "pets", "titres", "particules",
            "scoreboard", "jobs", "home", "tokens", "bienvenue", "tpdrops", "network", "iteminfo", "bal", "ignore",
            "trade", "bossbar", "infos", "rejoindre", "profil", "conseil", "void", "settings", "visuels", "mail", "csn",
            "minijeu", "jumps", "deco", "inpc", "jake", "shopsjoueurs", "shopjoueur", "marche", "sj", "shopj", "ventes",
            "ping", "liens", "henri", "bar", "exp", "classement", "cookies", "pieces", "pages", "colors", "trash");

    private final Rapprochement r = new Rapprochement(3, 4, 8);

    private void sur(String tape, String attendu) {
        Rapprochement.Resultat res = r.chercher(tape, TAB, 3);
        assertTrue(res.sur(), tape + " devrait être sûr : " + res);
        assertEquals(List.of(attendu), res.proches(), tape);
    }

    private void propose(String tape, String... attendus) {
        Rapprochement.Resultat res = r.chercher(tape, TAB, 3);
        assertFalse(res.sur(), tape + " ne devrait pas être sûr : " + res);
        assertEquals(List.of(attendus), res.proches(), tape);
    }

    private void rien(String tape) {
        assertTrue(r.chercher(tape, TAB, 3).proches().isEmpty(), tape);
    }

    @Test
    void debutDeCommande() {
        sur("sho", "shop");
        sur("vot", "vote");
        sur("spaw", "spawn");
        sur("sel", "sell");
        sur("jak", "jake");
        sur("noe", "noel");
        sur("hom", "home");
        sur("cal", "calendrier");
        sur("tpac", "tpaccept");
    }

    @Test
    void fautesDeFrappe() {
        sur("jobd", "jobs");
        sur("jons", "jobs");
        sur("sapwn", "spawn");
        sur("waprs", "warps");
        sur("shoop", "shop");
        sur("shoo", "shop");
        sur("kitd", "kits");
        sur("trashù", "trash");
    }

    @Test
    void signesEtMajusculesAutour() {
        sur("Spaw,", "spawn");
        sur("JOBD", "jobs");
    }

    @Test
    void plusieursCommandesPossibles() {
        propose("tpd", "tpdeny", "tpdrops");
        propose("col", "coll", "colors");
    }

    @Test
    void tropCourtOuTropLoin() {
        // trois lettres : pas de faute permise
        rien("shp");
        rien("jos");
        rien("bo");
        // faute sur la première lettre : compte double
        rien("qhop");
        rien("tempfly");
        rien("xyzzy");
    }

    @Test
    void laCommandeExacteNEstPasUneFaute() {
        rien("shop");
        rien("Shop");
    }

    @Test
    void plier() {
        assertEquals("spawn", Rapprochement.plier("/Spawn,"));
        assertEquals("generateur", Rapprochement.plier("Générateur"));
        assertEquals("shop", Rapprochement.plier("//shop"));
        assertEquals("is go", Rapprochement.plier("IS GO"));
    }
}
