<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHChatControl

*Le chat du serveur : ligne de chat, messages privés, mentions, espion du staff, arrivées, règles de commandes et commandes mal tapées.*

<img src="https://img.shields.io/badge/Paper-26.4-f2a900?style=for-the-badge" alt="Paper 26.4"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale%20%C2%B7%20Lobby-3aa655?style=for-the-badge" alt="SkyHand Opale · Lobby">

</div>

---

## Présentation

Tout ce que les joueurs lisent et écrivent dans le chat :

- **la ligne de chat**, faite de parties décrites dans `chat.yml` : signalement, titre, grade, pseudo, message, bouton de
  retrait du staff. Chaque partie peut dépendre de la catégorie de l'auteur (joueur, VIP, staff) et d'une permission du
  lecteur, avoir son survol (une fiche du joueur : temps de jeu, monnaies, île, arrivée) et son clic ;
- **les messages privés** : `/mp` et ses alias, `/r` dans les deux sens, la conversation privée (`/mp <joueur>` sans
  message : le chat part en privé ; quand elle se ferme toute seule, le message écrit juste après n'est montré à personne), l'heure au survol et le clic pour répondre, l'avertissement quand le destinataire est
  AFK, le joueur hors ligne ou caché à qui l'on propose un `/mail`, le refus pour un joueur muet par LiteBans quel que
  soit l'alias ;
- **le retour d'AFK** : un joueur AFK revoit à son retour les messages privés et les mentions reçus entre-temps, sous un
  titre, avec leur ancienneté et le même clic pour répondre (dix au plus, le reste compté). Un message retiré ou d'un
  joueur ignoré entre-temps ne revient pas ; rien n'est gardé après une déconnexion ;
- **les mentions** : un pseudo entier écrit dans le chat est mis en avant chez ce joueur, avec un son, et chez l'auteur du
  message, sans le son ; les autres lisent le message normal, et un joueur caché n'est jamais mentionné ;
- **les mots-clés** de `mots-cles.yml`, dans le chat et les messages privés : `[item]` montre l'objet tenu en main (son
  survol, et au clic un aperçu de l'objet ou du contenu d'une boîte de shulker ou d'un sac), et chaque mot-clé maison
  (`[warps]`, `[money]`…) devient un texte rempli pour celui qui l'a tapé, avec son survol et son clic ; une
  `[/commande]` tapée devient cliquable (le clic l'écrit dans la barre de chat du lecteur) ; la touche Tab du chat
  propose à chaque joueur les mots-clés qu'il a le droit d'utiliser, avec les pseudos, dans le chat comme après `/mp` et
  `/r` ;
- **les couleurs** : les codes `&` tapés par un joueur restent du texte, sauf pour qui a `shchatcontrol.couleurs` ;
- **l'espion du staff**, par permission : messages privés, pancartes posées, objets renommés à l'enclume, livres signés
  (lisibles d'un clic) ; `/spy` le coupe ou le rallume ;
- **le nettoyage du chat** : `/clearchat` pousse l'ancien chat hors de l'écran (lignes vides) pour tout le monde sauf `shchatcontrol.clearchat.bypass`, pour un joueur (`/clearchat <joueur>`) ou pour soi (`/clearchat self`, sans permission) ;
- **les arrivées** annoncées dans le chat (rien pour un joueur caché), les messages de départ, d'expulsion et de mort du
  jeu coupés, un joueur tué par un autre annoncé dans la barre d'action de tous ;
- **les règles de commandes** de `regles.yml` : des commandes refusées avec un message, par monde et par permission,
  « /plugin:commande » et boutons de menu compris (une entrée écrite `minecraft:msg` ne vise que cette forme). Une règle
  peut aussi refuser en bloc tout un espace de noms (`espaces-de-noms` : `bukkit` refuse `/bukkit:plugins` et toute autre
  `/bukkit:…`, `"*"` les refuse tous), avec des exceptions (`sauf-commandes`) et une
  permission qui laisse passer (`sauf-permission`). `/shchatcontrol` n'est jamais refusée : les clics du chat la lancent ;
- **les commandes envoyées en rafale** par une touche maintenue ou une macro (`repetitions` de `config.yml`, `/sell` et
  `/vendre` au départ) : la même commande du même joueur, reçue de nouveau avant 500 ms, est ignorée avant d'atteindre le
  serveur, sans message ni ligne dans la console. Une passe toujours à chaque délai écoulé ;
- **les commandes proposées avec Tab**, par groupe, dans `tab.yml` : la liste de commandes que le serveur envoie au jeu de
  chaque joueur est réduite à celles de son groupe (groupes à priorité, qui héritent les uns des autres, donnés par une
  permission `shchatcontrol.tab.<groupe>` modifiable). La liste est filtrée avant d'être envoyée, et renvoyée au joueur
  seulement quand son groupe change (permissions, monde) ou après un reload. Une commande absente de la liste reste
  utilisable si le joueur y a droit ; `shchatcontrol.bypass.tab` voit tout. La commande `/shchatcontrol` n'est proposée
  qu'à qui peut en utiliser une sous-commande ;
- **les joueurs absents proposés avec Tab**, section `joueurs-recents` de `tab.yml` : sur les commandes qui savent quoi faire d'un
  joueur absent, Tab montre les joueurs en ligne, puis les derniers venus. Plusieurs listes de commandes, chacune avec sa période,
  son nombre de pseudos et, si besoin, la permission qu'il faut avoir. Les alias d'une commande comptent comme elle. Un joueur
  invisible n'est jamais trahi. La liste est gardée dans `data/joueurs-vus.txt` ;
- **les commandes citées par le serveur** : « +50 SHCoins (/money) » ou « ouvrez /settings », écrit par n'importe quel plugin,
  se clique (`commandes-citees` de `config.yml`). Une commande sans risque, de la liste `lancer`, part dès le clic ; une autre,
  que le joueur voit avec Tab, s'écrit dans sa barre de chat. Depuis la 1.21.6 le jeu demande une confirmation avant une
  commande absente de sa liste Tab : le clic d'une commande de la liste passe alors par le serveur, sans question, même quand
  un autre plugin l'avait posé. Ce qu'un joueur écrit dans le chat ou en privé n'est jamais touché ;
- **les icônes écrites dans un texte** (`icones-dans-les-textes`) : `{icone:item/clock_00}`, `{icone:block/oak_log}` ou `{icone:gui/hud/heart/full}`, écrit dans le texte de n'importe quel plugin (barre d'action, chat, titre), devient l'image du jeu juste avant le départ du paquet, sans pack de ressources. Le nom est celui de l'image dans le jeu. Un client d'avant la 1.21.9 et un joueur Bedrock lisent le texte sans elle ; ce qu'un joueur tape dans le chat n'en fait jamais une.
- **les commandes mal tapées**, sans que le joueur s'en aperçoive : « /SHOP », « / shop », « /spawn, » ou « //shop » sont
  relancées sous leur bonne forme ; une faute de frappe (« /sho », « /sapwn ») est corrigée parmi les commandes que le
  joueur voit avec Tab, lancée quand une seule correspond, sinon proposée à la place de « Commande inconnue » ; quand rien n'y ressemble, `commandes-ratees.aucune`
  (messages.yml) peut dire où chercher, avec un bouton vers un menu ;
  « :shop » ou « !vote » écrit dans le chat lance la commande sans être montré à personne (jamais un smiley comme
  « :p »). Une commande relancée passe par les mêmes contrôles qu'une commande tapée.

### Le bouton [X] du staff

Après un clic sur [X], « Message retiré » propose « Retirer ses 6 autres messages » (le vrai nombre) : ils partent d'un
coup, chaque joueur ne voit son chat renvoyé qu'une fois. `/shchatcontrol removeall <joueur>` fait la même chose pour un
joueur déjà parti. Qui a retiré quoi, avec les textes, reste dans la console et dans le journal de SHLogs
(`retrait.journal-commande`). Seuls les 300 derniers messages du chat peuvent être retirés (`retrait.memoire-messages`).

Chaque joueur garde sur sa connexion ses dernières lignes de chat, telles qu'elles sont parties (survols d'objets
compris) : une simple référence par ligne. Retirer un message vide le chat de ceux qui l'ont reçu puis leur renvoie leurs
lignes sans lui, dix joueurs toutes les 50 ms, chacun sur son fil réseau. Rien ne passe par le fil principal, et un
joueur qui n'a plus le message dans son historique n'est pas touché.

### Performances

La ligne d'un message est construite une fois par variante de lecteur et partagée, mots-clés compris (remplacés une
seule fois, avant l'envoi : aucun paquet n'est relu ni réécrit en route) ; la fiche de survol et les parties
d'un joueur sont gardées `chat.cache-secondes` ; les mentions passent par un index des pseudos en ligne, et la ligne de
l'auteur reprend celle du joueur cité quand il n'en cite qu'un. La liste de complétion d'un joueur n'est envoyée qu'à la
connexion puis, pour ce qui a changé, après un reload ou un changement de ses permissions. Le chat est mis
en forme sur un fil à part, y compris quand un plugin fait parler un joueur depuis le fil principal. Les messages privés
ont leur propre fil (la vérification du mute LiteBans est une requête en base).

