# Plan — modernisation de l'interface de T9

État : **proposé le 25 décembre 2026**. Les lots 0 à 5 sont faits, le 26 décembre 2026 : 1.2.4 et 1.2.5, puis 1.3.0, 1.4.0, 1.5.0, 1.6.0 et 1.7.0. La 1.7.1 complète les adresses. La suite est dans `REVUE-T9.md`, la revue complète du 27 décembre 2026 ; son premier lot est fait en 1.7.2, le deuxième en 1.7.3, le troisième en 1.7.4, le quatrième en 1.7.5, le cinquième en 1.7.6, le sixième et dernier en 1.7.7. La 1.7.8 passe à vaadinUi 3.6.0, la 1.7.9 donne à T9 son icône, la 1.7.10 passe à vaadinUi 3.8.0 et à T10 0.0.198, et la 1.7.11 à vaadinUi 3.8.1. Base de la revue : T9 1.2.3, vaadinUi 3.3.3, T10 0.0.188, Vaadin 25.4.1.

Au moment de la revue, vaadinUi 3.3.3 était la dernière version et le pom l'utilisait déjà : le travail consistait à employer ce qu'elle apporte. T9 est passé à vaadinUi 3.4.0 avec la 1.5.0, à la 3.5.1 avec la 1.7.0, à la 3.6.0 avec la 1.7.8, à la 3.8.0 avec la 1.7.10, puis à la 3.8.1 avec la 1.7.11.

## Comment la revue a été faite

- Lecture de toutes les vues de T9, des services qu'elles appellent et de l'API publique de vaadinUi 3.3.3.
- T9 lancé dans une copie jetable, en mode production, avec un compte de test et un faux domaine de six entrées. Ces constats sont marqués **vu**.
- Le reste vient de la lecture du code et est marqué **lu**.
- Non vérifié : le mode sombre, l'interface en anglais, et une vraie mise à jour chez Cloudflare.

## Constat

### Ce qui était faux en 1.2.3

D1 à D5 sont corrigés en 1.2.4 ; D6, D8 et D9 en 1.2.5 ; D7 en 1.3.0.

| # | Défaut | Où | |
|---|---|---|---|
| D1 | Avec la fréquence « Chaque minute », la grille DNS est gelée en permanence : le seuil de gel (60 s) couvre tout le cycle (60 s). 72 relevés sur 72, sur plus d'un cycle complet. | `T9DnsGrid` | vu, corrigé |
| D2 | Un compte effacé dans T10 reste entier dans T9 : jeton Cloudflare, domaines, réglages. Le moteur continue de le mettre à jour jusqu'à son échéance, six mois au plus. T9 n'écoute que `onLoginSuccess`. | `AccountBootstrap` | lu, corrigé |
| D3 | Le détecteur de réseau ne démarre que depuis la console : il est arrêté après chaque redémarrage de T9. | `StartupListener` | lu, corrigé |
| D4 | « Port en service » affiche le port configuré, pas celui qui écoute : 5080 affiché alors que T9 tournait sur 5095. | `T9DashboardPart`, `T9ServerPart` | vu, corrigé |
| D5 | La version affichée est écrite en dur : 1.0.0. | `HomeView` | vu, corrigé |
| D6 | `/register` et `/setting` ouvrent le tableau de bord, pas les pages qu'ils remplacent. | `T9DevCenter` | vu, corrigé |
| D7 | La colonne des onglets, une fois repliée, est vide : elle n'affiche que des icônes et aucun onglet n'en a. | `AppPanelBase` | vu, corrigé |
| D8 | L'accueil et la page 404 n'ont pas de titre d'onglet de navigateur. | `HomeView`, `InfrastructureErrorPanel` | vu, corrigé |
| D9 | Un formulaire est imbriqué dans un autre sur « Préférences DDNS », ce que HTML interdit. | `T9UserSettingsPart` | vu, corrigé |

### Ce qui a vieilli

Constat fait en 1.2.3. Le lot 1 a réglé l'en-tête, les icônes, les identifiants, les mots de code, le mélange des langues, les libellés et l'accueil ; le lot 2, les quinze onglets, le tableau de bord, la hauteur des tableaux et le suivi en direct. Rien ne reste de cette liste.

