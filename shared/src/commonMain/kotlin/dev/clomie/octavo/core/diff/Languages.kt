package dev.clomie.octavo.core.diff

import dev.clomie.octavo.core.diff.SyntaxSpan.Kind.Function
import dev.clomie.octavo.core.diff.SyntaxSpan.Kind.Number
import dev.clomie.octavo.core.diff.SyntaxSpan.Kind.Type

private val CComment = "/*" to "*/"

private fun words(vararg lines: String) = lines.flatMap { it.split(' ') }.toSet()

/** [words] のどれかの直後に、名前を書いて定義する */
private fun after(words: String) = DefinitionRule("""\b(?:${words.replace(' ', '|')})\s+""")

/** `型 名前(` と `型 名前 =` のように、型の直後に名前を書いて定義する */
private val AfterType =
    DefinitionRule(
        before = """([\w>\]]+)[*&?\s]*[*&?\s](?:\w+::)*""",
        after = """\s*(?:\(|=[^=]|;)""",
        notTypes = words("await case delete else goto in new not return throw typeof yield"),
    )

private val Kotlin =
    Syntax(
        keywords =
            words(
                "abstract actual annotation as break by catch class companion const constructor continue crossinline data do",
                "else enum expect external false final finally for fun get if import in infix init inline inner interface",
                "internal is lateinit noinline null object open operator out override package private protected public",
                "reified return sealed set super suspend tailrec this throw true try typealias val value var vararg when",
                "where while",
            ),
        lineComments = listOf("//"),
        blockComment = CComment,
        multilineQuotes = listOf("\"\"\""),
        definitions =
            listOf(
                DefinitionRule(
                    """\b(?:class|fun|interface|object|typealias|val|var)\s+(?:<.*>\s*)?(?:(?:[\w.?]|<[^()=]*>)+\.)?""",
                    // 拡張関数の対象の型は、定義ではない
                    after = """(?!(?:<[^()=]*>)?\??\.)""",
                ),
            ),
    )

private val Java =
    Syntax(
        keywords =
            words(
                "abstract assert boolean break byte case catch char class const continue default do double else enum",
                "extends false final finally float for if implements import instanceof int interface long native new null",
                "package private protected public record return sealed short static super switch synchronized this throw",
                "throws transient true try var void volatile while yield",
            ),
        lineComments = listOf("//"),
        blockComment = CComment,
        multilineQuotes = listOf("\"\"\""),
        definitions =
            listOf(
                after("class enum interface record"),
                AfterType,
            ),
    )

private val Go =
    Syntax(
        keywords =
            words(
                "any bool break byte case chan const continue default defer else error fallthrough false float32 float64",
                "for func go goto if import int int32 int64 interface iota map nil package range return rune select string",
                "struct switch true type uint uint32 uint64 var",
            ),
        lineComments = listOf("//"),
        blockComment = CComment,
        multilineQuotes = listOf("`"),
        definitions =
            listOf(
                after("const type var"),
                DefinitionRule("""\bfunc\s+(?:\([^)]*\)\s*)?"""),
                // `名前 := 値`
                DefinitionRule("", after = """(?:\s*,\s*\w+)*\s*:="""),
                // 構造体の項目のように、行の初めに名前と型だけを書く
                DefinitionRule("""^\s+""", after = """\s+[\w*\[\].]+(?:\s+`.*)?\s*(?://.*)?$"""),
            ),
    )

private val TypeScript =
    Syntax(
        keywords =
            words(
                "abstract any as async await boolean break case catch class const continue debugger declare default delete",
                "do else enum export extends false finally for from function get if implements import in infer instanceof",
                "interface is keyof let namespace never new null number of private protected public readonly return",
                "satisfies set static string super switch this throw true try type typeof undefined unknown var void while",
                "yield",
            ),
        lineComments = listOf("//"),
        blockComment = CComment,
        multilineQuotes = listOf("`"),
        definitions =
            listOf(
                after("class const enum function interface let namespace type var"),
                // クラスのメソッド
                DefinitionRule(
                    """^\s*(?:(?:async|get|override|private|protected|public|readonly|set|static)\s+)*""",
                    after = """\s*(?:<.*>)?\(.*\)\s*(?::[^=]*)?\{\s*$""",
                ),
            ),
    )