Utilisé sur : **Opale · Lobby**.

## Pour un autre plugin

Quatre évènements, appelés hors du fil principal (paquet `org.Cry_Legende.sHChatControl.api`) :

| Évènement | Quand | Ce qu'il permet |
|---|---|---|
| `ChatAvantEnvoiEvent` | Un message du chat va partir | Changer le message, retirer des destinataires, l'annuler |
| `ChatApresEnvoiEvent` | Le message est parti | Lire son texte brut et le nombre de destinataires |
| `MessagePriveEvent` | Un message privé va partir | Changer le texte, l'annuler (prévenir l'émetteur soi-même) |
| `MentionEvent` | Un joueur va être mis en avant par une mention | L'annuler (le message arrive sans mise en avant ni son) |

Le plugin n'annule jamais un message normal de l'évènement de chat de Paper : un plugin qui l'écoute plus tard le voit
passer. Un message écrit pendant une conversation privée (`/mp <joueur>` sans message) est, lui, annulé :
`Conversations.destinataire(evenement)` donne alors le pseudo de celui à qui il était destiné, `null` sinon. Un plugin qui
lit le chat avant celui-ci (un filtre) demande `Conversations.enCours(joueur)`.

Deux placeholders PlaceholderAPI. `%shchatcontrol_espion%` vaut `oui` quand le joueur espionne (espion allumé et au moins une permission `shchatcontrol.spy.<type>`), `non` sinon. `%shchatcontrol_couleur%` : la couleur du grade du joueur, c'est-à-dire la dernière
couleur de son préfixe LuckPerms (`&c`, `&#rrggbb`), pour colorer son pseudo ailleurs (ligne de chat, tablist, menus,
titres). Elle est calculée une fois par joueur et gardée jusqu'à un changement dans LuckPerms ou de monde.