- **La console n'a pas d'en-tête.** Le menu Accueil / Console n'existe que sur l'accueil. La console et les écrans de compte de T10 n'ont pas de menu pour revenir à T9 ; la connexion n'a qu'un bouton « Retour à l'accueil ».
- **Quinze onglets au même niveau**, sans icône ni regroupement. Un rechargement ramène toujours au tableau de bord et une page ne peut pas être mise en favori.
- **Le tableau de bord n'aide pas à décider.** Il liste sept réglages ; il ne dit ni l'adresse IP publique, ni combien d'entrées sont en erreur, ni quand la dernière mise à jour a réussi.
- **Les utilisateurs apparaissent par identifiant** (`Rpj1Y-uCVF-…`) partout, alors que T10 sait donner leur nom (`Accounts.getUsername`).
- **Des mots de code à l'écran** : `IDLE`, `SYNCED`, `DESYNC`, `server — RESTART`.
- **De l'anglais dans la page française** : les textes par défaut de vaadinUi (« Loading… », « Collapse / expand tabs », et la pagination dès qu'un tableau a plusieurs pages). T9 n'appelle jamais `setLabel`.
- **Du français dans la page anglaise** : fréquences, fournisseurs d'IP et menu sont écrits dans le code (`UpdateFrequency`, `ProviderIpV4`, `NavigationMenu`).
- **Une quinzaine de libellés à réécrire** : « mettre a jour le delay », « changer le couple de verification ip v4 », « Ip support Type », « Server T9 », « DnsUpdater fonctionne normalement ».
- **Les tableaux occupent 420 px** même pour une ligne.
- **Le moteur ne se suit pas en direct** : sa page demande un clic sur « Actualiser », alors que la grille DNS reçoit déjà ses événements.
- **L'accueil** montre un cube décoratif, après une animation plein écran. Son « code de la version » est une constante écrite dans le code, toujours à 1.

## Ce que vaadinUi 3.3.3 apporte et que T9 n'utilise pas

Depuis la 1.3.0, T9 utilise `SiteHeader`, `SiteFooter`, `Tab` avec icône et `T48Theme.Density.COMPACT` ; depuis la 1.4.0, `AdminPanel`, `SpecSheet`, `Skeleton`, `setSearchable` et `setTableHeight` ; depuis la 1.5.0, `DynamicPanel` et, avec vaadinUi 3.4.0, `setAutoHeight` à la place de `setTableHeight` ; depuis la 1.6.0, `ExportRow` pour les fichiers CSV et `ImportRow`.

| Composant | Emploi dans T9 |
|---|---|
| `SiteHeader`, `SiteFooter` | Un en-tête et un pied communs : menu, compte, bascule clair / sombre, version |
| `AdminPanel`, `AdminPanelItem` | Le tableau de bord : un panneau par domaine, coloré selon son état, avec des liens vers les pages |
| `SpecSheet` | Les listes « libellé / valeur » du tableau de bord, de « Système » et de « Serveur » |
| `Timeline` | L'historique des révisions et de l'audit. Celui des adresses IP est un tableau : un an d'adresses IPv6 se cherche et se pagine |
| `GridTable.setSearchable` | La recherche dans les entrées DNS, les utilisateurs, l'audit |
| `GridTable.setTableHeight` | Une hauteur adaptée au contenu |
| `DynamicPanel` | L'ajout d'un domaine en trois étapes : jeton, choix des entrées, résumé |
| `ExportRow`, `ImportRow` | Télécharger et déposer un instantané, au lieu de copier du XML |
| `FormComponent.setSubmitButton` | Valider avec Entrée dans la console |
| `T48Theme.Density.COMPACT` | Des surfaces opaques et resserrées dans la console, prévues pour les écrans de travail : les bulles de couleur passent aujourd'hui derrière les données |
| `Tab` avec icône | Rend utile la colonne repliée (D7) |
| `Skeleton` | L'attente des adresses IP publiques |

