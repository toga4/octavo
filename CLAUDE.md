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
- Android と iOS で違う処理は、`commonMain` の interface に `androidMain` の実装を渡す。`expect` / `actual` の class は Beta の警告でビルドが失敗する
- `iosArm64` と `iosSimulatorArm64` は、共通のコードが Android に依存していないことを CI で確かめるために宣言している。iOS のアプリはまだ無い
- `jvm` は、Android SDK の無い環境でテストと画面の描画を動かすためのターゲットで、アプリは無い

## ビルドとテスト

JDK 21 だけで、整形・共通のコードのコンパイルとテスト・画面の描画ができる。

```bash
./gradlew formatKotlin :shared:jvmTest
```

Android のコンパイル・lint・Robolectric のテストには Android SDK が要る。
手元に無いときは、Draft PR を作って CI の結果で確かめる。

```bash
./gradlew lintKotlin :androidApp:lintRelease :shared:testAndroidHostTest :shared:jvmTest :shared:compileKotlinIosSimulatorArm64 :androidApp:assembleRelease
```

- `shared/src/commonTest`: UI を使わないロジックのテスト。Android と JVM の両方で動く
- `shared/src/androidHostTest`: Robolectric で動かす UI のテスト
- `shared/src/jvmTest`: 画面を `shared/build/screens/` に画像で描く。画面を変えたら画像を見る。CI は成果物の `screens` に置く
- R8 で最適化した APK の起動は、PR に `smoke` ラベルを付けてから push すると、CI がエミュレータで確かめる。シリアライズや依存を変えたときに付ける
- Kotlin と Android lint の警告は、ビルドの失敗にする

## 依存の版

- Kotlin・AGP・Gradle は、[Kotlin の互換表](https://kotlinlang.org/docs/gradle-configure-project.html)が正式に対応する範囲で上げる。Dependabot の PR が範囲を超えていたら、互換表が追いつくまで待つ
- Compose Multiplatform を上げるときは、リリースノートで `compileSdk` の下限を確かめる
- GitHub Actions の `uses:` はタグで書き、`gh actions-lock --no-interactive` で `.github/workflows/actions.lock` を更新する

## リリース

main に push すると、`.github/workflows/ci.yaml` が APK に署名して Releases に置く。
PR でも同じ鍵で署名し、APK を CI の成果物に置く。Dependabot の PR では署名しない。

- `versionCode` は `ci.yaml` の実行番号で、main と PR で共通に増える。そのため、PR の APK を入れた端末にも、後から main の APK を上書きできる。ワークフローのファイル名を変えると番号が 1 に戻り、端末のアプリを更新できなくなる
- 署名鍵は Actions の Secret (`SIGNING_KEYSTORE_BASE64`・`SIGNING_KEYSTORE_PASSWORD`) にある。別の鍵で署名すると端末のアプリを更新できなくなるため、CI は証明書のハッシュを照合する