## Dépendances

- Optionnelles : `PlaceholderAPI` (valeurs de la ligne de chat et de la fiche, `%shchatcontrol_couleur%`), `LiteBans`
  (messages privés refusés aux joueurs muets), `LuckPerms` (couleur du grade de `%shchatcontrol_couleur%`), `ViaVersion`
  (version du jeu du joueur, pour le clic d'une commande citée), `SHIgnore` (un joueur ignoré pendant une absence ne revient pas)

Le plugin se charge avant `Essentials` pour que `/msg`, `/r`, `/tell`… soient les siens.

## Commandes

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/mp <joueur> <message>` | `/msg`, `/m`, `/mess`, `/messg`, `/message`, `/tell`, `/t`, `/pm`, `/w`, `/whisper` | Envoyer un message privé. | `shchatcontrol.mp` |
| `/mp <joueur>` | mêmes alias | Parler en privé à ce joueur dans le chat, ou revenir au chat public. | `shchatcontrol.mp` |
| `/r <message>` | `/reply`, `/rep`, `/repondre` | Répondre au dernier message privé, reçu ou envoyé. | `shchatcontrol.mp` |
| `/spy` | — | Couper ou rallumer l'espion. | `shchatcontrol.spy` |
| `/clearchat` | `/cc` | Nettoyer le chat de tous les joueurs (sauf `shchatcontrol.clearchat.bypass`) et l'annoncer. | `shchatcontrol.clearchat` |
| `/clearchat <joueur>` | `/cc` | Nettoyer le chat d'un joueur et le prévenir. | `shchatcontrol.clearchat.other` |
| `/clearchat self` | `/cc` | Nettoyer son propre chat. | aucune |
| `/shchatcontrol reload` | — | Recharger les six fichiers. | `shchatcontrol.admin.reload` |
| `/shchatcontrol tab [joueur]` | — | Dire quel groupe de `tab.yml` reçoit un joueur. | `shchatcontrol.admin.tab` |
| `/shchatcontrol remove <id>` | — | Retirer un message du chat de tous (le bouton [X]). | `shchatcontrol.admin.remove` |
| `/shchatcontrol removeall <joueur>` | — | Retirer tous les messages récents d'un joueur. | `shchatcontrol.admin.remove` |
| `/shchatcontrol book <id>` | — | Ouvrir un livre signé vu par l'espion (lancée par le clic sur `[Lire]`). | `shchatcontrol.spy.book` |
| `/shchatcontrol objet <id>` | — | Ouvrir l'aperçu d'un objet montré dans le chat (lancée par le clic sur un `[item]`). | `shchatcontrol.objet` |

## Permissions

| Permission | Description | Par défaut |
|---|---|---|
| `shchatcontrol.mp` | Envoyer des messages privés (`/mp`), y répondre (`/r`) et parler en privé dans le chat. | `true` |
| `shchatcontrol.objet` | Ouvre l'aperçu d'un objet montré dans le chat (clic sur un `[item]`). | `true` |
| `shchatcontrol.couleurs` | Ses codes de couleur (`&c`, `&#rrggbb`) sont lus dans ses messages ; sans elle ils restent du texte. | `op` |
| `shchatcontrol.staff` | Ses messages portent la marque du staff dans le chat, son arrivée est annoncée « (Staff) ». | `op` |
| `shchatcontrol.vip` | Ses messages s'écrivent en blanc dans le chat (grades VIP). | `op` |
| `shchatcontrol.sansgrade` | Voit les messages des joueurs sans grade dans leur couleur à part. | `op` |
| `shchatcontrol.spy` | `/spy` pour couper ou rallumer l'espion. | `op` |
| `shchatcontrol.clearchat` | `/clearchat` : nettoyage général du chat. | `op` |
| `shchatcontrol.clearchat.bypass` | Son chat est épargné par le nettoyage général. | `op` |
| `shchatcontrol.clearchat.other` | `/clearchat <joueur>`. | `op` |
| `shchatcontrol.spy.pm` | Espionne les messages privés. | `op` |
| `shchatcontrol.spy.sign` | Espionne les pancartes posées. | `op` |
| `shchatcontrol.spy.anvil` | Espionne les objets renommés à l'enclume. | `op` |
| `shchatcontrol.spy.book` | Espionne les livres signés et peut les lire. | `op` |
| `shchatcontrol.admin` | Toutes les sous-commandes de `/shchatcontrol`. | `op` |
| `shchatcontrol.admin.reload` | Recharger les fichiers du plugin. | `op` |
| `shchatcontrol.admin.remove` | Voit le bouton [X] des messages du chat et retire un message du chat de tous. | `op` |
| `shchatcontrol.admin.tab` | `/shchatcontrol tab`, le groupe de commandes Tab d'un joueur. | `op` |
| `shchatcontrol.bypass.commandes` | Les règles de commandes qui la nomment dans `sauf-permission` ne l'arrêtent pas. | `op` |
| `shchatcontrol.bypass.tab` | Voit toutes ses commandes avec Tab, sans le filtre de `tab.yml`. | `op` |
| `shchatcontrol.tab.<groupe>` | Donne un groupe de `tab.yml` (nom modifiable dans le fichier). | `false` |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Un fichier faux annule un `/shchatcontrol reload` (rien ne change) ; au démarrage
du serveur, celui du jar le remplace jusqu'à sa correction (un `regles.yml` faux laisse la place aux dernières règles valides).
Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHChatControl/
├── <a href="src/main/resources/config.yml">config.yml</a>     catégories d'auteur, cache, mentions, complétion, messages privés, retrait, arrivées, morts
├── <a href="src/main/resources/chat.yml">chat.yml</a>       la ligne de chat, partie par partie, et les fiches de survol
├── <a href="src/main/resources/mots-cles.yml">mots-cles.yml</a>  les mots-clés du chat et des messages privés ([item]…)
├── <a href="src/main/resources/regles.yml">regles.yml</a>     les commandes refusées, par monde et par permission
├── <a href="src/main/resources/tab.yml">tab.yml</a>        les commandes que chaque groupe voit avec Tab, et les joueurs absents proposés
└── <a href="src/main/resources/messages.yml">messages.yml</a>   tous les textes
</pre>

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le pom parent et les classes communes viennent de [SHSocle](https://github.com/CryLegende/SHSocle) : `mvn install` dans son dossier avant la première compilation.

Le jar est généré dans `target/`. `mvn install` le pose dans le dépôt local pour les plugins qui écoutent ses évènements.

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
