package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CiteesTest {

    private static final Set<String> VUES = Set.of("is", "pay", "cut", "place");
    private final Citees citees = new Citees(List.of("/money", "is", "is leave", "is acces", "settings", "warp", "warp *", "vote"),
            new Citees.Survols(c -> Component.text("L" + c), c -> Component.text("E" + c)));

    /** « texte cliqué -> clic », dans l'ordre. */
    private static List<String> clics(Component c) {
        List<String> out = new ArrayList<>();
        collecter(c, out);
        return out;
    }

    private static void collecter(Component c, List<String> out) {
        ClickEvent<?> e = c.clickEvent();
        if (e != null) {
            String valeur = e.payload() instanceof ClickEvent.Payload.Text t ? t.value()
                    : e.payload() instanceof ClickEvent.Payload.Custom x ? "@" + Citees.commande(x.key()) : "?";
            out.add(((TextComponent) c).content() + " -> " + valeur);
        }
        for (Component enfant : c.children()) {
            collecter(enfant, out);
        }
    }

    private static String texte(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    private List<String> neuf(String codes) {
        Component avant = Couleurs.lire(codes);
        Component apres = citees.rendre(avant, true, VUES);
        assertEquals(texte(avant), texte(apres));
        return clics(apres);
    }

    @Test
    void entreParentheses() {
        assertEquals(List.of("/money -> @money"), neuf("&8 • &a+50 SHCoins &7(/money)"));
    }

    @Test
    void plusieursMots() {
        assertEquals(List.of("/is leave -> @is leave"), neuf("&7Pour partir, &e/is leave"));
        assertEquals(List.of("/is acces -> @is acces"), neuf("&7Quittez-le dans &e/is acces&7."));
    }

    @Test
    void auMilieuDUnePhrase() {
        assertEquals(List.of("/is leave -> @is leave"), neuf("&7Tapez /is leave pour quitter"));
        assertEquals(List.of("/settings -> @settings", "/vote -> @vote"), neuf("&7Ouvrez /settings, ou /vote !"));
    }

    @Test
    void familleSeulementSurUnMot() {
        assertEquals(List.of("/warp box -> @warp box"), neuf("&7utilisées au &e/warp box&7."));
        assertEquals(List.of("/warp -> @warp"), neuf("&7Tapez /warp pour voir les lieux"));
    }

    @Test
    void uneAutreCommandeSEcrit() {
        assertEquals(List.of("/pay  -> /pay "), neuf("&7Tapez &e/pay <joueur> <montant>").stream().map(s -> s.replace("/pay ->", "/pay  ->")).toList());
        assertEquals(List.of("/cut confirm -> /cut confirm"), neuf("&7Utilisez &6/cut confirm &7pour confirmer."));
        assertEquals(List.of("/place -> /place"), neuf("&7Tapez /place cancel pour annuler"));
    }

    @Test
    void pasUneCommande() {
        for (String s : List.of("et/ou", "1/2", "https://skyhand.fr/vote", "50 SHCoins/h", "le 24/12", "/inconnue", "a /1 b", "<click:/vote>")) {
            Component c = Couleurs.lire("&7" + s);
            assertSame(c, citees.rendre(c, true, VUES), s);
        }
        Component c = Couleurs.lire("&7Bonjour");
        assertSame(c, citees.rendre(c, true, null));
    }

    @Test
    void ancienClientSansPassageParLeServeur() {
        assertEquals(List.of("/money -> /money"), clics(citees.rendre(Couleurs.lire("&7(/money)"), false, VUES)));
        Component deja = Component.text("ici").clickEvent(ClickEvent.runCommand("/vote"));
        assertSame(deja, citees.rendre(deja, false, VUES));
    }

    @Test
    void clicDejaPoseSansQuestion() {
        Component deja = Component.text("Voir ").append(Component.text("ici /money").clickEvent(ClickEvent.runCommand("/vote")));
        assertEquals(List.of("ici /money -> @vote"), clics(citees.rendre(deja, true, VUES)));
        Component autre = Component.text("Oui").clickEvent(ClickEvent.runCommand("/tpaccept Tom"));
        assertSame(autre, citees.rendre(autre, true, VUES));
    }

    @Test
    void leTexteDUnJoueurResteDuTexte() {
        Component c = Component.textOfChildren(Component.text("va dans /money"), Ligne.JOUEUR);
        assertSame(c, citees.rendre(c, true, VUES));
    }

    @Test
    void survolGardeOuPose() {
        Component sien = Component.text("/money").hoverEvent(HoverEvent.showText(Component.text("X")));
        Component r = citees.rendre(sien, true, VUES);
        assertEquals(List.of("/money -> @money"), clics(r));
        assertEquals("X", texte((Component) r.hoverEvent().value()));
        assertNull(r.children().getFirst().hoverEvent());
        Component sans = citees.rendre(Component.text("/money"), true, VUES);
        assertEquals("L/money", texte((Component) sans.children().getFirst().hoverEvent().value()));
    }

    @Test
    void stylesEtEnfantsGardes() {
        Component c = Component.text("Allez dans /money", net.kyori.adventure.text.format.NamedTextColor.RED).append(Component.text(" vite"));
        Component r = citees.rendre(c, true, VUES);
        assertEquals("Allez dans /money vite", texte(r));
        assertEquals(net.kyori.adventure.text.format.NamedTextColor.RED, r.color());
        assertEquals(List.of("/money -> @money"), clics(r));
    }

    @Test
    void cles() {
        assertEquals("is leave", Citees.commande(Citees.cle("Is Leave")));
        assertNull(Citees.cle("warp été"));
        assertNull(Citees.commande(net.kyori.adventure.key.Key.key("shdialogs", "menu/x")));
        assertTrue(citees.sure("WARP Box"));
        assertFalse(citees.sure("warp box moi"));
        assertFalse(citees.sure("pay Tom 100"));
        assertFalse(citees.sure("is disband"));
    }
}
