package dev.clomie.octavo.core.diff

import dev.clomie.octavo.core.code.SourceLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DefinitionRuleTest {
    @Test
    fun findsKotlin() {
        assertDefines("a.kt", "internal class Row(val size: Int) : Item()", "Row", "size")
        assertDefines("a.kt", "fun <T : Any> List<Map<K, V>>.columns(first: T): Int = first.width()", "columns")
        assertDefines("a.kt", "private suspend inline fun String.columns(): Int {", "columns")
        assertDefines("a.kt", "val state by model.state.collect()", "state")
        assertDefines("a.kt", "fun interface Reader { fun read() }", "Reader", "read")
        assertDefines("a.kt", "enum class Kind { Name }", "Kind")
        assertDefines("a.kt", "row.width = size")
    }

    @Test
    fun findsGo() {
        assertDefines("a.go", "func (r *Row) Width(s string) int { return len(s) }", "Width")
        assertDefines("a.go", "func Map[T any](items []T) []T {", "Map")
        assertDefines("a.go", "type Row struct {", "Row")
        assertDefines("a.go", "\trow, err := load(ctx)", "row", "err")
        assertDefines("a.go", "\tSize int64 `json:\"size\"`", "Size")
        assertDefines("a.go", "\treturn width")
        assertDefines("a.go", "\tload(ctx)")
    }

    @Test
    fun findsTypeScript() {
        assertDefines("a.ts", "export const load = async (id: string): Promise<Row> => {", "load")
        assertDefines("a.ts", "export default async function load(id: string) {", "load")
        assertDefines("a.ts", "  private async read(id: string): Promise<void> {", "read")
        assertDefines("a.ts", "  describe(name, () => {")
        assertDefines("a.ts", "  if (ready) {")
        assertDefines("a.ts", "interface Row extends Item {", "Row")
    }

    @Test
    fun findsNamesAfterTypes() {
        assertDefines("a.java", "    public List<Row> rows(int count) {", "rows")
        assertDefines("a.java", "    private final int count = first;", "count")
        assertDefines("a.java", "    return rows(first);")
        assertDefines("a.java", "    var row = new Row(first);", "row")
        assertDefines("a.cpp", "int Row::width(const char *text) {", "width")
        assertDefines("a.c", "#define LIMIT 10", "LIMIT")
    }

    @Test
    fun findsOthers() {
        assertDefines("a.py", "    def width(self, text):", "width")
        assertDefines("a.py", "LIMIT = 10", "LIMIT")
        assertDefines("a.py", "    limit = 10")
        assertDefines("a.rb", "  def self.width(text)", "width")
        assertDefines("a.rs", "pub fn width(text: &str) -> usize { let mut count = 0;", "width", "count")
        assertDefines("a.swift", "    func width(of text: String) -> Int {", "width")
        assertDefines("a.sh", "build() {", "build")
        assertDefines("a.sh", "  local name=$1", "name")
        assertDefines("a.sql", "CREATE TABLE IF NOT EXISTS app.rows (id INT64)", "rows")
        assertDefines("a.graphql", "type Row implements Node {", "Row")
        assertDefines("a.proto", "  rpc Load(LoadRequest) returns (Row);", "Load")
    }

    /** 文書と設定のファイルでは、名前を押しても探さない */
    @Test
    fun ignoresFilesWithoutDefinitions() {
        for (path in listOf("a.md", "a.yaml", "a.json", "a.html")) {
            assertTrue(Syntax.of(path)?.hasDefinitions == false, path)
        }
    }

    /** [line] の中で定義しているのは、[names] だけである */
    private fun assertDefines(
        path: String,
        line: String,
        vararg names: String,
    ) {
        val code = SourceLine.readAll(path, listOf(line)).single()
        val syntax = checkNotNull(Syntax.of(path))
        val found = code.names().filter { syntax.isDefinition(code.text, it) }.map { code.text.substring(it) }
        assertEquals(names.asList(), found, line)
    }
}
