<div align="center">

<img src="assets/logo.png" alt="SkyHand" width="140">

# SHVotePunish

*Un système de sanction par vote communautaire.*

<img src="https://img.shields.io/badge/Paper-26.4-f2a900?style=for-the-badge" alt="Paper 26.4"> <img src="https://img.shields.io/badge/Java-25-e76f00?style=for-the-badge" alt="Java 25"> <img src="https://img.shields.io/badge/SkyHand-Opale-3aa655?style=for-the-badge" alt="SkyHand Opale">

</div>

---

## Présentation

Un système de sanction par vote communautaire.

Utilisé sur : **Opale**.

Une cible qui se déconnecte n'arrête pas le vote : il continue jusqu'à son terme (sanction à trois voix, sinon il expire), `/votepunish <pseudo>` l'ouvre toujours, et un échec ne pénalise pas celui qui l'a lancé. Lancer un nouveau vote contre un absent reste refusé.

Une fois le vote donné, le bouton garde son image et se voile de blanc. Un jeu qui ne dessine pas ce voile montre une teinture verte.

## Garde-fous

Section `protections` du `config.yml` :

- **Staff connecté** : un vote ne peut pas être lancé quand un membre du staff actif (inactif depuis moins de `staff-actif-minutes`, vanish compris) est sur le serveur ; `/votepunish` répond que le vote n'est pas disponible, sans dire qu'un membre du staff est là, et renvoie vers `/signaler`.
- **Temps de jeu** : minimum pour lancer un vote (`temps-de-jeu-lancer-minutes`) et pour voter (`temps-de-jeu-voter-minutes`).
- **Délais** : entre deux votes lancés par un même joueur, et plus long après un vote qu'il a lancé et qui a échoué ; plafond de lancements par 24 heures.
- **Un vote par IP** : un double compte sur la même connexion ne vote pas deux fois (l'initiateur compte dès le lancement).
- **Preuves** : le menu de vote montre les derniers messages de la cible (`{derniers_messages}` dans `vote_menu.player_head_lore`) ; un message refusé par le filtre du chat est signalé sans être recopié. Le webhook prévient aussi dès le lancement (`discord_webhook.au_lancement`).

Le staff (`permissions.admin`) n'est pas soumis aux garde-fous.

Après un vote réussi, le joueur ne peut pas être visé de nouveau pendant `protection-apres-sanction-jours` jours (7 ;
0 : jamais protégé ; -1 : pour toujours). Une sanction enregistrée sans date compte comme ancienne.

## Dépendances

- Obligatoires : `Vault`
- Optionnelles : `SHLogs`, `SHSkins` (têtes des joueurs dans les menus avec leur skin, sinon têtes sans texture : Steve ou Alex)

## Commandes

| Commande | Alias | Description | Permission |
|---|---|---|---|
| `/votepunish <joueur>` | `/punish` | Lance un vote contre le joueur, ou ouvre le menu du vote en cours. | `permissions.use` (`shvotepunish.use`) |
| `/shvotepunish ignore <joueur>` | — | Interdit au joueur de participer aux votes. | `shvotepunish.admin.ignore` |
| `/shvotepunish unignore <joueur>` | — | Autorise de nouveau le joueur à participer aux votes. | `shvotepunish.admin.unignore` |
| `/shvotepunish unpunish <joueur>` | — | Permet de nouveau un vote contre un joueur déjà sanctionné. | `shvotepunish.admin.unpunish` |
| `/shvotepunish list <ignored\|punished> [page]` | — | Liste les joueurs interdits de vote, ou déjà sanctionnés par un vote. | `shvotepunish.admin.list` |
| `/shvotepunish info <joueur>` | — | Dit si un joueur est interdit de vote ou déjà sanctionné par un vote, et ses permissions pour voter et pour ne pas être visé. | `shvotepunish.admin.info` |
| `/shvotepunish reload` | — | Relit `config.yml` et `messages.yml` ; un fichier illisible ne change rien, un vote en cours garde ses réglages, les listes ne sont jamais touchées. | `shvotepunish.admin.reload` |

Les formes `/votepunish ignore|unignore|unpunish <joueur>` marchent aussi, avec les mêmes droits. Les sous-commandes de `/shvotepunish` marchent aussi depuis la console.

## Permissions

Vérifiées avec Vault ; les noms de `use`, `bypass`, `admin` et `eligibility_bypass` se règlent dans la section `permissions` du `config.yml` (valeurs par défaut ci-dessous).

| Permission | Description | Par défaut |
|---|---|---|
| `shvotepunish.use` | Lancer un vote et voter. | `op` |
| `shvotepunish.bypass` | Ne peut pas être la cible d'un vote. | `op` |
| `shvotepunish.staff` | Compte comme staff connecté : les votes sont refusés (`protections.permission-staff`). | `op` |
| `shvotepunish.admin` | Toutes les sous-commandes de `/shvotepunish`. | `op` |
| `shvotepunish.admin.ignore` | `/shvotepunish ignore`. | `op` |
| `shvotepunish.admin.unignore` | `/shvotepunish unignore`. | `op` |
| `shvotepunish.admin.unpunish` | `/shvotepunish unpunish`. | `op` |
| `shvotepunish.admin.reload` | `/shvotepunish reload`. | `op` |
| `shvotepunish.admin.list` | `/shvotepunish list`. | `op` |
| `shvotepunish.admin.info` | `/shvotepunish info`. | `op` |

## Configuration

Fichiers par défaut, avec des valeurs d'exemple. Cliquez sur un fichier pour l'ouvrir :

<pre>
plugins/SHVotePunish/
├── <a href="src/main/resources/config.yml">config.yml</a>
└── <a href="src/main/resources/messages.yml">messages.yml</a>
</pre>

Le début, la participation et le résultat de chaque vote sont écrits dans le fichier `votes` du dossier `SHVotePunish` de SHLogs (`plugins/SHLogs/`), avec les textes `log_*` de `messages.yml`. Sans SHLogs, elles passent dans la console.

## Compilation

Java 25 et Maven :

```bash
mvn clean package
```

Le pom parent et les classes communes viennent de [SHSocle](https://github.com/CryLegende/SHSocle) : `mvn install` dans son dossier avant la première compilation.

Le jar est généré dans `target/`.

SHSkins doit être installé dans le dépôt Maven local (`mvn install` dans `SHSkins-Velocity`).

---

<div align="center">

<sub>Développé par <b>Cry_Legende</b> pour le serveur <b>SkyHand</b> · Tous droits réservés</sub>

</div>