Écartés : `Calendar`, `Cart`, `ProductCard`, `Recipe`, `FreshnessWindow` et `ProfileChart` n'ont pas d'objet ici. `SimpleMap` envoie les visiteurs vers un serveur de tuiles tiers, que la politique de contenu de T9 bloque.

## Fonctions manquantes

| # | Fonction | Ce qui existe déjà | Priorité | Taille |
|---|---|---|---|---|
| F1 | Joindre les données T9 à l'export d'un compte | fait en 1.2.5 : T9 propose son propre fichier JSON au moment où T10 remet le sien, sans les jetons de registrar | — | — |
| F2 | Démarrer le détecteur avec T9 | fait en 1.2.4, avec un réglage sur la page « Réseau » | — | — |
| F3 | Recharger une zone | fait en 1.5.0, depuis la page. Les entrées disparues sont retirées, les nouvelles ajoutées sans être suivies, les choix gardés | — | — |
| F4 | Mettre à jour un seul domaine | fait en 1.5.0 : le bouton ne concerne plus que le domaine affiché ; la mise à jour de tous reste sur la page « Moteur DDNS » | — | — |
| F5 | Être prévenu d'un échec | fait : compteur sur la vue d'ensemble en 1.4.0, état de chaque domaine en 1.5.0, alerte par webhook en 1.6.0 | — | — |
| F6 | Historique des adresses IP publiques et des mises à jour | fait en 1.5.0, page « Historique » de l'entrée « Domaines » | — | — |
| F7 | Espace du titulaire : ses domaines, ses réglages, son état | fait en 1.7.0 : `/mes-domaines`, quatre pages | — | — |
| F8 | Télécharger, importer et supprimer les instantanés et les sauvegardes | fait en 1.6.0 | — | — |
| F9 | Sauvegarde planifiée de la base, avec un nombre maximal gardé | fait en 1.6.0, arrêtée tant que personne ne l'active | — | — |
| F10 | Filtrer et exporter l'audit et les journaux | fait en 1.6.0 : période, action ou niveau, mot-clé, fichier CSV | — | — |
| F11 | Afficher la dernière réussite d'une entrée | fait en 1.5.0 | — | — |
| F12 | Retirer du service un utilisateur qui a encore un compte | fait en 1.2.4 pour ceux que T10 ne connaît plus : signalés sur la page « Utilisateurs du service », effacés après confirmation | basse | petite |
| F13 | Créer une entrée DNS, régler son TTL et son mode proxy | fait en 1.7.0, dans la console et dans l'espace du titulaire, avec la recréation d'une entrée absente | — | — |
| F14 | Autres registrars (OVH, Route 53…) | `RegisterNormalised` est prévu pour | hors de ce plan | grande |

Trois canaux proposés dans « Journaux » (`webSocketSend`, `fonctionPoolConnection`, `sqlSelect`) ne recevaient jamais rien : ils sont retirés en 1.2.5.

## Dessin

### 1. Un cadre commun

Fait en 1.3.0 : `SiteFrame`. Le choix clair / sombre est dans le menu des comptes de T10 depuis la 1.7.10 ; le mode compact et la couleur se choisissent dans « Mon compte ». La console n'est pas proposée à un compte qui n'a pas le droit de l'ouvrir.

Le realm `T9` implémente `ViewHeaderFooterSupport` (T10-vaadin). Un seul endroit donne alors l'en-tête et le pied à la console, à la connexion, à l'inscription et aux centres de T10. L'accueil et les pages d'erreur prennent les mêmes composants. Le menu des comptes de T10 se place dans l'en-tête et son menu flottant est désactivé.

La classe garde son nom et son `instance()`, comme `T9SettingsStep` : les changer créerait une autre instance ou redemanderait l'étape à tous les comptes.

### 2. Quinze pages en huit entrées

