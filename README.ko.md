<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Android 플레이어 셸 · 직접 준비한 소스 · TV와 스마트폰</b></p>

<p align="center">TVBox API · 라이브 / 편성표 · 오프라인 다운로드 · 자막 · mpv 엔진 · LAN 리모컨</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <b>한국어</b> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Android 플레이어 셸 · 직접 준비한 소스 · TV와 스마트폰</b></p>

<p align="center">TVBox API · 라이브 / 편성표 · 오프라인 다운로드 · 자막 · mpv 엔진 · LAN 리모컨</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <b>한국어</b> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

Kotlin + Jetpack Compose로 작성된 Android 미디어 플레이어 셸입니다. 하나의 코드베이스로 **TV 버전**과 **모바일 버전**을 만듭니다.

재생 기능만 제공합니다. 영상 콘텐츠, 라이브 소스, API 주소를 포함하거나 추천하지 않으며, 직접 가져온 TVBox API / m3u를 넣어야 콘텐츠가 나타납니다.

웹사이트 및 다운로드: https://looomix.github.io/TVboxOS/ ｜ 현재 버전 1.7.4 ｜ MIT License

## 기능

- **API**: TVBox 단일/다중 저장소 JSON(`urls`), 병렬 가져오기(최대 24개), 화이트리스트 검증, 실패 시 마지막 캐시로 폴백, 붙여넣기 또는 LAN QR 코드로 가져오기, 첫 실행 시 매일 1회 자동 업데이트.
- **홈 및 탐색**: Hero, 이어 보기, 사이트 그리드, 사이트 고정/숨기기, 사이트별 실패 횟수 표시, 카테고리 페이징, 상세 페이지(포스터, 평점, 연도/지역, 줄거리, 소스, 에피소드 페이징).
- **검색**: 여러 사이트 병렬 검색(최대 32개), 정규화 제목으로 병합·중복 제거, 최근 검색 20건.
- **플레이어**: Media3 ExoPlayer(HLS / DASH / RTMP)와 mpv 엔진(RTSP, 16KB 페이지 기기의 RTMP, 비트맵 자막), 사이트+제목+소스+회차 단위 정확한 이어 보기, 오류 유형별 복구, 재생 속도 0.75x~2x(사이트별 기억), 4가지 화면 모드, 리모컨/키보드/터치 제스처, 오디오 트랙, 인트로/아웃트로 자동 건너뛰기, 5초 후 다음 회차, 시작·버퍼링 와치독, 라이브 따라잡기.
- **자막**: 외부 srt / ass / vtt(UTF-8 → GBK 재시도), 같은 이름 파일 자동 탐색, 글자 크기 12~44sp, 지연 ±60초. PGS / VobSub 비트맵 자막은 mpv로 표시.
- **라이브 TV 및 편성표**: m3u / m3u8 / txt, 그룹, 즐겨찾기, 동시 속도 테스트, 지연순 정렬, 숫자키 채널 입력, 두 단계 버퍼, XMLTV 편성표(오늘·내일, 하루 8페이지×3시간).
- **PIP**: 휴대폰(Android 8+)에서 재생 중 뒤로 가기를 누르면 16:9 시스템 창으로 전환됩니다.
- **즐겨찾기·기록·데이터**: 시청 중/완료/중단 그룹, 기록 60건, JSON 백업, CSV / Markdown 내보내기, 이미지 캐시 정리.
- **휴대폰으로 TV 설정**: 8899 포트 웹 페이지와 QR 코드. 휴대폰에서 API URL 전송, 검색어 원격 입력, 리모컨 조작 가능. 세션은 5분 후 만료.
- **설정**: API, 라이브 소스, EPG, User-Agent, 테마(다크/라이트/시스템), **언어: 시스템 따르기 + 11개 언어(English, 简体中文, 繁體中文, Français, Deutsch, Español, Português, 日本語, 한국어, Русский, हिन्दी)**, 드롭다운 선택 후 즉시 적용·기억, 재생과 홈, 사이트 관리, 백업, 상태, 저장공간, 앱 정보.
- **개인정보**: 기록, 즐겨찾기, 설정, 충돌 로그는 기기에만 저장. 분석·광고 SDK 없음. 연락처/위치/저장소 권한을 요청하지 않습니다.

## 제한

- JS / JAR 크롤러 사이트(`type=3`), WebView 스니핑(`parse type=0`)은 지원하지 않습니다.
- mpv는 Android 8.0+ 및 전체 ABI가 필요하며, 충족하지 않으면 자동으로 ExoPlayer로 돌아갑니다.
- DLNA, 다중 사용자 프로필은 미구현. TMDB 메타데이터는 기본 꺼짐(선택 활성화).

## 설치

Releases에 두 가지 패키지가 있습니다.

- `TVboxOS-TV-*.apk`: TV / TV 박스용. Leanback 런처, 가로 화면 + 리모컨.
- `TVboxOS-Mobile-*.apk`: 휴대폰 / 태블릿용. 일반 런처, 세로 화면 + 제스처.

두 패키지는 같은 데이터 계층과 플레이어를 공유합니다. 릴리스 keystore가 없으면 디버그 서명을 사용합니다(개인용/테스트용).

## 빌드

JDK 17과 Android SDK 34가 필요합니다.

```bash
./gradlew :app:assembleTvRelease :app:assembleMobileRelease
./gradlew :app:testTvDebugUnitTest
./gradlew :app:lintTvDebug
```

## 개인정보

이 프로젝트는 개인정보를 수집하거나 업로드하지 않습니다. 모든 데이터는 앱 전용 디렉터리에 저장되며, 네트워크 요청은 사용자의 조작으로 사용자가 입력한 제3자 주소로만 전송됩니다.

## 면책 조항

이 프로젝트는 **콘텐츠가 없는 범용 재생 셸**입니다. 작품, 라이브 방송, API 주소를 포함·호스팅·추천·색인하지 않으며 제3자 크롤러 스크립트를 실행하지 않습니다. 법이 허용하는 범위에서 사용하고 **법적으로 접근 권한이 있는** 소스만 연결하세요. 제3자 소스의 적법성과 안전성은 해당 운영자와 사용자 본인의 책임입니다. 이 저장소의 Releases 또는 공식 웹사이트에서만 설치하세요. 소프트웨어는 "있는 그대로" 보증 없이 MIT 라이선스로 제공됩니다. 전체 약관(영문·중문)은 [`DISCLAIMER.md`](DISCLAIMER.md)를 참조하세요.

## 라이선스

MIT License, [LICENSE](LICENSE) 참조. 전체 문서(중국어): [README.md](README.md) · (영어): [README.en.md](README.en.md).