<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Android プレーヤーシェル · 自分で用意したソース · TV とスマホ</b></p>

<p align="center">TVBox API · ライブ / 番組表 · オフラインダウンロード · 字幕 · mpv エンジン · LAN リモコン</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <b>日本語</b> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Android プレーヤーシェル · 自分で用意したソース · TV とスマホ</b></p>

<p align="center">TVBox API · ライブ / 番組表 · オフラインダウンロード · 字幕 · mpv エンジン · LAN リモコン</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <b>日本語</b> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <a href="README.hi.md">हिन्दी</a>
</p>

---

Kotlin + Jetpack Compose で書かれた Android 向け動画プレーヤーシェル。1 つのコードベースから **TV 版**と**スマホ版**を生成します。

再生機能だけを提供します。動画コンテンツ・ライブソース・API アドレスは一切内蔵せず、推奨もしません。自分でインポートした TVBox API / m3u を入れて初めてコンテンツが表示されます。

公式サイト・ダウンロード：https://looomix.github.io/TVboxOS/ ｜ 現在のバージョン 1.7.4 ｜ MIT License

## 機能

- **API**：TVBox 単一リポジトリ／複数リポジトリ JSON（`urls`）対応。並列取得（最大 24 リポジトリ）、ホワイトリスト検証、失敗時は前回キャッシュにフォールバック、貼り付けまたは LAN の QR コードでインポート、初回起動時に 1 日 1 回サイレント更新。
- **ホームとブラウズ**：Hero、続きを見る、サイト一覧グリッド、サイトのピン留め／非表示、サイトごとの失敗回数表示、カテゴリ別ページング、詳細ページ（ポスター、評価、年・地域、あらすじ、ソース、エピソードのページング）。
- **検索**：複数サイト並列検索（最大 32 サイト）、正規化タイトルで統合・重複排除、直近 20 件の検索履歴。
- **プレーヤー**：Media3 ExoPlayer（HLS / DASH / RTMP）と mpv エンジン（RTSP、16 KB ページ端末での RTMP、ビットマップ字幕）、サイト＋作品＋ソース＋話数単位の正確な続き再生、エラー種別ごとの復旧、再生速度 0.75x〜2x（サイト別に記憶）、4 つの画面モード、リモコン／キーボード／タッチ操作、音声トラック、イントロ・アウトロの自動スキップ、5 秒後に次の話へ、起動・バッファ用ウォッチドッグ、ライブ追従。
- **字幕**：外部 srt / ass / vtt（UTF-8 → GBK 自動再試行）、同名ファイルの自動検出、文字サイズ 12〜44 sp、遅延 ±60 秒。PGS / VobSub のビットマップ字幕は mpv で表示。
- **ライブ TV と番組表**：m3u / m3u8 / txt、グループ、お気に入り、並列スピードテスト、遅延順ソート、数字キーでのチャンネル選択、2 段階のバッファ、XMLTV 番組表（今日・明日、1 日 8 ページ×3 時間）。
- **ピクチャーインピクチャー**：スマホ（Android 8+）では再生中に戻るを押すと 16:9 のフローティングウィンドウへ。
- **お気に入り・履歴・データ**：視聴中／視聴済み／中断のグループ、履歴 60 件、JSON バックアップ、CSV / Markdown エクスポート、画像キャッシュの削除。
- **スマホで TV を設定**：ポート 8899 の Web ページと QR コード。スマホから API URL の送信、検索語の遠隔入力、リモコン操作が可能。セッションは 5 分で失効。
- **設定**：API、ライブソース、EPG、User-Agent、テーマ（ダーク／ライト／システム）、**言語：システムに従う＋11 言語（English、简体中文、繁體中文、Français、Deutsch、Español、Português、日本語、한국어、Русский、हिन्दी）**、ドロップダウンで選択し即時反映・記憶、再生とホーム、サイト管理、バックアップ、動作状況、ストレージ、このアプリについて。
- **プライバシー**：履歴・お気に入り・設定・クラッシュログは端末内のみ。解析 SDK・広告 SDK なし。連絡先／位置情報／ストレージ権限は要求しません。

## 制限

- JS / JAR クローラーサイト（`type=3`）、WebView スニッフィング（`parse type=0`）は非対応。
- mpv は Android 8.0 以上かつ完全な ABI が必要。満たさない場合は ExoPlayer に自動で戻ります。
- DLNA、複数ユーザープロファイルは未実装。TMDB メタデータは既定でオフ（任意で有効化）。

## インストール

Releases には 2 つのパッケージがあります。

- `TVboxOS-TV-*.apk`：TV / TV ボックス向け。Leanback ランチャー、横画面＋リモコン。
- `TVboxOS-Mobile-*.apk`：スマホ / タブレット向け。通常ランチャー、縦画面＋ジェスチャー。

両者は同じデータ層とプレーヤーを共有します。リリース用 keystore 未設定時はデバッグ署名になります（個人利用・テスト向け）。

## ビルド

JDK 17 と Android SDK 34 が必要です。

```bash
./gradlew :app:assembleTvRelease :app:assembleMobileRelease
./gradlew :app:testTvDebugUnitTest
./gradlew :app:lintTvDebug
```

## プライバシー

本プロジェクトは個人情報を収集・送信しません。すべてのデータはアプリのプライベート領域に保存され、ネットワーク通信はあなたの操作により、あなたが入力した第三者アドレスへ直接送られます。

## 免責事項

本プロジェクトは**コンテンツを含まない汎用再生シェル**です。作品・ライブ配信・API アドレスを内蔵・ホスト・推奨・索引せず、第三者のクローラースクリプトも実行しません。法令の範囲内で使用し、**合法的にアクセスする権利のある**ソースのみを接続してください。第三者のソースの合法性・安全性はその運営者および利用者の責任です。本リポジトリの Releases または公式サイトからのみインストールしてください。本ソフトウェアは「現状のまま」無保証で提供され、MIT ライセンスに従います。完全な条項（英語・中国語）は [`DISCLAIMER.md`](DISCLAIMER.md) をご覧ください。

## ライセンス

MIT License。[LICENSE](LICENSE) を参照。詳細ドキュメント（中国語）：[README.md](README.md) ／（英語）：[README.en.md](README.en.md)。