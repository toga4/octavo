# Octavo

Android 用の GitHub クライアント。
Issue を書いてから PR をレビューしてマージするまでの開発の流れを、ブラウザに移らずに進められる。
差分とレビューの読みやすさを大事にしている。

Kotlin Multiplatform と Compose Multiplatform で書いている。
現状は Android のみに対応している。

GitHub の公式アプリではない。

名前は、紙を八つ折りにした本の判型の octavo から取った。

## 今はまだ作らないもの

後から作ることはある。

- 端末への通知の配信
- Mac で動くサーバーを経由した、開発ツールへの直接の送信
- GitHub にあるリポジトリ・organization・利用者の設定を変える画面
- 2 つ以上のファイルにまたがるコードの編集
- GitHub Actions のキャッシュ・ランナー・使用量の管理
- Package の版を消す操作。間違えて消すと、戻せないことがある

## インストール

Android 12 以上の端末のブラウザで GitHub にログインし、最新の [Release](https://github.com/toga4/octavo/releases) の APK をダウンロードして開く。
main に入れる前の変更は、PR の CI の成果物にある APK で試せる。

## 開発

| 知りたいこと | 見る場所 |
|---|---|
| 今の挙動と仕様 | コードとテスト |
| 決めたことと、その経緯 | [Issue](https://github.com/toga4/octavo/issues?q=is%3Aissue) と [PR](https://github.com/toga4/octavo/pulls?q=is%3Apr) |
| 進め方・設計の決まり・ビルドとテスト | [CLAUDE.md](CLAUDE.md) |
| 画面のデザイン | [design](design) |
| 同梱するソフトウェアと書体のライセンス | [licenses](licenses) |
