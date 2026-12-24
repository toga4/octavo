package dev.clomie.octavo.core.diff

import kotlin.test.Test
import kotlin.test.assertEquals

class FileKindTest {
    @Test
    fun findsTests() {
        listOf(
            "pkg/user_test.go",
            "web/src/list.test.tsx",
            "web/src/__tests__/list.ts",
            "app/src/commonTest/kotlin/Fake.kt",
            "app/src/main/DiffLineTest.kt",
            "app/src/main/APITest.kt",
            "app/src/main/HTTPTests.swift",
            "app/src/main/LoginIT.java",
            "app/user_spec.rb",
            "app/test_user.py",
            "pkg/testdata/input.json",
            "e2e/login.ts",
        ).forEach { assertEquals(FileKind.Test, FileKind.of(it, isGenerated = false), it) }
    }

    @Test
    fun findsGeneratedFiles() {
        listOf("go.sum", "web/pnpm-lock.yaml", ".terraform.lock.hcl").forEach {
            assertEquals(FileKind.Generated, FileKind.of(it, isGenerated = false), it)
        }
        assertEquals(FileKind.Generated, FileKind.of("pkg/testdata/api_test.go", isGenerated = true))
    }

    @Test
    fun leavesOtherFilesAsSource() {
        listOf(
            "pkg/user.go",
            "src/latest.ts",
            "src/Contest.kt",
            "src/EDIT.kt",
            "src/TestRunner.kt",
            "docs/test.md",
            "attestation/key.go",
        ).forEach { assertEquals(FileKind.Source, FileKind.of(it, isGenerated = false), it) }
    }
}
