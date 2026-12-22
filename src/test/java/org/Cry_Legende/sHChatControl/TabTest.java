package org.Cry_Legende.sHChatControl;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TabTest {

    private static YamlConfiguration yaml(String texte) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(texte);
        return y;
    }

    @Test
    void unGroupeReprendLesCommandesDeCeuxDontIlHerite() throws Exception {
        Tab t = Tab.lire(yaml("""
                actif: true
                groupes:
                  default:
                    commandes: ["/spawn", "/sell"]
                  vip:
                    priorite: 1
                    herite: default
                    commandes: ["/back", "/sell hand"]
                  vipelite:
                    priorite: 3
                    herite: vip
                    commandes: ["/Speed"]
                """));
        assertEquals(Set.of("spawn", "sell"), t.parDefaut.commandes());
        assertEquals(Set.of("spawn", "sell", "back"), t.groupes.get(1).commandes());
        assertEquals("vipelite", t.groupes.get(0).nom());
        assertEquals(Set.of("spawn", "sell", "back", "speed"), t.groupes.get(0).commandes());
        assertEquals("shchatcontrol.tab.vipelite", t.groupes.get(0).permission());
    }

    @Test
    void unHeritageEnBoucleOuUnParentAbsentEstRefuse() {
        assertThrows(IllegalArgumentException.class, () -> Tab.lire(yaml("""
                actif: true
                groupes:
                  default:
                    herite: vip
                  vip:
                    herite: default
                """)));
        assertThrows(IllegalArgumentException.class, () -> Tab.lire(yaml("""
                actif: true
                groupes:
                  default:
                    herite: inconnu
                """)));
    }

    @Test
    void sansGroupeParDefautUnFiltreActifEstRefuseEtUnFiltreCoupeEstLibre() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> Tab.lire(yaml("actif: true\ngroupes:\n  vip:\n    commandes: [/a]\n")));
        assertFalse(Tab.lire(yaml("actif: false\n")).actif);
        assertTrue(Tab.lire(yaml("actif: true\ngroupes:\n  default:\n    commandes: [/a]\n")).actif);
    }
}
