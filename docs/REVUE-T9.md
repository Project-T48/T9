# Revue complète de T9

Faite dans la nuit du 27 décembre 2026, sur la version 1.7.1 (commit `fb457a5`). Le texte des points décrit cette version ; ce qui a été corrigé depuis est dans la partie « Suivi ».

- **Partie A** : la revue du code.
- **Partie B** : les registrars à ajouter.

## Suivi

| Lot | Version | État |
|---|---|---|
| 1. Le moteur | 1.7.2 | A1, A2 et A3 corrigés ; A15 en partie |
| 2. Arrêt et alertes | 1.7.3 | A5, A6, A7 et A11 corrigés ; A15 avance |
| 3. Réseau et installation | 1.7.4 | A4 et A12 corrigés ; l'installation réelle du service reste à essayer |
| 4. Zone et base | 1.7.5 | A8, A9, A10 et A17 corrigés |
| 5. Ménage | 1.7.6 | A13, A14, A21 et A22 corrigés ; l'historique de Git reste à nettoyer avant une publication |
| 6. Finitions | 1.7.7 | A16, A18, A19 et A20 corrigés ; A15 avance |

Les six lots sont faits. Il reste les essais réels, listés dans [ESSAIS-REELS.md](ESSAIS-REELS.md).

- **A1.** Un compte qui rejoint le moteur est mis à jour 30 secondes plus tard : au démarrage de T9, à celui du moteur, et quand un compte est réactivé. L'option de la console « Première mise à jour sans attendre », qui ne valait que pour l'ajout d'un domaine, supprime aussi ces 30 secondes. Après une panne passagère (réseau coupé, adresse introuvable, Cloudflare débordé, domaine occupé), T9 réessaie après 1, 5, puis 15 minutes, et ensuite toutes les 15 minutes tant qu'elle dure, sans dépasser la fréquence choisie. Un refus net, comme un jeton révoqué, attend le cycle suivant. La fréquence par défaut passe d'une fois par jour à 15 minutes ; un compte qui a déjà enregistré ses préférences garde la sienne.
- **A2.** Une liste de comptes illisible n'est plus une liste vide : aucun compte n'est oublié et le moteur réessaie une minute après. S'il démarre alors que la base ne répond pas, il relit les comptes manquants chaque minute. L'alerte proposée n'a donc plus d'objet.
- **A3.** Dans un nom à plusieurs adresses du même type, T9 ne change que celle de cette machine, reconnue grâce à l'historique des adresses. S'il n'en reconnaît aucune, il n'écrit rien et le message dit quoi faire. Un tel nom n'est plus coché d'avance.
- **A4.** T9 ne répond plus qu'à la machine où il tourne (`127.0.0.1`). La page « Serveur » de la console permet d'ouvrir une autre adresse, ou toutes (`0.0.0.0`) ; elle prévient alors que rien n'est chiffré. **Ceux qui ouvrent T9 depuis un autre poste doivent faire ce réglage après la mise à jour** ([INSTALLATION.md](INSTALLATION.md) dit comment, même sans écran sur la machine). Un second réglage donne l'adresse du serveur HTTPS placé devant T9 : lui seul est cru sur l'adresse du visiteur et sur HTTPS. HSTS, le cookie `Secure` et l'adresse calculée par T10 sont alors justes. Une adresse que la machine n'a pas est attendue 30 secondes, puis remplacée par `127.0.0.1`. La création de compte ouverte à tous est un réglage de T10, inchangé.
- **A5.** Une alerte part par webhook 30 jours avant l'arrêt d'un compte, 7 jours avant, puis le jour même. Chacune ne part qu'une fois, même si T9 redémarre, et recommence si le compte est prolongé. Le jour de l'arrêt, une ligne « Tout le compte — Arrêté » s'inscrit dans l'historique ; les deux annonces, elles, n'y sont pas : la vue d'ensemble montre déjà ces comptes. Sans adresse de webhook, seuls l'historique et la vue d'ensemble préviennent. Le moteur fait ce contrôle : arrêté, il n'annonce rien. La limite de six mois vaut toujours pour tous, administrateurs compris : c'est encore à décider.
- **A6.** Arrêter le moteur ne coupe plus rien : l'entrée en cours se termine, et la suivante ne commence pas. Un redémarrage, une restauration et l'arrêt de T9 attendent jusqu'à 10 secondes la fin de ce qui est en cours. Au-delà, l'appel est coupé et l'entrée garde son état d'avant, sans panne inscrite ni alerte. Pendant une restauration, aucune mise à jour ne commence, même demandée depuis un écran.
- **A7.** T9 lit une zone en une fois au lieu d'un appel par entrée, et attend 15 secondes au plus au lieu de 60. Après une première panne, il ne demande plus rien à cette zone jusqu'à l'essai suivant. Il ne cherche l'adresse IPv6 que si une entrée la suit. Les comptes passent toujours l'un après l'autre.
- **A8.** Si le réseau coupe pendant une création, T9 garde ce que Cloudflare a déjà accepté, le suit, l'inscrit dans l'historique et annonce « Accepté en partie seulement ». Quand seule la réponse s'est perdue, il relit la zone pour savoir si l'enregistrement existe. Si la zone ne répond plus non plus, le message dit que la demande a peut-être abouti et de recharger la zone. Le TTL et le proxy suivent la même règle : une réponse perdue se redemande une fois.
- **A9.** « Recharger la zone » et « Changer le jeton » lisent toute la zone. La préférence IPv4 ou IPv6 du compte ne sert plus qu'aux entrées que T9 ne connaît pas encore. Le résumé montre aussi les entrées suivies en IPv4 et IPv6 à qui il ne reste qu'une adresse.
- **A10.** Une base qui ne répond pas donne une erreur à l'écran, et non plus une zone vide, un compte inconnu ou un geste annoncé comme fait. Le moteur, lui, réessaie plus tard. Reste volontairement dans le journal seul : l'état d'une entrée que le moteur n'a pas pu noter, réécrit au passage suivant.
- **A11.** L'effacement d'un compte attend la fin de ce que le moteur faisait pour lui. L'historique n'accepte plus de ligne pour une entrée qui n'est plus dans T9.
- **A12.** Le service installé par la console tourne avec un compte limité : `NT SERVICE\T9` sous Windows, `t9` sous Linux. Il n'écrit que dans les dossiers de données T9, T10 et logFacility. Sous Linux, le reste du disque est en lecture seule pour lui, et l'unité est copiée dans `/etc/systemd/system` : liée depuis les données de T9, elle aurait permis au compte de se redonner `root`. Si un de ces dossiers appartient déjà au service d'une autre application, rien n'est installé. **Un service installé avant la 1.7.4 garde tous ses droits** : il faut le désinstaller, puis l'installer de nouveau ; le bouton « État » montre son compte. Sous Windows, le programme WinSW reste dans les données de T9, où le compte du service peut écrire : un administrateur ne devrait pas l'y lancer s'il soupçonne T9 d'avoir été attaqué.
- **A13.** `tomcat-users.xml` et `mgmt-users.properties` sont supprimés. **Leurs mots de passe restent dans l'historique de Git** : à changer s'ils servent encore ailleurs. Avant une première publication, l'historique est à nettoyer, ou le dépôt à refaire.
- **A14.** Un `.gitignore` écarte ce que Maven, Vaadin et IntelliJ refont, et `target/` n'est plus suivi ; il reste sur le disque. `prod.bundle` reste suivi et vient d'être refait : périmé depuis la 1.2.5, il obligeait à reconstruire l'interface avec Node à chaque fois. À jour, une construction de production prend environ 18 secondes au lieu de 75 et ne le modifie plus. Il faut le refaire quand l'interface change.
- **A15.** `UpdateServiceTest` teste les cycles, le démarrage, les nouveaux essais et une base muette. `EngineStopTest` (1.7.3) teste l'arrêt, le remplacement de la base et l'effacement d'un compte pendant que Cloudflare tarde à répondre. `ServerNetworkTest` et `ServiceInstallerTest` (1.7.4) testent l'adresse d'écoute, le serveur HTTPS de confiance et les fichiers de service produits. `DomainWritesTest` (1.7.5) teste les écritures d'un domaine quand la base refuse ou ne répond pas, et les ajouts simultanés. `ServiceUserServiceTest` (1.7.6) teste la suspension et le retour d'un compte. `SecurityHeadersFilterTest` (1.7.7) teste les en-têtes de sécurité. Restent sans test : le détecteur de réseau et l'accès aux pages d'un compte sans droit.
- **A16.** Les cases et les listes des tableaux disent maintenant de quelle entrée il s'agit : « Suivre exemple.fr », « Adresses suivies : exemple.fr ». Chaque page n'a plus qu'un titre de premier niveau ; ceux de ses parties sont annoncés au second, sans changer à l'écran. Les champs des formulaires ont un nom depuis la 1.7.8, avec vaadinUi 3.6.0.
- **A17.** Un domaine s'ajoute, se recharge et se supprime en une seule transaction : son nom, ses entrées, son jeton et sa place dans la liste du compte. Si une écriture échoue, rien n'a changé. Deux ajouts de la même zone au même instant n'en gardent qu'un. La contrainte d'unicité proposée n'a pas été ajoutée : la base ne s'ouvre qu'à un seul T9 à la fois, un verrou dans T9 suffit donc, sans modifier les tables ni buter sur une zone déjà en double.
- **A18.** T9 n'accepte plus qu'une adresse publique. Il refuse celles d'un réseau local ou de la machine elle-même, et celles qui sont réservées, puis interroge le service d'adresse suivant.
- **A19.** Le champ du jeton demande au navigateur de ne pas proposer de mot de passe connu ni de retenir la saisie, comme celui du webhook.
- **A20.** `script.`, `media.` et `data.project-t48.com` sont retirés, et aucun autre site ne peut plus appeler T9 depuis un navigateur. Les pages de T9 et les centres de T10 s'ouvrent sans rien de bloqué.
- **A21.** Tout ce qui était listé est retiré, avec trois dossiers que plus rien n'utilisait dans `CommonDir`. `ServiceUserService.addManualDisable` reste : l'interrupteur d'un compte s'en sert maintenant. `T9.iml` reste sur le disque, parce qu'IntelliJ s'en sert, mais n'est plus suivi. T9 ne lit et n'écrit le JSON qu'avec Gson. `mvnw` et `mvnw.cmd`, absents de la liste, sont laissés en place ; sans leur dossier `.mvn`, ils ne marchent sans doute plus.
- **A22.** `commons-net`, `jsch` et les deux `jstl` sont retirés, ainsi qu'`org.json`. Aucune classe des bibliothèques chargées par T9 ne les appelle, sauf une d'Atmosphere pour `org.json`, que T9 et Vaadin n'emploient pas. T9 démarre et ses 22 pages s'ouvrent sans eux.

