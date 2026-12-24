# Octavo

作る機能と設計の決まりは [README.md](README.md) にある。

## 構成

| モジュール | 内容 |
|---|---|
| `shared` | UI とロジック。Android と iOS で共通のコードを `commonMain` に書く |
| `androidApp` | Android の入口。`MainActivity`・マニフェスト・アイコン・リリースの設定だけを置く |

- 機能は `shared` の `dev.clomie.octavo.feature.<機能名>` パッケージに、複数の機能が使う部品は `dev.clomie.octavo.core.<部品名>` パッケージに置く
- 機能のパッケージから、別の機能のパッケージを参照しない。後でモジュールに分けられるようにするためである
- モジュールは、ビルドの時間か依存の向きで困ってから分ける
- `iosArm64` と `iosSimulatorArm64` は、共通のコードが Android に依存していないことを CI で確かめるために宣言している。iOS のアプリはまだ無い

## ビルドとテスト

JDK 21 と Android SDK が要る。
手元に無いときは、Draft PR を作って CI の結果で確かめる。

```bash
./gradlew lintKotlin :androidApp:lintRelease :shared:testAndroidHostTest :shared:compileKotlinIosSimulatorArm64 :androidApp:assembleRelease
```

- `./gradlew formatKotlin`: ktlint で整形する。JDK だけで動き、Android SDK は要らない
- `:shared:testAndroidHostTest`: Compose の UI テストを Robolectric で実行する。テストは `shared/src/androidHostTest` に置く
- Kotlin と Android lint の警告は、ビルドの失敗にする

## 依存の版

- Kotlin・AGP・Gradle は、[Kotlin の互換表](https://kotlinlang.org/docs/gradle-configure-project.html)が正式に対応する範囲で上げる。Dependabot の PR が範囲を超えていたら、互換表が追いつくまで待つ
- Compose Multiplatform を上げるときは、リリースノートで `compileSdk` の下限を確かめる
- GitHub Actions の `uses:` はタグで書き、`gh actions-lock --no-interactive` で `.github/workflows/actions.lock` を更新する

## リリース

main に push すると、`.github/workflows/ci.yaml` が APK に署名して Releases に置く。

- `versionCode` は main のコミット数である。main の履歴を書き換えると数が減り、端末のアプリを更新できなくなるため、main に force push しない
- 署名鍵は Actions の Secret (`SIGNING_KEYSTORE_BASE64`・`SIGNING_KEYSTORE_PASSWORD`) にある。別の鍵で署名すると端末のアプリを更新できなくなるため、CI は証明書のハッシュを照合する
