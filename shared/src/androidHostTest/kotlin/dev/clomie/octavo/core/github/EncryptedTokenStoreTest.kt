package dev.clomie.octavo.core.github

import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException
import java.security.ProviderException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

// Robolectric には Android Keystore が無いため、鍵だけを差し替える
@RunWith(RobolectricTestRunner::class)
class EncryptedTokenStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { folder.root.resolve("token") }
    private val key = newKey()

    @Test
    fun savesEncryptedToken() =
        runTest {
            store().write("token-1")

            assertEquals("token-1", store().read())
            assertFalse(file.readBytes().decodeToString().contains("token-1"))
        }

    @Test
    fun returnsNothingBeforeSaving() =
        runTest {
            assertNull(store().read())
        }

    @Test
    fun returnsNothingAfterClearing() =
        runTest {
            val store = store()
            store.write("token-1")

            store.clear()

            assertNull(store.read())
        }

    @Test
    fun failsWhenKeyIsLost() =
        runTest {
            store().write("token-1")

            for (findKey in listOf(::newKey, { null })) {
                assertFailsWith<IOException> { store(findKey).read() }
            }
            // 鍵を作り直さず、元の鍵が使えるようになったら読める
            assertEquals("token-1", store().read())
        }

    @Test
    fun failsWhenFileIsBroken() =
        runTest {
            file.writeBytes(byteArrayOf(1, 2, 3))

            assertFailsWith<IOException> { store().read() }
        }

    @Test
    fun failsWhenKeystoreIsUnavailable() =
        runTest {
            store().write("token-1")

            assertFailsWith<IOException> { store { throw ProviderException("unavailable") }.read() }
        }

    @Test
    fun keepsSavedTokenWhenWritingFails() =
        runTest {
            store().write("token-1")

            assertFailsWith<IOException> {
                store { throw ProviderException("unavailable") }.write("token-2")
            }
            assertEquals("token-1", store().read())
        }

    @Test
    fun createsKeyWhenSavingForFirstTime() =
        runTest {
            store { null }.write("token-1")

            assertEquals("token-1", store().read())
        }

    private fun store(findKey: () -> SecretKey? = { key }) =
        EncryptedTokenStore(file, findKey = findKey, createKey = { key })

    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
}
