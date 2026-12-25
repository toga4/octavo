## 変更点

長い行を **折り返し** と *横送り* で切り替える。~~古い~~ `code` と [リンク](https://example.com/a?b=1&c=2)、#22、@toga4、f888ca2d2ade2771e3e61c3286e0717f44037ca8、:tada: :rocket:[^1]
改行の次の行。<br>brの次 H<sub>2</sub>O x<sup>2</sup> <kbd>Ctrl</kbd>

- 項目 1
  - 入れ子
    1. 番号
    2. 番号 2

       続きの段落
- [ ] まだ
- [x] 済み `a`
  - [ ] 入れ子のタスク

3. 三
4. 四

| 左 | 中 | 右 |
|:--|:-:|--:|
| `a` | **b** | 1 |
| x \| y | [l](https://example.com) | 22 |

> 引用
> 2 行目
>
> > 入れ子

> [!WARNING]
> 注意 **する**

<details open><summary>計測の <b>結果</b></summary>

中の文

```kotlin
// comment
fun main(a: String): Int = 1 // "x"
val s = "a${'$'}b\n"
```

</details>

```diff
- old
+ new
@@ -1 +1 @@
```

```suggestion
val x = 1
```

```mermaid
graph TD
  A["<b>x</b> & y"] --> B
```

    indented code

![画像](https://github.com/toga4.png) <img width="120" alt="b" src="https://github.com/toga4.png">

<table><tr><td>a</td><td><img src="https://github.com/toga4.png" width="50"></td></tr></table>

$x^2$ と

$$
\sum_{i=0}^n i
$$

---

`#ff0000`

[^1]: 脚注の文。
