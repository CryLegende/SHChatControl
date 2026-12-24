package org.Cry_Legende.sHChatControl;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.command.UnknownCommandEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Commandes ratées (config.yml, commandes-ratees). Quand le serveur ne trouve pas une commande tapée par un joueur :
 * <ul>
 *   <li>sa forme simple (minuscules, sans accents, sans espace après le /, sans signe collé comme « spawn, » ou
 *   « //shop ») est une commande qu'il peut utiliser : elle est relancée, sans message ;</li>
 *   <li>sinon une commande qu'il voit avec Tab est à une faute de frappe près : lancée si c'est la seule et que rien
 *   n'est écrit derrière, proposée à la place de « Commande inconnue » sinon.</li>
 * </ul>
 * Un message du chat qui commence par un préfixe collé à une commande qu'il voit avec Tab (« :shop ») n'est envoyé à
 * personne et la commande est lancée. Une commande relancée repasse par tout le chemin d'une commande tapée (règles,
 * blocages, mutes) ; si elle échoue à son tour, le joueur reçoit le message normal. Une commande lancée par un plugin
 * pour le joueur n'est jamais corrigée.
 */
final class CommandesRatees implements Listener {

    /** La dernière commande tapée par un joueur et le tick où elle est arrivée. */
    private record Tapee(String ligne, int tick) {
    }

    private final SHChatControl plugin;
    /** Commandes que chaque joueur voit avec Tab : racines en minuscules, sans les formes « plugin:commande ». */
    private final Map<UUID, Set<String>> visibles = new ConcurrentHashMap<>();
    private final Map<UUID, Tapee> tapees = new ConcurrentHashMap<>();
    /** Commande en train d'être relancée pour un joueur : si elle échoue aussi, elle n'est pas corrigée à nouveau. */
    private final Map<UUID, String> relancees = new ConcurrentHashMap<>();