Trois défauts absents de la revue, trouvés et corrigés en route :

- **Port déjà pris** (lot 3). Tomcat notait l'erreur puis continuait : T9 tournait sans console, son moteur en marche, peut-être à côté d'un autre T9. Il s'arrête maintenant avec un message clair, et le superviseur réessaie.
- **Messages perdus** (lot 3). Les messages de démarrage du serveur, erreurs comprises, n'étaient écrits nulle part. Ils sortent maintenant au même endroit que ceux du superviseur. Tomcat crée aussi son dossier de travail dans les données de T9 (`T9-tomcat`), et non plus dans le dossier de lancement ; un ancien dossier `tomcat.<port>` ne sert plus.
- **Captcha bloqué** (lot 6). T10 permet d'activer un captcha devant la page de connexion, mais la politique de contenu de T9 bloquait son script : plus personne n'aurait pu se connecter, pas même l'administrateur. T9 autorise maintenant le site du captcha choisi, et lui seul, tant qu'il est activé. ALTCHA s'affiche ; le cocher et se connecter reste à essayer, comme Turnstile.

## En bref

**État général : bon, avec trois points graves dans le moteur de mise à jour.** Les comptes sont bien séparés, les requêtes SQL sont propres, les jetons ne sortent pas de la base, les sauvegardes sont solides et les bibliothèques sont toutes à jour. Les 133 tests passent (1 ignoré) et la version de production se construit.

**Les trois points graves :**

