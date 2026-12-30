# Installation

Installer T9, le lancer à la main ou en service, le mettre à jour, le retirer.

---

## Ce qu'il faut

| | |
|---|---|
| Java | JDK 27 ou plus récent |
| Système | Windows ou Linux |
| Réseau sortant | HTTPS vers `api.cloudflare.com` et vers les services d'adresse IP publique |
| DNS | un domaine géré par Cloudflare |

Pour un jeton Cloudflare, voir [Écrans](05-ECRANS.md#ajouter-un-domaine).

---

## Construire le programme

Depuis le dossier du projet :

```powershell
.\mvnw.cmd -Pproduction package
```

```powershell
.\mvnw.cmd -Pproduction dependency:copy-dependencies "-DoutputDirectory=target/lib" "-DincludeScope=compile"
```

Sous Linux, remplacez `.\mvnw.cmd` par `./mvnw`. Gardez `-Pproduction` dans les deux commandes : sans lui, la
seconde copie aussi les outils de développement de l'interface.

Le dossier d'installation contient trois choses :

```
T9.jar                  (target/T9.jar)
lib/                    (target/lib)
src/main/webapp/        (ou webapp/ à côté de T9.jar)
```

T9 cherche son application web (le dossier qui contient `WEB-INF/web.xml`) dans cet ordre :

1. le dossier donné par `-DT9.webapp.dir=...` ;
2. `src/main/webapp` depuis le dossier courant ;
3. `webapp` à côté du jar.

---

## Lancer à la main

Sous Windows, depuis le dossier d'installation :

```powershell
java -cp "T9.jar;lib/*" com.projectt48.T9.server.Main
```

Sous Linux :

```bash
java -cp "T9.jar:lib/*" com.projectt48.T9.server.Main
```

Lancez toujours la classe `Main`. Elle lance T9 dans un second processus et le relance après une panne ou
après un redémarrage demandé depuis la console. Ne lancez pas `java -jar T9.jar` : le jar ne contient pas
la liste de ses bibliothèques.

`Ctrl+C` arrête T9.

### Port et adresse d'écoute

Par défaut, T9 répond sur `127.0.0.1`, port `5080` : seule la machine elle-même peut l'ouvrir. Deux
arguments facultatifs changent cela pour ce lancement, sans rien enregistrer : le port, puis l'adresse.

```powershell
java -cp "T9.jar;lib/*" com.projectt48.T9.server.Main 8080 0.0.0.0
```

| Adresse | Qui peut ouvrir T9 |
|---|---|
| `127.0.0.1` | cette machine seulement |
| `0.0.0.0` | toutes les machines qui peuvent la joindre |
| une adresse de la machine | les machines qui peuvent joindre cette adresse |

Les réglages durables sont dans la console, page « Serveur » — voir
[Configuration](02-CONFIGURATION.md#le-serveur).

Sans HTTPS, les mots de passe et les jetons Cloudflare passent en clair sur le réseau. Pour atteindre un
serveur sans écran sans rien ouvrir, utilisez un tunnel SSH depuis votre poste, puis ouvrez
<http://localhost:5080> :

```bash
ssh -L 5080:127.0.0.1:5080 votre-compte@serveur.example.com
```

### Sous Linux sans root

Les données vont dans `/var/lib/project-t48`. Un compte ordinaire n'a pas le droit d'y créer des
dossiers. Créez-les une fois :

```bash
sudo install -d -o "$USER" -m 700 /var/lib/project-t48/T9 /var/lib/project-t48/T10 /var/lib/project-t48/logFacility
```

Ou choisissez d'autres dossiers avec les variables d'environnement `T9_DATA_DIR`, `T10_DATA_DIR` et
`LOGFACILITY_DATA_DIR` — voir [Configuration](02-CONFIGURATION.md#variables-denvironnement-et-propriétés-système).

---

## Premier démarrage et premier compte

Au premier démarrage, T10 crée un compte administrateur, parce qu'il n'y a encore aucun compte.

| | |
|---|---|
| Adresse de connexion | `admin@t9.t10.local`, affichée sur la console |
| Mot de passe | 20 caractères tirés au hasard, **écrits en clair** dans un fichier |
| Fichier | `configAccountAdmin/T9.xml`, dans le dossier `t9` des données de T10 |

Sous Windows, ce dossier est `%ProgramData%\project-t48\T10\t9`. Sous Linux, c'est
`/var/lib/project-t48/T10/t9`.

1. Ouvrez <http://localhost:5080> et choisissez « Se connecter ».
2. Saisissez l'adresse et le mot de passe du fichier.
3. Notez les **clés de secours** qui vous sont remises : elles servent quand un mot de passe ou un
   second facteur est perdu.
4. Répondez à l'étape « Réglages DDNS » : quelles adresses suivre, à quelle fréquence.
5. Changez le mot de passe dans « Mon compte ».

Ce compte est **exploitant** : il ouvre la console `/t9Dev`. Voir
[Sécurité](03-SECURITE.md#le-premier-compte-administrateur).

---

## En service sous Windows

Un service démarre avec la machine et tourne sans session ouverte. T9 s'installe avec
[WinSW](https://github.com/winsw/winsw), un petit programme qui transforme une application en service.

Le service tourne avec le compte `NT SERVICE\T9`. Windows le crée avec le service ; il n'a pas de mot de
passe. Il doit pouvoir lire le dossier du programme et Java : un dossier sous `C:\Users` ne convient pas.

### Depuis la console

1. Lancez T9 à la main, **en administrateur**, depuis son dossier d'installation.
2. Page « Serveur », activez « Autoriser l'installation comme service », puis « Enregistrer pour le
   prochain démarrage ».
3. Redémarrez T9.
4. Copiez l'exécutable WinSW dans le dossier `T9-service` des données de T9, sous le nom `T9-service.exe`.
   La page « Serveur » affiche ce dossier.
5. Choisissez « Installer le service » et saisissez `INSTALLER`.
6. Arrêtez le T9 lancé à la main, puis démarrez le service :

```powershell
sc.exe start T9
```

L'installation reprend l'exécutable Java, la liste des jars et le dossier courant du T9 qui l'installe. Si
le compte limité ne peut pas être donné, le service est retiré.

Les boutons « Créer le fichier de service », « État » et « Désinstaller le service » sont sur la même page.

### À la main

Le fichier `src/main/dist/service/T9-service.xml` du projet décrit le service. Placez-le dans le dossier
d'installation avec WinSW renommé `T9-service.exe`, définissez la variable `JAVA_HOME`, puis suivez, dans
un terminal administrateur :

```powershell
.\T9-service.exe install
```

```powershell
sc.exe config T9 obj= "NT SERVICE\T9"
```

Créez les trois dossiers de données s'ils manquent, puis donnez-les au compte du service :

```powershell
foreach ($d in "T9","T10","logFacility") { $p = "$env:ProgramData\project-t48\$d"; New-Item -ItemType Directory -Force $p | Out-Null; icacls $p /grant "NT SERVICE\T9:(OI)(CI)F" /T /C /Q; icacls $p /setowner "NT SERVICE\T9" /T /C /Q }
```

Les dossiers `T10` et `logFacility` peuvent être partagés avec d'autres applications Project-T48 de la
machine. Dans ce cas, ne changez pas leur propriétaire sans vérifier.

```powershell
.\T9-service.exe start
```

Sans la commande `sc.exe config`, le service tourne avec le compte système, qui peut tout sur la machine.

---

## En service sous Linux

T9 s'installe comme service **systemd**, le gestionnaire de services des distributions Linux courantes.

### À la main

Le fichier `src/main/dist/service/t9.service` suppose que T9 est dans `/opt/t9` et Java dans
`/usr/bin/java`.

```bash
sudo useradd --system --user-group --no-create-home --home-dir /var/lib/project-t48/T9 --shell /usr/sbin/nologin t9
```

```bash
sudo cp t9.service /etc/systemd/system/ && sudo systemctl daemon-reload
```

```bash
sudo systemctl enable --now t9
```

Le service crée les dossiers de données et les donne au compte `t9`. Le reste du disque est en lecture seule
pour lui. Il peut écouter sur un port inférieur à 1024.

Si vous changez un dossier de données avec une variable, ajoutez une ligne `Environment=` et changez aussi
le chemin dans `ExecStartPre` et `ReadWritePaths`.

### Depuis la console

Activez la gestion du service comme sous Windows (étapes 2 et 3), puis choisissez « Installer le service ».

| Si T9 tourne | Le bouton |
|---|---|
| en root | crée le compte `t9`, copie l'unité (le fichier qui décrit le service) dans `/etc/systemd/system/`, recharge systemd et active le service |
| sous un autre compte | n'installe rien : il affiche les commandes `sudo` à lancer, et le service tournera avec ce compte |

Dans les deux cas, le service est activé ou à activer, mais pas démarré. Arrêtez le T9 lancé à la main,
puis :

```bash
sudo systemctl start t9
```

La console ne remplace et ne retire que l'unité qu'elle a écrite elle-même. Une unité copiée à la main est
laissée en place.

---

## HTTPS : un serveur placé devant

T9 ne parle que HTTP. Pour l'ouvrir aux autres machines, placez devant lui un serveur HTTPS (nginx,
Caddy…) qui lui transmet les demandes.

1. Gardez l'adresse d'écoute `127.0.0.1` si ce serveur est sur la même machine.
2. Page « Serveur », champ « Serveur HTTPS placé devant T9 » : donnez l'adresse IP de ce serveur, comme
   `127.0.0.1`.
3. Redémarrez T9.

T9 croit alors les en-têtes `X-Forwarded-For`, `X-Forwarded-Proto` et `X-Forwarded-Port` de ce serveur, et
de lui seul. Sans ce réglage, T9 se croit en HTTP.

Le serveur placé devant doit aussi transmettre le nom demandé (`Host`) et les connexions WebSocket, que
l'interface utilise pour se rafraîchir. Exemple avec nginx, à adapter :

```nginx
location / {
    proxy_pass http://127.0.0.1:5080;
    proxy_http_version 1.1;
    proxy_set_header Host $host;
    proxy_set_header Upgrade $http_upgrade;
    proxy_set_header Connection "upgrade";
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_set_header X-Forwarded-Port $server_port;
}
```

---

## Mettre à jour

Les données sont hors du dossier d'installation : une mise à jour ne les touche pas.

1. Faites une sauvegarde — voir [Exploitation](04-EXPLOITATION.md#sauvegarder).
2. Arrêtez T9.
3. Remplacez `T9.jar`, **tout** le dossier `lib/` et le dossier `webapp`. Ne mélangez pas les anciens jars
   avec les nouveaux.
4. Redémarrez.

La version est affichée en bas de chaque page.

---

## Désinstaller

1. Arrêtez le service (`sc.exe stop T9` ou `sudo systemctl stop t9`).
2. Retirez-le : bouton « Désinstaller le service » (saisir `RETIRER`), ou `.\T9-service.exe uninstall`, ou sous Linux :

```bash
sudo systemctl disable t9 && sudo rm /etc/systemd/system/t9.service && sudo systemctl daemon-reload
```

3. Supprimez le dossier d'installation.
4. Supprimez les données **seulement si vous ne voulez plus rien garder** : le dossier `T9` et le dossier
   `T10/t9`. `logFacility` et le reste de `T10` peuvent servir à d'autres applications.

Vos enregistrements chez Cloudflare restent tels qu'ils sont.

---

## T9 ne démarre pas

Lisez la console, ou le journal du service (`T9-service.out.log` et `T9-service.err.log` à côté de
`T9-service.exe`, ou `journalctl -u t9` sous Linux). T9 écrit la raison, souvent à la
fin de la ligne `T9 cannot start on …, port … :`.

| Message ou symptôme | Que faire |
|---|---|
| `Protocol handler initialization failed` | le port est pris : un autre T9 tourne peut-être. Arrêtez-le, ou donnez un autre port en argument |
| `Secret refused, … it is open to …` | un fichier secret est ouvert à un compte ou à un groupe de trop. Le message nomme le fichier et donne les commandes qui le referment |
| `application web introuvable` | lancez T9 depuis son dossier, ou donnez `-DT9.webapp.dir` |
| `This machine does not have the address …` | l'adresse réglée n'existe pas sur la machine. T9 a attendu 30 secondes puis écoute sur `127.0.0.1` : corrigez-la dans la page « Serveur » |
| `identifiants de base inutilisables` | le fichier des identifiants est illisible ou ouvert à d'autres comptes. Ne le supprimez pas : voir [Exploitation](04-EXPLOITATION.md#diagnostic) |
| `pannes en …, abandon` | cinq pannes en dix minutes : le lanceur abandonne. Cherchez la première erreur plus haut |
| erreur à la compilation ou au lancement sur la version de Java | il faut un JDK 27 ou plus récent |

Si un réglage enregistré vous empêche d'ouvrir la console, lancez T9 avec le port et l'adresse en
arguments : ils l'emportent sur le réglage.

---

## Suite

- [Configuration](02-CONFIGURATION.md) — tous les réglages
- [Écrans](05-ECRANS.md) — ajouter votre premier domaine
- [Sécurité](03-SECURITE.md) — avant d'ouvrir T9 au réseau
