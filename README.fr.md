<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Coque de lecture Android · vos propres sources · TV et mobile</b></p>

<p align="center">API TVBox · Direct / EPG · Téléchargements hors ligne · Sous-titres · moteur mpv · télécommande LAN</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <b>Français</b> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Coque de lecture Android · vos propres sources · TV et mobile</b></p>

<p align="center">API TVBox · Direct / EPG · Téléchargements hors ligne · Sous-titres · moteur mpv · télécommande LAN</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <b>Français</b> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

Coque de lecture multimédia pour Android, écrite en Kotlin + Jetpack Compose : un seul code produit la version **TV** et la version **mobile**.

Elle ne fournit que la lecture : aucune œuvre, aucun flux ni aucune adresse d'API n'est intégré ou recommandé. Le contenu n'apparaît qu'après avoir importé votre propre API TVBox / m3u.

Site et téléchargements : https://looomix.github.io/TVboxOS/ ｜ Version actuelle 1.7.4 ｜ Licence MIT

## Fonctionnalités

- **API** : JSON TVBox mono-dépôt ou multi-dépôts (`urls`), récupération parallèle (24 sous-dépôts max), validation par liste blanche, retour au dernier cache en cas d'échec, import par collage ou QR code sur le réseau local, mise à jour silencieuse une fois par jour.
- **Accueil et navigation** : Hero, « Reprendre », grille des sites, épinglage / masquage des sites, compteur d'échecs par site, navigation par catégories avec pagination, page de détail complète (affiche, note, année/région, synopsis, sources, épisodes paginés).
- **Recherche** : multi-sites en parallèle (32 sites max), fusion et déduplication par titre normalisé, historique des 20 dernières recherches.
- **Lecteur** : Media3 ExoPlayer (HLS / DASH / RTMP) et moteur mpv (RTSP, RTMP sur appareils à pages de 16 Ko, sous-titres bitmap), reprise exacte par site + titre + source + épisode, gestion des erreurs par catégorie, vitesse 0,75x–2x mémorisée par site, quatre modes d'image, télécommande / clavier / gestes tactiles, pistes audio, intro/générique avec saut automatique, lecture de l'épisode suivant après 5 s, chiens de garde au démarrage et en mise en mémoire tampon, rattrapage du direct.
- **Sous-titres** : srt / ass / vtt externes (UTF-8 puis GBK), détection automatique des fichiers de même nom, taille 12–44 sp, décalage ±60 s ; sous-titres bitmap PGS / VobSub avec mpv.
- **Direct et guide TV** : m3u / m3u8 / txt, groupes, favoris, test de débit concurrent, tri par latence, saisie numérique de chaîne, deux profils de tampon, grille XMLTV (aujourd'hui et demain, 8 pages de 3 h par jour).
- **Picture-in-picture** : sur mobile (Android 8+), le bouton retour passe en fenêtre flottante 16:9.
- **Favoris, historique, données** : groupes « En cours / Terminé / Abandonné », 60 entrées d'historique, sauvegarde JSON, export CSV / Markdown, nettoyage du cache d'images.
- **Configuration par téléphone** : page web sur le port 8899 avec QR code ; le téléphone pousse l'URL d'API, saisit une recherche à distance et sert de télécommande. Session valable 5 minutes.
- **Réglages** : API, sources directes, EPG, User-Agent, thème (sombre / clair / système), **langue : suivre le système + 11 langues (English, 简体中文, 繁體中文, Français, Deutsch, Español, Português, 日本語, 한국어, Русский, हिन्दी)**, choix par liste déroulante, appliqué immédiatement et mémorisé, lecture et accueil, gestion des sites, sauvegarde, état, stockage, à propos.
- **Confidentialité** : historique, favoris, réglages et journaux de crash restent sur l'appareil ; aucune statistique ni publicité ; aucune permission contacts / position / stockage.

## Limites

- Sites crawler JS / JAR (`type=3`) et analyse WebView (`parse type=0`) : non pris en charge.
- mpv nécessite Android 8.0+ et des ABI complètes ; sinon retour automatique à ExoPlayer.
- DLNA, profils multi-utilisateurs : non implémentés. Métadonnées TMDB : désactivées par défaut (opt-in).

## Installation

Deux paquets sont publiés dans les Releases :

- `TVboxOS-TV-*.apk` : TV / box, lanceur Leanback, paysage + télécommande.
- `TVboxOS-Mobile-*.apk` : téléphone / tablette, lanceur normal, portrait + gestes.

Les deux partagent la même couche de données et le même lecteur. Sans keystore de release configuré, la signature de débogage est utilisée (usage personnel / test).

## Compilation

JDK 17 et Android SDK 34 requis.

```bash
./gradlew :app:assembleTvRelease :app:assembleMobileRelease
./gradlew :app:testTvDebugUnitTest
./gradlew :app:lintTvDebug
```

## Confidentialité

Le projet ne collecte et n'envoie aucune information personnelle. Toutes les données restent dans le répertoire privé de l'application ; les requêtes réseau sont initiées par vos actions vers les adresses tierces que vous avez saisies.

## Avertissement

Ce projet est une **coque de lecture générique sans aucun contenu** : il n'héberge, ne recommande et n'indexe aucune œuvre, aucun flux ni aucune adresse d'API, et n'exécute aucun script crawler tiers. Utilisez-le uniquement dans le respect de la loi et connectez uniquement des sources que vous êtes **légalement autorisé à consulter**. La légalité des sources tierces relève de leurs opérateurs et de vous-même. Installez uniquement depuis les Releases de ce dépôt ou le site officiel. Le logiciel est fourni « en l'état », sans garantie, sous licence MIT ; les conditions complètes (y compris la version anglaise et chinoise) figurent dans [`DISCLAIMER.md`](DISCLAIMER.md).

## Licence

MIT License, voir [LICENSE](LICENSE). Documentation complète en chinois : [README.md](README.md) · en anglais : [README.en.md](README.en.md).