1. T9 ne met rien à jour quand il démarre, et son compte à rebours repart de zéro à chaque démarrage. Avec le réglage par défaut (une fois par jour), une adresse fausse peut le rester 24 heures, ou toujours si la machine est éteinte chaque soir. → [A1](#a1)
2. Une seule erreur de lecture de la base au mauvais moment arrête les mises à jour de tous les comptes. La console affiche pourtant que tout va bien. → [A2](#a2)
3. Quand un nom a plusieurs adresses du même type, T9 remplace celle d'un autre serveur, puis reste en erreur. → [A3](#a3)

**Les trois registrars à ajouter en premier :** OVHcloud, puis Gandi, puis Hetzner. Avant cela, il faut corriger le point 3 et rendre commune une partie du code encore propre à Cloudflare. → [Mon classement](#classement)

**Ce qui n'a pas été vérifié :** le vrai Cloudflare, un vrai service de webhook, une restauration sur une autre machine, Linux, l'installation comme service, l'interface en anglais à l'écran, et le refus de la console à un compte sans droit (lu dans le code, pas essayé). Pour les registrars, seules leurs documentations ont été lues ; ce qu'elles ne disent pas est marqué « non vérifié ».

---

# Partie A — La revue du code

## Comment lire cette partie

- **Démontré** : je l'ai provoqué dans une copie du projet, avec un faux Cloudflare, ou je l'ai vu à l'écran de cette copie.
- **Lu** : je l'ai constaté dans le code, sans le provoquer.
- **Taille** : petite (moins d'une heure), moyenne (une demi-journée), grande (plus).
- Les chemins courts partent de `src/main/java/com/projectt48/T9/`.

| N° | Point | Gravité | Preuve | Taille |
|---|---|---|---|---|
| [A1](#a1) | Aucune mise à jour au démarrage | **grave** | démontré | moyenne |
| [A2](#a2) | Une erreur de base arrête tout sans le dire | **grave** | démontré | petite |
| [A3](#a3) | Plusieurs adresses pour un même nom | **grave** | démontré | moyenne |
| [A4](#a4) | T9 écoute sur tout le réseau, sans chiffrement | à corriger | démontré en partie | moyenne |
| [A5](#a5) | Un compte s'arrête après six mois, sans alerte | à corriger | démontré | petite |
| [A6](#a6) | Arrêter le moteur crée une fausse panne | à corriger | démontré | moyenne |
| [A7](#a7) | Un domaine lent fait attendre tous les autres | à corriger | lu | moyenne |
| [A8](#a8) | Une coupure pendant une création laisse un reste | à corriger | démontré | petite |
| [A9](#a9) | « Recharger la zone » retire des entrées qui existent | à corriger | démontré | petite |
| [A10](#a10) | D'autres erreurs de base sont cachées | à corriger | lu | moyenne |
| [A11](#a11) | Un compte effacé peut revenir dans l'historique | à corriger | démontré | petite |
| [A12](#a12) | Le service installé a trop de droits | à corriger | lu | petite |
| [A13](#a13) | Des fichiers de mots de passe sont suivis par Git | à corriger | démontré | petite |
| [A14](#a14) | `target/` est suivi par Git | à corriger | démontré | petite |
| [A15](#a15) | Le moteur n'a presque pas de tests | à corriger | lu | moyenne |
| [A16](#a16) | Des cases à cocher sans nom | mineur | démontré | petite |
| [A17](#a17) | L'ajout d'un domaine n'est pas fait d'un bloc | mineur | lu | petite |
| [A18](#a18) | Une adresse privée est acceptée | mineur | démontré | petite |
| [A19](#a19) | Le navigateur peut retenir le jeton | mineur | démontré en partie | petite |
| [A20](#a20) | Des sites autorisés pour rien | mineur | lu | petite |
| [A21](#a21) | Du code et des fichiers qui ne servent plus | mineur | lu | petite |
| [A22](#a22) | Des bibliothèques peut-être inutiles | mineur | lu | petite |

## Points graves

<a id="a1"></a>
### A1. Aucune mise à jour au démarrage — grave, démontré

**Où :** `service/UpdateService.java:155-184` (le délai entier est posé aux lignes 164-166), `model/Setting.java:13` (fréquence par défaut : une fois par jour), `service/NetworkChangeDetector.java:87-105`.

**Ce qui se passe.** Au démarrage, chaque compte reçoit un compte à rebours complet. Rien ne regarde quand la dernière mise à jour a eu lieu. Dans l'essai, l'entrée était fausse et n'avait jamais été mise à jour : T9 annonçait la prochaine mise à jour dans 86 399 secondes et n'a rien écrit. Après un arrêt et un redémarrage, le compte repart à 86 399.

Trois conséquences :

- L'adresse a changé pendant que T9 était arrêté (coupure de courant, redémarrage de la box) : elle reste fausse jusqu'à 24 heures.
- La machine est éteinte chaque soir : le compte n'arrive jamais au bout, et T9 ne met jamais rien à jour.
- Internet est coupé au moment prévu : la mise à jour échoue, et l'essai suivant n'a lieu qu'au cycle suivant (`UpdateService.java:297-303`). Ce dernier point est lu.

Le détecteur de réseau ne compense pas. Il ne regarde que les cartes réseau de la machine : quand la box change d'adresse publique, la machine garde la sienne et le détecteur ne voit rien.

**Correction.**
1. Au démarrage, faire une mise à jour après un court délai (30 secondes, par exemple), ou calculer l'échéance depuis la dernière réussite.
2. Après un échec, réessayer plus tôt : 1 minute, puis 5, puis 15, sans dépasser la fréquence choisie.
3. Proposer 5 ou 15 minutes par défaut. Pour ne pas appeler Cloudflare à chaque fois, comparer d'abord l'adresse publique à la dernière connue.

<a id="a2"></a>
### A2. Une erreur de base arrête tout sans le dire — grave, démontré

**Où :** `db/ServiceUserDataBase.java:54-69`, puis `service/UpdateService.java:282-284`.

**Ce qui se passe.** Au début de chaque cycle, T9 relit la liste des comptes actifs. Si la base répond par une erreur, la méthode l'écrit au journal et rend une liste **vide**. Le moteur croit alors qu'il n'y a plus aucun compte et efface tous les comptes à rebours.

Dans l'essai, la table a été rendue illisible pendant 1,5 seconde. Ensuite, la base répondait de nouveau et le compte était actif, mais le moteur ne le suivait plus. Le bouton « Mettre à jour maintenant » n'y changeait rien. La console affiche toujours « En attente du prochain cycle », en vert, et aucune alerte ne part. Il faut redémarrer le moteur ou se reconnecter.

**Correction.** Laisser remonter l'erreur au lieu de rendre une liste vide : le cycle s'arrête, les comptes à rebours restent. Ajouter une alerte si un compte actif n'est pas suivi par le moteur.

<a id="a3"></a>
### A3. Plusieurs adresses pour un même nom — grave, démontré

**Où :** `service/CloudflareHttpClient.java:242-274` (écriture), `:159-199` (lecture), `service/CloudflareConfigService.java:64-68` (case cochée d'avance).

**Ce qui se passe.** Un nom peut avoir deux enregistrements A, un par serveur : c'est courant pour répartir la charge ou avoir un secours. T9 les voit comme une seule entrée et donne la même adresse aux deux. J'ai essayé avec un autre serveur et notre ancienne adresse :

| Avant | Après la mise à jour |
|---|---|
| l'autre serveur, puis notre ancienne adresse | notre nouvelle adresse, puis **notre ancienne adresse** |

L'adresse de l'autre serveur est perdue, l'ancienne reste, et l'entrée passe en erreur. Cloudflare refuse en effet deux enregistrements identiques ; dans l'essai, c'est le faux Cloudflare qui imite ce refus. L'erreur revient à chaque cycle.

De plus, l'assistant coche d'avance ce nom dès qu'**un seul** des deux enregistrements mène à la machine.

**Correction.** Si un nom a plusieurs enregistrements du même type, ne modifier que celui qui porte une adresse que cette machine a déjà eue. Si aucun ne correspond, ne rien écrire et afficher un message clair. Ne pas cocher d'avance un tel nom.

## Points à corriger

<a id="a4"></a>
### A4. T9 écoute sur tout le réseau, sans chiffrement — à corriger, démontré en partie

**Où :** `server/TomcatServer.java:64-73` et `:44`.

**Ce qui se passe.** Le journal annonce une adresse en `localhost`, mais aucune adresse d'écoute n'est donnée à Tomcat (démontré : elle est vide). T9 répond donc à toutes les machines qui peuvent le joindre, en HTTP simple. Ce qui suit est lu :

- Depuis une autre machine, le mot de passe et le jeton Cloudflare passent en clair sur le réseau.
- « Créer un compte » est ouvert à tous les visiteurs (vu dans la copie).
- Derrière un serveur HTTPS (nginx, Caddy), T9 croit être en HTTP. L'en-tête HSTS n'est pas envoyé, le cookie de session n'est pas marqué `Secure`, et l'adresse que T10 calcule pour les clés d'accès et la connexion par un autre service est fausse.

**Correction.** Ajouter un réglage « adresse d'écoute », avec `127.0.0.1` par défaut, et corriger la ligne du journal. Ajouter la prise en charge d'un serveur HTTPS placé devant (`RemoteIpValve` de Tomcat), pour des adresses de confiance seulement. Le changement de valeur par défaut est à annoncer : ceux qui ouvrent T9 depuis une autre machine devront le régler.

<a id="a5"></a>
### A5. Un compte s'arrête après six mois, sans alerte — à corriger, démontré

**Où :** `service/ServiceUserService.java:27-45` et `:50-63`.

**Ce qui se passe.** Un compte qui ne se connecte pas pendant six mois cesse d'être mis à jour. Or T9 est fait pour qu'on l'oublie. Dans l'essai, le compte est passé à « expiré », le moteur ne le suivait plus, rien n'est entré dans l'historique et aucune alerte n'est partie. La vue d'ensemble prévient 30 jours avant, mais seulement celui qui ouvre la console.

**Correction.** Envoyer une alerte par webhook 30 jours avant, 7 jours avant et le jour même, et l'écrire dans l'historique. À décider : garder cette limite, ou ne pas l'appliquer aux administrateurs.

<a id="a6"></a>
### A6. Arrêter le moteur crée une fausse panne — à corriger, démontré

**Où :** `service/UpdateService.java:210-218`, `service/InstantUpdate.java:56-60`, `service/BackupService.java:136-151`.

**Ce qui se passe.** L'arrêt coupe l'appel en cours et n'attend pas sa fin. Il a lieu à chaque redémarrage demandé depuis la console et à chaque restauration.

- L'entrée en cours est notée en erreur, avec le message « InterruptedException ». L'historique l'enregistre comme une panne, et une alerte peut partir. Dans l'essai, Cloudflare avait pourtant bien changé l'adresse.
- `stop()` rend la main pendant que le cycle tourne encore (démontré). Une restauration peut donc remplacer la base pendant qu'un cycle y écrit (lu).

J'ai aussi cherché si cette coupure pouvait abîmer la base : 806 interruptions en 25 secondes, aucune erreur ensuite.

**Correction.** Demander l'arrêt, laisser finir l'appel en cours, attendre au plus 10 secondes. Si l'appel est coupé, remettre l'entrée dans son état d'avant. Pendant une restauration, bloquer aussi les mises à jour demandées depuis un écran.

<a id="a7"></a>
### A7. Un domaine lent fait attendre tous les autres — à corriger, lu

**Où :** `service/UpdateService.java:254` et `:310-357`, `service/CloudflareHttpClient.java:48`, `service/ServiceUtil.java:39-80`.

**Ce qui se passe.** Tous les comptes passent l'un après l'autre dans le même fil. Chaque entrée fait son propre appel, avec 60 secondes d'attente au plus. Si Cloudflare ne répond pas, 20 entrées peuvent bloquer tout le monde pendant 20 minutes. De plus, T9 cherche l'adresse IPv6 à chaque cycle, même si aucune entrée ne la suit : sans IPv6, cela fait trois essais perdus par compte.

**Correction.** Réduire l'attente à 10 ou 15 secondes. Abandonner la zone après une première panne de réseau. Lire la zone en une fois au lieu d'un appel par entrée. Chercher l'IPv6 seulement si une entrée suivie en a besoin.

<a id="a8"></a>
### A8. Une coupure pendant une création laisse un reste — à corriger, démontré

**Où :** `service/CloudflareEntryService.java:98-99` et `:122-142`.

**Ce qui se passe.** On crée une entrée avec IPv4 et IPv6. Le premier enregistrement passe, puis le réseau coupe. L'IPv4 existe alors chez Cloudflare, mais T9 ne la connaît pas et l'historique est vide. Un nouvel essai répond « nom déjà pris ».

**Correction.** Traiter une coupure comme un refus : garder ce qui a été accepté et l'annoncer comme une création partielle.

<a id="a9"></a>
### A9. « Recharger la zone » retire des entrées qui existent — à corriger, démontré

**Où :** `service/RegisterNormalisedService.java:112-141`, avec la lecture filtrée de `service/CloudflareHttpClient.java:169`.

**Ce qui se passe.** Si le compte règle ses préférences sur « IPv4 » puis recharge une zone :

- une entrée qui n'a qu'une adresse IPv6 est annoncée comme disparue et retirée de T9, alors qu'elle est toujours dans la zone ;
- une entrée suivie en IPv4 et IPv6 passe à IPv4 seul, et le résumé n'en dit rien.

**Correction.** Lire toute la zone au rechargement ; la préférence ne doit servir qu'aux entrées nouvelles. Ajouter au résumé les entrées dont le type suivi a changé.

<a id="a10"></a>
### A10. D'autres erreurs de base sont cachées — à corriger, lu

C'est le même défaut que A2, à d'autres endroits. Il faut une erreur de base au bon moment, donc c'est rare.

| Où | Ce que l'erreur devient | Conséquence |
|---|---|---|
| `db/DnsListDataBase.java:278-283` | une zone vide | un rechargement ajouterait toutes les entrées en double, non suivies |
| `db/ServiceUserDataBase.java:71-85` | « compte inconnu » | à la connexion, un compte suspendu par un administrateur redevient actif |
| `db/ServiceUserDataBase.java:35-49` | rien | la suspension est annoncée comme faite, mais n'est pas enregistrée |
| `db/RegisterNormalisedDataBase.java:120-146` | rien | le jeton Cloudflare reste dans la base après « domaine supprimé » |

**Correction.** Faire remonter l'erreur partout. Les écrans savent déjà l'afficher (`PanelContext.attempt`).

<a id="a11"></a>
### A11. Un compte effacé peut revenir dans l'historique — à corriger, démontré

**Où :** `service/UserLifecycleService.java:93-100`, `service/InstantUpdate.java:73-76`.

**Ce qui se passe.** Si le compte est effacé pendant qu'un cycle traite ses entrées, le cycle finit son travail et écrit une ligne d'historique avec l'identifiant du compte et le nom du domaine. Rien ne l'efface avant un an. C'est gênant pour une demande d'effacement (RGPD).

**Correction.** Retirer d'abord le compte du moteur, attendre la fin de son traitement, puis effacer. N'écrire dans l'historique que si l'entrée existe encore.

<a id="a12"></a>
### A12. Le service installé a trop de droits — à corriger, lu

**Où :** `service/ServiceInstaller.java:120-138`, `src/main/dist/service/`.

**Ce qui se passe.** Sous Linux, le fichier fourni (`t9.service`) fait tourner T9 avec un compte `t9`. Celui que la **console** installe n'a pas cette ligne : T9 tourne alors en `root`. Sous Windows, le service tourne avec le compte système. Une faille dans T9 donnerait toute la machine.

**Correction.** Linux : ajouter `User=` au fichier généré, et des protections simples (`NoNewPrivileges=yes`, `ProtectSystem=strict`, `ReadWritePaths=` pour les données). Ajouter aussi `SuccessExitStatus=143`, sans quoi systemd peut noter un arrêt normal comme un échec. Windows : un compte de service avec des droits sur le seul dossier de données.

<a id="a13"></a>
### A13. Des fichiers de mots de passe sont suivis par Git — à corriger, démontré

**Où :** `tomcat-users.xml` (mot de passe en clair), `mgmt-users.properties` (empreinte MD5), à la racine.

**Ce qui se passe.** Ils servaient à d'anciens serveurs (Tomcat 10 et WildFly) que T9 n'emploie plus. Il n'y a pas de dépôt distant aujourd'hui, donc rien n'est sorti. Mais les supprimer ne suffit pas : ils restent dans l'historique de Git.

**Correction.** Si l'un de ces mots de passe sert encore ailleurs, le changer. Supprimer les fichiers. Avant une première publication du dépôt, nettoyer l'historique ou repartir d'un dépôt neuf.

<a id="a14"></a>
### A14. `target/` est suivi par Git — à corriger, démontré

**Où :** pas de `.gitignore` à la racine ; 196 fichiers suivis dans `target/`.

**Ce qui se passe.** Chaque construction change des fichiers suivis : le projet en compte environ 200 en ce moment, et les vrais changements s'y perdent. `src/main/bundles/prod.bundle` change aussi à chaque construction de production, même sans changement du code : celui de ma copie diffère du vôtre. Le garder est un choix défendable, car il permet de construire sans Node.

**Correction.** Ajouter un `.gitignore` (`target/`, `node_modules/`, `tomcat.8080/`, `*.log`) et retirer `target/` du suivi avec `git rm -r --cached target`. N'enregistrer `prod.bundle` que lors d'une nouvelle version.

<a id="a15"></a>
### A15. Le moteur n'a presque pas de tests — à corriger, lu

**Ce qui se passe.** Les 133 tests couvrent bien Cloudflare, les sauvegardes, les alertes, la configuration et les textes. Mais aucun ne teste un cycle du moteur, son démarrage ou son arrêt : c'est là que se trouvent A1, A2 et A6. N'ont pas de tests non plus : le détecteur de réseau, les fichiers de service produits, les en-têtes de sécurité, et l'accès aux pages avec un compte sans droit.

**Correction.** Pouvoir remplacer l'horloge et la recherche d'adresse dans les tests, comme c'est déjà fait dans `CloudflareEntryService`, puis écrire un test par point du lot 1. Mes essais peuvent servir de base : leur principe est décrit dans chaque point.

## Points mineurs

<a id="a16"></a>
### A16. Des cases à cocher sans nom — mineur, démontré

**Où :** `view/ddns/T9DnsGrid.java:252-264` et `:279-294`, `view/ddns/CloudflareDomainWizard.java:95-108`.

Les cases « suivre cette entrée » et les listes de type d'adresse n'ont pas de nom. Un lecteur d'écran dit « case à cocher », sans dire laquelle. **Correction :** `setAriaLabel` avec le nom de l'entrée. Chaque page a aussi deux ou trois titres de premier niveau ; un seul suffit.

<a id="a17"></a>
### A17. L'ajout d'un domaine n'est pas fait d'un bloc — mineur, lu

**Où :** `service/CloudflareConfigService.java:76-91`, `service/RegisterNormalisedService.java:137-141`.

Les entrées sont enregistrées d'abord, le jeton ensuite, en plusieurs écritures. Une panne entre les deux laisse des entrées sans configuration. Deux ajouts de la même zone au même instant passent tous les deux. **Correction :** une seule transaction et une contrainte d'unicité dans la base.

<a id="a18"></a>
### A18. Une adresse privée est acceptée — mineur, démontré

**Où :** `service/ServiceUtil.java:94-103`.

`192.168.1.10`, `127.0.0.1` ou `0.0.0.0` passent la vérification. Il faudrait qu'un service d'adresse réponde mal, donc c'est peu probable, mais T9 écrirait cette adresse partout. **Correction :** refuser les adresses privées, locales et réservées.

<a id="a19"></a>
### A19. Le navigateur peut retenir le jeton — mineur, démontré en partie

**Où :** `view/ddns/CloudflareRegisterForm.java:51-66`.

Le champ du jeton est un champ de mot de passe sans indication pour le navigateur (vu à l'écran). Celui-ci peut donc proposer de l'enregistrer, ou y mettre un mot de passe déjà connu. Le champ du webhook, lui, a la bonne indication. **Correction :** la même ligne, `setAutocomplete(NEW_PASSWORD)`.

<a id="a20"></a>
### A20. Des sites autorisés pour rien — mineur, lu

**Où :** `security/SecurityHeadersFilter.java:24-43`.

La politique de contenu autorise `script.`, `media.` et `data.project-t48.com`, et `data.` peut appeler T9 avec la session du visiteur. Rien dans T9 ne s'en sert. `styles.project-t48.com` et `cdnjs` ne sont cités que par vaadinUi. **Correction :** retirer les trois premiers et l'appel depuis `data.`, puis vérifier les écrans.

<a id="a21"></a>
### A21. Du code et des fichiers qui ne servent plus — mineur, lu

- **Classes sans appel :** `VersionType`, `WaitExecutorService`.
- **Méthodes sans appel :** `RegisterNormalised.fromIdRegisterToModel`, `UpdateFrequency.fromDelay` et `getDelayInMs`, `IdUtil.generateNumeric`, `generateHex` et `generateSecureRescueKey`, `ServiceUserDataBase.loadExpiredUsers`, `ServiceUserService.addManualDisable` (les tests s'en servent), `getAllConfigurationConf`, `getConfigurationConf`.
- **Valeurs sans emploi :** toutes celles d'`InternalString`, sauf l'adresse de Cloudflare.
- **Texte sans emploi :** `otherSnackbarErrorCritical`.
- **Tests étrangers à T9 :** `src/test/java/legacy/`, `src/test/java/tamagotchi/`.
- **Anciens serveurs :** `Dockerfile`, `DockerfileTomcat` (ils copient un fichier `.war` qui n'existe plus), `context.xml`, `mgmt-groups.properties`, `T9.iml`, `.idea/HiF.iml`, `tomcat.8080/`, et le greffon `war` du `pom.xml`.
- **En double :** `CloudflareHttpClient` lit le JSON avec deux bibliothèques, Gson et `org.json`. Une seule suffit.

<a id="a22"></a>
### A22. Des bibliothèques peut-être inutiles — mineur, lu

`commons-net`, `jsch` et `jstl` ne sont appelés ni par T9, ni par T10, ni par T10-vaadin, ni par vaadinUi. **Correction :** les retirer une par une, avec une construction et un démarrage à chaque fois. Une autre bibliothèque peut en avoir besoin sans que cela se voie dans le code.

## Ce qui est bien fait

- **Séparation des comptes.** `/mes-domaines` prend l'identifiant dans la session, jamais dans l'adresse. Toutes les requêtes de T9 portent l'identifiant du compte. Un test existant vérifie qu'un compte ne lit ni n'écrit chez un autre.
- **Accès.** Sans connexion, la console renvoie à la page de connexion (vu). Elle demande un droit précis à T10 (lu).
- **Secrets.** Le jeton n'est jamais renvoyé au navigateur. L'adresse du webhook n'est ni affichée ni écrite au journal. L'export d'un compte ne contient pas les jetons.
- **Sauvegardes.** Un fichier abîmé ne touche pas la base, et l'état d'avant est gardé. L'écran dit bien qu'il faut garder à part le dossier des identifiants.
- **Erreurs.** Les visiteurs voient une référence, pas le détail technique.
- **Textes.** 630 textes en français et autant en anglais : aucun ne manque, aucun n'est en double.
- **Écrans.** Les pages s'ouvrent sans erreur. Celles de « Mes domaines » tiennent dans 390 pixels de large. Les thèmes clair et sombre s'affichent bien.
- **Bibliothèques.** Toutes celles du `pom.xml` qui sont publiées sur Maven Central sont à leur dernière version stable.

## Ce qui vient des projets voisins

À traiter dans leurs projets, pas dans T9.

- **vaadinUi — les champs n'ont pas de nom pour un lecteur d'écran** (démontré). `TextFieldRow`, `SelectRow`, `IntegerFieldRow` et `PasswordFieldRow` affichent leur libellé sans le relier au champ. Seules les cases à cocher appellent `linkLabelToField` (`components/form/row/BaseRow.java:53`), et même là le nom ne parvient pas au champ. Tous les formulaires de T9 et de T10 sont touchés. C'est la correction d'accessibilité la plus utile. **Corrigé dans vaadinUi 3.6.0**, que T9 emploie depuis la 1.7.8.
- **vaadinUi et T10 — deux textes restent en anglais** sur la page de connexion en français : « Loading… » et « Show password » (vu).
- **T10 — le mot de passe du premier administrateur** reste en clair dans un fichier du dossier de données. C'est un choix expliqué dans sa documentation. Pensez à le changer après la première connexion et à supprimer le fichier.

## Ce qui n'a jamais été essayé en vrai

Ces essais ont besoin de vous. La liste, avec les étapes, est dans [ESSAIS-REELS.md](ESSAIS-REELS.md).

## Ordre de correction proposé

| Lot | Contenu | Points | Taille |
|---|---|---|---|
| **1. Le moteur** | Mettre à jour au démarrage, réessayer après un échec, ne plus s'arrêter sur une erreur de base, protéger les noms à plusieurs adresses, avec leurs tests | A1, A2, A3, A15 | moyenne à grande |
| **2. Arrêt et alertes** | Arrêt propre, alerte avant les six mois, effacement complet, attentes plus courtes | A5, A6, A7, A11 | moyenne |
| **3. Réseau et installation** | Adresse d'écoute, HTTPS placé devant, compte de service | A4, A12 | moyenne |
| **4. Zone et base** | Création coupée, rechargement, erreurs cachées, transaction | A8, A9, A10, A17 | moyenne |
| **5. Ménage** | `.gitignore`, anciens fichiers et mots de passe, code et bibliothèques inutiles | A13, A14, A21, A22 | petite |
| **6. Finitions** | Noms des cases, adresses privées, champ du jeton, sites autorisés | A16, A18, A19, A20 | petite |

Je commencerais par le lot 1 : il touche la raison d'être de T9. Le lot 5 peut se faire à tout moment, et le faire tôt rendrait les changements suivants plus faciles à relire.

---

# Partie B — Registrars à ajouter

## Comment lire cette partie

T9 a besoin de quatre choses : **lire** les entrées d'une zone, **changer** l'adresse d'une entrée A ou AAAA, en **créer** une, et régler son **TTL**. Le proxy n'existe que chez Cloudflare.

- Tout vient de la documentation publique, lue le 27 décembre 2026. Je n'ai ouvert aucun compte, ni appelé aucune de ces API : rien n'a été essayé.
- **Non vérifié** : la documentation lue ne le dit pas, ou la page ne s'ouvrait pas.
- **Aucune obligation trouvée** : les pages lues ne demandent pas de déclarer une adresse IP. Ce n'est pas une promesse du fournisseur.
- Les tailles sont celles de la partie A : petite (moins d'une heure), moyenne (une demi-journée), grande (plus). Elles supposent que la partie commune est déjà faite.

**Le point qui élimine :** certains registrars n'acceptent les demandes que depuis des adresses IP déclarées d'avance. Pour T9 c'est un piège : quand l'adresse de la maison change, le registrar refuse justement la demande qui devait la corriger. Parmi ceux que j'ai pu vérifier, un seul l'impose à tous : Namecheap.

## Vue d'ensemble

| Registrar | Lire | Changer | Créer | TTL | Accès limité à une zone | IP déclarée d'avance | Avis |
|---|---|---|---|---|---|---|---|
| [OVHcloud](#b-ovh) | oui | oui | oui | oui | oui, par chemin | facultatif (non vérifié) | **1er** |
| [Gandi](#b-gandi) | oui | oui | oui | oui, dès 300 s | oui | aucune obligation trouvée | **2e** |
| [Hetzner](#b-hetzner) | oui | oui | oui | oui, dès 60 s | oui, un projet par zone | aucune obligation trouvée | **3e** |
| [DynDNS2](#b-dyndns2) (protocole) | non | oui | non | non | selon le service | aucune obligation trouvée | 4e |
| [deSEC](#b-desec) | oui | oui | oui | oui, minimum par domaine | oui, et même à un seul nom | facultatif | 5e |
| [IONOS](#b-ionos) | oui | oui | oui | oui | non proposé | aucune obligation trouvée | 6e |
| [Porkbun](#b-porkbun) | oui | oui | oui | oui, dès 600 s en général | oui | facultatif | 7e |
| [Infomaniak](#b-infomaniak) | oui | oui | oui | oui | non proposé | aucune obligation trouvée | 8e |
| [Hostinger](#b-hostinger) | oui | oui | oui | oui | non | aucune obligation trouvée | plus tard |
| [DigitalOcean](#b-digitalocean) | oui | oui | oui | oui | non | aucune obligation trouvée | plus tard |
| [AWS Route 53](#b-aws) | oui | oui | oui | oui | oui, et même à un nom | aucune obligation trouvée | plus tard |
| [Google Cloud DNS](#b-google) | oui | oui | oui | oui | oui | aucune obligation trouvée | plus tard |
| [Azure DNS](#b-azure) | oui | oui | oui | oui | oui | aucune obligation trouvée | plus tard |
| [Scaleway](#b-scaleway) | oui | oui | oui | oui | par projet | facultatif | plus tard |
| [DNSimple](#b-dnsimple) | oui | oui | oui | oui | oui, offre payante | aucune obligation trouvée | plus tard |
| [GoDaddy](#b-godaddy) | oui | oui | oui | oui, dès 600 s | non | aucune obligation trouvée | plus tard |
| [Linode (Akamai)](#b-linode) | oui | oui | oui | oui, valeurs fixes dès 300 s | non | aucune obligation trouvée | plus tard |
| [Bunny](#b-bunny) | oui | oui | oui | oui | non vérifié | facultatif | plus tard |
| [Name.com](#b-namecom) | oui | oui | oui | oui | non vérifié | non vérifié | plus tard |
| [Spaceship](#b-spaceship) | oui | oui | oui | oui | non vérifié | non vérifié | plus tard |
| [Vultr](#b-vultr) | oui | oui | oui | oui | non | selon les réglages | à écarter |
| [netcup](#b-netcup) | oui | oui | oui | pour toute la zone | non vérifié | non vérifié | à écarter |
| [Namecheap](#b-namecheap) | non vérifié | en renvoyant toute la zone | oui | oui, dès 60 s | non vérifié | **obligatoire, IPv4 seulement** | **à écarter** |
| [No-IP, Dynu](#b-noip) | voir le texte | oui | voir le texte | voir le texte | par nom ou par compte | aucune obligation trouvée | par DynDNS2 |
| [DuckDNS](#b-duckdns) | non | oui | non | non | non | aucune obligation trouvée | à écarter |
| [NameSilo, INWX, Dynadot](#b-autres) | non vérifié | non vérifié | non vérifié | non vérifié | non vérifié | non vérifié | à écarter |
| [RFC 2136](#b-rfc2136) (protocole) | non | oui | oui | oui | selon le serveur | selon le serveur | à écarter |

<a id="classement"></a>
## Mon classement

Le nombre d'utilisateurs est **mon estimation**, en pensant surtout à un public français et européen. Je n'ai lu aucun chiffre.

| Rang | Registrar | Facilité | Utilisateurs probables | Sécurité du jeton | Taille |
|---|---|---|---|---|---|
| 1 | **OVHcloud** | moyenne : trois clés, demandes signées | très nombreux en France | bonne : limitée aux chemins d'une zone | grande |
| 2 | **Gandi** | très simple | nombreux en France | très bonne : domaines choisis, mais expire en un an au plus | moyenne |
| 3 | **Hetzner** | très simple | nombreux chez les gens qui ont un serveur | bonne : un projet par domaine | moyenne |
| 4 | DynDNS2 | simple, mais T9 doit accepter un domaine sans lire sa zone | nombreux (No-IP, Dynu, DynHost d'OVHcloud, Infomaniak, deSEC) | bonne si l'identifiant est propre à un nom | grande |
| 5 | deSEC | simple | peu nombreux | la meilleure de la liste | moyenne |
| 6 | IONOS | très simple | nombreux en Europe | faible : la clé ouvre tout | moyenne |
| 7 | Porkbun | simple | surtout hors d'Europe | très bonne | moyenne |
| 8 | Infomaniak | simple | surtout en Suisse | moyenne : limitée au DNS, pas à un domaine | moyenne |

**Pourquoi ces trois premiers :**

1. **OVHcloud** est, à mon avis, celui que vos utilisateurs demanderont le plus. Il fait les quatre choses, et l'accès peut se limiter à une zone.
2. **Gandi** est le plus court à écrire. Une demande suffit pour changer une adresse, sans chercher de numéro d'entrée.
3. **Hetzner** ne fait pas payer ses zones DNS. C'est aussi une solution pour un domaine acheté chez un registrar à écarter, comme Namecheap : on y place seulement le DNS.

**À écarter pour l'instant :** Namecheap (adresse IP déclarée d'avance), Vultr (la clé ouvre tout le compte, et la protection proposée est le filtre par adresse IP), netcup (pas de TTL par entrée), DuckDNS (seulement des noms en `duckdns.org`), RFC 2136 (il faut écrire un client DNS), NameSilo, INWX et Dynadot (documentation trop peu lisible pour décider).

<a id="b-commun"></a>
## Ce qui doit devenir commun avant le deuxième registrar

Une bonne partie l'est déjà : le moteur, les alertes, l'historique, la liste des registrars (`enums/RegisterNormalised.java`), l'enregistrement des configurations (`service/RegisterNormalisedService.java`), et la mise à jour d'une adresse, que chaque registrar écrit à sa façon (`interfaces/ConfigurationService.java`). Ajouter un registrar ne demande donc pas de toucher au moteur.

Voici ce qui reste propre à Cloudflare :

| Quoi | Où | Ce qu'il faut faire | Taille |
|---|---|---|---|
| Lire une zone, ajouter, modifier, recharger | `service/CloudflareConfigService.java` | Garder la logique commune (comparer, enregistrer, résumer les changements) et ne laisser à chaque registrar que la lecture de sa zone | moyenne |
| Créer, recréer, changer une entrée | `service/CloudflareEntryService.java` | Même chose : contrôles et enregistrement communs, un seul appel propre au registrar | moyenne |
| Une fiche par registrar | à créer | Champs à saisir, TTL le plus court, proxy oui ou non, création possible, zone lisible ou non | moyenne |
| Assistant d'ajout | `view/ddns/CloudflareDomainWizard.java` | Ajouter une première étape « quel registrar ? » | moyenne |
| Formulaire du jeton | `view/ddns/CloudflareRegisterForm.java`, `model/CloudflareConf.java` | Dessiner les champs d'après la fiche : un jeton, ou deux ou trois clés, et une date d'expiration | moyenne |
| Liste des domaines | `view/ddns/T9DomainList.java:92`, `116`, `125-129`, `147-169` | Tout autre registrar y est affiché comme « non reconnu » : passer par la fiche | petite |
| Tableau des entrées | `view/ddns/T9DnsGrid.java:62`, `165`, `197`, `208`, `219` | Appeler le service commun | petite |
| TTL et proxy | `view/ddns/T9EntryForm.java:31` | La liste des TTL est celle de Cloudflare. Cacher le proxy et les TTL trop courts d'après la fiche | petite |
| Messages | `T9*.properties`, `service/CloudflareHttpClient.java` | Cinq textes par langue nomment Cloudflare, ainsi que des messages d'erreur : y mettre le nom du registrar | petite |
| Essais | `src/test/java/com/projectt48/T9/service/FakeCloudflare.java` | Une série d'essais communs que chaque registrar doit passer | moyenne |

**Taille totale : grande.** Six parties moyennes et quatre petites, soit environ trois jours pour une personne. C'est plus long que d'ajouter ensuite un registrar.

Quatre choses à prévoir dès cette étape :

- **Corriger [A3](#a3) avant.** Gandi, Hetzner, AWS, Google, Azure et deSEC ne connaissent pas l'entrée seule, mais le groupe « nom + type ». Écrire une adresse remplace donc **toutes** celles du nom : le défaut d'A3 y serait plus grave que chez Cloudflare.
- **Ne plus compter sur un numéro d'entrée.** Chez les mêmes, une entrée se reconnaît à son nom et à son type.
- **Prévenir avant qu'un jeton expire.** Celui de Gandi vit un an au plus. Sans alerte, T9 s'arrêterait en silence.
- **Déconseiller le filtre par adresse IP**, dans l'aide du formulaire. Il est facultatif chez [Cloudflare](https://developers.cloudflare.com/fundamentals/api/get-started/create-token/), Porkbun, Bunny, deSEC et Scaleway. S'il est activé, T9 se bloque au premier changement d'adresse.

## Les registrars, un par un

<a id="b-ovh"></a>
### OVHcloud — à faire en premier

- **Ce que l'API permet :** lire, créer et modifier les entrées (`/domain/zone/{zone}/record`), avec le TTL. Il faut ensuite un appel « refresh » pour appliquer. TTL le plus court : non vérifié.
- **À saisir :** trois clés (application, secret, consommateur). Chaque demande est signée.
- **Limité à une zone :** oui. La clé reçoit des droits par chemin d'API. J'en déduis qu'on peut n'autoriser que les chemins d'une zone ; la page n'en donne pas l'exemple.
- **Conditions :** la clé a une durée de validité, à choisir. Limite du nombre de demandes : non vérifié.
- **Adresse IP déclarée :** le guide n'en parle pas. Un client cite sur le forum d'OVHcloud un champ « restricted IP » au moment de créer la clé. Facultatif, semble-t-il : non vérifié.
- **Aussi :** DynHost, un identifiant propre à un sous-domaine, au format DynDNS2, en IPv4 et IPv6.
- **Pages lues :** [premiers pas](https://docs.ovhcloud.com/en/guides/manage-and-operate/api/first-steps), [liste des appels](https://eu.api.ovh.com/1.0/domain.json), [DynHost](https://docs.ovhcloud.com/en/guides/web-cloud/domains/dns-dynhost), [message du forum](https://community.ovhcloud.com/t/creation-dun-token-dapi-restriction-ip/30019).

<a id="b-gandi"></a>
### Gandi — à faire en deuxième

- **Ce que l'API permet :** les quatre choses, par nom et par type. TTL de 300 secondes à 30 jours.
- **À saisir :** un jeton d'accès personnel. L'ancienne clé d'API est déconseillée par Gandi.
- **Limité à une zone :** oui, « Restrict to selected products » permet de choisir les domaines, et les droits se choisissent aussi.
- **Conditions :** le jeton expire toujours, après 7, 30, 60 ou 90 jours, ou un an. 1000 demandes par minute.
- **Adresse IP déclarée :** aucune obligation trouvée.
- **Pages lues :** [LiveDNS](https://api.gandi.net/docs/livedns/), [connexion](https://api.gandi.net/docs/authentication/), [jetons](https://docs.gandi.net/en/managing_an_organization/organizations/personal_access_token.html).

<a id="b-hetzner"></a>
### Hetzner — à faire en troisième

- **Ce que l'API permet :** les quatre choses, par nom et par type. TTL dès 60 secondes. « Set records » remplace toutes les adresses du nom.
- **À saisir :** un jeton « lecture et écriture ».
- **Limité à une zone :** le jeton ouvre un projet entier. En mettant une seule zone dans un projet, on obtient le même résultat.
- **Conditions :** les zones DNS sont gratuites. 3600 demandes par heure et par projet, 500 entrées par zone. Attention : l'ancienne API `dns.hetzner.com` renvoie maintenant vers la nouvelle console, il faut viser la nouvelle.
- **Adresse IP déclarée :** aucune obligation trouvée.
- **Pages lues :** [description de l'API](https://docs.hetzner.cloud/cloud.spec.json), [jeton](https://docs.hetzner.com/cloud/api/getting-started/generating-api-token/), [zones DNS](https://docs.hetzner.com/networking/dns/overview/).

<a id="b-dyndns2"></a>
### DynDNS2 — protocole commun, quatrième

- **Ce qu'il permet :** seulement changer l'adresse d'un nom qui existe déjà. Ni lecture, ni création, ni TTL.
- **À saisir :** l'adresse du service, un identifiant, un mot de passe et les noms à suivre.
- **Intérêt :** un seul développement ouvre No-IP, Dynu, DynHost d'OVHcloud, Infomaniak et deSEC. Chacun a ses petites différences, surtout pour IPv6.
- **À respecter :** ne rien envoyer quand l'adresse n'a pas changé, et attendre 30 minutes après une réponse « 911 ». Sinon le service peut bloquer le client.
- **Pages lues :** [description de Dyn](https://help.dyn.com/perform-update.html), [réponses chez No-IP](https://www.noip.com/integrate/response).

<a id="b-desec"></a>
### deSEC

- **Ce que l'API permet :** les quatre choses. Le TTL le plus court est fixé pour chaque domaine.
- **À saisir :** un jeton.
- **Limité à une zone :** oui, et même à un nom et à un type. C'est le jeton le plus sûr de la liste.
- **Conditions :** 300 écritures par jour et par domaine, 15 par minute. Le jeton peut avoir une durée de vie. Prix : non vérifié.
- **Adresse IP déclarée :** facultatif (`allowed_subnets`).
- **Pages lues :** [jetons](https://desec.readthedocs.io/en/latest/auth/tokens.html), [entrées](https://desec.readthedocs.io/en/latest/dns/rrsets.html), [limites](https://desec.readthedocs.io/en/latest/rate-limits.html), [adresse dynamique](https://desec.readthedocs.io/en/latest/dyndns/update-api.html).

<a id="b-ionos"></a>
### IONOS

- **Ce que l'API permet :** les quatre choses, par numéro d'entrée.
- **À saisir :** une clé en deux morceaux (préfixe public et secret).
- **Limité à une zone :** les pages lues ne le proposent pas.
- **Conditions :** il faut activer l'accès à l'API sur son compte. 1200 demandes par heure. IONOS prévient qu'une modification peut désactiver les entrées d'un autre de ses services, si elles se contredisent.
- **Adresse IP déclarée :** aucune obligation trouvée.
- **Pages lues :** [API DNS](https://developer.hosting.ionos.com/docs/dns), [premiers pas](https://developer.hosting.ionos.com/docs/getstarted).

<a id="b-porkbun"></a>
### Porkbun

- **Ce que l'API permet :** les quatre choses, par numéro ou par nom et type. TTL de 600 secondes au moins, en général.
- **À saisir :** deux clés.
- **Limité à une zone :** oui, une clé peut être limitée à des domaines et à des droits.
- **Conditions :** il faut autoriser l'API pour chaque domaine, ou pour tous. Nombre exact de demandes permises : non vérifié. Porkbun accepte une écriture même si le domaine est géré ailleurs : il répond alors par un avertissement, que T9 devrait lire.
- **Adresse IP déclarée :** facultatif.
- **Pages lues :** [documentation](https://porkbun.com/api/json/v3/documentation), [DNS](https://porkbun.com/llms/dns), [adresse dynamique](https://porkbun.com/llms/guides/dynamic-dns), [premiers pas](https://porkbun.com/llms/guides/getting-started).

<a id="b-infomaniak"></a>
### Infomaniak

- **Ce que l'API permet :** les quatre choses. TTL le plus court : non vérifié. Infomaniak accepte aussi une mise à jour au format DynDNS2.
- **À saisir :** un jeton.
- **Limité à une zone :** les pages lues parlent d'une limite par produit, pas par domaine.
- **Conditions :** 60 demandes par minute. Le jeton n'expire pas par défaut, mais il est désactivé après un an sans usage.
- **Adresse IP déclarée :** aucune obligation trouvée.
- **Pages lues :** [entrées DNS](https://developer.infomaniak.com/docs/api/get/2/zones/%7Bzone%7D/records), [premiers pas](https://developer.infomaniak.com/getting-started), [jetons](https://www.infomaniak.com/en/support/faq/2582/manager-create-and-manage-authentication-tokens-for-the-infomaniak-api), [adresse dynamique](https://www.infomaniak.com/en/support/faq/2376).

<a id="b-hostinger"></a>
### Hostinger (ajouté à la liste)

- **Ce que l'API permet :** les quatre choses. On peut remplacer **une** adresse précise en gardant les autres du même nom : c'est exactement ce qui manque pour [A3](#a3).
- **À saisir :** un jeton, avec une expiration si on veut.
- **Limité à une zone :** non, le jeton a tous les droits de la personne qui l'a créé.
- **Conditions :** 90 demandes par minute.
- **Adresse IP déclarée :** aucune obligation trouvée.
- **Pages lues :** [présentation](https://docs.hostinger.com/api-reference/overview), [description de l'API](https://developers.hostinger.com/openapi/openapi.json).

<a id="b-digitalocean"></a>
### DigitalOcean

- **Ce que l'API permet :** les quatre choses, par numéro d'entrée.
- **À saisir :** un jeton, avec des droits au choix et une expiration.
- **Limité à une zone :** non. Les droits portent sur tous les domaines.
- **Conditions :** 5000 demandes par heure, 250 par minute.
- **Adresse IP déclarée :** aucune obligation trouvée.
- **Pages lues :** [entrées](https://docs.digitalocean.com/reference/api/reference/domain-records/), [jetons](https://docs.digitalocean.com/reference/api/create-personal-access-token/).

<a id="b-aws"></a>
### AWS Route 53

- **Ce que l'API permet :** les quatre choses. « UPSERT » crée ou remplace en un seul appel.
- **À saisir :** un identifiant de clé et un secret. Chaque demande est signée, les réponses sont en XML.
- **Limité à une zone :** oui, et même à des noms et des types précis.
- **Conditions :** payant, 0,50 $ par zone et par mois pour les 25 premières, plus les requêtes. Limite de demandes : non vérifié. La création du compte et des droits est difficile pour un débutant.
- **Adresse IP déclarée :** aucune obligation trouvée.
- **Pages lues :** [modifier](https://docs.aws.amazon.com/Route53/latest/APIReference/API_ChangeResourceRecordSets.html), [droits](https://docs.aws.amazon.com/Route53/latest/DeveloperGuide/specifying-conditions-route53.html), [prix](https://aws.amazon.com/route53/pricing/).

<a id="b-google"></a>
### Google Cloud DNS

- **Ce que l'API permet :** les quatre choses, par nom et type.
- **À saisir :** la clé d'un compte de service.
- **Limité à une zone :** oui, les droits peuvent se donner sur une seule zone.
- **Conditions :** payant, par zone et par mois, plus les requêtes.
- **Adresse IP déclarée :** aucune obligation trouvée.
- **Pages lues :** [entrées](https://docs.cloud.google.com/dns/docs/reference/rest/v1/resourceRecordSets), [droits par zone](https://docs.cloud.google.com/dns/docs/zones/iam-per-resource-zones).

<a id="b-azure"></a>
### Azure DNS

- **Ce que l'API permet :** les quatre choses, par nom et type.
- **À saisir :** la connexion d'une application (OAuth2). Liste exacte des champs : non vérifié.
- **Limité à une zone :** oui, avec le rôle « DNS Zone Contributor » donné sur une zone.
- **Conditions :** payant ; le montant ne s'affichait pas dans la page lue.
- **Adresse IP déclarée :** aucune obligation trouvée.
- **Pages lues :** [créer ou modifier](https://learn.microsoft.com/en-us/rest/api/dns/record-sets/create-or-update), [droits](https://learn.microsoft.com/en-us/azure/dns/dns-protect-zones-recordsets).

<a id="b-scaleway"></a>
### Scaleway

- **Ce que l'API permet :** les quatre choses. Un domaine acheté ailleurs est accepté.
- **À saisir :** une clé secrète.
- **Limité à une zone :** non, mais à un projet. Le DNS n'est pas dans la liste des produits où les droits se limitent à une seule ressource.
- **Conditions :** prix et limite de demandes non vérifiés.
- **Adresse IP déclarée :** facultatif, par une condition sur `request.ip`.
- **Pages lues :** [API](https://www.scaleway.com/en/developers/api/domains-and-dns), [conditions sur la demande](https://www.scaleway.com/en/docs/iam/policies-permissions/understanding-request-level-conditions), [produits concernés](https://www.scaleway.com/en/docs/iam/policies-permissions/supported-products-resource-level).

<a id="b-dnsimple"></a>
### DNSimple

- **Ce que l'API permet :** les quatre choses.
- **À saisir :** un jeton.
- **Limité à une zone :** oui, mais seulement avec l'offre à 19 $ par mois ou plus. Le jeton simple ouvre tout le compte.
- **Conditions :** 0,50 $ par zone et par mois, même avec l'offre gratuite. 2400 demandes par heure.
- **Adresse IP déclarée :** aucune obligation trouvée.
- **Pages lues :** [entrées](https://developer.dnsimple.com/v2/zones/records/), [jetons](https://support.dnsimple.com/articles/api-access-token/), [prix](https://dnsimple.com/pricing).

<a id="b-godaddy"></a>
### GoDaddy

- **Ce que l'API permet :** les quatre choses. TTL obligatoire, de 600 à 86 400 secondes. Une création renvoyée après une erreur peut faire un doublon.
- **À saisir :** un jeton d'accès personnel, avec des droits au choix. L'ancienne clé est en fin de vie pour les domaines.
- **Limité à une zone :** non, GoDaddy l'écrit clairement.
- **Conditions :** le compte doit avoir au moins un domaine, ou une offre qui donne cet accès. 600 demandes par fenêtre d'environ 23 minutes.
- **Adresse IP déclarée :** aucune obligation trouvée.
- **Pages lues :** [connexion et conditions](https://developer.godaddy.com/en/docs/api-users/auth), [DNS](https://developer.godaddy.com/en/docs/api-users/domains/manage/dns), [limites](https://developer.godaddy.com/en/docs/api-users/rate-limits).

<a id="b-linode"></a>
### Linode (Akamai)

- **Ce que l'API permet :** les quatre choses, par numéro d'entrée. Le TTL est arrondi à une valeur d'une liste qui commence à 300 secondes.
- **À saisir :** un jeton avec le droit « Domains ».
- **Limité à une zone :** non, tous les domaines du compte.
- **Conditions :** 200 lectures de liste et 1600 autres demandes par minute.
- **Adresse IP déclarée :** aucune obligation trouvée.
- **Pages lues :** [modifier](https://techdocs.akamai.com/linode-api/reference/put-domain-record), [limites](https://techdocs.akamai.com/linode-api/reference/rate-limits), [jetons](https://techdocs.akamai.com/cloud-computing/docs/manage-personal-access-tokens).

<a id="b-bunny"></a>
### Bunny (ajouté à la liste)

- **Ce que l'API permet :** les quatre choses.
- **À saisir :** une clé.
- **Limité à une zone :** une clé peut se limiter à des droits, des ressources et des adresses IP. Qu'une zone DNS soit une de ces ressources : non vérifié.
- **Conditions :** la clé limitée expire à une date choisie. Prix et limite de demandes : non vérifiés.
- **Adresse IP déclarée :** facultatif.
- **Pages lues :** [modifier](https://bunny.net/docs/api-reference/core/dns-zone/update-dns-record), [clés](https://bunny.net/docs/api-reference/authentication).

<a id="b-namecom"></a>
### Name.com

- **Ce que l'API permet :** les quatre choses. Une modification doit contenir l'entrée entière.
- **À saisir :** le nom d'utilisateur et un jeton.
- **Conditions :** avec la connexion en deux étapes, il faut autoriser l'API dans les réglages du compte. Limite de demandes, limite à une zone et adresse IP déclarée : non vérifié.
- **Pages lues :** [créer une entrée](https://docs.name.com/api/v1/reference/dns/create-record), [connexion](https://docs.name.com/guides/authentication).

<a id="b-spaceship"></a>
### Spaceship (ajouté à la liste)

- **Ce que l'API permet :** lire et enregistrer les entrées, avec le TTL.
- **À saisir :** une clé et un secret, avec un droit de lecture et un droit d'écriture du DNS.
- **Conditions :** limite à une zone, limite de demandes DNS et adresse IP déclarée : non vérifié.
- **Page lue :** [documentation](https://docs.spaceship.dev/).

<a id="b-vultr"></a>
### Vultr — à écarter

- **Ce que l'API permet :** les quatre choses.
- **Limité à une zone :** non. Vultr l'écrit : une clé ouvre tout le compte, donc aussi les serveurs.
- **Adresse IP déclarée :** Vultr a une liste d'adresses permises. Deux lignes, « Any IPv4 » et « Any IPv6 », ouvrent à toutes. Avec T9 il faut les garder, et donc perdre cette protection.
- **Conditions :** 30 demandes par seconde.
- **Pages lues :** [API](https://www.vultr.com/api/), [adresses permises](https://docs.vultr.com/platform/api/manage-api-access-control), [portée des clés](https://docs.vultr.com/support/platform/api/can-i-scope-api-keys-to-specific-products).

<a id="b-netcup"></a>
### netcup — à écarter pour l'instant (ajouté à la liste)

- **Ce que l'API permet :** lire, changer et créer. Le TTL se règle pour toute la zone, pas pour une entrée.
- **À saisir :** un numéro de client et une clé, puis une session à ouvrir. Limite à une zone et adresse IP déclarée : non vérifié.
- **Conditions :** ouvert à tout client qui a un domaine chez netcup, géré par ses serveurs DNS.
- **Pages lues :** [présentation](https://www.netcup.com/en/helpcenter/documentation/domain/our-api), [liste des appels](https://ccp.netcup.net/run/webservice/servers/endpoint.php).

<a id="b-namecheap"></a>
### Namecheap — à écarter

- **Adresse IP déclarée : obligatoire.** Au moins une adresse doit être déclarée, et seulement en IPv4. Après un changement d'adresse, T9 serait refusé.
- **Autre danger :** une modification doit renvoyer **toutes** les entrées du domaine. Celles qui manquent sont effacées.
- **Conditions :** 20 domaines, ou 50 $ sur le compte, ou 50 $ dépensés en deux ans.
- **Une petite porte :** son DNS dynamique marche sans adresse déclarée, avec un mot de passe par domaine. Mais en IPv4 seulement, et le mot de passe passe dans l'adresse de la page.
- **Pages lues :** [présentation](https://www.namecheap.com/support/api/intro/), [conditions](https://www.namecheap.com/support/knowledgebase/article.aspx/9739/63/api-faq/), [modifier](https://www.namecheap.com/support/api/methods/domains-dns/set-hosts/), [DNS dynamique](https://www.namecheap.com/support/knowledgebase/article.aspx/29/11/how-to-dynamically-update-the-hosts-ip-with-an-https-request/).

<a id="b-noip"></a>
### No-IP et Dynu — par DynDNS2

- **No-IP :** mise à jour seule. Une « DDNS Key » peut se limiter à un nom ou à un groupe de noms. L'offre gratuite donne un nom, à confirmer tous les 30 jours. Pages lues : [demande](https://www.noip.com/integrate/request), [clés](https://www.noip.com/ddns-keys), [offre gratuite](https://www.noip.com/free).
- **Dynu :** même protocole, IPv4 et IPv6 ensemble, avec un mot de passe à part pour les adresses. Dynu a aussi une vraie API, avec une clé qui n'expire jamais ; ce qu'elle permet sur les entrées : non vérifié. Pages lues : [protocole](https://www.dynu.com/DynamicDNS/IP-Update-Protocol), [API](https://www.dynu.com/Support/API).

<a id="b-duckdns"></a>
### DuckDNS — à écarter

Seulement pour les noms en `duckdns.org`, sans lecture ni TTL. Un seul jeton ouvre tout le compte, et il passe dans l'adresse de la page. [Page lue](https://www.duckdns.org/spec.jsp).

<a id="b-autres"></a>
### NameSilo, INWX, Dynadot — à écarter pour l'instant

- **NameSilo :** toutes les demandes passent la clé dans l'adresse de la page, où elle peut rester dans des journaux. La liste des appels DNS ne s'affichait pas. [Page lue](https://www.namesilo.com/api-reference).
- **INWX :** une API existe, avec un système d'essai gratuit. Le détail n'a pas pu être lu. [Page lue](https://www.inwx.com/en/offer/api).
- **Dynadot :** la page a refusé la lecture. Rien de vérifié.

<a id="b-rfc2136"></a>
### RFC 2136 — à écarter pour l'instant

Le protocole des serveurs DNS que l'on gère soi-même. Il sait créer, changer et régler le TTL, avec une clé partagée (TSIG). Mais il ne parle pas en HTTP : T9 devrait fabriquer des messages DNS, ce qui demande une bibliothèque de plus. Lire la zone passe par un autre mécanisme. Peu d'utilisateurs, beaucoup de travail. Pages lues : [RFC 2136](https://www.rfc-editor.org/rfc/rfc2136.txt), [RFC 8945](https://www.rfc-editor.org/rfc/rfc8945.txt).

## L'ordre que je propose

1. Le **lot 1** de la partie A, avec [A3](#a3) : sans lui, un nouveau registrar aurait le même défaut, en plus grave.
2. [La partie commune](#b-commun), sans changer ce que voit l'utilisateur de Cloudflare.
3. **OVHcloud**, puis **Gandi**, puis **Hetzner**.
4. Ensuite DynDNS2, si des utilisateurs de No-IP ou de Dynu le demandent.

Avant chaque registrar, il faudra un vrai compte et un domaine de test, que vous seul pouvez ouvrir.
