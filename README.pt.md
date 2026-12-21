<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Capa de reprodutor Android · suas próprias fontes · TV e celular</b></p>

<p align="center">API TVBox · Ao vivo / EPG · Downloads offline · Legendas · motor mpv · controle por LAN</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <b>Português</b> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Capa de reprodutor Android · suas próprias fontes · TV e celular</b></p>

<p align="center">API TVBox · Ao vivo / EPG · Downloads offline · Legendas · motor mpv · controle por LAN</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <b>Português</b> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

Capa de reprodutor de mídia para Android, escrita em Kotlin + Jetpack Compose: um único código gera a versão **TV** e a versão **móvel**.

Oferece apenas reprodução: não inclui, hospeda nem recomenda conteúdos, fontes ao vivo ou endereços de API. O conteúdo só aparece depois de importar sua própria API TVBox / m3u.

Site e downloads: https://looomix.github.io/TVboxOS/ ｜ Versão atual 1.7.4 ｜ Licença MIT

## Recursos

- **API**: JSON TVBox de repositório único ou múltiplo (`urls`), busca em paralelo (até 24 sub-repositórios), validação por lista branca, retorno ao último cache em caso de falha, importação colando ou por QR code na rede local, atualização silenciosa uma vez por dia na primeira abertura.
- **Início e navegação**: Hero, «Continuar assistindo», grade de sites, fixar / ocultar sites, contador de falhas por site, categorias com paginação, página de detalhes completa (pôster, nota, ano/região, sinopse, fontes, episódios paginados).
- **Busca**: vários sites em paralelo (até 32), fusão e deduplicação por título normalizado, histórico das últimas 20 buscas.
- **Player**: Media3 ExoPlayer (HLS / DASH / RTMP) e motor mpv (RTSP, RTMP em aparelhos com páginas de 16 KB, legendas bitmap), retomada exata por site + título + fonte + episódio, erros tratados por categoria, velocidade 0,75x–2x memorizada por site, quatro modos de imagem, controle remoto / teclado / gestos, faixas de áudio, intro/outro com salto automático, próximo episódio após 5 s, watchdogs de início e buffer, acompanhamento do ao vivo.
- **Legendas**: srt / ass / vtt externos (UTF-8 e depois GBK), busca automática de arquivos com o mesmo nome, tamanho 12–44 sp, atraso ±60 s; legendas bitmap PGS / VobSub com mpv.
- **TV ao vivo e guia**: m3u / m3u8 / txt, grupos, favoritos, teste de velocidade concorrente, ordenação por latência, entrada numérica de canal, dois perfis de buffer, grade XMLTV (hoje e amanhã, 8 páginas de 3 h por dia).
- **Picture-in-picture**: em celulares (Android 8+), o botão voltar abre uma janela flutuante 16:9.
- **Favoritos, histórico e dados**: grupos «Assistindo / Concluído / Abandonado», 60 itens de histórico, backup JSON, exportação CSV / Markdown, limpeza do cache de imagens.
- **Configuração pelo celular**: página web na porta 8899 com QR code; o celular envia a URL da API, digita buscas remotamente e serve de controle. Sessão válida por 5 minutos.
- **Ajustes**: API, fontes ao vivo, EPG, User-Agent, tema (escuro / claro / sistema), **idioma: seguir o sistema + 11 idiomas (English, 简体中文, 繁體中文, Français, Deutsch, Español, Português, 日本語, 한국어, Русский, हिन्दी)**, escolha em lista suspensa, aplicada na hora e memorizada; reprodução e início, gerenciar sites, backup, status, armazenamento, sobre.
- **Privacidade**: histórico, favoritos, ajustes e logs de falha ficam no aparelho; sem SDK de análise ou anúncios; sem permissões de contatos, localização ou armazenamento.

## Limites

- Sites raspadores JS / JAR (`type=3`) e análise por WebView (`parse type=0`): não suportados.
- mpv exige Android 8.0+ e ABIs completas; caso contrário volta automaticamente ao ExoPlayer.
- DLNA e perfis multiusuário: não implementados. Metadados TMDB: desligados por padrão (opt-in).

## Instalação

As Releases trazem dois pacotes:

- `TVboxOS-TV-*.apk`: TV / TV box, launcher Leanback, paisagem + controle remoto.
- `TVboxOS-Mobile-*.apk`: celular / tablet, launcher comum, retrato + gestos.

Ambos compartilham a mesma camada de dados e o mesmo player. Sem keystore de release, usa-se a assinatura de depuração (uso pessoal e testes).

## Compilação

Requer JDK 17 e Android SDK 34.

```bash
./gradlew :app:assembleTvRelease :app:assembleMobileRelease
./gradlew :app:testTvDebugUnitTest
./gradlew :app:lintTvDebug
```

## Privacidade

O projeto não coleta nem envia informações pessoais. Todos os dados ficam no diretório privado do app; as requisições de rede partem das suas ações para os endereços de terceiros que você informar.

## Aviso legal

Este projeto é uma **capa de reprodução genérica sem qualquer conteúdo**: não hospeda, recomenda nem indexa filmes, transmissões ou endereços de API, e não executa scripts raspadores de terceiros. Use apenas dentro da lei e conecte somente fontes que você tem **direito legal de acessar**. A legalidade e segurança de fontes de terceiros são de responsabilidade de seus operadores e sua. Instale apenas pelas Releases deste repositório ou pelo site oficial. O software é fornecido «como está», sem garantias, sob licença MIT; os termos completos (em inglês e chinês) estão em [`DISCLAIMER.md`](DISCLAIMER.md).

## Licença

MIT License, veja [LICENSE](LICENSE). Documentação completa em chinês: [README.md](README.md) · em inglês: [README.en.md](README.en.md).