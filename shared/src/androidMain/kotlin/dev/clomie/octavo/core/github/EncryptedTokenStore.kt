package dev.clomie.octavo.core.github

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** トークンを [key] で暗号化し、[file] に保存する */
class EncryptedTokenStore(
    file: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val key: () -> SecretKey,
) : TokenStore {
    private val file = AtomicFile(file)

    override suspend fun read(): String? =
        withContext(dispatcher) {
            if (!file.baseFile.exists()) return@withContext null
            try {
                val saved = file.readFully()
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, saved, 0, IV_BYTES))
                cipher.doFinal(saved, IV_BYTES, saved.size - IV_BYTES).decodeToString()
            } catch (_: IOException) {
                null
            } catch (_: GeneralSecurityException) {
                // 端末のロックの設定を変えたときなどに、Keystore の鍵が無くなることがある
                null
            } catch (_: ProviderException) {
                // Keystore が動いていないことがある
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

    override suspend fun write(token: String) =
        withContext(dispatcher) {
            val encrypted = encrypt(token)
            val stream = file.startWrite()
            try {
                stream.write(encrypted)
                file.finishWrite(stream)
            } catch (e: IOException) {
                file.failWrite(stream)
                throw e
            }
        }

    private fun encrypt(token: String): ByteArray =
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            cipher.iv + cipher.doFinal(token.encodeToByteArray())
        } catch (e: GeneralSecurityException) {
            throw IOException("トークンを暗号化できない", e)
        } catch (e: ProviderException) {
            throw IOException("トークンを暗号化できない", e)
        }

    override suspend fun clear() = withContext(dispatcher) { file.delete() }

    companion object {
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_BYTES = 12
        private const val TAG_BITS = 128
        private const val KEY_BITS = 256
        private const val PROVIDER = "AndroidKeyStore"
        private const val ALIAS = "token"

        /** Android Keystore から取り出せない鍵で暗号化する */
        fun withKeystore(context: Context) =
            EncryptedTokenStore(File(context.noBackupFilesDir, "token"), key = ::keystoreKey)

        private fun keystoreKey(): SecretKey {
            val keyStore = KeyStore.getInstance(PROVIDER).apply { load(null) }
            (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
            generator.init(
                KeyGenParameterSpec
                    .Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(KEY_BITS)
                    .build(),
            )
            return generator.generateKey()
        }
    }
}
