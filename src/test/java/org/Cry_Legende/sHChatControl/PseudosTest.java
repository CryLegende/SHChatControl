package org.Cry_Legende.sHChatControl;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PseudosTest {

    private static List<Pseudos.Liste> lire(String texte) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(texte);
        return Pseudos.lire(y);
    }

    @Test
    void chaqueListeASesLimites() throws Exception {
        List<Pseudos.Liste> l = lire("""
                joueurs-recents:
                  joueurs:
                    commandes: ["/pay <joueur>"]
                  equipe:
                    jours: 0
                    maximum: 9999
                    commandes: ["/eco * <joueur>"]
                """);
        assertEquals(92, l.get(0).jours());
        assertEquals(500, l.get(0).maximum());
        assertEquals(0, l.get(1).jours());
        assertEquals(1000, l.get(1).maximum());
        assertEquals("eco", l.get(1).places().get(0).racine);
    }

    @Test
    void sansSectionRienEtUneLigneSansJoueurEstRefusee() throws Exception {
        assertTrue(lire("actif: false\n").isEmpty());
        FichierFaux e = assertThrows(FichierFaux.class, () -> lire("joueurs-recents:\n  joueurs:\n    commandes: [/pay]\n"));
        assertEquals("tab.yml", e.fichier);
    }

    @Test
    void leFichierDuJarSeLit() throws Exception {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(new java.io.File("src/main/resources/tab.yml"));
        assertEquals(2, Pseudos.lire(y).size());
    }
}
