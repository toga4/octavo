package dev.clomie.octavo.feature.issue

import dev.clomie.octavo.core.field.FieldOption
import dev.clomie.octavo.core.field.FieldValue
import dev.clomie.octavo.core.github.IssueRef
import dev.clomie.octavo.core.label.LabelColor
import dev.clomie.octavo.fakeGitHub
import dev.clomie.octavo.nodes
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

class IssueFieldApiTest {
    private val ref = IssueRef("toga4", "octavo", 12)
    private val high = FieldOption("high", "High", LabelColor.named("RED"), "すぐに直す")
    private val low = FieldOption("low", "Low", LabelColor.named("GRAY"))
    private val web = FieldOption("web", "Web", LabelColor.named("BLUE"))
    private val sent = mutableListOf<String>()

    @Test
    fun readsEveryKind() =
        runTest {
            val fields =
                api(
                    fieldsResponse(
                        fields =
                            listOf(
                                field("SingleSelect", "priority", OPTIONS),
                                field("MultiSelect", "area", OPTIONS),
                                field("Number", "estimate"),
                                field("Date", "start"),
                                field("Text", "team"),
                            ),
                        values =
                            listOf(
                                """{"field": {"id": "priority", "name": "priority"},
                                    "optionId": "low", "optionName": "Low", "color": "GRAY"}""",
                                """{"field": {"id": "area", "name": "area"},
                                    "options": [{"id": "web", "name": "Web", "color": "BLUE"}]}""",
                                """{"field": {"id": "estimate", "name": "estimate"}, "number": 3.0}""",
                                """{"field": {"id": "start", "name": "start"}, "date": "2026-02-03"}""",
                            ),
                    ),
                ).load(ref)

            assertEquals(true, fields.canSet)
            assertEquals(
                listOf(
                    select("priority", isMultiple = false, FieldValue.Selected(listOf(low))),
                    select("area", isMultiple = true, FieldValue.Selected(listOf(web))),
                    IssueField("estimate", "estimate", IssueField.Kind.Number, FieldValue.Number(3.0)),
                    IssueField("start", "start", IssueField.Kind.Date, FieldValue.Date(LocalDate(2026, 2, 3))),
                    IssueField("team", "team", IssueField.Kind.Text),
                ),
                fields.items,
            )
        }

    /** 選んだものの ID が届かなくても、付いている値を隠さない */
    @Test
    fun showsOptionWithoutId() =
        runTest {
            val value = """{"field": {"id": "priority", "name": "priority"},
                "optionId": null, "optionName": "Low", "color": "GRAY"}"""
            val fields =
                api(fieldsResponse(listOf(field("SingleSelect", "priority", OPTIONS)), listOf(value))).load(ref)

            assertEquals(FieldValue.Selected(listOf(low.copy(id = ""))), fields.items.single().value)
        }

    /** 項目を使えないリポジトリでは null が届き、読めないときは失敗が届く。どちらでも、Issue は見せられる */
    @Test
    fun readsNothingWhenUnavailable() =
        runTest {
            val issue = """{"viewerCanSetFields": null}"""
            val unavailable = """{"data": {"repository": {"issueFields": null, "issue": $issue}}}"""
            val refused = """{"errors": [{"message": "Field 'issueFields' doesn't exist"}]}"""

            assertEquals(listOf(IssueFields(), IssueFields()), listOf(unavailable, refused).map { api(it).load(ref) })
        }

    @Test
    fun sendsValueOfEachKind() =
        runTest {
            suspend fun send(
                kind: IssueField.Kind,
                value: FieldValue?,
            ): String {
                api("""{"data": {}}""").set("issue", IssueField("field", "Field", kind), value)
                return sent.last().substringAfter(""""issueFields":[""").substringBefore("]}}")
            }
            val one = IssueField.Kind.Select(listOf(high, low), isMultiple = false)
            val many = IssueField.Kind.Select(listOf(high, low), isMultiple = true)

            assertEquals("""{"fieldId":"field","textValue":"a"}""", send(IssueField.Kind.Text, FieldValue.Text("a")))
            assertEquals(
                """{"fieldId":"field","numberValue":1.5}""",
                send(IssueField.Kind.Number, FieldValue.Number(1.5)),
            )
            assertEquals(
                """{"fieldId":"field","dateValue":"2026-02-03"}""",
                send(IssueField.Kind.Date, FieldValue.Date(LocalDate(2026, 2, 3))),
            )
            assertEquals(
                """{"fieldId":"field","singleSelectOptionId":"high"}""",
                send(one, FieldValue.Selected(listOf(high))),
            )
            assertContains(
                send(many, FieldValue.Selected(listOf(high, low))),
                """"multiSelectOptionIds":["high","low"""",
            )
            assertEquals("""{"fieldId":"field","delete":true}""", send(one, value = null))
        }

    /** 整数は、小数点を付けずに見せる */
    @Test
    fun showsNumberShortly() {
        assertEquals(listOf("3", "-2", "0.5"), listOf(3.0, -2.0, 0.5).map { "${FieldValue.Number(it)}" })
    }

    private fun select(
        name: String,
        isMultiple: Boolean,
        value: FieldValue,
    ) = IssueField(name, name, IssueField.Kind.Select(listOf(high, low, web), isMultiple), value)

    private suspend fun api(response: String) =
        IssueFieldApi(
            fakeGitHub {
                sent += it
                response
            },
        )

    private fun fieldsResponse(
        fields: List<String>,
        values: List<String>,
    ) = """{"data": {"repository": {"issueFields": ${nodes(*fields.toTypedArray())}, "issue": {
        "viewerCanSetFields": true, "issueFieldValues": ${nodes(*values.toTypedArray())}}}}}"""

    private fun field(
        type: String,
        name: String,
        options: String = "[]",
    ) = """{"__typename": "IssueField$type", "id": "$name", "name": "$name", "options": $options}"""

    private companion object {
        const val OPTIONS = """[{"id": "high", "name": "High", "color": "RED", "description": "すぐに直す"},
            {"id": "low", "name": "Low", "color": "GRAY"}, {"id": "web", "name": "Web", "color": "BLUE"}]"""
    }
}
