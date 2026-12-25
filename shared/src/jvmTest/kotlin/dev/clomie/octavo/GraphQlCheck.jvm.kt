package dev.clomie.octavo

import graphql.ErrorType
import graphql.ExecutionInput
import graphql.GraphQL
import graphql.GraphQLContext
import graphql.execution.CoercedVariables
import graphql.language.InterfaceTypeDefinition
import graphql.language.UnionTypeDefinition
import graphql.language.Value
import graphql.schema.Coercing
import graphql.schema.GraphQLScalarType
import graphql.schema.idl.RuntimeWiring
import graphql.schema.idl.ScalarInfo
import graphql.schema.idl.SchemaGenerator
import graphql.schema.idl.SchemaParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

internal actual fun findGraphQlProblem(body: String): String? =
    GitHubSchema
        .problemsOf(Json.parseToJsonElement(body).jsonObject)
        .takeIf { it.isNotEmpty() }
        ?.joinToString("\n", prefix = "GitHub が断る問い合わせ:\n")

/** GitHub が公開している GraphQL のスキーマ */
internal object GitHubSchema {
    private val gitHub: GraphQL by lazy {
        val file = checkNotNull(javaClass.getResource("/github-schema.graphql")) { "スキーマが無い" }
        val types = file.openStream().reader().use { SchemaParser().parse(it) }
        val wiring = RuntimeWiring.newRuntimeWiring()
        types
            .scalars()
            .keys
            .filterNot(ScalarInfo::isGraphqlSpecifiedScalar)
            .forEach { wiring.scalar(anyValue(it)) }
        // 型ごとの処理は無い。どの項目も null を返し、問い合わせの形だけを確かめる
        types
            .types()
            .values
            .filter { it is InterfaceTypeDefinition || it is UnionTypeDefinition }
            .forEach { type -> wiring.type(type.name) { it.typeResolver { null } } }
        GraphQL.newGraphQL(SchemaGenerator().makeExecutableSchema(types, wiring.build())).build()
    }

    /** 要求 [request] の問い合わせと変数のうち、スキーマに合わない点 */
    fun problemsOf(request: JsonObject): List<String> {
        val input =
            ExecutionInput
                .newExecutionInput(request.getValue("query").jsonPrimitive.content)
                .variables(request["variables"]?.jsonObject.orEmpty().mapValues { (_, value) -> value.toValue() })
        return gitHub
            .execute(input)
            .errors
            .filter { it.errorType == ErrorType.InvalidSyntax || it.errorType == ErrorType.ValidationError }
            .map { it.message }
    }

    /** 日時や URL など、GitHub が決めた値の型。中身の形は確かめない */
    private fun anyValue(name: String) =
        GraphQLScalarType
            .newScalar()
            .name(name)
            .coercing(AnyValue)
            .build()

    private fun JsonElement.toValue(): Any? =
        when (this) {
            is JsonNull -> null
            is JsonObject -> mapValues { (_, value) -> value.toValue() }
            is JsonArray -> map { it.toValue() }
            is JsonPrimitive -> if (isString) content else booleanOrNull ?: intOrNull ?: doubleOrNull
        }

    private object AnyValue : Coercing<Any, Any> {
        override fun parseValue(
            input: Any,
            graphQLContext: GraphQLContext,
            locale: Locale,
        ) = input

        override fun parseLiteral(
            input: Value<*>,
            variables: CoercedVariables,
            graphQLContext: GraphQLContext,
            locale: Locale,
        ) = input
    }
}
