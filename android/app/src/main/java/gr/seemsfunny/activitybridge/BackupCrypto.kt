package gr.seemsfunny.activitybridge

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

object BackupCrypto {
    private fun hex(bytes:ByteArray)=bytes.joinToString(""){ "%02x".format(it.toInt() and 255) }
    private fun unhex(value: String): ByteArray {
        require(value.length % 2 == 0 && value.length <= 50_000_000)
        return ByteArray(value.length / 2) { index ->
            value.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
    }

    fun open(envelope: String, password: String): String {
        require(password.length >= 12)
        require(envelope.length <= 25 * 1024 * 1024)
        val root = JSONObject(envelope)
        require(root.optString("format") == "activity-vault-v1")
        val salt = unhex(root.getString("salt"))
        val iv = unhex(root.getString("iv"))
        val ciphertext = unhex(root.getString("ciphertext"))
        require(salt.size == 16 && iv.size == 12 && ciphertext.size >= 16)
        val spec = PBEKeySpec(password.toCharArray(), salt, 600000, 256)
        val derived = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(derived, "AES"), GCMParameterSpec(128, iv))
            cipher.updateAAD("activity-vault-v1".toByteArray(Charsets.UTF_8))
            return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } finally {
            derived.fill(0)
        }
    }

    fun seal(text:String,password:String):String {
        require(password.length>=12)
        val random=SecureRandom()
        val salt=ByteArray(16).also{random.nextBytes(it)}
        val iv=ByteArray(12).also{random.nextBytes(it)}
        val spec=PBEKeySpec(password.toCharArray(),salt,600000,256)
        val derived=try{SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded}finally{spec.clearPassword()}
        try{
            val cipher=Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE,SecretKeySpec(derived,"AES"),GCMParameterSpec(128,iv))
            cipher.updateAAD("activity-vault-v1".toByteArray(Charsets.UTF_8))
            return JSONObject().put("format","activity-vault-v1").put("salt",hex(salt)).put("iv",hex(iv)).put("ciphertext",hex(cipher.doFinal(text.toByteArray(Charsets.UTF_8)))).toString()
        }finally{derived.fill(0)}
    }
}