| Entrée | Réunit |
|---|---|
| Vue d'ensemble | Tableau de bord |
| Domaines | Registrars, Entrées DNS, Historique (1.5.0) |
| Comptes | Utilisateurs du service, Préférences DDNS |
| Moteur | Moteur DDNS |
| Réseau | Détecteur, Fournisseurs d'IP |
| Base de données | Console H2, Sauvegardes (page à part depuis la 1.6.0) |
| Configuration | Serveur, En attente, Historique, Instantanés |
| Suivi | Système, Alertes (1.6.0), Audit, Journaux |

Fait en 1.4.0. Chaque entrée a une icône et une adresse (`/t9Dev/domaines`), et chaque page aussi (`/t9Dev/domaines/entrees-dns`) ; la première page d'une entrée a l'adresse de l'entrée. Choisir un onglet est une navigation : T10 revérifie le droit d'accès, et le bouton « Précédent » revient à la page d'avant. Une adresse inconnue donne la page 404.

- `/register` mène à Domaines, `/setting` à Comptes, page « Préférences DDNS ».
- Réseau garde une seule page, avec ses deux parties.
- `T9Page` porte la liste ; `T9PageTest` fige les adresses, qui sont dans des favoris.
- **Le compte et le domaine choisis sont aussi dans l'adresse** depuis la 1.7.1 (`?compte=…&domaine=…`, des identifiants et non des noms) : actualiser, un favori et « Précédent » les gardent. L'adresse ne donne accès à rien : ce qu'elle nomme n'est retenu que si la page le propose déjà (`PanelContext.opening`). Rien n'est enregistré dans le navigateur ni en session, et vaadinUi n'y est pour rien : c'est à l'application de lier ses onglets à ses adresses.
- Le bandeau de configuration ne s'affiche plus quand il n'y a rien à dire : la vue d'ensemble le dit.

### 3. Une vue d'ensemble qui répond à trois questions

Faite en 1.4.0 (`T9OverviewPart`) ; « depuis quand » en 1.5.0, avec l'historique des adresses (F6).

1. **Est-ce que ça marche ?** État du moteur, dernière mise à jour réussie, entrées en erreur ou désynchronisées.
2. **Quelle est mon adresse ?** IPv4 et IPv6 publiques, et depuis quand (F6).
3. **Qu'est-ce qui m'attend ?** Changements en attente, comptes bientôt expirés, détecteur arrêté.

Un `AdminPanel` par sujet, suivi en direct par `UpdateServiceListener`. Les entrées en échec y sont nommées, cinq au plus, et viennent en tête du tableau « Entrées DNS ». Un compte est « bientôt expiré » à moins de 30 jours de son échéance.

### 4. L'accueil

Fait en 1.3.0. L'animation d'ouverture reste sur l'accueil seulement.

Les versions ont leur page, « Versions et bibliothèques » (`/dependencies`), sur le modèle de celle de HiF : publique, ouverte depuis le pied de page. `Dependencies` lit les versions sur le T9 qui tourne, et `DependenciesTest` compare la liste à `pom.xml`.

Il est public : il dit que T9 tourne, sa vraie version, et mène à la connexion. Il ne montre ni adresse IP ni domaine. L'animation plein écran disparaît des pages d'erreur.

### 5. Des textes justes dans les deux langues

Fait en 1.3.0, vérifié par `TextsTest`. Restent écrits en français dans le code : des messages d'erreur, les détails de l'audit et les commentaires de révision, qui sont enregistrés tels quels.

Les états, les modes, les fréquences et les fournisseurs passent par `T9_fr` et `T9_en`. Une petite classe pose les libellés des composants vaadinUi, une fois pour toutes. Un test vérifie que les fichiers ont les mêmes clés et que chaque valeur d'énumération affichée a la sienne.

### 6. Domaines, zone et historique

Fait en 1.5.0.

- **Ajout en trois étapes** (`CloudflareDomainWizard`) : jeton, choix des entrées, résumé. Seules les entrées qui mènent à une adresse que cette machine a eue sont cochées d'avance. Rien n'est enregistré avant la fin.
- **Une entrée sans enregistrement du type suivi est « Absente de la zone »** (`DESYNC`). Depuis la 1.7.0, sa ligne propose de la recréer ou de la retirer du suivi.
- **Le moteur n'écrit que l'état et les enregistrements d'une entrée** (`DnsListDataBase.saveState`). Avant, il réécrivait l'entrée entière après son appel : une case décochée pendant ce temps revenait, une entrée retirée réapparaissait.
- **Historique** (`HistoryService`, gardé un an) : `publicAddresses` vaut pour la machine, sans titulaire ; `dnsHistory` appartient au compte, effacé et exporté avec lui. Une entrée n'y est notée que si son état ou son adresse change.

