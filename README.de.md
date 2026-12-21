<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Android-Medienplayer-Hülle · eigene Quellen · TV & Smartphone</b></p>

<p align="center">TVBox-API · Live-TV / EPG · Offline-Downloads · Untertitel · mpv-Engine · LAN-Fernbedienung</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <b>Deutsch</b> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Android-Medienplayer-Hülle · eigene Quellen · TV & Smartphone</b></p>

<p align="center">TVBox-API · Live-TV / EPG · Offline-Downloads · Untertitel · mpv-Engine · LAN-Fernbedienung</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <b>Deutsch</b> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

Eine Android-Medienplayer-Hülle in Kotlin + Jetpack Compose: eine Codebasis erzeugt die **TV-** und die **Smartphone-Version**.

Sie bietet nur die Wiedergabe. Keine Inhalte, Live-Quellen oder API-Adressen sind integriert oder empfohlen – Inhalte erscheinen erst nach dem Import einer eigenen TVBox-API / m3u.

Website und Downloads: https://looomix.github.io/TVboxOS/ ｜ Aktuelle Version 1.7.4 ｜ MIT-Lizenz

## Funktionen

- **API**: TVBox-JSON mit einem oder mehreren Repos (`urls`), paralleles Laden (max. 24 Unter-Repos), Whitelist-Prüfung, Rückfall auf den letzten Cache bei Fehlern, Import per Einfügen oder LAN-QR-Code, tägliche stille Aktualisierung beim ersten Start.
- **Startseite & Browsen**: Hero, „Weiterschauen“, Raster der Seiten, Anheften / Ausblenden von Seiten, Fehlerzähler je Seite, Kategorien mit Seitenblättern, vollständige Detailseite (Poster, Bewertung, Jahr/Region, Handlung, Quellen, Folgen mit Seitenblättern).
- **Suche**: parallele Suche auf mehreren Seiten (max. 32), Zusammenführung und Deduplizierung nach normalisiertem Titel, Verlauf der letzten 20 Suchanfragen.
- **Player**: Media3 ExoPlayer (HLS / DASH / RTMP) und mpv-Engine (RTSP, RTMP auf 16-KB-Seiten-Geräten, Bitmap-Untertitel), exakte Fortsetzung nach Seite + Titel + Quelle + Folge, Fehlerbehandlung nach Kategorie, Geschwindigkeit 0,75x–2x je Seite gemerkt, vier Bildmodi, Fernbedienung / Tastatur / Touch-Gesten, Tonspuren, Intro/Outro mit automatischem Überspringen, nächste Folge nach 5 s, Start- und Puffer-Watchdogs, Live-Nachführung.
- **Untertitel**: externe srt / ass / vtt (UTF-8, dann GBK), automatische Erkennung gleichnamiger Dateien, Größe 12–44 sp, Versatz ±60 s; PGS-/VobSub-Bitmap-Untertitel mit mpv.
- **Live-TV & TV-Zeitung**: m3u / m3u8 / txt, Gruppen, Favoriten, paralleler Geschwindigkeitstest, Sortierung nach Latenz, numerische Kanalwahl, zwei Puffermodi, XMLTV-Raster (heute und morgen, 8 Seiten à 3 h pro Tag).
- **Bild-in-Bild**: auf Smartphones (Android 8+) öffnet die Zurück-Taste ein 16:9-Systemfenster.
- **Favoriten, Verlauf, Daten**: Gruppen „Läuft / Beendet / Abgebrochen“, 60 Verlaufseinträge, JSON-Sicherung, CSV-/Markdown-Export, Bild-Cache leeren.
- **Konfiguration per Smartphone**: Webseite auf Port 8899 mit QR-Code; das Smartphone sendet die API-URL, tippt Suchbegriffe remote und dient als Fernbedienung. Sitzung 5 Minuten gültig.
- **Einstellungen**: API, Live-Quellen, EPG, User-Agent, Design (dunkel / hell / System), **Sprache: System folgen + 11 Sprachen (English, 简体中文, 繁體中文, Français, Deutsch, Español, Português, 日本語, 한국어, Русский, हिन्दी)**, Auswahl per Dropdown, sofort wirksam und gespeichert, Wiedergabe & Startseite, Seitenverwaltung, Sicherung, Status, Speicher, Über.
- **Datenschutz**: Verlauf, Favoriten, Einstellungen und Absturzprotokolle bleiben auf dem Gerät; keine Statistik- oder Werbe-SDKs; keine Kontakte-/Standort-/Speicherberechtigungen.

## Grenzen

- JS-/JAR-Crawler-Seiten (`type=3`) und WebView-Sniffing (`parse type=0`) werden nicht unterstützt.
- mpv benötigt Android 8.0+ und vollständige Geräte-ABIs; sonst automatischer Rückfall auf ExoPlayer.
- DLNA und Mehrbenutzerprofile: nicht implementiert. TMDB-Metadaten: standardmäßig aus (Opt-in).

## Installation

Releases enthalten zwei Pakete:

- `TVboxOS-TV-*.apk`: TV / Box, Leanback-Launcher, Querformat + Fernbedienung.
- `TVboxOS-Mobile-*.apk`: Smartphone / Tablet, normaler Launcher, Hochformat + Gesten.

Beide teilen dieselbe Datenschicht und denselben Player. Ohne Release-Keystore wird mit Debug-Signatur signiert (für Eigenbedarf und Tests).

## Bauen

JDK 17 und Android SDK 34 erforderlich.

```bash
./gradlew :app:assembleTvRelease :app:assembleMobileRelease
./gradlew :app:testTvDebugUnitTest
./gradlew :app:lintTvDebug
```

## Datenschutz

Das Projekt erhebt und überträgt keine personenbezogenen Daten. Alle Daten bleiben im privaten App-Verzeichnis; Netzwerkanfragen entstehen nur durch Ihre Aktionen an die von Ihnen eingegebenen Drittadressen.

## Haftungsausschluss

Dieses Projekt ist eine **allgemeine Wiedergabehülle ohne jegliche Inhalte**: Es hostet, empfiehlt oder indexiert keine Filme, Livestreams oder API-Adressen und führt keine Dritt-Crawler-Skripte aus. Nutzen Sie es nur im gesetzlich zulässigen Rahmen und verbinden Sie nur Quellen, auf die Sie **rechtmäßig zugreifen dürfen**. Für Rechtmäßigkeit und Sicherheit von Drittquellen haften deren Betreiber und Sie selbst. Installieren Sie nur aus den Releases dieses Repos oder von der offiziellen Website. Die Software wird „wie besehen“ ohne Gewährleistung unter der MIT-Lizenz bereitgestellt; die vollständigen Bedingungen (englisch und chinesisch) stehen in [`DISCLAIMER.md`](DISCLAIMER.md).

## Lizenz

MIT-Lizenz, siehe [LICENSE](LICENSE). Vollständige Dokumentation auf Chinesisch: [README.md](README.md) · auf Englisch: [README.en.md](README.en.md).