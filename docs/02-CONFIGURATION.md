# Configuration

Tous les réglages de T9 : où ils se règlent, leur valeur par défaut, leurs limites, et quand ils
s'appliquent.

---

## Où sont les réglages

| Sorte | Où | Qui les change | Gardés dans |
|---|---|---|---|
| Réglages de l'installation | console `/t9Dev` | un exploitant | fichiers XML du dossier `T9-configstore` |
| Alertes | console, page « Alertes » | un exploitant | la base chiffrée |
| Préférences DDNS d'un compte | « Préférences DDNS » | le titulaire ou un exploitant | la base chiffrée |
| Réglages d'une entrée DNS | la liste des entrées | le titulaire ou un exploitant | la base, et Cloudflare |
| Comptes et connexion | panneaux de T10 | selon les rôles | les bases de T10 |
| Démarrage | arguments, variables | la personne qui a la main sur la machine | la commande de lancement |

« À chaud » veut dire : le réglage s'applique tout de suite, sans redémarrer.

---

## Priorité entre les sources

**Port et adresse d'écoute** :

1. les arguments de lancement (`<port> <adresse>`) ;
2. le réglage enregistré (section « Serveur ») ;
3. les valeurs par défaut.

Un argument invalide est signalé au journal et ignoré.

**Dossiers de données** :

1. la propriété système (`-DT9_DATA_DIR=...`) ;
2. la variable d'environnement (`T9_DATA_DIR`) ;
3. le dossier par défaut.

---

## Le serveur

Page « Serveur » (`/t9Dev/configuration`). Tous ces réglages s'appliquent **au redémarrage**, avec le
bouton « Enregistrer pour le prochain démarrage ».

| Réglage | Défaut | Limites |
|---|---|---|
| « Adresse d'écoute » | `127.0.0.1` | une adresse IP ; `0.0.0.0` pour toutes les interfaces |
| « Port d'écoute » | `5080` | 1 à 65535 |
| « Serveur HTTPS placé devant T9 » | vide | une ou plusieurs adresses IP, séparées par des virgules |
| « Autoriser l'installation comme service » | non | autorise la console à créer, installer et retirer le service |
| « Moteur DDNS au démarrage » | oui | démarre les mises à jour avec T9 |

La page avertit quand T9 répond aux autres machines sans serveur HTTPS déclaré.

---

## Le moteur DDNS

Page « Moteur DDNS » (`/t9Dev/moteur`), bouton « Enregistrer et appliquer » — **à chaud**.

| Réglage | Défaut | Limites |
|---|---|---|
| « Préparation avant la mise à jour (s) » | 30 | au moins 1 |
| « Gel des modifications avant la mise à jour (s) » | 60 | au moins la préparation, au plus 3600 |

Pendant le gel, la liste des entrées d'un compte n'est plus modifiable. Le gel ne dépasse jamais la moitié
du temps qui sépare deux mises à jour.

---

## Le réseau

Page « Réseau » (`/t9Dev/reseau`), bouton « Enregistrer et appliquer ».

### Détecteur de réseau local

Il regarde les interfaces réseau de la machine. Quand elles changent, il attend, puis lance une mise à jour
sans attendre le cycle suivant (si le moteur tourne).

| Réglage | Défaut | Limites | Effet |
|---|---|---|---|
| « Intervalle de relevé (s) » | 10 | 1 à 3600 | à chaud : un détecteur en marche redémarre |
| « Attente après un changement (s) » | 15 | 0 à 600 | à chaud |
| « Démarrer le détecteur avec T9 » | oui | | au prochain démarrage |

Il voit les interfaces de la machine, pas un changement d'adresse publique fait par votre box. Celui-ci est
vu au cycle suivant.

### Services d'adresse IP publique

| Réglage | Défaut | Limites |
|---|---|---|
| « Délai de réponse (s) » | 3 | 1 à 60 |
| « Nom envoyé aux services (User-Agent) » | `Project-t48/T9` | non vide |

---

## La base et ses sauvegardes

Page « Console H2 » (`/t9Dev/base-de-donnees`). La console H2 est une page web qui montre la base. Elle est
fermée au démarrage. Réglages **à chaud** (une console ouverte redémarre) :

| Réglage | Défaut | Limites |
|---|---|---|
| « Port de la console » | 8082 | 1 à 65535 |
| « Accessible depuis le réseau » | non | à éviter : la console donne toute la base |

Page « Sauvegardes » (`/t9Dev/base-de-donnees/sauvegardes`), réglages **à chaud** :

| Réglage | Défaut | Limites |
|---|---|---|
| « Sauvegarder la base automatiquement » | non | |
| « Fréquence » | tous les jours | 1 à 744 heures ; la page propose 6, 12, 24, 48 et 168 heures |
| « Sauvegardes planifiées gardées » | 14 | 1 à 365 |

---

## Les alertes

Page « Alertes » (`/t9Dev/suivi/alertes`), **à chaud**.

| Réglage | Défaut | Limites |
|---|---|---|
| « Adresse du webhook » | aucune | adresse complète `https://` ou `http://`, sans nom d'utilisateur, 2048 caractères au plus |