### 7. Sauvegardes, exports et alertes

Fait en 1.6.0.

- **Une sauvegarde est relue en entier dans une base en mémoire avant de toucher à la vraie** (`DbParam.checkBackup`). Restaurer vide la base avant de lire le fichier : une sauvegarde abîmée laissait T9 sans données. Si la restauration échoue malgré tout, l'état précédent est remis.
- **Importer ne restaure rien** : le fichier rejoint la liste, et se restaure de là. Il en va de même pour un instantané, qui se collait en XML.
- **Une sauvegarde ne se relit qu'avec les identifiants de sa base** (dossier `H2-file`). La page le dit : sans une copie de ce dossier, une sauvegarde téléchargée ne sauve rien.
- **Sauvegarde planifiée** (`BackupScheduler`, section `backup`) : l'échéance se compte depuis la dernière sauvegarde présente, un redémarrage ne la repousse pas. Seules les planifiées s'effacent d'elles-mêmes. Après un échec, nouvel essai une heure plus tard.
- **Alerte** (`AlertService`) : un message par domaine quand des entrées se mettent à échouer ou se rétablissent, et pour la sauvegarde planifiée. Une panne qui dure ne se répète pas. Trois essais si le service ne répond pas ; une alerte perdue se voit sur la vue d'ensemble.
- **L'adresse du webhook est un secret** : dans la base chiffrée et non dans la configuration, dont les instantanés sont en clair. L'écran, l'audit et les journaux n'en montrent que l'hôte.
- **Le CSV contient ce que les filtres montrent**, avec les identifiants en plus des noms. Une cellule qui commence comme une formule est neutralisée.

### 8. L'espace du titulaire

Fait en 1.7.0, dans `view/holder`. Tout compte de T9 connecté y entre, sans permission particulière ; la console reste réservée au rôle `DEV`.

| Adresse | Page |
|---|---|
| `/mes-domaines` | Domaines : état des mises à jour, adresse publique, liste des domaines |
| `/mes-domaines/entrees-dns` | Entrées DNS d'un domaine |
| `/mes-domaines/historique` | Ce qui est arrivé à ses entrées |
| `/mes-domaines/preferences` | Préférences DDNS |

- **Chacun ne voit que ce qui est à lui.** L'identifiant du compte vient de la session, jamais de l'adresse ni de l'écran. `CloudflareEntryServiceTest` vérifie qu'un compte qui emploie l'identifiant d'un domaine d'autrui ne lit et n'écrit rien.
- **La console et l'espace montrent les mêmes composants**, dans `view/ddns`. `T9UserPart` n'ajoute à la console que le choix du compte.
- **Restent à l'exploitant** (`PanelContext.forOperators`) : créer d'office les enregistrements manquants, lancer la première mise à jour dès l'ajout, l'historique des adresses de la machine, réactiver un compte suspendu, le texte d'une erreur SQL.
- **Un compte suspendu voit son espace**, avec un message qui le renvoie à un administrateur ; rien ne part vers Cloudflare.
- Une alerte par webhook nomme aussi les domaines des titulaires : elle est destinée à l'exploitant.

### 9. Créer et régler une entrée

Fait en 1.7.0 (`CloudflareEntryService`).

