# Écrans

Chaque page de T9 : à quoi elle sert, ce qu'on peut y faire, qui y a accès.

---

## Vue d'ensemble

| Espace | Adresse | Qui |
|---|---|---|
| Accueil | `/` ou `/home` | tout le monde |
| « Mes domaines » (titulaire) | `/mes-domaines` | un compte connecté |
| « Console » (exploitant) | `/t9Dev` | rôle « Exploitant » ([Sécurité](03-SECURITE.md#accès-aux-pages)) |
| « Versions et bibliothèques » | `/dependencies` | tout le monde |

Un **titulaire** est la personne qui confie ses domaines à T9. L'en-tête porte les liens « Accueil »,
« Mes domaines », « Console » et le menu des comptes. L'accueil propose « Se connecter », « Ouvrir la
console » ou « Voir mes domaines » selon qui vous êtes.

---

## Ajouter un domaine

Depuis « Mes domaines », ou depuis la console pour le compte d'un autre.

### Avant : le jeton Cloudflare

1. Chez Cloudflare, ouvrez le domaine et copiez l'**identifiant de la zone** (page « Vue d'ensemble »,
   rubrique API). La zone est le domaine tel que Cloudflare le gère.
2. Créez un **jeton d'API** limité à cette zone, avec les permissions *Zone › Zone › Lecture* et
   *Zone › DNS › Modification*.

### Dans T9

1. Cliquez « Ajouter un domaine chez Cloudflare ».
2. **Identifiants** : saisissez l'« Identifiant de la zone » et le « Jeton d'API », puis « Lire la zone ».
   Rien n'est encore enregistré.
3. **Entrées DNS** : cochez les entrées que T9 doit tenir à jour. Celles qui mènent déjà à une adresse que
   cette machine a eue sont cochées d'avance. Un nom qui a plusieurs adresses ne l'est pas. Laissez
   décochées celles qui mènent à un autre serveur : T9 remplacerait leur adresse. Si un nom a les deux
   types d'adresse, choisissez « Adresses suivies ». Puis « Continuer ».
4. **Résumé** : vérifiez, puis « Ajouter le domaine ».

Seuls les enregistrements A et AAAA des types choisis dans vos préférences sont proposés. Une zone déjà
enregistrée sur le même compte est refusée.

La première mise à jour a lieu au prochain cycle, ou dès l'ajout si l'exploitant a activé « Première mise à
jour sans attendre » pour le compte.

## Créer une entrée

Dans les entrées d'un domaine, « Créer une entrée » :

1. « Nom » : le début du nom (`vpn` pour `vpn.example.com`). Vide ou `@` : le domaine lui-même. `*` : tous
   les noms sans entrée propre.
2. « Adresses suivies » : IPv4, IPv6 ou les deux.
3. « Proxy Cloudflare » et « Durée de vie (TTL) ».
4. « Créer une entrée ».

T9 crée les enregistrements chez Cloudflare avec votre adresse publique actuelle, puis les suit. Un nom qui
a déjà un enregistrement A, AAAA ou CNAME est refusé.

---

## L'espace « Mes domaines »

En haut, le bouton « Mon compte » ouvre la page de compte de T10.

### Domaines — `/mes-domaines`

Deux cartes : « Mises à jour DNS » (dernière réussite, prochaine mise à jour, entrées suivies, fin du
service) et « Adresse publique » (IPv4, IPv6, « Vérifier de nouveau »). Puis la liste des domaines.

| Bouton | Effet |
|---|---|
| « Ajouter un domaine chez Cloudflare » | voir plus haut |
| « Entrées DNS » | ouvre les entrées du domaine |
| « Changer le jeton » | vérifie le nouveau jeton, puis relit la zone ; un champ vide garde l'ancien |
| « Supprimer » | retire le domaine, son jeton et ses entrées de T9 (saisir `SUPPRIMER`). Rien ne change chez Cloudflare |

### Entrées DNS — `/mes-domaines/entrees-dns`

Choisissez un « Domaine ». La liste montre, par entrée : la case de suivi, le nom, l'« État », les
« Adresses suivies », les enregistrements et la « Dernière réussite ». La ligne se déplie (dates, dernière
erreur, TTL, proxy).

| Bouton ou geste | Effet |
|---|---|
| case d'une ligne, ou de l'en-tête | suivre ou ne plus suivre |
| « Mettre ce domaine à jour » | mise à jour immédiate de ce domaine |
| « Créer une entrée » | voir plus haut |
| « Recharger la zone » | relit la zone : ajoute les nouvelles entrées sans les suivre, retire les disparues, garde vos choix |
| « TTL et proxy » | règle tous les enregistrements A et AAAA du nom |
| « Recréer » | remet chez Cloudflare les enregistrements d'une entrée disparue |
| « Retirer » | retire l'entrée de T9 ; rien ne change chez Cloudflare |

| État | Sens |
|---|---|
| « À jour » | la dernière mise à jour a réussi |
| « À traiter » | en cours de traitement |
| « En erreur » | échec ; la raison est dans la ligne dépliée |
| « Non suivie » | T9 n'y touche pas |
| « Absente de la zone » | le nom ou l'adresse suivie n'est plus chez Cloudflare |

### Historique — `/mes-domaines/historique`

Ce qui est arrivé à vos entrées : une adresse posée, une panne qui commence ou qui finit, l'arrêt du
compte. Les 500 derniers changements.

### Préférences DDNS — `/mes-domaines/preferences`

Vos adresses publiques actuelles et les réglages du compte. Voir
[Configuration](02-CONFIGURATION.md#préférences-ddns-dun-compte).

---

## La console `/t9Dev`

Des onglets à gauche, des sous-onglets en haut de certaines pages. Un bandeau signale les changements en
attente et les fichiers de configuration abîmés. Le bouton « Centre des comptes (T10) » mène à
`/devCenter`.

### Vue d'ensemble — `/t9Dev`

Cartes : « Mises à jour DNS », « Entrées DNS » (suivies, non suivies, les cinq premiers échecs),
« Adresse publique », « Ce qui vous attend » (changements en attente, comptes bientôt expirés, détecteur
arrêté, sauvegarde absente ou en échec, alerte perdue) et « Serveur ».

### Domaines

| Page | Adresse | Ce qu'on y fait |
|---|---|---|
| « Registrars » | `/t9Dev/domaines` | les domaines d'un « Utilisateur » : ajouter, changer le jeton, supprimer |
| « Entrées DNS » | `/t9Dev/domaines/entrees-dns` | les entrées d'un utilisateur |
| « Historique » | `/t9Dev/domaines/historique` | adresses publiques successives, et changements de tous les comptes |

Un **registrar** est ici le fournisseur qui gère la zone ; Cloudflare est le seul.

### Comptes

| Page | Adresse | Ce qu'on y fait |
|---|---|---|
| « Utilisateurs du service » | `/t9Dev/comptes` | voir l'état et l'échéance de chaque compte, « Activer » ou « Désactiver » |
| « Préférences DDNS » | `/t9Dev/comptes/preferences` | les préférences d'un utilisateur |

Un compte devient utilisateur du service à sa première connexion. États : « Actif », « Désactivé
manuellement » (une connexion ne le réactive pas), « Expiré » (une connexion le réactive). Un utilisateur
« Inconnu de T10 » peut être effacé avec « Effacer » (saisir `SUPPRIMER`).

Effacer un compte dans T10 efface aussi ses données dans T9.

### Moteur DDNS — `/t9Dev/moteur`

Le **moteur** est la partie de T9 qui lance les mises à jour. Boutons « Démarrer », « Arrêter »,
« Mettre à jour maintenant ». Un tableau donne la prochaine mise à jour et la fréquence de chaque compte.
En bas, les deux seuils ([Configuration](02-CONFIGURATION.md#le-moteur-ddns)).

### Réseau — `/t9Dev/reseau`

« Démarrer le détecteur », « Arrêter le détecteur », « Redémarrer le détecteur », ses réglages, et ceux des
services d'adresse IP.

### Base de données

| Page | Adresse | Ce qu'on y fait |
|---|---|---|
| « Console H2 » | `/t9Dev/base-de-donnees` | « Ouvrir la console », « Fermer la console », « Identifiants de connexion » (saisir `AFFICHER`) |
| « Sauvegardes » | `/t9Dev/base-de-donnees/sauvegardes` | [Exploitation](04-EXPLOITATION.md#sauvegarder) |

### Configuration

| Page | Adresse | Ce qu'on y fait |
|---|---|---|
| « Serveur » | `/t9Dev/configuration` | adresse, port, serveur HTTPS, service système |
| « Changements en attente » | `/t9Dev/configuration/en-attente` | comparer, « Retirer », « Redémarrer maintenant » |
| « Historique des révisions » | `/t9Dev/configuration/historique` | voir et rétablir une révision |
| « Instantanés » | `/t9Dev/configuration/instantanes` | exporter, importer, restaurer |

### Suivi

| Page | Adresse | Ce qu'on y fait |
|---|---|---|
| « Système » | `/t9Dev/suivi` | version de Java, mémoire, dossiers, « Redémarrer » |
| « Alertes » | `/t9Dev/suivi/alertes` | [Exploitation](04-EXPLOITATION.md#alertes) |
| « Journal d'audit » | `/t9Dev/suivi/audit` | qui a fait quoi |
| « Journaux » | `/t9Dev/suivi/journaux` | les messages du programme |

Les anciennes adresses `/register` et `/setting` renvoient vers « Registrars » et « Préférences DDNS ».

---

## Les pages de compte (T10)

| Adresse | À quoi elle sert |
|---|---|
| `/login` | se connecter ou créer un compte |
| `/resumeAccount` | « Mon compte » : sécurité, langue, affichage, export et effacement |
| `/adminCenter` | les utilisateurs et les réglages de sécurité |
| `/devCenter` | la configuration du realm et les bases des comptes |

Quand vous demandez l'export de vos données, T9 propose en plus « Télécharger mes données T9 » : service,
réglages, domaines, entrées et historique, sans les jetons.

---

## Suite

- [Configuration](02-CONFIGURATION.md) — tous les réglages
- [Exploitation](04-EXPLOITATION.md) — diagnostic
