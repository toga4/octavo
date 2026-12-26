# 見本の文書

アプリで [フォルダー](images) と [別の文書](./more.md#続き) と [根のファイル](/README.md) へのリンクを確かめる。
[ページの中](#図と数式) と [外](https://example.com/a?b=c#d) へのリンクもある。

![見本の画像](images/sample.png)

<img src="images/sample.svg" width="80" alt="SVG の画像">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="images/dark.png">
  <img src="images/sample.png" alt="暗い画面の画像">
</picture>

> [!NOTE]
> 囲みの中の `コード` を見せる。

## 図と数式

```mermaid
graph LR
  A --> B
```

文の中の $a^2 + b^2$ と、1 行の数式を見せる。

$$
\int_0^1 x\,dx
$$

```kotlin
val answer = 42
```

- [x] 済んだこと
- [ ] 残ったこと

| 名前 | 値 |
|---|--:|
| a | 1 |

脚注を付ける[^1]。

[^1]: 脚注の [文](more.md)。
