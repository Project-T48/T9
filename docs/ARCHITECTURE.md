# Architecture

Comment T9 fonctionne à l'intérieur, pour contribuer au code.

---

## En bref

Application Java (paquet racine `com.projectt48.T9`), interface Vaadin Flow (interface web écrite en Java),
serveur Tomcat embarqué, base H2 chiffrée, comptes fournis par la bibliothèque T10. Le résultat de la
construction est un jar, `T9.jar`, accompagné de ses bibliothèques et du dossier `src/main/webapp`.

---

## Les paquets

| Paquet | Contenu |
|---|---|
| `server` | lancement : `Main`, `StartedEmbed`, `TomcatServer`, `ServerNetwork` |
| `context` | démarrage et arrêt de l'application web, accroches sur T10, langue |
| `realm` | le realm T9 déclaré à T10 (un realm est un espace de comptes) |
| `service` | le moteur DDNS, Cloudflare, alertes, sauvegardes, service système |
| `db` | les accès à la base H2 |
| `model`, `records`, `enums` | les données |
| `interfaces` | contrats, dont ceux d'un registrar |
| `configstore` | réglages versionnés, audit, instantanés, lanceur, redémarrage |
| `projectfiles` | écriture des fichiers et droits d'accès |
| `functions` | petites fonctions : adresses IP, noms DNS, identifiants, version |
| `security` | les en-têtes web |
| `view` | les écrans : `HomeView`, `view.admin` (console), `view.holder` (titulaire), `view.ddns`, `view.panel` (socle des deux), `view.registration` |

---

## Le démarrage

```
Main                    lanceur (ProcessSupervisor)
 └─ processus fils : StartedEmbed
     ├─ T9ConfigStore.boot()      reprend les fichiers modifiés, applique les valeurs en attente
     └─ TomcatServer
         ├─ lit adresse et port, ouvre Tomcat
         └─ StartupListener
             ├─ AccountBootstrap  enregistre le realm et les accroches T10
             ├─ moteur DDNS       si « Moteur DDNS au démarrage »
             ├─ détecteur réseau  si « Démarrer le détecteur avec T9 »
             └─ BackupScheduler
```

Le lanceur relance le fils : tout de suite sur le code de sortie 75 (redémarrage demandé), après une
attente qui double à chaque panne sinon. Un code 0 l'arrête. À la cinquième panne en dix minutes, il
abandonne.

Si l'application web ne démarre pas, `TomcatServer` sort avec le code 1 et donne la raison.

À l'arrêt, `StartupListener` arrête la planification, le détecteur, puis le moteur (qui laisse finir la
mise à jour en cours), puis la console H2.

`AccountBootstrap` branche trois événements de T10 : connexion réussie (inscrit ou prolonge le compte dans
le service), effacement d'un compte (efface ses données dans T9), export des données.

---

## Le cycle d'une mise à jour DNS

`UpdateService` porte le moteur. Chaque compte actif a son compte à rebours (`UserClock`), décompté chaque
seconde.

1. Quelques secondes avant l'échéance, le moteur passe « En préparation ».
2. À l'échéance, un cycle traite les comptes dus, **l'un après l'autre**.
3. Pour chaque domaine, `CloudflareZone` lit la zone une fois. Après une première panne de communication,
   elle n'appelle plus Cloudflare pour ce domaine.
4. `PublicAddresses` cherche l'adresse IPv4 ou IPv6 une seule fois, seulement si une entrée en a besoin.
   `ServiceUtil` interroge les services dans l'ordre et refuse toute réponse qui n'est pas une adresse
   publique de la bonne famille.
5. `InstantUpdate.syncEntry` met à jour chaque entrée suivie, note le résultat, et prévient l'historique
   et les alertes.

Règles à connaître :

- quand un nom a plusieurs adresses du même type, une seule est à cette machine : la seule qui
  correspond à l'adresse actuelle ou à une adresse passée. Sinon rien n'est changé ;
