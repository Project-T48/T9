# Documentation T9

T9 est un service de DNS dynamique : il surveille l'adresse IP publique de la machine et met à jour les
entrées DNS de vos domaines Cloudflare quand elle change.

Écrite à partir de la version 1.7.14.

---

## Les documents

| Document | Répond à |
|---|---|
| [Installation](01-INSTALLATION.md) | Comment installer, lancer, mettre à jour, désinstaller ? Pourquoi T9 ne démarre-t-il pas ? |
| [Configuration](02-CONFIGURATION.md) | Quels réglages existent ? Quelle valeur par défaut ? Quand s'appliquent-ils ? |
| [Sécurité](03-SECURITE.md) | Qu'est-ce qui protège quoi ? Qu'est-ce qui n'est **pas** couvert ? |
| [Exploitation](04-EXPLOITATION.md) | Où sont les données ? Comment sauvegarder, restaurer, changer de machine ? |
| [Écrans](05-ECRANS.md) | À quoi sert chaque page ? Comment ajouter un domaine ? |
| [Architecture](ARCHITECTURE.md) | Comment ça marche à l'intérieur ? |

---

## Par où commencer

| Vous êtes… | Lisez |
|---|---|
| titulaire d'un domaine | Écrans : [Ajouter un domaine](05-ECRANS.md#ajouter-un-domaine), puis [L'espace « Mes domaines »](05-ECRANS.md#lespace--mes-domaines-) |
| administrateur d'une installation | Installation, puis Configuration, puis Exploitation |
| responsable d'un audit | Sécurité, en particulier [Ce qui n'est pas couvert](03-SECURITE.md#ce-qui-nest-pas-couvert) |
| contributeur au code | Architecture |

---

## En cas d'urgence

| Situation | Faites |
|---|---|
| un jeton Cloudflare a fuité | supprimez-le **chez Cloudflare**, créez-en un autre, puis « Changer le jeton » |
| un compte est compromis | bloquez-le dans T10 et « Désactiver » dans « Utilisateurs du service » |
| les mises à jour DNS doivent cesser tout de suite | « Arrêter » dans « Moteur DDNS », ou arrêtez T9 |
| plus personne ne doit se connecter (faille connue) | redémarrez avec `-Dt10.disabled="motif"` — les mises à jour DNS continuent |
| la console est inaccessible à cause d'un réglage | relancez avec le port et l'adresse en arguments : `… Main 5080 127.0.0.1` |
| T9 ne démarre plus | [Installation](01-INSTALLATION.md#t9-ne-démarre-pas) |

Détails dans [Sécurité](03-SECURITE.md#en-cas-dincident).

---

## Suite

- [Installation](01-INSTALLATION.md)
- [Sécurité](03-SECURITE.md)
