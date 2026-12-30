# Sécurité

Ce que T9 protège, comment, et — plus important — ce qu'il ne protège pas.

---

## Ce qui est à protéger

| Secret | Ce qu'il permet | Où il est |
|---|---|---|
| jeton d'API Cloudflare | modifier les DNS d'une zone | base H2 chiffrée |
| identifiants de la base | ouvrir la base, donc lire les jetons | fichier du dossier `H2-file` |
| adresse du webhook d'alerte | écrire dans votre service de messages | base H2 chiffrée |
| mot de passe du premier compte | administrer toute l'installation | fichier de T10, **en clair** |
| données des comptes | se faire passer pour quelqu'un | bases de T10 |

---

## Par défaut

| | |
|---|---|
| Qui peut joindre T9 | la machine elle-même (`127.0.0.1`) |
| Chiffrement réseau | aucun : T9 parle HTTP |
| Inscription | **ouverte** à toute personne qui atteint T9 |
| Console H2 | fermée |
| Sauvegarde automatique | arrêtée |

Avant d'ouvrir T9 au réseau : placez un serveur HTTPS devant
([Installation](01-INSTALLATION.md#https--un-serveur-placé-devant)), et décidez si l'inscription doit
rester ouverte.

---

## Accès aux pages

| Page | Qui |
|---|---|
| `/` (ou `/home`) | tout le monde |
| `/dependencies` | tout le monde |
| `/login` (T10) | tout le monde |
| `/mes-domaines` et ses pages | un compte connecté |
| `/t9Dev` et ses pages | un compte avec la permission `t10.installation.structure` |
| `/adminCenter`, `/devCenter` (T10) | selon les permissions de T10 |

Une **permission** est un droit précis ; un **rôle** regroupe des permissions. La permission de la console
est donnée par le rôle « Exploitant » de T10. Le lien « Console » n'est pas montré à un compte connecté qui
ne l'a pas, mais c'est le contrôle de la page, et non le lien, qui protège.

**Un exploitant voit tout** : les comptes, leurs domaines et leurs entrées. Il peut en ajouter et en
retirer pour eux. Il peut aussi afficher les identifiants de la base, donc lire les jetons. Ne donnez ce
rôle qu'à des personnes de confiance.

---

## Les comptes

Connexion, inscription, second facteur, clés de secours, passkeys et blocages sont fournis par T10. Ce
qu'un utilisateur de T9 en voit :

| | |
|---|---|
| inscription | depuis la page de connexion ; la double authentification y est proposée, cochée d'avance, et peut être refusée |
| connexion | adresse et mot de passe, puis le code du second facteur s'il y en a un ; ou une passkey |
| clés de secours | remises à la première connexion |
| « Mon compte » | mot de passe, second facteur, passkeys, connexions ouvertes, export et effacement |

Les règles de mot de passe par défaut de T10 s'appliquent : 14 caractères au moins, une majuscule, une
minuscule, un chiffre et un caractère spécial.

**Fermer l'inscription** : `/devCenter`, onglet « Configuration globale du domaine », décochez « Création de compte autorisée ».
La même page permet « Inscriptions validées par un administrateur ».

---

## La séparation entre titulaires

Chaque titulaire a ses propres configurations, jetons, entrées, réglages et historique.

- Les pages de `/mes-domaines` prennent l'identifiant du compte dans la session, jamais dans l'adresse de
  la page.
- L'adresse de la page peut choisir un domaine (`?domaine=…`), mais seulement parmi ceux du compte.
- Les écritures chez Cloudflare cherchent la configuration avec l'identifiant du compte.
- Un compte qui n'est pas actif dans le service ne peut ni créer ni régler une entrée.

C'est une séparation faite par le programme : tous les comptes partagent la même base.

---

## Les jetons Cloudflare

Créez un jeton **limité à une zone**, avec les permissions *Zone › Zone › Lecture* et
*Zone › DNS › Modification*. S'il fuit, seule cette zone est touchée. N'utilisez pas la clé globale de
votre compte.

- Le jeton n'est envoyé qu'à `api.cloudflare.com`, en HTTPS.
- Il est gardé dans la base chiffrée.
- Il n'est pas renvoyé au navigateur : au changement, le champ est vide.
- L'export des données d'un compte ne le contient pas.

Au changement de jeton, T9 le vérifie auprès de Cloudflare avant de l'enregistrer.

---

## La base chiffrée

La base H2 est chiffrée en AES-128. Ses deux mots de passe sont tirés au hasard à la première utilisation
et écrits dans le dossier `H2-file`. T9 ne les affiche que sur demande d'un exploitant, qui doit saisir
`AFFICHER` ; cet affichage est inscrit à l'audit.

Si ce fichier est illisible ou ouvert à d'autres comptes, T9 le refuse et **n'en crée pas un autre** : la
base deviendrait inaccessible.

Le chiffrement protège un fichier de base copié **seul**. Qui copie tout le dossier de données a la base et
sa clé.

Les sauvegardes de la base sont chiffrées avec ces mêmes identifiants.

---

## Les fichiers sur disque

| Système | Qui a accès aux dossiers de données |
|---|---|
| Windows | le compte qui lance T9, Système et Administrateurs |
| Linux | le compte qui lance T9, et lui seul (700 pour un dossier, 600 pour un fichier) |

Les dossiers sont créés avec ces droits. Un secret lisible par d'autres est refusé. Un secret qu'on ne peut
pas protéger n'est pas écrit.

Sous Windows, si T9 a été lancé par une personne puis par un service (ou l'inverse), le compte que le
dossier nomme déjà reste accepté. Un groupe ne l'est pas.

Si vous désignez un dossier avec `T9_DATA_DIR`, ce dossier-là garde les droits que vous lui avez donnés ;
T9 protège ce qu'il crée dedans.

---

## Le navigateur

T9 ajoute ces en-têtes (des consignes au navigateur) à ses réponses :

| En-tête | Effet |
|---|---|
| `Content-Security-Policy` | limite d'où la page peut charger scripts, styles, images et polices |
| `X-Frame-Options: SAMEORIGIN` | un autre site ne peut pas afficher T9 dans un cadre |
| `X-Content-Type-Options: nosniff` | le navigateur ne devine pas le type d'un fichier |
| `Referrer-Policy: strict-origin-when-cross-origin` | l'adresse complète d'une page ne part pas vers un autre site |
| `Strict-Transport-Security` | un an, envoyé en HTTPS seulement |

La politique de contenu autorise des styles et des polices venus de `styles.project-t48.com` et
`cdnjs.cloudflare.com`, pour le thème et les icônes de l'interface. Si un captcha est activé dans T10, son
origine est autorisée en plus. Aucun en-tête ne permet à un autre site d'appeler T9 depuis un navigateur.

---

## Le compte de service

| | Compte | Ce qu'il peut |
|---|---|---|
| Windows | `NT SERVICE\T9` | ses dossiers de données ; lire le programme |
| Linux | `t9` | écrire dans les dossiers de données ; écouter sous le port 1024 |

L'unité Linux ajoute `NoNewPrivileges`, `ProtectSystem=strict` et `PrivateTmp`. Sans compte limité, un
service Windows tourne avec le compte système : voir [Installation](01-INSTALLATION.md#en-service-sous-windows).

La gestion du service depuis la console est refusée tant que « Autoriser l'installation comme service »
n'est pas activé, ce qui demande un redémarrage. Lancer T9 en administrateur ou en root pour installer le
service donne ces droits à tout le programme pendant ce temps : arrêtez-le ensuite.

---

## Le premier compte administrateur

Au premier démarrage sans aucun compte, T10 crée `admin@t9.t10.local` et écrit son mot de passe **en clair**
dans `configAccountAdmin/T9.xml`. C'est le seul moyen d'entrer la première fois.

1. Connectez-vous et changez le mot de passe.
2. Gardez les clés de secours.
3. Ce fichier reste sur le disque : protégez le dossier de données de T10.

Ce compte reçoit le rôle « Exploitant » à chaque démarrage.

---

## En cas d'incident

| Incident | Geste |
|---|---|
| jeton Cloudflare exposé | supprimez-le chez Cloudflare, créez-en un autre, puis « Changer le jeton » |
| compte compromis | bloquez-le dans T10 (« Gestion des utilisateurs »), et « Désactiver » dans la console |
| faille connue dans l'authentification | redémarrez avec `-Dt10.disabled="motif"` |
| T9 lui-même suspect | arrêtez le service, puis remplacez les jetons |

`-Dt10.disabled` coupe toute connexion, y compris la vôtre. **Il n'arrête pas les mises à jour DNS** : si
le moteur démarre avec T9, il continue. Pour les arrêter, arrêtez T9.

Bloquer un compte dans T10 l'empêche de se connecter, mais n'arrête pas la mise à jour de ses domaines.
Utilisez « Désactiver », page « Utilisateurs du service ».

---

## Ce qui n'est pas couvert

- **Pas de HTTPS intégré.** Sans serveur placé devant, tout passe en clair sur le réseau.
- **La machine est de confiance.** Un administrateur ou root de la machine lit les dossiers de données,
  donc la base, sa clé et le mot de passe du premier compte.
- **Les jetons ne sont pas chiffrés un par un.** Leur protection est celle de la base.
- **L'inscription est ouverte par défaut**, sans validation. Tout compte créé peut confier un domaine à T9.
- **Le mot de passe du premier compte reste dans son fichier**, et rien n'oblige à le changer.
- **La version et les bibliothèques sont publiques** : `/dependencies` et le pied de page les affichent à
  un visiteur anonyme.
- **La politique de contenu garde `unsafe-inline` et `unsafe-eval`** pour les scripts : la bibliothèque
  d'interface (Vaadin) en a besoin.
- **Des ressources peuvent venir d'autres sites** (voir plus haut), qui voient alors le navigateur de
  chaque visiteur.
- **Les services d'adresse IP voient votre adresse**, et T9 croit ce qu'ils répondent. Il refuse ce qui
  n'est pas une adresse publique, mais pas une adresse publique fausse.
- **Le webhook peut être en `http://`** et viser une machine du réseau local. Seul un exploitant le règle.
- **La console H2 ouverte donne toute la base**, en HTTP. Laissez-la fermée.
- **Les instantanés de configuration ne sont pas chiffrés.** Ils ne contiennent que les réglages de
  l'installation, sans secret.
- **Le journal d'audit n'est pas inviolable** : ce sont des fichiers, effacés au bout d'un an.
- **Une seule installation par base** : deux T9 ne se partagent pas les mêmes données.

---

## Suite

- [Exploitation](04-EXPLOITATION.md) — dossiers, sauvegardes, journaux
- [Configuration](02-CONFIGURATION.md) — tous les réglages
