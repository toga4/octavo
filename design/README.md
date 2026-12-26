# 画面のデザイン

画面ごとの HTML で、見た目・文言・押したときの動きを決めている。
画面の日本語の名前は、[canvas.json](canvas.json) の `boards` にある。

- `<画面>.dc.html` は、`{{ }}`・`sc-if`・`sc-for` を使うテンプレートと、その値を作る `Component` からなる。値と押したときの動きは、ファイルの後ろの `Component` を読む
- `dc-import` だけの短いファイルは、別の画面を、違う状態や配色で表示する
- 出てくる PR・利用者・コードは、すべて架空の例である
- 書体は Google Fonts から読む。コードの書体は、そこに HackGen が無いため、M PLUS 1 Code で代える

次のコマンドで、画面を `design/build` に画像で描く。Chrome と Python が要る。

```bash
design/render.sh Home Talk
```

## 変えるとき

このディレクトリが正本である。
持ち主が触って確かめ、コメントを付けるために、同じファイルを [キャンバス](https://claude.ai/artifact/AhBS5Pavm5NL6zUzVMcJaX) にも置いている。キャンバスを開けるのは、持ち主と、持ち主が共有した人だけである。

- 見た目を変えるときは、決めた形を実装と同じ PR でここに入れ、キャンバスにも置いて、持ち主が後から確かめられるようにする。持ち主が Claude に任せている間は、了承を待たない。先に見たいと言われたら、実装の前にキャンバスで見せる
- キャンバスには、`*.dc.html` と `canvas.json` を `project/` の下に置く。`support.js` は、キャンバスの外で描くための代用品なので置かない
