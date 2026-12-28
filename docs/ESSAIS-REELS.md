# Essais réels de T9

À faire avec T9 1.7.11 ou plus récent. Les tests automatiques et les essais sur une copie locale passent ; ce qui suit demande un vrai service, une autre machine ou vos droits d'administrateur.

Avant de commencer : prenez un nom sans importance (`essai.votredomaine.fr`), et faites une sauvegarde (**Base de données**, **Sauvegardes**, « Sauvegarder maintenant »).

## 1. Cloudflare

Le plus important : aucun appel au vrai Cloudflare n'a été fait pendant les corrections.

- [ ] **Ajouter le domaine**, avec un jeton limité à cette zone (droits « Zone : lecture » et « DNS : modification »). Seules les entrées qui mènent déjà à votre machine doivent être cochées d'avance.
- [ ] **Créer une entrée** : elle apparaît chez Cloudflare avec votre adresse publique.
- [ ] **TTL et proxy** : changez les deux, puis regardez le résultat chez Cloudflare.
- [ ] **Mise à jour** : changez l'adresse de l'entrée à la main chez Cloudflare, puis « Mettre ce domaine à jour ». T9 doit remettre la vôtre et l'inscrire dans l'historique.
- [ ] **Recharger la zone** après avoir ajouté et supprimé un enregistrement chez Cloudflare.
- [ ] **Jeton révoqué** : l'entrée passe en échec, avec un message clair. « Changer le jeton » répare.
- [ ] **Redémarrage** : T9 doit mettre à jour environ 30 secondes après son démarrage, sans rien demander.
- [ ] **Coupure du réseau** pendant quelques minutes : T9 doit réessayer seul après 1, 5, puis 15 minutes.

## 2. Alertes

- [ ] **Suivi**, **Alertes** : donnez une vraie adresse de webhook (Discord, Slack ou autre), puis « Envoyer un essai ».
- [ ] Refaites l'essai du jeton révoqué : un message à l'échec, un autre au rétablissement, et rien entre les deux.

## 3. Deux titulaires

- [ ] Créez deux comptes ordinaires, chacun avec son domaine, dans deux navigateurs. Dans « Mes domaines », aucun ne doit voir le domaine, l'historique ni les préférences de l'autre.
- [ ] Ouvrez `/t9Dev` avec un compte ordinaire : l'accès doit être refusé.

## 4. Service

Les étapes sont dans [INSTALLATION.md](INSTALLATION.md).

- [x] **À la main, puis en service** : la 1.7.10, installée par-dessus la 1.7.9 qui répondait 404, a remis T9 en marche sans toucher aux droits des fichiers (28 décembre 2026).
- [ ] **De nouveau à la main** : arrêtez le service, lancez T9 à la main, puis redémarrez le service. Il doit répondre encore.
- [ ] **Redémarrer depuis la console** : changez un réglage du serveur, puis demandez le redémarrage. T9 doit revenir seul.
- [ ] **Windows** : installez le service, redémarrez la machine sans ouvrir de session. T9 doit répondre, et « État » doit montrer `NT SERVICE\T9`.
- [ ] **Linux** : de même, avec le compte `t9`. Votre Ubuntu-24.04 sous WSL peut suffire.
- [ ] Arrêtez le service pendant une mise à jour : elle doit se terminer proprement.
- [ ] Désinstallez-le : les données doivent rester.

## 5. HTTPS

- [ ] Placez nginx ou Caddy devant T9, et réglez « Serveur HTTPS placé devant T9 ». La connexion, les clés d'accès et les pages qui se rafraîchissent seules doivent marcher.
- [ ] L'adresse du visiteur que T10 note à la connexion doit être la vraie, pas celle de nginx ou de Caddy.

## 6. Restauration

- [ ] Sur une autre machine, copiez une sauvegarde et le dossier des identifiants, dont l'emplacement est écrit en haut de la page « Sauvegardes ». Importez la sauvegarde, puis restaurez-la.
- [ ] Les comptes sont dans la base de T10, que cette sauvegarde ne contient pas : voyez ce que donnent des domaines restaurés avec des comptes neufs.

## 7. Captcha, si vous comptez l'activer

- [ ] **Gardez une fenêtre ouverte en administrateur**, activez le captcha dans l'administration de T10, puis connectez-vous depuis une fenêtre privée. ALTCHA s'affiche sur la copie locale, mais personne ne l'a encore coché ; Turnstile n'a pas été essayé du tout.

## À ne pas oublier

- T9 ne répond plus qu'à la machine où il tourne. Pour l'ouvrir à d'autres : **Configuration**, **Serveur**, « Adresse d'écoute ».
- Un service installé avant la 1.7.4 garde tous ses droits : désinstallez-le, puis installez-le de nouveau.
- D'anciens mots de passe restent dans l'historique de Git (`tomcat-users.xml`, `mgmt-users.properties`). Changez-les s'ils servent ailleurs, et nettoyez l'historique avant de publier le dépôt.