La langue des messages est celle de la page au moment de l'enregistrement. Voir
[Exploitation](04-EXPLOITATION.md#alertes).

---

## Préférences DDNS d'un compte

Page « Préférences DDNS » : `/mes-domaines/preferences` pour le titulaire, `/t9Dev/comptes/preferences`
pour un exploitant. Chaque choix est enregistré dès qu'il est fait.

| Réglage | Défaut | Choix | Qui |
|---|---|---|---|
| « Services pour l'adresse IPv4 » | ipify, puis icanhazip et ifconfig.me | quatre ordres | les deux |
| « Services pour l'adresse IPv6 » | ipify, puis icanhazip et ident.me | trois ordres | les deux |
| « Fréquence des mises à jour » | toutes les 15 minutes | 1, 5, 15, 30 minutes, 1 heure, 12 heures, 1 jour | les deux |
| « Adresses à suivre » | IPv4 et IPv6 | IPv4, IPv6, les deux | les deux |
| « Première mise à jour sans attendre » | non | oui, non | exploitant |
| « Créer les enregistrements manquants » | non | oui, non | exploitant |

| Réglage | S'applique |
|---|---|
| fréquence | tout de suite, à l'attente en cours |
| services d'adresse, création des enregistrements manquants | à la mise à jour suivante |
| adresses à suivre | à l'ajout ou au rechargement d'un domaine, pour les entrées nouvelles |
| première mise à jour sans attendre | à l'ajout ou au rechargement d'un domaine, et au démarrage du moteur |

À sa première connexion, un compte sans réglages en choisit quatre à l'étape « Réglages DDNS » : les
adresses à suivre, les services IPv4 et IPv6, et la fréquence.

## Réglages d'une entrée DNS

| Réglage | Défaut | Choix |
|---|---|---|
| suivie ou non | voir [Écrans](05-ECRANS.md#ajouter-un-domaine) | case à cocher |
| « Adresses suivies » | ce qui existe dans la zone | IPv4, IPv6, les deux |
| « Durée de vie (TTL) » | « Automatique » | de 1 minute à 1 jour |
| « Proxy Cloudflare » | non à la création | avec le proxy, le TTL est automatique |

Le TTL et le proxy se règlent chez Cloudflare tout de suite.

---

## Valeurs fixes

Elles ne se règlent pas.

| Ce qui est fixe | Valeur |
|---|---|
| arrêt d'un compte sans connexion | après 6 mois ; une connexion relance les 6 mois |
| annonces avant cet arrêt | 30 jours avant, 7 jours avant, puis le jour même |
| première mise à jour d'un compte qui rejoint le moteur | après 30 secondes, ou tout de suite |
| nouvel essai après une panne passagère | après 1, 5, puis 15 minutes, jamais plus que la fréquence |
| historique des adresses et des entrées | 1 an |
| journal d'audit | 1 an |
| révisions gardées par section | 50 |
| attente d'une réponse de Cloudflare | 15 secondes par appel pour une mise à jour ou une écriture, 30 secondes pour lire une zone à l'écran |
| nouveaux essais d'une alerte | après 30 secondes, puis 5 minutes |
| abandon du lanceur | 5 pannes en 10 minutes |

---

## Variables d'environnement et propriétés système

| Nom | Rôle | Défaut |
|---|---|---|
| `T9_DATA_DIR` | données de T9 | `%ProgramData%\project-t48\T9` ou `/var/lib/project-t48/T9` |
| `T10_DATA_DIR` | données de T10 (comptes) ; l'instance est dans le sous-dossier `t9` | `…\project-t48\T10` ou `/var/lib/project-t48/T10` |
| `LOGFACILITY_DATA_DIR` | journaux ; ceux de T9 vont alors dans son sous-dossier `T9`, ceux de T10 dans `T10` | voir [Exploitation](04-EXPLOITATION.md#les-dossiers-de-données) |
| `-DT9.webapp.dir` | dossier de l'application web | voir [Installation](01-INSTALLATION.md#construire-le-programme) |
| `-Dt10.disabled="motif"` | coupe toute authentification (propriété de T10) | absent |
| `T9_SUPERVISED`, `-DT9.supervised` | posé par le lanceur ; ne le posez pas vous-même | |

`T9_DATA_DIR` ne déplace pas les journaux de T9 : seule `LOGFACILITY_DATA_DIR` le fait.

`T9_DATA_DIR` s'écrit aussi en propriété système (`-DT9_DATA_DIR=...`). Les options `-D` données au
lanceur sont transmises à T9.

Si vous installez le service depuis la console, les dossiers choisis par variable sont recopiés dans le
descripteur du service.

---

## Fichiers de configuration

Les réglages de l'installation sont rangés par **section** : `server`, `ddnsEngine`, `networkDetector`,
`ipProviders`, `h2Console`, `backup`. Chacune a son dossier :

```
T9-configstore/<section>/
    active.xml        la valeur appliquée
    pending.xml       la valeur en attente du prochain démarrage
    manifest.xml      la liste des révisions
    history/          les révisions passées
```

Une **révision** est une version enregistrée d'une section. Un fichier modifié à la main est repris comme
une nouvelle révision au démarrage, ou avec le bouton « Reprendre les fichiers modifiés à la main ». Une
valeur en attente qui sort des limites est refusée au démarrage, et la console l'affiche.

---

## Langue et thème

L'interface existe en **français** et en **anglais** ; le français est la langue par défaut. Chaque
personne choisit dans « Mon compte ».

| Choix | Où |
|---|---|
| langue | « Mon compte » |
| clair ou sombre | menu des comptes, dans l'en-tête |
| mode compact, couleur d'accent | « Mon compte » |

Les textes de T9 sont dans `src/main/resources/T9*.properties`.

---

## Comptes et connexion

L'inscription, la connexion, le second facteur et la durée de session sont ceux de T10. Ils se règlent dans
`/devCenter` (« Configuration globale du domaine » ; T10 appelle « realm » un espace de comptes) et `/adminCenter`. Voir
[Sécurité](03-SECURITE.md#les-comptes).

---

## Suite

- [Sécurité](03-SECURITE.md) — ce que ces réglages exposent
- [Exploitation](04-EXPLOITATION.md) — historique, instantanés et restauration
