/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom

/** Eşleştirme sürdürülemedi; [message] kullanıcıya gösterilir. */
class PairingException(message: String) : IOException(message)

/**
 * İki cihazın eşleştirme konuşması. TLS bağlantısı kurulmuştur ama karşıdaki henüz tanınmaz: araya giren biri iki
 * cihaza da kendi anahtarını göstermiş olabilir. Bunu, kullanıcının iki ekranda karşılaştırdığı altı haneli kod
 * ortaya çıkarır; kod iki cihazın gördüğü anahtarlardan hesaplanır, araya giren varsa ekranlarda farklı çıkar.
 *
 * Altı hane tek başına azdır, uygun kodu veren bir anahtar deneyerek bulunabilir. O yüzden koda iki tarafın rastgele
 * sayısı da girer ve başlatan taraf kendi sayısının özetini ötekini görmeden gönderir. Böylece kimse sayısını kodu
 * tutturacak biçimde seçemez; saldırganın her denemede milyonda bir şansı vardır ve deneme kullanıcının önünde olur.
 * (Bluetooth'un "Numeric Comparison" eşleştirmesiyle aynı yöntem.)
 *
 * @param ownId ve [peerId] TLS'te kullanılan anahtarların özetleri (bkz. [DeviceIdentity])
 */
class PairingTalk(
    private val input: DataInputStream,
    private val output: DataOutputStream,
    private val ownId: String,
    private val peerId: String,
    private val initiator: Boolean,
) {
    private val ids = if (initiator) ownId + peerId else peerId + ownId

    /** @return iki ekranda da aynı görünmesi gereken altı hane */
    fun agreeOnCode(): String {
        if (ownId == peerId) throw PairingException(string(R.string.pairing_self))
        val own = ByteArray(NONCE).also(SecureRandom()::nextBytes)
        val nonces = if (initiator) {
            send(commitment(own))
            val other = receive()
            send(own)
            own + other
        } else {
            val promised = receive()
            send(own)
            val other = receive()
            if (!MessageDigest.isEqual(promised, commitment(other))) {
                throw PairingException(string(R.string.pairing_inconsistent))
            }
            other + own
        }
        val digest = sha256("ecreader-pair-1 code", nonces)
        val number = digest.take(8).fold(0L) { sum, byte -> (sum shl 8) or (byte.toLong() and 0xFF) }
        return java.lang.Long.remainderUnsigned(number, 1_000_000).toString().padStart(6, '0')
    }

    fun exchangeNames(ownName: String): String {
        output.writeUTF(ownName)
        output.flush()
        return displayName(input.readUTF())
    }

    fun sendAnswer(same: Boolean) {
        output.writeBoolean(same)
        output.flush()
    }

    fun receiveAnswer(): Boolean = input.readBoolean()

    private fun commitment(nonce: ByteArray) = sha256("ecreader-pair-1 commitment", nonce)

    /** Uzunlukları sabit olduğu için parçaların sınırı karışmaz; [label] iki kullanımı ayırır. */
    private fun sha256(label: String, value: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(label.toByteArray() + ids.toByteArray() + value)

    private fun send(bytes: ByteArray) {
        output.write(bytes)
        output.flush()
    }

    private fun receive() = ByteArray(NONCE).also(input::readFully)

    companion object {
        /** Rastgele sayının ve SHA-256 özetinin uzunluğu. */
        private const val NONCE = 32
        private const val MAX_NAME = 40

        /** Ağdan gelen ad: satır sonu ve yazı yönünü çeviren gizli karakterler çıkarılır, kısaltılır. */
        fun displayName(raw: String): String =
            raw.filterNot { it.isISOControl() || it.category == CharCategory.FORMAT }.trim().take(MAX_NAME).ifEmpty { string(R.string.unnamed_device) }
    }
}
