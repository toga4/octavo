package dev.clomie.octavo.core.diff

/** 差分で分けて並べる、ファイルの種類 */
enum class FileKind {
    Source,
    Test,
    Generated,
    ;

    companion object {
        /**
         * [path] の種類を、どのリポジトリでも通じる名前の慣習だけで決める。
         *
         * [isGenerated] には、GitHub が `.gitattributes` の `linguist-generated` などから判定した結果を渡す。
         */
        fun of(
            path: String,
            isGenerated: Boolean,
        ): FileKind {
            val name = path.substringAfterLast('/')
            val directories = path.split('/').dropLast(1)
            return when {
                isGenerated || name in LockFiles || LockExtensions.any(name::endsWith) -> Generated

                directories.any { it in TestDirectories || it.matches(TestSourceSet) } ||
                    TestNames.any { it.matches(name) } -> Test

                else -> Source
            }
        }
    }
}

/** 依存の版を固定するファイル。GitHub が生成ファイルとみなさないものを含む */
private val LockFiles =
    setOf(
        "Cargo.lock",
        "Gemfile.lock",
        "Package.resolved",
        "Pipfile.lock",
        "Podfile.lock",
        "bun.lock",
        "bun.lockb",
        "composer.lock",
        "flake.lock",
        "go.sum",
        "go.work.sum",
        "gradle.lockfile",
        "npm-shrinkwrap.json",
        "package-lock.json",
        "pnpm-lock.yaml",
        "poetry.lock",
        "pubspec.lock",
        "uv.lock",
        "yarn.lock",
    )

private val LockExtensions = listOf(".lock.hcl")

private val TestDirectories =
    setOf(
        "__mocks__",
        "__snapshots__",
        "__tests__",
        "e2e",
        "fixtures",
        "test",
        "testFixtures",
        "testdata",
        "tests",
    )

/** Gradle の source set (androidTest・commonTest など) */
private val TestSourceSet = Regex("""[a-z][A-Za-z0-9]*Test""")

private const val TYPED_EXTENSIONS = "(kt|java|swift|cs|php|scala|groovy)"

private val TestNames =
    listOf(
        // Go・Python・Ruby・Rust・Dart
        Regex(""".+_(test|spec)\.[a-z]+"""),
        Regex("""test_.+\.py"""),
        Regex("""conftest\.py"""),
        // JavaScript・TypeScript
        Regex(""".+\.(test|spec|e2e|cy)\.[a-z]+"""),
        // Kotlin・Java・Swift・C#・PHP・Scala
        Regex(""".+(Test|Tests|TestCase|Spec)\.$TYPED_EXTENSIONS"""),
        // EDIT.kt のような、IT で終わるだけの名前を含めない
        Regex(""".*[a-z0-9]IT\.$TYPED_EXTENSIONS"""),
    )