    CommandesRatees(SHChatControl plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void commandesEnvoyees(PlayerCommandSendEvent e) {
        Set<String> s = new HashSet<>();
        for (String c : e.getCommands()) {
            if (c.indexOf(':') < 0) {
                s.add(c.toLowerCase(Locale.ROOT));
            }
        }
        this.visibles.put(e.getPlayer().getUniqueId(), Set.copyOf(s));
    }

    /** Les commandes que ce joueur voit avec Tab, ou null si on ne les a pas encore. */
    Set<String> vues(UUID id) {
        return this.visibles.get(id);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void depart(PlayerQuitEvent e) {
        UUID id = e.getPlayer().getUniqueId();
        this.visibles.remove(id);
        this.tapees.remove(id);
        this.relancees.remove(id);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void tapee(PlayerCommandPreprocessEvent e) {
        String message = e.getMessage();
        if (message.length() > 1) {
            this.tapees.put(e.getPlayer().getUniqueId(), new Tapee(message.substring(1), Bukkit.getCurrentTick()));
        }
    }

    @EventHandler(priority = EventPriority.NORMAL)
    public void inconnue(UnknownCommandEvent e) {
        if (!(e.getSender() instanceof Player p)) {
            return;
        }
        Reglages.Corrections r = this.plugin.reglages().corrections;
        if (!r.actif()) {
            return;
        }
        UUID id = p.getUniqueId();
        String ligne = e.getCommandLine();
        Tapee t = this.tapees.remove(id);
        if (t == null || t.tick() != Bukkit.getCurrentTick() || !t.ligne().equals(ligne) || ligne.equals(this.relancees.get(id))) {
            return;
        }
        String s = ligne.stripLeading();
        int espace = s.indexOf(' ');
        String mot = espace < 0 ? s : s.substring(0, espace);
        String reste = espace < 0 ? "" : s.substring(espace);
        if (mot.isEmpty() || mot.indexOf(':') >= 0) {
            return;
        }
        Map<String, Command> connues = Bukkit.getCommandMap().getKnownCommands();
        if (s.length() == ligne.length() && connues.containsKey(mot)) {
            // la commande existe telle quelle : refusée au joueur, ou ses arguments sont faux (le jeu montre alors où)
            if (!connues.get(mot).testPermissionSilent(p)) {
                aucune(e);
            }
            return;
        }
        String simple = Rapprochement.plier(mot);
        if (!simple.isEmpty() && simple.indexOf(' ') < 0) {
            Command c = connues.get(simple);
            if (c != null && c.testPermissionSilent(p)) {
                e.message(null);
                relancer(p, "/" + ligne, simple + reste);
                return;
            }
        }
        if (!r.fautes()) {
            return;
        }
        Set<String> vues = this.visibles.get(id);
        if (vues == null || vues.isEmpty()) {
            return;
        }
        Rapprochement.Resultat proches = r.rapprochement().chercher(mot, vues, r.propositions());
        if (proches.proches().isEmpty()) {
            aucune(e);
            return;
        }
        String premiere = proches.proches().getFirst();
        if (proches.sur() && r.lancerSiSur() && reste.isBlank() && !r.toujoursProposer().contains(premiere)) {
            e.message(null);
            relancer(p, "/" + ligne, premiere);
            return;
        }
        Component proposition = proposition(proches.proches(), reste.isBlank() ? "" : reste);
        if (proposition != null) {
            e.message(proposition);
        }
    }

    /** Rien d'approchant : la ligne « aucune » de messages.yml remplace le message du jeu, sauf si elle est vide. */
    private void aucune(UnknownCommandEvent e) {
        Component c = this.plugin.textes().composant("commandes-ratees.aucune", Map.of(), Map.of());
        if (c != null) {
            e.message(c);
        }
    }

    /** Avant la modération et le reste du chat : « :shop » n'est montré à personne. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void chat(AsyncChatEvent e) {
        Reglages.Corrections r = this.plugin.reglages().corrections;
        if (!r.actif() || r.prefixes().isEmpty()) {
            return;
        }
        String texte = e.signedMessage().message();
        String prefixe = null;
        for (String p : r.prefixes()) {
            if (texte.startsWith(p)) {
                prefixe = p;
                break;
            }
        }
        if (prefixe == null) {
            return;
        }
        String s = texte.substring(prefixe.length());
        int espace = s.indexOf(' ');
        String mot = espace < 0 ? s : s.substring(0, espace);
        String commande = Rapprochement.plier(mot);
        if (commande.length() < r.longueurMinimum() || commande.indexOf(' ') >= 0) {
            return;
        }
        Set<String> vues = this.visibles.get(e.getPlayer().getUniqueId());
        if (vues == null || !vues.contains(commande)) {
            return;
        }
        e.setCancelled(true);
        relancer(e.getPlayer(), texte, commande + (espace < 0 ? "" : s.substring(espace)));
    }

    /** Lance « /ligne » pour le joueur au prochain tick, comme s'il l'avait tapée. */
    private void relancer(Player p, String tapee, String ligne) {
        String console = this.plugin.reglages().corrections.console();
        if (!console.isEmpty()) {
            this.plugin.getLogger().info(Textes.remplacer(console, "joueur", p.getName(), "tapee", tapee, "lancee", "/" + ligne));
        }
        UUID id = p.getUniqueId();
        Bukkit.getScheduler().runTask(this.plugin, () -> {
            if (!p.isOnline()) {
                return;
            }
            this.relancees.put(id, ligne);
            try {
                p.chat("/" + ligne);
            } finally {
                this.relancees.remove(id, ligne);
            }
        });
    }

    /** « Commande inconnue, vouliez-vous dire … ? » avec chaque commande à cliquer (suivie des arguments tapés). */
    private Component proposition(List<String> commandes, String reste) {
        Textes t = this.plugin.textes();
        Component liste = Component.empty();
        for (int i = 0; i < commandes.size(); i++) {
            if (i > 0) {
                String sep = t.texte(i == commandes.size() - 1 ? "commandes-ratees.dernier-separateur" : "commandes-ratees.separateur");
                liste = liste.append(Couleurs.lire(sep));
            }
            Component c = t.composant("commandes-ratees.commande", Map.of("commande", "/" + commandes.get(i) + reste), Map.of());
            if (c != null) {
                liste = liste.append(c);
            }
        }
        return t.composant("commandes-ratees.proposition", Map.of(), Map.of("commandes", liste));
    }

    /** Rechargement à chaud : la liste Tab des joueurs déjà en ligne est renvoyée pour être connue. */
    void connaitreLesJoueursEnLigne() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            p.updateCommands();
        }
    }
}