- **Un nom déjà pris est refusé** : T9 regarde chez Cloudflare s'il y a un A, un AAAA ou un CNAME de ce nom avant de créer. Sans adresse publique connue, rien n'est créé.
- **Une création acceptée à moitié** garde ce que Cloudflare a accepté et ne suit que cette famille d'adresses. Le message de refus de Cloudflare est affiché.
- **TTL et proxy valent pour toutes les adresses d'un nom.** Derrière le proxy, le TTL est automatique : Cloudflare n'en accepte pas d'autre.
- **Un enregistrement créé par le moteur reprend le proxy de son nom.** Avant, une adresse IPv6 ajoutée sans proxy à côté d'une IPv4 derrière le proxy révélait l'adresse cachée.
- **Ces écritures prennent le verrou du domaine** (`UpdateService.whileIdle`) : jamais en même temps qu'une mise à jour.

### 10. Le rythme du moteur

Fait en 1.7.2 (`UserClock`, `UpdateService`), d'après les points A1 à A3 de `REVUE-T9.md`.

- **Un compte qui rejoint le moteur est mis à jour après 30 secondes**, puis à sa fréquence. L'attente durait un cycle entier, à chaque démarrage. L'option de la console « Première mise à jour sans attendre » supprime ces 30 secondes ; elle ne valait que pour l'ajout d'un domaine. Elle reste décochée d'origine : quand T9 démarre avec la machine, le réseau n'est pas toujours prêt.
- **La fréquence par défaut est de 15 minutes**, au lieu d'une fois par jour. Décidé le 27 décembre 2026. Un compte qui a déjà enregistré ses préférences garde la sienne.
- **Une panne passagère se retente après 1, 5, puis 15 minutes**, jamais plus tard que la fréquence du compte. `DnsUpdateResult.passing` dit si un nouvel essai a un sens : un refus net du registrar n'en a pas.
- **Une base illisible ne fait oublier aucun compte** : la lecture lève, et le moteur recommence une minute après.
- **Un nom à plusieurs adresses est partagé entre plusieurs serveurs** : T9 ne change que l'adresse que cette machine a eue, d'après `HistoryService`, et n'écrit rien s'il ne la reconnaît pas.
- **Le gel de la grille et la barre suivent l'attente en cours** (`Countdown.totalSeconds`), pas la fréquence, qui reste affichée dans la page du moteur.

### 11. Arrêter, attendre, prévenir

Fait en 1.7.3 (`EngineWork`, `CloudflareZone`, `ServiceUserService`), d'après les points A5, A6, A7 et A11 de `REVUE-T9.md`.

- **Tout travail du moteur est déclaré dans `EngineWork`** : cycle, mise à jour demandée, écriture chez un registrar. Un domaine n'en a qu'un à la fois. Une restauration (`whileNothingRuns`), l'effacement d'un compte (`forget`) et l'arrêt de T9 (`shutDown`) y attendent la fin de ce qui est en cours. Un nouveau travail long doit y passer aussi.
- **Un registrar ouvre une zone** (`ConfigurationService.openZone`) et met à jour ses entrées une à une. Un nouveau registrar choisit lui-même s'il lit la zone en une fois.
- **L'échéance d'un compte s'annonce deux fois, puis le jour même.** `userService.lastNotice` retient la dernière annonce faite.

### 12. À qui T9 répond, et avec quels droits

Fait en 1.7.4 (`ServerNetwork`, `ServiceAccount`, `ServiceInstaller`), d'après les points A4 et A12 de `REVUE-T9.md`. Le mode d'emploi est dans `INSTALLATION.md`.

- **T9 ne répond qu'à sa propre machine**, sauf réglage contraire dans la page « Serveur ». Le réglage demande une adresse IP, jamais un nom : le chercher dépendrait du réseau.
- **Un seul serveur est cru sur HTTPS et sur l'adresse du visiteur** : celui que le réglage nomme. Vide, personne ne l'est.
- **Le service n'a pas les droits de la machine.** Un nouveau dossier où T9 ou une bibliothèque écrit s'ajoute dans `ServiceAccount.dataFolders` et dans `src/main/dist/service`, sans quoi le service ne peut pas y écrire.

### 13. Quand le réseau ou la base lâche

Fait en 1.7.5 (`CloudflareEntryService`, `RegisterNormalisedService`, `DomainDataBase`), d'après les points A8, A9, A10 et A17 de `REVUE-T9.md`.

