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
            EncryptedTokenStore(file) { key }.write("token-1")

            assertEquals("token-1", EncryptedTokenStore(file) { key }.read())
            assertFalse(file.readBytes().decodeToString().contains("token-1"))
        }

    @Test
    fun returnsNothingBeforeSaving() =
        runTest {
            assertNull(EncryptedTokenStore(file) { key }.read())
        }

    @Test
    fun returnsNothingAfterClearing() =
        runTest {
            val store = EncryptedTokenStore(file) { key }
            store.write("token-1")

            store.clear()

            assertNull(store.read())
        }

    @Test
    fun returnsNothingWhenKeyIsLost() =
        runTest {
            EncryptedTokenStore(file) { key }.write("token-1")

            assertNull(EncryptedTokenStore(file, key = ::newKey).read())
        }

    @Test
    fun returnsNothingWhenFileIsBroken() =
        runTest {
            file.writeBytes(byteArrayOf(1, 2, 3))

            assertNull(EncryptedTokenStore(file) { key }.read())
        }

    @Test
    fun returnsNothingWhenKeystoreFails() =
        runTest {
            EncryptedTokenStore(file) { key }.write("token-1")

            assertNull(EncryptedTokenStore(file) { throw ProviderException("unavailable") }.read())
        }

    @Test
    fun keepsSavedTokenWhenWritingFails() =
        runTest {
            EncryptedTokenStore(file) { key }.write("token-1")

            assertFailsWith<IOException> {
                EncryptedTokenStore(file) { throw ProviderException("unavailable") }.write("token-2")
            }
            assertEquals("token-1", EncryptedTokenStore(file) { key }.read())
        }

    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
}
