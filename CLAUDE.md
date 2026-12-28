# Octavo

何のアプリかと、今はまだ作らないものは [README.md](README.md) に、画面のデザインは [design](design) にある。

## 書く場所

同じことを 2 か所に書くと、片方だけを直したときにずれる。次のように分ける。

| 内容 | 書く場所 |
|---|---|
| 今の挙動と仕様 | コードとテスト。文書には書かない |
| 知らずに変えると壊す理由 (GitHub の API に無い機能や、GitHub が断る条件など) | コードのコメント |
| 決めたこと・決めた理由・作らないと決めたこと | Issue か PR |
| 次に作る画面にも当てはめる決まりと、進め方 | この文書。検査か部品のコメントが示している決まりは、重ねて書かない |

README には、何のアプリか・今はまだ作らないもの・インストールの方法・ほかの文書への案内だけを書く。

## 進め方

持ち主は、このリポジトリの設計からマージまでを Claude に任せている。任せているのは、このリポジトリだけである。
会話の記録が無くても続きから始められるように、決めたことと残った作業は、すべてリポジトリと Issue に残す。

- 作業は Issue で管理する。[公式モバイルアプリから移行した後も、使いながら直す](https://github.com/toga4/octavo/issues/328) の sub-issue を、並んでいる順に作る。`gh api repos/toga4/octavo/issues/328/sub_issues --paginate --jq '.[] | "\(.number) \(.state) \(.title)"'` で一覧を見る。1 つの Issue に付けられる sub-issue は 100 件までのため、足せなくなったら、新しい親の Issue を作って開いているものを移し、この文書と README のリンクを替える
- 始める前に、開いている PR を見る。途中の作業は、Draft PR と、その Issue のコメントにある
- PR の本文に `Closes #番号` を書き、マージしたときに Issue が閉じるようにする
- 画面の見た目は、持ち主が Claude に任せている (2026-12-26 から)。作る前の了承は待たず、作った後に画像を見せ、コメントを受けて直す。ただし、持ち主が色について指摘したことに対応するときは、マージの前に、今の色と候補を同じ画面で並べた画像を見せ、了承を得る。`design` とキャンバスは、実装と同じ形に保つ
- 作る機能と要件が Issue に書かれていないときは、作る前に持ち主に確かめる。ただし、推奨がはっきりしていて、後から変えられ、進めてもデメリットの無いことは、確かめずに決めて、作った後に伝える。持ち主のアカウントの許可を増やす・何かを消す・外に公開する・費用がかかる・好みが分かれて作り直しが大きいことは、必ず確かめる。決めたことは、Issue か PR に書く
- 実装のしかたは持ち主に確かめずに決める。PR は Draft で作り、マージしてよいかを尋ねずにマージする。マージした後に、変えた見た目と APK のリンクを伝える。`.github/scripts/land.sh <PR の番号>` で auto-merge を予約し、新しい版ができるまで待つ。CI の `build`・`apk`・`smoke` が成功すると、GitHub がマージする。main の ruleset がこの 3 つを必須にしているため、CI を通っていないコミットは main に入らない。飛ばしたジョブは、成功として扱う
- `smoke` ラベルは、auto-merge を予約する前に付ける。予約した後に付けると、エミュレータで確かめる前にマージすることがある
- 途中でやめるときは、書いたコードを push し、残りの作業と分かったことを Issue のコメントに書く
- 作業中に見つけた、別の不具合や足りない機能は、新しい Issue にする
- このリポジトリは公開している。コード・Issue・PR・コミット文・CI のログと成果物は、だれでも読める。持ち主の勤め先や個人の情報と、実際の PR が写ったスクリーンショットを載せない。持ち主が会話で送った画像・URL・ファイル名も、そのまま書かない。見本には、架空の利用者とリポジトリを使う
- `owner` ラベルの Issue は、持ち主にしかできない作業である
- 実機での確認は、持ち主が使っていて気づいたときに伝えてもらう。新しい版で見てほしい点は、会話で 1、2 個だけ伝え、確かめ方を版ごとに書きためない。壊れていても気づきにくいか、壊れると取り返しがつかず、テストと API では確かめられない点だけを、[画面の操作を実機で確かめる](https://github.com/toga4/octavo/issues/37) に書く。持ち主がチェックを付けた項目は消す。持ち主も同じ本文を変えるため、書き換える直前に読み直す

## 品質

コードの品質は、プロダクトの品質である。

- 後で直す前提の実装を入れない。設計に無理が出たら、機能を足す前に設計を直す
- 不具合や間違いを直すときは、同じ PR に、同じ間違いを事前に見つける仕組みを入れる。型で防ぐ・静的解析・テスト・CI の順に、早く見つかる方法を選ぶ。この文書への追記だけで済ませるのは、機械で見つけられないときに限る
- 単純な作りにし、1 つの役割を持つ小さい部品を組み合わせて作る。抽象化は、今ある重複を無くすときと、OS かテストで実装を替えるときだけに入れ、将来のためには入れない。部品に引数を足して役割を増やす前に、部品を分けられないかを考える
- 同じことをするコードは、同じ書き方にする。より良い書き方に変えるときは、既にある箇所もすべて変える
- 静的解析の指摘を外すときは、対象をその箇所だけに絞り、外してよい理由をコメントに書く

## 構成

| モジュール | 内容 |
|---|---|
| `shared` | UI とロジック。Android と iOS で共通のコードを `commonMain` に書く |
| `androidApp` | Android の入口。`MainActivity`・マニフェスト・アイコン・リリースの設定だけを置く |

- 機能は `shared` の `dev.clomie.octavo.feature.<機能名>` パッケージに、複数の機能が使う部品は `dev.clomie.octavo.core.<部品名>` パッケージに置く
- 機能のパッケージから、別の機能のパッケージを参照しない。共通の部品から、機能のパッケージを参照しない。後でモジュールに分けられるようにするためで、`ArchitectureTest` が確かめる
- モジュールは、ビルドの時間か依存の向きで困ってから分ける
- Android と iOS で違う処理は、`commonMain` の interface に `androidMain` の実装を渡す。`expect` / `actual` の class は Beta の警告でビルドが失敗する
- `iosArm64` と `iosSimulatorArm64` は、共通のコードが Android に依存していないことを CI で確かめるために宣言している。iOS のアプリはまだ無い
- `jvm` は、Android SDK の無い環境でテストと画面の描画を動かすためのターゲットで、アプリは無い

## 画面の書き方

1 つの画面を、次の 4 つに分ける。

| 名前 | 役割 |
|---|---|
| `XxxUiState` | 画面に見せる状態 |
| `XxxViewModel` | 状態を持ち、操作で変える |
| `XxxScreen` | 状態と、操作のラムダだけを受け取って描く |
| `XxxRoute` | `XxxViewModel` と `XxxScreen` をつなぐ |

- 別の画面への移動・ブラウザ・クリップボードは、`XxxRoute` がラムダで受け取る。`App.kt` は画面をつなぐだけにし、画面の状態を持たない
- `XxxViewModel` は、GitHub とのやり取りと端末への保存を `TaskRunner` で実行し、進み具合と失敗を `XxxUiState` の `progress` で見せる。画面を閉じると、`TaskRunner` は読み込みをやめ、利用者が頼んだ変更は最後まで進める
- チェックボックスのように、GitHub の応答を待たずに見せる変更は `InstantChanges` で送る
- 1 つのものを開く画面は、`GitHubClient.titles` が覚えている題名を初めから見せ、読み終えるまでに、見えているものの位置を動かさない。一覧などで題名を読む API は、読んだ題名を `titles.remember` で覚えさせる
- 操作が多い画面は、操作を sealed interface の `XxxAction` にまとめ、`XxxScreen` は 1 つの `onPerform` で受け取る
- GitHub の状態は `GitHubClient.mutate` で変える。GitHub が受け付けなかったときに、失敗として扱うためである
- 新しい権限が要る機能を足すときは、`DeviceFlow` の `SCOPES` に権限を足す。前からログインしている端末では、`GitHubClient.mutate` が、許可を足すように頼んでから変更を送り直す。読み取りでは、許可が足りないことを見せ、利用者がやり直しを押したときだけ `GitHubClient.askingScopes` で頼む
- GraphQL の一覧は `Nodes` で受け取り、続きを読むか、欠けていることを見せるかを、使う所で選ぶ
- `XxxViewModel` には `commonTest` のテストを、`XxxScreen` には `jvmTest` の描画を付ける

### 見た目と言葉

検査で確かめられず、部品を使うだけでは守れない決まりを書く。

- 文言は、読み上げのための文も含めて、GitHub の Web と同じ英語にする。GitHub に無い言葉は、短い英語にする
- 文は、先頭だけを大文字にし、句点を付けない。出来事は、GitHub のタイムラインと同じく、人の名前に続けて小文字で始める
- 時刻は、行の右端では `3h`、人の名前の隣では `3 hours ago` と書く。省いた残りの数は `+2`、押すと残りを見せる行は `Show 2 more` と書く
- 状態は、説明の文より色・アイコン・有効と無効で示す。説明の文・確かめる画面・専用の画面を足す前に、今の画面の中で示せないかを考える
- アイコンだけで意味を示すと、値が空のときに、何の行か分からなくなる。値が空のときの画面も描き、短い名前が要るかを確かめる
- 情報の密度を高くし、文字は GitHub の公式モバイルアプリと同じくらい小さくする。一覧には、知って役に立つことだけを出す。CI の結果なら、失敗だけを示す
- まとまりの境目は、線ではなく背景の色で示す。同じ線が続くと、本文の始まりが分からなくなる
- 黄色は、利用者が付けた印 (選んだ行・書いたコメント・それをコピーするボタン) だけに使う
- 文字とアイコンは、画面の左端から `ScreenEdge` の所で始める。一覧の上のバーは高さをそろえ、タブを切り替えても一覧の始まりを動かさない
- 一覧の上のバーは、左から、何を並べるか (`ViewMenu`)、属性で絞る条件 (`MenuFilter`・`PickFilter`) の順に並べ、並べ替え (`SortMenu`) と言葉での絞り込み (`WordsButton`) を右端に固定する。いつも 1 つを選んでいるものは、絞り込みと見分けられるように `ViewMenu` にする
- 押すと見せ方が切り替わるアイコンは、押した後の見せ方を示す。入と切を色で見分けるボタンと、文字を添えたボタンは、今の状態を見せる
- 画面を GitHub の URL と対応させ、右上の共有のボタンで、見ている場所の URL を送れるようにする。対応する画面がまだ無い URL と、アプリで見られないものは、その場所からブラウザで開く
- 特定のリポジトリの構成や運用に合わせた規則を、アプリに入れない

## ビルドとテスト

push する前に、CI と同じ検査をすべて実行する。
JDK 21・Android SDK・[uv](https://docs.astral.sh/uv/) が要る。

```bash
./gradlew verify
```

Android SDK の無い環境では、次のコマンドでできる検査をすべて実行し、残りを Draft PR の CI で確かめる。

```bash
./gradlew verifyWithoutAndroidSdk
```

| 検査 | 確かめること | Android SDK |
|---|---|---|
| ktlint | 整形と Compose の書き方 | 不要 |
| detekt | 複雑さと誤りやすい書き方。`androidMain` と `androidApp` で型を調べる規則には、Android SDK が要る | 一部で必要 |
| `jvmTest` | ロジックのテスト・画面の描画・パッケージの依存の向き・GraphQL の問い合わせが GitHub のスキーマに合うこと | 不要 |
| iOS 向けのコンパイル | 共通のコードが Android に依存していないこと | 不要 |
| actionlint・zizmor・ShellCheck・`bareConditions`・`toolchainRange` | CI の設定とシェルスクリプト | 不要 |
| `checkLicenses` | APK に入る依存が、同じ版でライセンスの一覧に載っていること | 不要 |
| Android lint・Robolectric のテスト・リリースの APK | Android だけの誤り | 必要 |

検査を足すときは、CI の設定ではなく [build.gradle.kts](build.gradle.kts) の 2 つのタスクに足し、手元と CI で同じものが動くようにする。
書いている途中は、`./gradlew formatKotlin :shared:jvmTest` で整形・テスト・画面の描画だけを実行できる。

- `shared/src/commonTest`: UI を使わないロジックのテスト。Android と JVM の両方で動く
- `shared/src/androidHostTest`: Robolectric で動かす UI のテスト
- `shared/src/androidDeviceTest`: WebView や、数式を描く JavaScript の環境のように、Robolectric では確かめられない部品のテスト。CI の `smoke` がエミュレータで動かす
- `shared/src/jvmTest`: 画面を `shared/build/screens/` に、設定で一番大きくした画面を `shared/build/screens/large/` に画像で描き、狭くて読めない文字があれば失敗する。ボタンは位置ではなく名前で押す。位置を指定して触ると、大きくした画面では操作する前だけを描く。画面を変えたら画像を見る。ほかの画面も使う部品を変えたら、main の画像と比べ、変えるつもりの無い画面が変わっていないことを確かめる。CI は成果物の `screens` に置く
- R8 で最適化した APK の起動は、CI がエミュレータで確かめる。main では必ず動かし、PR では、マニフェスト・依存の版・端末のテストを変えたときに動かす。シリアライズ・WebView の使い方・Android だけのコードを変えた PR には、`smoke` ラベルを付けて動かす。Android だけのコードを変えたときは、CI の成果物の `smoke` にある画像を見てから、auto-merge を予約する
- Kotlin・ビルドスクリプト・Android lint の警告は、ビルドの失敗にする
- テストの GitHub (`testEngine`) は、GraphQL の問い合わせを GitHub のスキーマと照らし、GitHub が断る形ならテストを失敗させる。問い合わせと mutation を足したら、それを送るテストを書く
- GitHub への書き込みを本物で試すときは、持ち主が用意した非公開の試験用リポジトリだけに送る。ほかの人のものには送らない。`jvmTest` に使い捨てのテストを置き、`MockEngine` から `gh api -i` を呼ぶと、アプリの API のコードをそのまま使える。終わったら、テストを消す
- 関数の戻り値を使わずに捨てると、Kotlin のコンパイラが警告する。失敗を伝える戻り値を見落とさないためで、捨ててよいときは `val _ =` で受ける

## 依存の版

- Kotlin・AGP・Gradle は、[Kotlin の互換表](https://kotlinlang.org/docs/gradle-configure-project.html)が正式に対応する範囲で上げる。上限は [.github/dependabot.yml](.github/dependabot.yml) の `ignore` に書き、Dependabot に範囲の中の PR だけを作らせる。同じマイナー版の修正版は、表の上限より新しくても上げる。Kotlin を上げる PR では `toolchainRange` が失敗するため、互換表を見て範囲を直す
- Compose Multiplatform を上げるときは、リリースノートで `compileSdk` の下限を確かめる
- Mermaid と MathJax の版は、[config/npm/package.json](config/npm/package.json) に書く。Maven には新しい版が無いため、Gradle が npm の配布物から取り出し、ライセンスと一緒にアプリに入れる
- 依存を足して `bundleLicenses` が失敗したら、その依存のリポジトリか配布物からライセンスの文を写し、[licenses](licenses) に「グループの名前.txt」で置く。配ってよいライセンスかも確かめる
- GitHub の GraphQL のスキーマの版も、同じファイルに書く。テストだけで使い、アプリには入れない。GitHub が足したばかりの項目を使って検査に落ちたら、スキーマの版を上げる
- actionlint・zizmor・ShellCheck の版は [config/lint](config/lint/pyproject.toml) の `uv.lock` で固定する
- GitHub Actions の `uses:` は、コミットの SHA ではなくタグで書き、`gh actions-lock --no-interactive` で `.github/workflows/actions.lock` を更新する

## リリース

main に push すると、`.github/workflows/ci.yaml` が APK に署名し、エミュレータで起動することを確かめてから Releases に置く。
PR でも同じ鍵で署名し、APK を CI の成果物に置く。Dependabot の PR では署名しない。

続けて push すると、組み立てている途中の古い CI を取り消し、まとめて 1 つの版にする。
2 つ以上の PR をマージするときは、前の版ができるのを待たずに、PR ごとの `land.sh` を同時に動かす。

- `versionCode` は `ci.yaml` の実行番号で、main と PR で共通に増える。そのため、PR の APK を入れた端末にも、後から main の APK を上書きできる。ワークフローのファイル名を変えると番号が 1 に戻り、端末のアプリを更新できなくなる
- 署名鍵は Actions の Secret (`SIGNING_KEYSTORE_BASE64`・`SIGNING_KEYSTORE_PASSWORD`) にある。別の鍵で署名すると端末のアプリを更新できなくなるため、CI は証明書のハッシュを照合する。鍵の控えは、持ち主の 1Password にある
