# Orient Player TV — version d'essai

Une seule application pour trois marques : Samsung (Tizen), LG (webOS) et Hisense (VIDAA).
Elle utilise le même panel, la même activation par adresse MAC et les mêmes playlists que l'application Android.

**Dans cette version :** même présentation que l'application Android. Accueil, TV en direct avec petite vidéo, guide TV en grille, films, séries, radios, favoris, recherche, « Continuer à regarder », les plus regardés, historique, numéros de chaîne, reprise en direct après une coupure, langue du son et sous-titres, minuterie, code parental (0000 au début), bouquets à masquer et à ranger, 3 thèmes, diagnostic, rappel de fin d'abonnement, messages du panel (bandeau pendant une vidéo, fenêtre ensuite), téléphone comme télécommande, intro des séries à passer, français, anglais et arabe.
**Pas dans cette version :** playlists Stalker, replay, lecteur VLC (la télé utilise le sien).

Chaque télé, chaque émulateur et chaque navigateur crée un vrai appareil dans le panel, avec l'essai gratuit.

## 1. Le plus rapide : dans le navigateur du PC

1. Installez Node.js (version LTS) depuis https://nodejs.org
2. Double-cliquez sur `demarrer.bat` (ou lancez `node serveur.mjs`).
3. Ouvrez http://localhost:8080 dans Chrome.

Touches : flèches, Entrée (OK), Échap (Retour), Page précédente et suivante (CH+ et CH-), chiffres. La souris marche aussi.
TV en direct : Entrée montre la chaîne dans la petite vidéo, Entrée encore l'ouvre en plein écran. En plein écran, la flèche droite ouvre les options.
Pendant un film : Entrée pour la pause, gauche et droite pour reculer ou avancer, bas pour les options, Échap pour revenir.
Intro d'une série : pendant un épisode, ouvrez les options (bas), allez à la fin de l'intro et appuyez sur OK sur « Fin de l'intro ». Le bouton « Passer l'intro » apparaît alors dans les autres épisodes.
Téléphone : icône de télécommande sur l'accueil, puis scannez le QR code. Le téléphone et la télé doivent avoir Internet, mais pas forcément le même Wi-Fi.
Si la fenêtre noire dit qu'une ancienne version est ouverte, fermez toutes les fenêtres noires et recommencez.
Fermez la fenêtre noire après l'essai : elle rend l'application visible à tout le Wi-Fi.

## 2. LG

**Simulator (télés récentes) :** téléchargez « webOS TV Simulator » sur https://webostv.developer.lge.com, ouvrez-le, choisissez *File > Launch App*, puis le dossier `lg-webos`.

**Vraie télé :** installez l'application « Developer Mode » depuis le magasin LG, connectez-vous avec un compte développeur LG, activez *Dev Mode* et *Key Server*. Puis sur le PC :

```
npm install -g @webos-tools/cli
ares-setup-device
ares-novacom --device NOM --getkey
ares-install --device NOM app.orientplayer.tv_VERSION_all.ipk
ares-launch --device NOM app.orientplayer.tv
```

Le mode développeur a une durée limitée : l'application disparaît quand il se termine.

## 3. Samsung

Samsung exige que l'application soit signée avec votre certificat : personne ne peut le faire à votre place.

1. Installez Tizen Studio, puis dans *Package Manager* : « TV Extensions » et « Samsung Certificate Extension ».
2. *Tools > Certificate Manager* : créez un certificat. Gardez le fichier et son mot de passe : ils servent pour toutes les mises à jour.
3. *File > New > Tizen Project > Template > TV > Web Application > Basic Project*, nommé `OrientPlayer`.
4. Remplacez tout le contenu du projet par celui du dossier `samsung-tizen`.
5. *Tools > Emulator Manager* : créez et lancez une télé. Puis clic droit sur le projet, *Run As > Tizen Web Application*.

**Vraie télé :** dans Apps, tapez 12345 sur la télécommande, activez Developer mode, écrivez l'adresse IP du PC et redémarrez la télé. Ajoutez-la ensuite dans *Device Manager*.

## 4. Hisense (VIDAA)

VIDAA n'installe pas de fichier : la télé ouvre une adresse web.

1. Lancez `demarrer.bat` sur le PC, connecté au même Wi-Fi que la télé. Notez l'adresse « Sur la télé ».
2. Sur la télé, ouvrez le navigateur et cette adresse.
3. Pour une icône dans la liste des applications : tapez `hisense://debug` dans le navigateur, écrivez un nom et la même adresse, puis *Install*. Certaines télés récentes n'ont plus cette page.

## Pour modifier l'application

`npm ci`, `npm test`, `npm run build` dans le dossier `tv` : les trois versions sont dans `tv/dist`.
Le numéro de version est dans `tv/VERSION`.
