package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TextesTest {

    private static Textes textes(String yaml) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString("survol-commande: \"&7Lancer {commande}\"\n" + yaml);
        return new Textes(y);
    }

    private static List<String> lancees(Component c) {
        List<String> out = new ArrayList<>();
        if (c.clickEvent() != null && c.clickEvent().payload() instanceof ClickEvent.Payload.Text t) {
            out.add(t.value());
        }
        c.children().forEach(e -> out.addAll(lancees(e)));
        return out;
    }

    private static String brut(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    @Test
    void uneCommandeEcriteParUnJoueurNeSeCliquePas() throws Exception {
        Textes t = textes("recu: \"&e{emetteur} &8» &7{message} &8(&e[/r]&8)\"\n");
        Component c = t.composant("recu", Map.of("emetteur", "Bob"), Map.of("message", Component.text("[/pay Bob 1000] et [/is leave]")));
        assertEquals(List.of("/r"), lancees(c));
        assertEquals("Bob » [/pay Bob 1000] et [/is leave] (/r)", brut(c));
    }

    @Test
    void uneCommandeDuModeleGardeSaCouleurEtSesValeurs() throws Exception {
        Textes t = textes("refus: \"&7Tapez &e[/mp {joueur}] &7ou &a[/menu]\"\n");
        Component c = t.composant("refus", Map.of("joueur", "Bob"), Map.of());
        assertEquals(List.of("/mp Bob", "/menu"), lancees(c));
        assertEquals("Tapez /mp Bob ou /menu", brut(c));
        TextComponent style = (TextComponent) c.children().get(1);
        assertEquals(NamedTextColor.YELLOW, style.color());
    }

    @Test
    void uneLigneDeRegleRendSesCommandesCliquables() throws Exception {
        Component c = textes("").lire("&7Faites &c[/minijeu leave] &7pour le quitter.");
        assertEquals(List.of("/minijeu leave"), lancees(c));
        assertEquals("Faites /minijeu leave pour le quitter.", brut(c));
    }

    @Test
    void unTexteSansCommandeResteUnTexte() throws Exception {
        Component c = textes("").lire("&7Tapez &e/r <message> &7ou [Survolez]");
        assertEquals(List.of(), lancees(c));
        assertEquals("Tapez /r <message> ou [Survolez]", brut(c));
    }
}