private val Rust =
    Syntax(
        keywords =
            words(
                "as async await bool break char const continue crate dyn else enum extern f32 f64 false fn for i32 i64 if",
                "impl in let loop match mod move mut pub ref return self static str struct super trait true type u32 u64 u8",
                "unsafe use usize where while",
            ),
        lineComments = listOf("//"),
        blockComment = CComment,
        // ライフタイム ('a) を文字列として読まない
        quotes = listOf("\""),
        definitions =
            listOf(
                after("const enum fn mod mut static struct trait type union"),
                DefinitionRule("""\blet\s+"""),
                DefinitionRule("""\bmacro_rules!\s+"""),
            ),
    )

private val Swift =
    Syntax(
        keywords =
            words(
                "actor any as associatedtype async await break case catch class continue default defer deinit do else enum",
                "extension fallthrough false fileprivate for func get guard if import in init inout internal is let mutating",
                "nil open override private protocol public repeat return self set some static struct subscript super switch",
                "throw throws true try typealias var weak where while",
            ),
        lineComments = listOf("//"),
        blockComment = CComment,
        multilineQuotes = listOf("\"\"\""),
        definitions =
            listOf(
                after("actor associatedtype case class enum func let protocol struct typealias var"),
            ),
    )

private val CFamily =
    Syntax(
        keywords =
            words(
                "auto bool break case catch char class const constexpr continue",
                "default delete do double else enum explicit extern false float for foreach friend if in inline int internal",
                "is long namespace new null nullptr operator out override private protected public readonly ref return",
                "sealed short signed sizeof static string struct switch template this throw true try typedef typename union",
                "unsigned using var virtual void volatile while",
            ),
        lineComments = listOf("//"),
        blockComment = CComment,
        definitions =
            listOf(
                after("class enum function interface namespace struct union"),
                DefinitionRule("""^\s*#\s*define\s+"""),
                AfterType,
            ),
    )

private val Python =
    Syntax(
        keywords =
            words(
                "False None True and as assert async await break case class continue def del elif else except finally for",
                "from global if import in is lambda match nonlocal not or pass raise return self try while with yield",
            ),
        lineComments = listOf("#"),
        multilineQuotes = listOf("\"\"\"", "'''"),
        definitions =
            listOf(
                after("class def"),
                // モジュールの変数
                DefinitionRule("^", after = """\s*(?::[^=]+)?=[^=]"""),
            ),
    )

private val Ruby =
    Syntax(
        keywords =
            words(
                "alias and begin break case class def do else elsif end ensure false for if in module next nil not or",
                "private raise redo rescue retry return self super then true unless until when while yield",
            ),
        lineComments = listOf("#"),
        definitions =
            listOf(
                after("class module"),
                DefinitionRule("""\bdef\s+(?:self\.)?"""),
            ),
    )

private val Shell =
    Syntax(
        keywords =
            words(
                "break case continue do done echo elif else esac eval exec exit export fi for function if in local",
                "readonly return set shift then trap unset until while",
            ),
        lineComments = listOf("#"),
        plain = setOf(Type),
        definitions =
            listOf(
                after("function"),
                DefinitionRule("""^\s*""", after = """\s*\(\)"""),
                DefinitionRule("""^\s*(?:(?:export|local|readonly)\s+)?""", after = "="),
            ),
    )

private val Yaml =
    Syntax(keywords = words("false no null off on true yes"), lineComments = listOf("#"), plain = setOf(Type, Function))