- `EngineWork` garantit **un seul travail à la fois par domaine** (cycle, mise à jour demandée, écriture
  depuis l'écran). La restauration, l'effacement d'un compte et l'arrêt attendent les travaux en cours ;
- une panne passagère (408, 429, 5xx, réseau) rapproche l'essai suivant ;
- les écrans suivent le moteur par `UpdateServiceListener`.

Les gestes d'écran (créer, recréer, régler une entrée) passent par `CloudflareEntryService` ; la lecture et
l'enregistrement d'une zone par `CloudflareConfigService` et `RegisterNormalisedService` ; les appels HTTP
par `CloudflareHttpClient`.

---

## La base

`DbParam` ouvre la base H2 chiffrée `DB/globalBase` ; `DbCredentialFile` fournit ses identifiants.

| Table | Contenu |
|---|---|
| `userService` | état et échéance de chaque compte |
| `appSettings` | préférences DDNS |
| `registerConfigurations` | les configurations de chaque compte, par registrar |
| `providerConfigurations` | la configuration d'un registrar, jeton compris, en JSON |
| `dnsPrimaryDomains` | les domaines |
| `dnsConfigurations` | les entrées et leur état |
| `publicAddresses`, `dnsHistory` | l'historique, un an |
| `alertSetting` | l'adresse du webhook |

Chaque classe de `db` crée sa table et ajoute ses colonnes à la première utilisation : il n'y a pas d'outil
de migration pour cette base. **Une nouvelle table qui porte `idUser` s'ajoute aux deux listes de
`AccountDataBase`** (effacement et export). Les bases des comptes sont gérées par T10.

---

## La configuration

`T9ConfigStore` déclare les sections (`ConfigSection`) avec leur type (un `record`), leurs valeurs par
défaut, leur validation et leur mode : `HOT` (tout de suite) ou `RESTART` (au prochain démarrage).
`ConfigStore` garde la valeur active, la valeur en attente et les révisions ; `BootPromoter` applique les
valeurs en attente au démarrage.

Une nouvelle section : un `record` dans `records`, sa déclaration et son `register` dans `T9ConfigStore`,
un écouteur `onActivate` si quelque chose qui tourne doit la reprendre, son nom `Name_<section>` dans les
fichiers de traduction, et son mot dans `T9Names.WORDS`. La lecture d'une section n'écrit rien.

Une adresse secrète ne va pas dans la configuration : les instantanés sont en clair. Elle va dans la base,
comme le webhook.

---

## Les fils d'exécution

| Fil | Rôle |
|---|---|
| `DDNS-Clock-Core` | horloge du moteur et cycles |
| `dns-first-run-…`, `dns-on-demand-…` (virtuels) | mises à jour d'un seul domaine |
| `network-change-detector` | relevé des interfaces |
| `scheduled-backup` | vérifie chaque minute s'il faut sauvegarder |
| `alert`, `alert-test` (virtuels) | envois du webhook |
| `public-ip-lookup` (virtuel) | recherche d'adresse pour un écran |
| `restart-coordinator` | arrête les services puis sort avec le code 75 |

Un écran se met à jour depuis un autre fil avec `ui.access(...)`, et se désabonne dans `onDetach`.

---

## Les droits sur les fichiers

Tout fichier passe par `projectfiles`. `ProjectRoot` dit où (`T9_DATA_DIR` ou le dossier du système),
`CommonDir` liste les sous-dossiers, `AccessRights` pose les droits, `ProjectFiles.secrets()` refuse un
secret que d'autres peuvent lire. Les écritures remplacent le fichier en entier et les programmes écrivent
chacun leur tour.

Ce paquet est commun à plusieurs projets : seule la classe `ThisProject` est propre à T9.

---

## Les écrans

`AppPanelBase` construit les deux espaces à partir d'une liste d'onglets : `T9Page` pour la console,
`T9HolderPage` pour le titulaire. Une page reçoit un `PanelContext` (textes, réglages, audit). Une nouvelle
page : une constante dans l'un de ces `enum`, avec son adresse, son titre, son icône et sa fabrique.

L'accès est déclaré sur la classe de la route : `@AccountRealm`, et `@RequiredPermission` pour la console.
Un écran du titulaire ne prend jamais l'identifiant du compte dans l'adresse.

Les textes sont dans `T9.properties`, `T9_fr.properties` et `T9_en.properties`. Toute nouvelle clé va dans
les trois.

---

## Ajouter un registraire

Seul Cloudflare existe. Pour en ajouter un :

1. écrire son modèle de configuration dans `model` (comme `CloudflareConf`) ;
2. écrire son service, qui implémente `ConfigurationService` : modèle, identifiant du registrar, clé
   d'unicité, et `openZone` ;
3. implémenter `OpenZone.update(entry)` pour cette zone ;
4. ajouter une constante à `RegisterNormalised`, avec un identifiant unique et `createServiceInstance()`.

Le moteur n'a pas à changer. **Les écrans, si** : `T9DomainList` n'ajoute et ne modifie que Cloudflare, et
la création, la recréation et les réglages d'entrée (`CloudflareEntryService`, `T9DnsGrid`) sont écrits pour
Cloudflare. L'export d'un compte ne montre que `zoneId` et `idRegister` d'une configuration : le reste est
tenu pour secret.

---

## Construire et tester

```powershell
.\mvnw.cmd test
```

```powershell
.\mvnw.cmd -Pproduction package
```

| | |
|---|---|
| Java | `maven.compiler.release` : 27 |
| Profil `development` (par défaut) | ajoute les outils de développement de Vaadin |
| Profil `production` | les exclut et prépare l'interface |
| Tests | JUnit, dans `src/test` ; `FakeCloudflare` remplace Cloudflare |

En développement, lancez `StartedEmbed` depuis le dossier du projet : Tomcat sert `src/main/webapp`. Sans
lanceur, le redémarrage depuis la console n'est pas proposé.

Sous Windows, les tests écrivent les données sous `target/program-data` (réglé dans `pom.xml`). Ce réglage
passe par la variable `ProgramData`, que Linux n'utilise pas.

---

## Points à respecter

- Pas d'appel réseau dans le fil d'un écran quand il peut durer.
- Un message de journal nomme T9 (`LogAPI.infoFor(LogChannel.APPLICATION, …)`) : sans nom, il irait dans les
  journaux de l'application qu'une bibliothèque aurait déclarée. `LogFolderTest` le vérifie.
- Une lecture ne crée rien : ni réglage, ni révision.
- Une base muette ne doit ni arrêter le moteur, ni passer pour une liste vide.
- Un secret n'apparaît ni dans un journal, ni dans un message d'erreur, ni dans un instantané.
- Tout geste d'exploitation est inscrit à l'audit.
- Chaque correction de comportement se teste dans `src/test`.

---

## Suite

- [Sécurité](03-SECURITE.md) — les protections à ne pas casser
- [Configuration](02-CONFIGURATION.md) — les réglages
