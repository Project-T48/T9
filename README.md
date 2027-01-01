# T9

**Votre adresse IP change, vos domaines suivent.**

T9 est un service de DNS dynamique pour les domaines **Cloudflare**. Il surveille l'adresse IP publique de
votre machine et met à jour vos entrées DNS quand elle change. Vous le réglez depuis une interface web.

![La console de T9](captures/05-console.png)

## Ce que T9 sait faire

- **Suivre vos entrées DNS** en IPv4 et IPv6, avec le TTL et le proxy Cloudflare.
- **Gérer plusieurs comptes**, chacun avec ses domaines et son jeton.
- **Protéger la connexion** : double authentification, passkeys, clés de secours, OIDC.
- **Prévenir** par webhook quand une mise à jour échoue.
- **Sauvegarder** sa base chiffrée, à la demande ou chaque jour.
- **Tourner en service** sous Windows et Linux.
- **Parler français et anglais**, en thème clair ou sombre.

## Aperçu

| Mes domaines | Entrées DNS |
|---|---|
| ![Mes domaines](captures/02-mes-domaines.png) | ![Entrées DNS](captures/03-entrees-dns.png) |

| Ajouter un domaine | Historique |
|---|---|
| ![Ajouter un domaine](captures/04-ajouter-un-domaine.png) | ![Historique](captures/06-historique.png) |

| Thème sombre | Sur téléphone |
|---|---|
| ![Thème sombre](captures/10-console-sombre.png) | <img src="captures/12-telephone.png" alt="T9 sur un téléphone" width="260"> |

[Voir toutes les captures](captures/README.md)

## Démarrer

Il vous faut :

- **Java 27** ou plus récent ;
- les bibliothèques **`com.projectt48`** dans votre dépôt Maven local : `pom.xml` ne dit pas où les télécharger ;
- un domaine chez **Cloudflare** et un jeton d'API limité à ce domaine.

Sous Windows :

```powershell
.\mvnw.cmd -Pproduction package
```

```powershell
.\mvnw.cmd -Pproduction dependency:copy-dependencies "-DoutputDirectory=target/lib" "-DincludeScope=compile"
```

```powershell
java -cp "target/T9.jar;target/lib/*" com.projectt48.T9.server.Main
```

Sous Linux, utilisez `./mvnw` et remplacez `;` par `:` dans la dernière commande.

Ouvrez ensuite <http://localhost:5080>. Au premier démarrage, T9 crée un
[compte administrateur](docs/01-INSTALLATION.md#premier-démarrage-et-premier-compte).

> **Avant d'ouvrir T9 au réseau**, lisez [Sécurité](docs/03-SECURITE.md). Au départ, T9 ne répond qu'à la
> machine où il tourne, mais l'inscription de nouveaux comptes est ouverte.

## Documentation

- [Menu](docs/00-MENU.md) : par où commencer
- [Installation](docs/01-INSTALLATION.md)
- [Configuration](docs/02-CONFIGURATION.md)
- [Sécurité](docs/03-SECURITE.md)
- [Exploitation](docs/04-EXPLOITATION.md) : sauvegardes, alertes, dépannage
- [Écrans](docs/05-ECRANS.md)
- [Architecture](docs/ARCHITECTURE.md) : pour contribuer au code