- **Création.** Deux messages de plus. « Accepté en partie seulement » ferme la fenêtre et montre l'entrée avec la seule adresse acceptée. « Le registrar n'a pas répondu » laisse la fenêtre ouverte, avec ce qui a été saisi, pour réessayer.
- **Rechargement.** Le résumé a une ligne de plus, « Suivies sur une seule adresse, l'autre n'existe plus ». Une entrée n'est annoncée comme retirée que si elle a vraiment quitté la zone.
- **Base en panne.** Chaque écran affiche l'erreur au lieu d'une liste vide. Un titulaire voit une phrase simple, un exploitant voit la cause.

## Les lots

Chaque lot se livre seul, avec sa version, et laisse T9 utilisable.

| Lot | Version | Contenu | Fini quand |
|---|---|---|---|
| 0. Corrections | 1.2.4, puis 1.2.5 | D1 à D6, D8, D9, F1, F2, effacement d'un compte, canaux morts, `prod.bundle` | fait |
| 1. Cadre et textes | 1.3.0 | en-tête et pied, densité compacte, icônes (D7), textes et traductions, noms des utilisateurs | fait |
| 2. Console | 1.4.0 | huit entrées avec adresse, vue d'ensemble, `SpecSheet`, tableaux à la bonne hauteur, recherche, suivi en direct | fait |
| 3. Fonctions DDNS | 1.5.0 | F3, F4, F5 (compteur), F6, F11, ajout d'un domaine par étapes, vaadinUi 3.4.0 | fait |
| 4. Exploitation | 1.6.0 | F8, F9, F10, F12, alerte sortante (F5) | fait |
| 5. Espace du titulaire | 1.7.0 | F7, puis F13, vaadinUi 3.5.1 | fait |

## Points d'attention

- **`view/panel` est partagé.** `globalEncrypt-vaadin` (Prism v2, dans `prism-project`) a sa copie de `AppPanelBase`, comme les anciens `globalEncryptPrism`. Ce qui change ici de façon générique (adresses en 1.2.5 ; icônes, densité, textes des tableaux et noms en 1.3.0 ; `PanelEntry`, adresse de chaque page et hauteur des tableaux en 1.4.0 ; retrait des contournements avec vaadinUi 3.4.0 en 1.5.0 ; téléchargement, CSV, période et import d'un instantané en 1.6.0, avec `SnapshotService` ; rôle `USER` d'`AppPanelBase`, `forOperators` et `reason` de `PanelContext`, textes d'`ImportRow` en 1.7.0 ; choix gardés dans l'adresse en 1.7.1 ; `PanelContext.title`, de second niveau, en 1.7.8) est à reporter là-bas ; le reste va dans `view/admin`.
- **`prod.bundle` suit la version de Vaadin.** Régénéré en 1.2.5 pour la 25.4.1. Après une montée de version, il faut le régénérer, sinon chaque construction de production recompile l'interface.
- **vaadinUi 3.4.0** (1.5.0) comble les limites trouvées aux lots 1 et 2, et T9 n'a plus aucun de leurs contournements. Une version plus ancienne ne convient plus : T9 emploie `setAutoHeight`, `addComponentColumn` avec texte de recherche, `setContentFirst` et `LABEL_REVEAL`.
- **vaadinUi 3.5.1** (1.7.0) donne au bouton d'`ImportRow` un texte et un nom pour un lecteur d'écran, que T9 traduit, et garde à sa place une colonne figée à droite. Les boutons d'une entrée DNS restent donc visibles sans faire défiler ; sur un téléphone, ils sont l'un sous l'autre pour laisser voir le nom, et l'état vient juste après lui.
- **vaadinUi 3.6.0** (1.7.8) donne à chaque champ d'un formulaire le nom de son libellé, pour un lecteur d'écran, et `createTitle` accepte un niveau de titre. Un champ sans libellé à l'écran doit encore recevoir son nom de T9 (`setAriaLabel`), comme les cases des tableaux.
- **L'icône de T9** (1.7.9) vient de `docs/icone/T9.png`. Les images employées sont dans `src/main/webapp/icons` : l'icône complète pour l'en-tête (40 et 80 pixels) et pour l'écran d'accueil d'un téléphone (192), et le globe avec « T9 » seul pour l'onglet (16, 32 et 48). Un fond blanc sous le dessin garde le contour des lettres sur un thème sombre. L'en-tête reçoit une image de 40 pixels, parce que vaadinUi 3.6.0 ne réduisait pas une image plus grande ; c'est corrigé depuis la 3.6.1.
- **`Details` n'est pas dans `prod.bundle`.** Depuis la page des versions, chaque construction de production recompile donc l'interface. vaadinUi doit combler cette limite ; `prod.bundle` n'est pas régénéré d'ici là.
- **Tester sans risque** : `ProgramData` et `T9_DATA_DIR` vers un dossier jetable, port en argument, entrées DNS décochées. Rien ne part alors vers Cloudflare.

