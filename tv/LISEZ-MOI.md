# Orient Player TV — version d'essai

Une seule application pour trois marques : Samsung (Tizen), LG (webOS) et Hisense (VIDAA).
Elle utilise le même panel, la même activation par adresse MAC et les mêmes playlists que l'application Android.

**Dans cette version :** accueil, films, séries, « Continuer à regarder », nouveautés, favoris, recherche, activation, playlists du panel, TV en direct, programme en cours et suivant, liste par-dessus la vidéo, numéro de chaîne, chaîne d'avant (0), reprise en direct après une coupure, français, anglais et arabe.
**Pas encore :** radios, guide en grille, choix de la langue audio et des sous-titres, playlists Stalker. Les bouquets adultes sont cachés.

Chaque télé, chaque émulateur et chaque navigateur crée un vrai appareil dans le panel, avec l'essai gratuit.

## 1. Le plus rapide : dans le navigateur du PC

1. Installez Node.js (version LTS) depuis https://nodejs.org
2. Double-cliquez sur `demarrer.bat` (ou lancez `node serveur.mjs`).
3. Ouvrez http://localhost:8080 dans Chrome.

Touches : flèches, Entrée (OK), Échap (Retour), Page précédente et suivante (CH+ et CH-), chiffres. La souris marche aussi.
Pendant un film : Entrée pour la pause, gauche et droite pour reculer ou avancer, Échap pour revenir.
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
