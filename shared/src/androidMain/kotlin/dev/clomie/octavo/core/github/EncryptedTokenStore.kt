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

/** トークンを、[findKey] が返す鍵で暗号化し、[file] に保存する。鍵が無ければ、保存するときに [createKey] で作る */
class EncryptedTokenStore(
    file: File,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val findKey: () -> SecretKey?,
    private val createKey: () -> SecretKey,
) : TokenStore {
    private val file = AtomicFile(file)

    override suspend fun read(): String? =
        withContext(dispatcher) {
            if (!file.baseFile.exists()) return@withContext null
            failingAsIo("Can't read the token") {
                val saved = file.readFully()
                // ここで鍵を作り直すと、保存したトークンを二度と読めなくなる
                val key = findKey() ?: throw IOException("No key for the token")
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, saved, 0, IV_BYTES))
                cipher.doFinal(saved, IV_BYTES, saved.size - IV_BYTES).decodeToString()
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
        failingAsIo("Can't encrypt the token") {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, findKey() ?: createKey())
            cipher.iv + cipher.doFinal(token.encodeToByteArray())
        }

    /** 暗号と Keystore の失敗を、[message] を添えた [IOException] にする */
    private inline fun <T> failingAsIo(
        message: String,
        block: () -> T,
    ): T {
        val cause =
            try {
                return block()
            } catch (e: GeneralSecurityException) {
                // 端末のロックの設定を変えたときなどに、Keystore の鍵が使えなくなることがある
                e
            } catch (e: ProviderException) {
                // Keystore が動いていないことがある
                e
            } catch (e: IllegalArgumentException) {
                // ファイルが壊れている
                e
            }
        throw IOException(message, cause)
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
            EncryptedTokenStore(
                File(context.noBackupFilesDir, "token"),
                findKey = ::findKeystoreKey,
                createKey = ::createKeystoreKey,
            )

        private fun findKeystoreKey(): SecretKey? =
            KeyStore.getInstance(PROVIDER).apply { load(null) }.getKey(ALIAS, null) as? SecretKey

        private fun createKeystoreKey(): SecretKey {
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