## Prism v2

Prism v2 (`prism-project` : `globalEncrypt-prism`, `-vaadin`, `-rest`, 2.0.3) apporte le chiffrement asymétrique, avec des clés hybrides RSA-4096 et ML-KEM-1024. Une application chiffre avec une clé publique, qu'elle peut garder 7 jours sans joindre Prism ; pour déchiffrer, il faut toujours Prism. T9 a déjà `vector`, qui sert à s'y connecter.

| Où dans T9 | Aujourd'hui | Avec Prism |
|---|---|---|
| Sauvegardes de la base (F8, F9) | chiffrées avec le mot de passe de la base, gardé sur la même machine ; restaurables seulement sur cette installation | un fichier volé ne s'ouvre pas sans Prism ; elles se restaurent sur une autre machine qui a accès à la même zone |
| Jetons Cloudflare | dans la base chiffrée | possible, mais le moteur les lit à chaque cycle : Prism arrêté, plus de mise à jour |
| Export d'un compte (F1) | — | sans intérêt : son titulaire doit pouvoir le lire |

Relire une vieille sauvegarde est possible, avec un geste :

- Une clé remplacée n'est pas supprimée, elle cesse d'être acceptée : après 8 jours au moins pour une clé hybride, plus si on le règle. Ses anciennes versions restent dans le coffre tant que personne ne les détruit.
- Pour ouvrir une sauvegarde plus ancienne, un administrateur de Prism accepte de nouveau ces versions pour quelques heures (écran « Clés », ou `acceptReplacedKeys` en Java). L'API REST ne le permet pas, et T9 ne peut pas le faire seul.
- Passer une sauvegarde à la clé en service demande de la déchiffrer puis de la rechiffrer en entier (`decryptHybridFile`, `encryptHybridFile` de `vector`), tant que l'ancienne version est acceptée.

Limites à connaître :

- La protection vaut pour un fichier volé. Un T9 piraté pendant qu'il tourne peut demander l'ouverture à Prism.
- Sans le coffre de Prism (OpenBao) ni sa photo, ces sauvegardes sont perdues. La photo se garde ailleurs que sur la machine sauvegardée.
- Détruire les anciennes versions d'une clé rend illisibles les sauvegardes faites avec elles.

Lu dans la documentation et le code de Prism 2.0.3, avec les précisions de la session Prism ; pas essayé avec T9.

## À décider

1. **Un espace pour les titulaires (F7) ?** Décidé le 26 décembre 2026 : oui, ouvert à tout compte de T9. Fait en 1.7.0.
2. **Quelle alerte sortante (F5) ?** Décidé le 26 décembre 2026 : le webhook, qui ne demande pas de serveur de messagerie. Fait en 1.6.0.
3. **Combien de temps garder l'historique des adresses (F6) ?** La proposition est appliquée en 1.5.0 : un an, comme l'audit. La durée est dans `HistoryService`.
4. **Prism v2 pour les sauvegardes ?** Laissé de côté au lot 4, le 26 décembre 2026. Proposition : oui, plus tard, si la photo du coffre est gardée ailleurs et si quelqu'un peut accepter les anciennes clés le jour d'une restauration. Pas pour les jetons, tant que le moteur doit tourner sans Prism.
