package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.ObjectComponent;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.SpriteObjectContents;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

/** Les icônes écrites dans une barre d'action. */
class IconesTest {

    private static Component lire(String texte) {
        return LegacyComponentSerializer.legacyAmpersand().deserialize(texte);
    }

    /** Le texte à plat : chaque icône y est écrite [atlas image]. */
    private static String plat(Component c) {
        StringBuilder sb = new StringBuilder();
        if (c instanceof TextComponent t) {
            sb.append(t.content());
        } else if (c instanceof ObjectComponent o && o.contents() instanceof SpriteObjectContents s) {
            sb.append('[').append(s.atlas().value()).append(' ').append(s.sprite().value()).append(']');
        }
        c.children().forEach(x -> sb.append(plat(x)));
        return sb.toString();
    }

    @Test
    void lIconePrendLaPlaceDeSonNom() {
        Component c = Icones.rendre(lire("{icone:item/clock_00} &7Encore &c12 s &8{icone:block/oak_log}{icone:gui/hud/heart/full} fin"), true);
        assertEquals("[items item/clock_00] Encore 12 s [blocks block/oak_log][gui hud/heart/full] fin", plat(c));
    }

    @Test
    void sansIconeLeTexteNaPasDeTrou() {
        assertEquals("Encore 12 s", plat(Icones.rendre(lire("{icone:item/clock_00} &7Encore &c12 s"), false)));
    }

    @Test
    void uneBarreSansIconeResteLeMemeObjet() {
        Component c = lire("&7Vos cookies &8&l» &6{cookies}");
        assertSame(c, Icones.rendre(c, true));
        assertSame(c, Icones.rendre(c, false));
    }

    @Test
    void ellesNePrennentNiLaCouleurNiLeGras() {
        Component image = Icones.image("item/iron_sword");
        assertEquals(NamedTextColor.WHITE, image.color());
        assertEquals(TextDecoration.State.FALSE, image.decoration(TextDecoration.BOLD));
    }

    @Test
    void ceQuUnJoueurTapeResteDuTexte() {
        Component tape = Component.text("regarde {icone:item/diamond} ça");
        assertEquals("regarde {icone item/diamond} ça", plat(Icones.rendre(Icones.taper(tape), true)));
        Component autre = Component.text("coucou");
        assertSame(autre, Icones.taper(autre));
    }

    @Test
    void unNomQuiNEstPasUneImageResteEcrit() {
        assertEquals("{icone:Item/Clock} {icone:../x} a", plat(Icones.rendre(lire("{icone:Item/Clock} {icone:../x} a"), true)));
    }
}
