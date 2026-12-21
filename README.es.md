<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Carcasa de reproductor Android · tus propias fuentes · TV y móvil</b></p>

<p align="center">API TVBox · Directo / EPG · Descargas sin conexión · Subtítulos · motor mpv · mando por LAN</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <b>Español</b> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Carcasa de reproductor Android · tus propias fuentes · TV y móvil</b></p>

<p align="center">API TVBox · Directo / EPG · Descargas sin conexión · Subtítulos · motor mpv · mando por LAN</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <b>Español</b> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

Carcasa de reproductor multimedia para Android, escrita en Kotlin + Jetpack Compose: un solo código genera la versión **TV** y la versión **móvil**.

Solo ofrece reproducción: no incluye, aloja ni recomienda contenidos, fuentes en directo ni direcciones de API. El contenido aparece únicamente tras importar tu propia API de TVBox / m3u.

Web y descargas: https://looomix.github.io/TVboxOS/ ｜ Versión actual 1.7.4 ｜ Licencia MIT

## Funciones

- **API**: JSON de TVBox de un repositorio o varios (`urls`), carga en paralelo (hasta 24 subrepositorios), validación por lista blanca, vuelta a la última caché si falla, importación pegando texto o con código QR en la red local, actualización silenciosa una vez al día al primer inicio.
- **Inicio y navegación**: Hero, «Seguir viendo», cuadrícula de sitios, anclar / ocultar sitios, contador de fallos por sitio, navegación por categorías con paginación, página de detalle completa (póster, nota, año/región, sinopsis, fuentes, episodios paginados).
- **Búsqueda**: multi-sitio en paralelo (hasta 32 sitios), fusión y deduplicación por título normalizado, historial de las últimas 20 búsquedas.
- **Reproductor**: Media3 ExoPlayer (HLS / DASH / RTMP) y motor mpv (RTSP, RTMP en dispositivos de páginas de 16 KB, subtítulos de mapa de bits), reanudación exacta por sitio + título + fuente + episodio, errores tratados por categoría, velocidad 0,75x–2x recordada por sitio, cuatro modos de imagen, mando / teclado / gestos táctiles, pistas de audio, intro/outro con salto automático, siguiente episodio tras 5 s, perros guardianes de arranque y búfer, seguimiento del directo.
- **Subtítulos**: srt / ass / vtt externos (UTF-8 y luego GBK), detección automática de archivos con el mismo nombre, tamaño 12–44 sp, desfase ±60 s; subtítulos de mapa de bits PGS / VobSub con mpv.
- **TV en directo y guía**: m3u / m3u8 / txt, grupos, favoritos, prueba de velocidad concurrente, orden por latencia, entrada numérica de canal, dos perfiles de búfer, parrilla XMLTV (hoy y mañana, 8 páginas de 3 h al día).
- **Imagen en imagen**: en móviles (Android 8+), el botón atrás abre una ventana flotante 16:9.
- **Favoritos, historial y datos**: grupos «Siguiendo / Visto / Abandonado», 60 entradas de historial, copia JSON, exportación CSV / Markdown, borrado de caché de imágenes.
- **Configuración desde el móvil**: página web en el puerto 8899 con código QR; el móvil envía la URL de la API, escribe búsquedas en remoto y sirve de mando. Sesión válida 5 minutos.
- **Ajustes**: API, fuentes directas, EPG, User-Agent, tema (oscuro / claro / sistema), **idioma: seguir el sistema + 11 idiomas (English, 简体中文, 繁體中文, Français, Deutsch, Español, Português, 日本語, 한국어, Русский, हिन्दी)**, selección desplegable, se aplica al instante y se recuerda; reproducción e inicio, gestión de sitios, copia de seguridad, estado, almacenamiento, acerca de.
- **Privacidad**: historial, favoritos, ajustes y registros de fallos permanecen en el dispositivo; sin SDK de analítica ni publicidad; sin permisos de contactos, ubicación ni almacenamiento.

## Límites

- Sitios rastreadores JS / JAR (`type=3`) y análisis por WebView (`parse type=0`): no compatibles.
- mpv requiere Android 8.0+ y ABI completas; si no, vuelve automáticamente a ExoPlayer.
- DLNA y perfiles multiusuario: no implementados. Metadatos TMDB: desactivados por defecto (opt-in).

## Instalación

Las Releases incluyen dos paquetes:

- `TVboxOS-TV-*.apk`: TV / caja, lanzador Leanback, horizontal + mando.
- `TVboxOS-Mobile-*.apk`: móvil / tableta, lanzador normal, vertical + gestos.

Ambos comparten la misma capa de datos y el mismo reproductor. Sin keystore de release se firma con la firma de depuración (uso personal y pruebas).

## Compilación

Requiere JDK 17 y Android SDK 34.

```bash
./gradlew :app:assembleTvRelease :app:assembleMobileRelease
./gradlew :app:testTvDebugUnitTest
./gradlew :app:lintTvDebug
```

## Privacidad

El proyecto no recopila ni sube información personal. Todos los datos quedan en el directorio privado de la app; las peticiones de red las inician tus acciones hacia las direcciones de terceros que introduzcas.

## Descargo de responsabilidad

Este proyecto es una **carcasa de reproducción genérica sin contenido alguno**: no aloja, recomienda ni indexa películas, emisiones ni direcciones de API, y no ejecuta scripts rastreadores de terceros. Úsalo solo dentro de la ley y conecta únicamente fuentes a las que tengas **derecho legal de acceso**. La legalidad y seguridad de fuentes de terceros corresponden a sus operadores y a ti. Instala solo desde las Releases de este repositorio o la web oficial. El software se ofrece «tal cual», sin garantías, bajo licencia MIT; los términos completos (en inglés y chino) están en [`DISCLAIMER.md`](DISCLAIMER.md).

## Licencia

MIT License, véase [LICENSE](LICENSE). Documentación completa en chino: [README.md](README.md) · en inglés: [README.en.md](README.en.md).