private val Hcl =
    Syntax(
        keywords =
            words(
                "bool data dynamic false for for_each if in list locals map module moved null number object output provider",
                "resource string terraform true variable",
            ),
        lineComments = listOf("#", "//"),
        blockComment = CComment,
        plain = setOf(Type),
    )

private val Sql =
    Syntax(
        keywords =
            words(
                "add all alter and array as asc begin between bool bytes by case cascade check column commit constraint",
                "create cross date default delete desc distinct drop else end exists false float64 foreign from full group",
                "having if in index inner insert int64 interleave into is join json key left like limit not null numeric on",
                "or order outer over parent partition primary references replace returning right rollback row select set",
                "string struct table then timestamp true union unique unnest update using values view when where with",
            ),
        lineComments = listOf("--", "#"),
        blockComment = CComment,
        plain = setOf(Type),
        ignoresCase = true,
        definitions =
            listOf(
                DefinitionRule(
                    """\bcreate\b.*\b(?:function|index|procedure|table|type|view)\s+(?:if\s+not\s+exists\s+)?(?:\w+\.)*""",
                    after = """(?!\.)""",
                    option = setOf(RegexOption.IGNORE_CASE),
                ),
            ),
    )

private val GraphQl =
    Syntax(
        keywords =
            words(
                "directive enum extend false fragment implements input interface mutation null on query repeatable scalar",
                "schema subscription true type union",
            ),
        lineComments = listOf("#"),
        multilineQuotes = listOf("\"\"\""),
        definitions =
            listOf(
                after("enum fragment input interface mutation query scalar subscription type union"),
            ),
    )

private val Protobuf =
    Syntax(
        keywords =
            words(
                "bool bytes double enum extend false fixed32 fixed64 float import int32 int64 map message oneof option",
                "optional package repeated reserved returns rpc service stream string syntax true uint32 uint64",
            ),
        lineComments = listOf("//"),
        blockComment = CComment,
        definitions =
            listOf(
                after("enum message rpc service"),
            ),
    )

private val Css =
    Syntax(keywords = emptySet(), lineComments = emptyList(), blockComment = CComment, plain = setOf(Type))

private val Markup =
    Syntax(
        keywords = emptySet(),
        lineComments = emptyList(),
        blockComment = "<!--" to "-->",
        quotes = listOf("\""),
        plain = setOf(Type, Function, Number),
    )

/** 文章なので、コメントだけを見分ける */
private val Markdown =
    Syntax(
        keywords = emptySet(),
        lineComments = emptyList(),
        blockComment = "<!--" to "-->",
        quotes = emptyList(),
        plain = setOf(Type, Function, Number),
    )

private val Json =
    Syntax(
        keywords = words("false null true"),
        lineComments = listOf("//"),
        blockComment = CComment,
        plain = setOf(Type, Function),
    )

internal val SyntaxByExtension: Map<String, Syntax> =
    listOf(
        Kotlin to "kt kts gradle",
        Java to "java scala groovy",
        Go to "go",
        TypeScript to "ts tsx mts cts js jsx mjs cjs vue svelte",
        Rust to "rs",
        Swift to "swift",
        CFamily to "c h cc cpp cxx hpp cs m mm dart php",
        Python to "py pyi bzl star",
        Ruby to "rb rake",
        Shell to "sh bash zsh fish",
        Yaml to "yaml yml toml ini properties editorconfig",
        Hcl to "tf tfvars hcl",
        Sql to "sql",
        GraphQl to "graphql graphqls gql",
        Protobuf to "proto",
        Css to "css scss sass less",
        Markup to "html htm xml svg",
        Markdown to "md mdx",
        Json to "json jsonc json5",
    ).flatMap { (syntax, extensions) -> extensions.split(' ').map { it to syntax } }.toMap()

internal val SyntaxByName: Map<String, Syntax> =
    mapOf(
        "Dockerfile" to Shell,
        "Gemfile" to Ruby,
        "Makefile" to Shell,
        "Rakefile" to Ruby,
        ".gitignore" to Shell,
        "go.mod" to Go,
    )
