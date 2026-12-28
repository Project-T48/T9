# Installer T9 : réseau, HTTPS, service

Vaut à partir de T9 1.7.4.

## Qui peut ouvrir T9

Par défaut, T9 ne répond qu'à la machine où il tourne : `http://127.0.0.1:5080`.

Pour l'ouvrir à d'autres postes : console, **Configuration**, **Serveur**, « Adresse d'écoute », puis redémarrer T9. `0.0.0.0` l'ouvre à toutes les machines qui peuvent joindre la sienne. Les mots de passe et les jetons Cloudflare passent alors en clair sur le réseau, sauf avec un serveur HTTPS devant T9.

Si la machine n'a pas d'écran, deux façons d'atteindre la console la première fois :

- par SSH, sans rien changer à T9. Pendant que cette commande tourne, T9 s'ouvre sur `http://127.0.0.1:5080` depuis votre poste :

  ```
  ssh -L 5080:127.0.0.1:5080 utilisateur@machine
  ```

- en lançant T9 depuis son dossier avec le port, puis l'adresse. Ces deux arguments l'emportent sur le réglage (sous Windows, `;` remplace `:`) :

  ```
  java -cp "T9.jar:lib/*" com.projectt48.T9.server.Main 5080 0.0.0.0
  ```

Dans un conteneur Docker, l'adresse doit être `0.0.0.0` : `127.0.0.1` y désigne le conteneur lui-même.

## Un serveur HTTPS devant T9

1. Laissez « Adresse d'écoute » sur `127.0.0.1` si le serveur HTTPS est sur la même machine.
2. Mettez son adresse IP dans « Serveur HTTPS placé devant T9 » : `127.0.0.1` dans ce cas.
3. Redémarrez T9.

Sans l'étape 2, T9 se croit en HTTP : les clés d'accès et la connexion par un autre service ne marchent pas.

**Caddy** transmet déjà ce qu'il faut :

```
t9.exemple.fr {
    reverse_proxy 127.0.0.1:5080
}
```

**nginx** doit transmettre le nom demandé, HTTPS et les connexions WebSocket :

```
map $http_upgrade $connection_upgrade {
    default upgrade;
    ''      close;
}

server {
    listen 443 ssl;
    server_name t9.exemple.fr;
    ssl_certificate     /chemin/du/certificat.pem;
    ssl_certificate_key /chemin/de/la/cle.pem;

    location / {
        proxy_pass http://127.0.0.1:5080;
        proxy_http_version 1.1;
        proxy_set_header Host              $host;
        proxy_set_header X-Forwarded-For   $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_set_header X-Forwarded-Port  $server_port;
        proxy_set_header Upgrade           $http_upgrade;
        proxy_set_header Connection        $connection_upgrade;
        proxy_read_timeout 1h;
    }
}
```

Sur un autre port que 443, l'en-tête `X-Forwarded-Port` est nécessaire.

## Le service

Le service tourne avec un compte limité, qui n'écrit que dans les dossiers de données `T9`, `T10` et `logFacility`. Ces dossiers lui appartiennent ensuite ; les administrateurs gardent leur accès.

- **Depuis la console** : autorisez l'installation comme service, redémarrez T9, puis « Installer le service ». T9 doit avoir été lancé en administrateur, ou en `root`. Sous Windows, déposez d'abord WinSW dans le dossier indiqué. Arrêtez ensuite ce T9 et démarrez le service.
- **À la main** : les fichiers `T9-service.xml` et `t9.service`, dans `src/main/dist/service`, donnent les commandes.

Le compte du service doit pouvoir lire le programme et Java : ne les placez pas dans un dossier personnel.

### Le service ne démarre pas : « Secret refused »

T9 refuse un mot de passe que d'autres peuvent lire. Il s'arrête alors, et la ligne « T9 cannot start » de `t9-service.err.log` dit quel fichier, et à qui il est ouvert :

- **à un groupe** (Utilisateurs, Tout le monde) : c'est souvent le cas après une copie à la main, qui donne aux fichiers les droits du dossier d'arrivée ;
- **à un compte ajouté à ce seul fichier**, et que son dossier ne nomme pas.

Lancer T9 à la main puis l'installer comme service ne pose plus ce problème depuis la 1.7.10 : les fichiers restent ouverts au compte qui a lancé T9, et le journal le signale. Jusqu'à la 1.7.9, le service les refusait et T9 répondait 404 à toutes les pages : installez la 1.7.10 par-dessus, sans toucher aux droits.

Pour un service qui tourne sous `LocalSystem`, comme ceux de javaDeployFacility, ces commandes ne laissent l'accès qu'au système et au groupe Administrateurs. Arrêtez d'abord tout programme qui emploie logFacility, puis, dans PowerShell ouvert en administrateur :

```powershell
Stop-Service t9
foreach ($d in 'T9', 'T10\t9', 'logFacility') {
    $p = "$env:ProgramData\project-t48\$d"
    icacls $p /inheritance:r /grant:r '*S-1-5-18:(OI)(CI)F' '*S-1-5-32-544:(OI)(CI)F' /Q
    icacls $p /remove:g (whoami) /Q
    icacls $p /remove:g '*S-1-5-32-545' '*S-1-1-0' '*S-1-5-11' /Q
    icacls $p /setowner '*S-1-5-32-544' /Q
    icacls "$p\*" /reset /T /C /Q
}
Start-Service t9
```

Rien n'est effacé, et un administrateur garde son accès par son groupe. Si le message nomme un autre compte, retirez-le aussi : `icacls <dossier> /remove:g "MACHINE\compte" /T /C /Q`. N'employez pas ces commandes pour le service installé depuis la console de T9 : il a son propre compte, `NT SERVICE\T9`, et la console lui a déjà donné ses dossiers.

**La classe à lancer s'appelle `com.projectt48.T9.server.Main` depuis la 1.7.11** ; avant, c'était `Supervisor`. Un service installé depuis la console ou à la main avec une version plus ancienne ne démarre donc plus après la mise à jour : désinstallez-le avant, puis installez-le de nouveau. Un installateur la trouve dans le jar. N'y choisissez pas `StartedEmbed` : T9 marcherait, mais la console ne pourrait plus le redémarrer.

**Un service installé avant la 1.7.4 garde tous ses droits.** Désinstallez-le, puis installez-le de nouveau. Le bouton « État » montre son compte : `LocalSystem` sous Windows, ou aucun compte sous Linux, veut dire qu'il a encore tous les droits.
