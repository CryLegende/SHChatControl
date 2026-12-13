package org.Cry_Legende.sHChatControl;

import com.google.gson.JsonObject;
import org.Cry_Legende.sHNetwork.api.NetPlayer;
import org.Cry_Legende.sHNetwork.api.SHNetworkAPI;

import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Pont vers SHNetwork pour /clearchat. Cette classe n'est chargée que si SHNetwork est installé. */
final class LienShNetwork implements Nettoyage.ReseauClear {

    private static final String CANAL_TOUS = "clearchat.tous";
    private static final String CANAL_JOUEUR = "clearchat.joueur";

    private final SHNetworkAPI api = SHNetworkAPI.get();

    private LienShNetwork() {
    }

    static Nettoyage.ReseauClear ouvrir(Consumer<String> surTous, BiConsumer<UUID, String> surJoueur) {
        LienShNetwork lien = new LienShNetwork();
        lien.api.subscribe(CANAL_TOUS, message -> {
            try {
                surTous.accept(message.object().get("par").getAsString());
            } catch (RuntimeException e) {
                // message illisible : le bus ne s'arrête jamais pour lui
            }
        }, true);
        lien.api.subscribe(CANAL_JOUEUR, message -> {
            try {
                JsonObject json = message.object();
                surJoueur.accept(UUID.fromString(json.get("joueur").getAsString()), json.get("par").getAsString());
            } catch (RuntimeException e) {
                // idem
            }
        }, true);
        return lien;
    }

    @Override
    public Distant trouver(String pseudo) {
        Optional<NetPlayer> trouve = api.find(pseudo).filter(p -> !p.server().equals(api.serverName()));
        return trouve.map(p -> new Distant(p.uuid(), p.name())).orElse(null);
    }

    @Override
    public void nettoyerTous(String par) {
        JsonObject json = new JsonObject();
        json.addProperty("par", par);
        api.publish(CANAL_TOUS, json.toString());
    }

    @Override
    public void nettoyerJoueur(UUID joueur, String par) {
        JsonObject json = new JsonObject();
        json.addProperty("joueur", joueur.toString());
        json.addProperty("par", par);
        api.publish(CANAL_JOUEUR, json.toString());
    }
}
