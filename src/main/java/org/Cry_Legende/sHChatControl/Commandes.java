package org.Cry_Legende.sHChatControl;

import net.kyori.adventure.inventory.Book;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** /mp, /r, /spy et /shchatcontrol. */
final class Commandes implements TabExecutor {

    private static final String PERM_MP = "shchatcontrol.mp";
    private static final String PERM_SPY = "shchatcontrol.spy";

    private final SHChatControl plugin;

    Commandes(SHChatControl plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] args) {
        switch (cmd.getName()) {
            case "mp" -> mp(s, args);
            case "r" -> reponse(s, args);
            case "spy" -> espion(s);
            case "clearchat" -> plugin.nettoyage().commande(s, args);
            default -> admin(s, args);
        }
        return true;
    }

    private void mp(CommandSender s, String[] args) {
        Textes t = plugin.textes();
        if (!s.hasPermission(PERM_MP)) {
            t.envoyer(s, "refus");
            return;
        }
        if (args.length == 0) {
            t.envoyer(s, "mp.usage");
            return;
        }
        if (args.length == 1 && s instanceof Player p && args[0].equalsIgnoreCase("off") && plugin.prives().quitterConversation(p)) {
            return;
        }
        Player cible = Prives.cible(s, args[0]);
        if (cible == null) {
            t.envoyer(s, "mp.hors-ligne", "joueur", args[0]);
            return;
        }
        if (cible == s) {
            t.envoyer(s, "mp.soi-meme");
            return;
        }
        if (args.length == 1) {
            if (s instanceof Player p) {
                plugin.prives().basculerConversation(p, cible);
            } else {
                t.envoyer(s, "mp.usage");
            }
            return;
        }
        plugin.prives().envoyer(s, cible, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
    }

    private void reponse(CommandSender s, String[] args) {
        Textes t = plugin.textes();
        if (!(s instanceof Player p)) {
            t.envoyer(s, "joueur-seulement");
            return;
        }
        if (!p.hasPermission(PERM_MP)) {
            t.envoyer(p, "refus");
            return;
        }
        if (args.length == 0) {
            t.envoyer(p, "mp.usage-reponse");
            return;
        }
        Prives.Correspondant c = plugin.prives().reponse(p.getUniqueId());
        if (c == null) {
            t.envoyer(p, "mp.personne");
            return;
        }
        Player cible = Bukkit.getPlayer(c.id());
        if (cible == null || !Prives.visible(p, cible)) {
            t.envoyer(p, "mp.hors-ligne", "joueur", c.nom());
            return;
        }
        plugin.prives().envoyer(p, cible, String.join(" ", args));
    }

    private void espion(CommandSender s) {
        Textes t = plugin.textes();
        if (!(s instanceof Player p)) {
            t.envoyer(s, "joueur-seulement");
            return;
        }
        if (!p.hasPermission(PERM_SPY)) {
            t.envoyer(p, "refus");
            return;
        }
        t.envoyer(p, plugin.espion().basculer(p) ? "espion.actif" : "espion.coupe");
    }

    private void admin(CommandSender s, String[] args) {
        Textes t = plugin.textes();
        String sous = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sous) {
            case "reload" -> {
                if (s.hasPermission("shchatcontrol.admin.reload")) {
                    plugin.recharger(s);
                    return;
                }
            }
            case "remove" -> {
                if (s.hasPermission("shchatcontrol.admin.remove")) {
                    if (args.length < 2) {
                        t.envoyer(s, "admin.usage-remove");
                        return;
                    }
                    Retraits.Envoi e = plugin.retraits().retirer(args[1], s instanceof Player p ? p.getUniqueId() : null);
                    if (e == null) {
                        t.envoyer(s, "retrait.introuvable");
                    } else if (!Reseau.pret()) {
                        t.envoyer(s, "retrait.indisponible");
                    } else {
                        retire(s, e);
                        noter(s.getName() + " a retiré du chat le message de " + e.auteur() + " « " + e.texte() + " »");
                    }
                    return;
                }
            }
            case "removeall" -> {
                if (s.hasPermission("shchatcontrol.admin.remove")) {
                    if (args.length < 2) {
                        t.envoyer(s, "admin.usage-removeall");
                    } else if (!Reseau.pret()) {
                        t.envoyer(s, "retrait.indisponible");
                    } else {
                        retirerTous(s, args[1]);
                    }
                    return;
                }
            }
            case "objet" -> {
                // Clic sur un objet montré dans le chat : son aperçu
                if (s instanceof Player p && args.length >= 2 && p.hasPermission("shchatcontrol.objet")) {
                    MotsCles.Montre montre = plugin.motsCles().objet(args[1]);
                    if (montre == null) {
                        t.envoyer(p, "apercu.introuvable");
                    } else {
                        plugin.apercu().ouvrir(p, montre, plugin.motsCles().reglage());
                    }
                    return;
                }
            }
            case "tab" -> {
                if (s.hasPermission("shchatcontrol.admin.tab")) {
                    Player cible = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : s instanceof Player p ? p : null;
                    if (cible == null) {
                        t.envoyer(s, args.length >= 2 ? "admin.tab-absent" : "admin.usage-tab", "joueur", args.length >= 2 ? args[1] : "");
                    } else {
                        Tab tab = plugin.reglages().tab;
                        String groupe = plugin.commandesVisibles().groupe(cible);
                        if (groupe == null) {
                            t.envoyer(s, "admin.tab-tout", "joueur", cible.getName());
                        } else {
                            Tab.Groupe g = tab.groupeDe(cible);
                            t.envoyer(s, "admin.tab", "joueur", cible.getName(), "groupe", groupe,
                                    "nombre", Integer.toString(g.commandes().size()));
                        }
                    }
                    return;
                }
            }
            case "book" -> {
                if (s.hasPermission("shchatcontrol.spy.book") && s instanceof Player p && args.length >= 2) {
                    Book livre = plugin.espion().livre(args[1]);
                    if (livre == null) {
                        t.envoyer(p, "espion.livre-introuvable");
                    } else {
                        p.openBook(livre);
                    }
                    return;
                }
            }
            default -> {
            }
        }
        List<String> permis = sousCommandes(s);
        if (permis.isEmpty()) {
            t.envoyer(s, "refus");
        } else {
            t.envoyer(s, "admin.usage", "commandes", String.join("|", permis));
        }
    }

    /** « Message retiré », avec le bouton qui enlève les autres messages récents de son auteur quand il en reste. */
    private void retire(CommandSender s, Retraits.Envoi e) {
        Textes t = plugin.textes();
        Component fait = t.composant("retrait.fait", Textes.paires("joueur", e.auteur()), Map.of());
        int autres = plugin.retraits().compter(e.auteur());
        Component bouton = autres == 0 ? null : t.composant(autres == 1 ? "retrait.autre" : "retrait.autres",
                Textes.paires("joueur", e.auteur(), "nombre", Integer.toString(autres)), Map.of());
        if (fait == null) {
            fait = bouton;
        } else if (bouton != null) {
            fait = Component.text().append(fait).append(Component.space()).append(bouton).build();
        }
        if (fait != null) {
            s.sendMessage(fait);
        }
    }

    private void retirerTous(CommandSender s, String pseudo) {
        Textes t = plugin.textes();
        List<Retraits.Envoi> retires = plugin.retraits().retirerTous(pseudo, s instanceof Player p ? p.getUniqueId() : null);
        if (retires.isEmpty()) {
            t.envoyer(s, "retrait.aucun", "joueur", pseudo);
            return;
        }
        String auteur = retires.get(0).auteur();
        t.envoyer(s, retires.size() == 1 ? "retrait.tous-un" : "retrait.tous",
                "joueur", auteur, "nombre", Integer.toString(retires.size()));
        noter(s.getName() + " a retiré du chat " + retires.size() + " message(s) de " + auteur + " :");
        for (Retraits.Envoi e : retires) {
            noter("  " + auteur + " « " + e.texte() + " »");
        }
    }

    /** La preuve d'un retrait : la console, et le journal du serveur (retrait.journal-commande) s'il est là. */
    private void noter(String ligne) {
        plugin.getLogger().info(ligne);
        String commande = plugin.reglages().journalRetraits;
        if (!commande.isEmpty() && Bukkit.getCommandMap().getCommand(commande.split(" ", 2)[0]) != null) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), commande.replace("{ligne}", ligne.strip()));
        }
    }

    static List<String> sousCommandes(CommandSender s) {
        List<String> out = new ArrayList<>();
        if (s.hasPermission("shchatcontrol.admin.reload")) {
            out.add("reload");
        }
        if (s.hasPermission("shchatcontrol.admin.remove")) {
            out.add("remove");
            out.add("removeall");
        }
        if (s.hasPermission("shchatcontrol.admin.tab")) {
            out.add("tab");
        }
        return out;
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String label, String[] args) {
        String debut = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        switch (cmd.getName()) {
            case "mp" -> {
                if (args.length == 1 && s.hasPermission(PERM_MP)) {
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (p != s && Prives.visible(s, p) && p.getName().toLowerCase(Locale.ROOT).startsWith(debut)) {
                            out.add(p.getName());
                        }
                    }
                } else if (args.length > 1) {
                    motsCles(s, debut, out);
                }
            }
            case "r" -> {
                if (args.length > 0) {
                    motsCles(s, debut, out);
                }
            }
            case "clearchat" -> {
                if (args.length == 1) {
                    out.addAll(plugin.nettoyage().completer(s, debut));
                }
            }
            case "shchatcontrol" -> {
                if (args.length == 1) {
                    for (String c : sousCommandes(s)) {
                        if (c.startsWith(debut)) {
                            out.add(c);
                        }
                    }
                } else if (args.length == 2 && args[0].equalsIgnoreCase("removeall")
                        && s.hasPermission("shchatcontrol.admin.remove")) {
                    for (String nom : plugin.retraits().auteurs()) {
                        if (nom.toLowerCase(Locale.ROOT).startsWith(debut)) {
                            out.add(nom);
                        }
                    }
                } else if (args.length == 2 && args[0].equalsIgnoreCase("tab") && s.hasPermission("shchatcontrol.admin.tab")) {
                    for (Player p : Bukkit.getOnlinePlayers()) {
                        if (p.getName().toLowerCase(Locale.ROOT).startsWith(debut)) {
                            out.add(p.getName());
                        }
                    }
                }
            }
            default -> {
            }
        }
        return out;
    }

    /** Les mots-clés que le joueur peut écrire dans un message privé, quand ils y sont actifs. */
    private void motsCles(CommandSender s, String debut, List<String> out) {
        if (s instanceof Player p && s.hasPermission(PERM_MP) && plugin.motsCles().prives()) {
            out.addAll(plugin.completions().commencant(p, debut));
        }
    }
}
