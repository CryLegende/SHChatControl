package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MentionsTest {

    private static final Style STYLE = Style.style(NamedTextColor.YELLOW, TextDecoration.BOLD);

    /** Les morceaux du message qui portent le style, dans l'ordre. */
    private static List<String> mis(Component c) {
        List<String> out = new ArrayList<>();
        collecter(c, out);
        return out;
    }

    private static void collecter(Component c, List<String> out) {
        if (c instanceof net.kyori.adventure.text.TextComponent t && STYLE.color().equals(t.color())
                && t.decoration(TextDecoration.BOLD) == TextDecoration.State.TRUE) {
            out.add(t.content());
        }
        for (Component enfant : c.children()) {
            collecter(enfant, out);
        }
    }

    private static String texte(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    @Test
    void unPseudoEntier() {
        Component r = Mentions.mettreEnAvant(Component.text("salut Bruno, ça va ?"), "Bruno", STYLE);
        assertEquals(List.of("Bruno"), mis(r));
        assertEquals("salut Bruno, ça va ?", texte(r));
    }

    @Test
    void majusculesDuTexteGardees() {
        Component r = Mentions.mettreEnAvant(Component.text("coucou bRuNo"), "Bruno", STYLE);
        assertEquals(List.of("bRuNo"), mis(r));
        assertEquals("coucou bRuNo", texte(r));
    }

    @Test
    void pasDansUnAutreMot() {
        assertEquals(List.of(), mis(Mentions.mettreEnAvant(Component.text("Brunon et xBruno et Bruno_2"), "Bruno", STYLE)));
    }

    @Test
    void plusieursPseudosEnUnPassage() {
        Component r = Mentions.mettreEnAvant(Component.text("Aline, Bruno et Chloe, venez ; Bruno ?"), List.of("Bruno", "Aline"), STYLE);
        assertEquals(List.of("Aline", "Bruno", "Bruno"), mis(r));
        assertEquals("Aline, Bruno et Chloe, venez ; Bruno ?", texte(r));
    }

    @Test
    void unPseudoQuiEnContientUnAutre() {
        Component r = Mentions.mettreEnAvant(Component.text("Cm1 Cm12 Cm123"), List.of("Cm1", "Cm12"), STYLE);
        assertEquals(List.of("Cm1", "Cm12"), mis(r));
    }

    @Test
    void pseudoBedrockAvecOuSansLePoint() {
        Component r = Mentions.mettreEnAvant(Component.text("salut Pseudo et .Pseudo ."), ".Pseudo", STYLE);
        assertEquals(List.of("Pseudo", ".Pseudo"), mis(r));
        assertEquals("salut Pseudo et .Pseudo .", texte(r));
    }

    @Test
    void caracteresSpeciauxDuPseudo() {
        Component r = Mentions.mettreEnAvant(Component.text("a.b et axb"), "a.b", STYLE);
        assertEquals(List.of("a.b"), mis(r));
    }
}
