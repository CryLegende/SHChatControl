package org.Cry_Legende.sHChatControl;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ReglagesTest {

    private final Logger log = Logger.getAnonymousLogger();
    private YamlConfiguration config;
    private YamlConfiguration chat;
    private YamlConfiguration regles;
    private YamlConfiguration tab;

    private static YamlConfiguration duJar(String nom) {
        return YamlConfiguration.loadConfiguration(
                new InputStreamReader(ReglagesTest.class.getResourceAsStream("/" + nom), StandardCharsets.UTF_8));
    }

    @BeforeEach
    void lire() {
        log.setLevel(Level.OFF);
        config = duJar("config.yml");
        // un son se cherche dans les registres du serveur, absents ici
        config.set("mentions.son.nom", "none");
        config.set("messages-prives.son.nom", "none");
        chat = duJar("chat.yml");
        regles = duJar("regles.yml");
        tab = duJar("tab.yml");
    }

    private String fautif() {
        return assertThrows(FichierFaux.class, () -> Reglages.lire(config, chat, regles, tab, log)).fichier;
    }

    @Test
    void lesFichiersDuJarVontEnsemble() {
        assertEquals(10_000L, Reglages.lire(config, chat, regles, tab, log).conversationRetenueMillis);
    }

    @Test
    void lErreurNommeLeFichierFautif() {
        chat.set("parties.message.auteurs", List.of("inconnue"));
        assertEquals("chat.yml", fautif());
        chat = new YamlConfiguration();
        assertEquals("chat.yml", fautif());
        chat = duJar("chat.yml");
        regles.set("regles.exemple-monde-evenement.commandes", null);
        assertEquals("regles.yml", fautif());
        regles = duJar("regles.yml");
        tab.set("actif", true);
        tab.set("groupe-par-defaut", "absent");
        assertEquals("tab.yml", fautif());
    }

    @Test
    void unFormatDeDateFauxLaisseCeluiDeLaNotice() {
        var instant = LocalDateTime.of(2026, 12, 24, 20, 5).atZone(ZoneId.of("Europe/Paris"));
        config.set("formats.date", "jj/mm/aaaa");
        assertEquals("24/12/2026", Reglages.format(config, "formats.date", "dd/MM/yyyy", log).format(instant));
        config.set("formats.date", "d MMMM");
        assertEquals("24 décembre", Reglages.format(config, "formats.date", "dd/MM/yyyy", log).format(instant));
    }
}
