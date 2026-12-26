package dev.clomie.octavo.core.diff

import kotlin.test.Test
import kotlin.test.assertEquals

/** 端末の正規表現は、テストを動かす Java と実装が違う。書き方を読めないと、コードを開いたときにアプリが落ちる */
class SyntaxOnDeviceTest {
    @Test
    fun findsDefinitions() {
        val lines =
            mapOf(
                "a.kt" to "fun <T> List<T>.name(): Int",
                "a.java" to "    public int name(int count) {",
                "a.go" to "func (r *Row) name(s string) int {",
                "a.ts" to "  private async name(id: string): Promise<void> {",
                "a.rs" to "    let mut name = 0;",
                "a.swift" to "func name() {",
                "a.c" to "#define name 10",
                "a.py" to "name = 10",
                "a.rb" to "def self.name",
                "a.sh" to "export name=1",
                "a.sql" to "CREATE TABLE app.name (id INT64)",
                "a.graphql" to "type name {",
                "a.proto" to "message name {",
            )

        val found =
            lines.filter { (path, line) ->
                val start = line.indexOf("name")
                Syntax.of(path)?.isDefinition(line, start until start + "name".length) == true
            }

        assertEquals(lines, found)
    }
}
