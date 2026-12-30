# T9

T9 est un service de **DNS dynamique**. Il surveille l'adresse IP publique de votre machine et met à
jour les entrées DNS de vos domaines **Cloudflare** quand elle change. Une entrée DNS est la ligne qui
dit à quelle adresse mène un nom, comme `vpn.example.com`.

![Icône de T9](src/main/webapp/icons/t9-80.png)

C'est une application Java avec une interface web. Elle embarque son serveur web (Tomcat) et sa base de
données (H2, chiffrée). Les comptes sont gérés par la bibliothèque T10.

## Ce que ça couvre

| | |
|---|---|
| **DNS** | enregistrements A (IPv4) et AAAA (IPv6) chez Cloudflare : mise à jour, création, recréation, TTL et proxy |
| **Adresse publique** | plusieurs services interrogés, avec relais si l'un ne répond pas ; détecteur de changement de réseau |
| **Plusieurs comptes** | chaque titulaire a son jeton, ses domaines, ses entrées et ses réglages |
| **Comptes et connexion** | fournis par T10 : mot de passe, double authentification, clés de secours, passkeys, OIDC |
| **Console** | vue d'ensemble, moteur, réseau, base, sauvegardes chiffrées, réglages avec historique |
| **Suivi** | alertes par webhook, historique des adresses et des entrées, journal d'audit, journaux |
| **Service** | Windows (avec WinSW) et Linux (systemd), avec redémarrage depuis la console |
| **Langues** | français et anglais |

## Démarrage rapide

Il faut un JDK 27 ou plus récent (voir les prérequis).

```powershell
.\mvnw.cmd -Pproduction package
```

```powershell
.\mvnw.cmd -Pproduction dependency:copy-dependencies "-DoutputDirectory=target/lib" "-DincludeScope=compile"
```

```powershell
java -cp "target/T9.jar;target/lib/*" com.projectt48.T9.server.Main
```

Sous Linux, utilisez `./mvnw` et séparez le classpath (la liste des jars) par `:` au lieu de `;`.

Ouvrez ensuite <http://localhost:5080>. Au premier démarrage, T9 crée un compte administrateur : son
adresse s'affiche sur la console, et son mot de passe est écrit dans un fichier. Voir
[Installation](docs/01-INSTALLATION.md#premier-démarrage-et-premier-compte).

Par défaut, T9 ne répond **qu'à la machine où il tourne**, et l'inscription de nouveaux comptes est
**ouverte**. Avant de l'ouvrir au réseau, lisez [Sécurité](docs/03-SECURITE.md).

## Documentation

| Document | Pour qui |
|---|---|
| [Menu](docs/00-MENU.md) | savoir par où commencer, et quoi faire en cas d'urgence |
| [Installation](docs/01-INSTALLATION.md) | installer, lancer, mettre à jour, désinstaller |
| [Configuration](docs/02-CONFIGURATION.md) | tous les réglages |
| [Sécurité](docs/03-SECURITE.md) | ce qui protège quoi, et ce qui n'est pas protégé |
| [Exploitation](docs/04-EXPLOITATION.md) | données, sauvegardes, alertes, diagnostic |
| [Écrans](docs/05-ECRANS.md) | chaque page, et comment ajouter un domaine |
| [Architecture](docs/ARCHITECTURE.md) | contribuer au code |

## Prérequis

- **Java 27** ou plus récent : le code est compilé pour cette version.
- **Maven** : le script `mvnw` fourni le télécharge.
- **Les bibliothèques `com.projectt48`** (T10, T10-vaadin, vaadinUi, logFacility, globalModel,
  globalEncrypt). `pom.xml` ne déclare aucun dépôt pour les télécharger : elles doivent être dans votre
  dépôt Maven local, ou dans un dépôt que vos réglages Maven déclarent.
- Un **domaine géré par Cloudflare**, et un jeton d'API limité à sa zone.
- Un accès sortant vers `api.cloudflare.com` et vers les services d'adresse IP publique
  (ipify, icanhazip, ifconfig.me, ident.me).

## Construire

| But | Commande |
|---|---|
| lancer les tests | `.\mvnw.cmd test` |
| construire le jar de production | `.\mvnw.cmd -Pproduction package` |

Le profil `production` est nécessaire : l'application tourne en mode production, et le profil par défaut
(`development`) ne prépare pas l'interface pour ce mode. Voir
[Architecture](docs/ARCHITECTURE.md#construire-et-tester).
