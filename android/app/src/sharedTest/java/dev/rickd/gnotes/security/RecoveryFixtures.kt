package dev.rickd.gnotes.security

import dev.rickd.gnotes.data.LocalNote
import java.util.Base64

object RecoveryFixtures {
    const val PASSWORD = "Synthetic passphrase 日本語"
    val note = LocalNote("10000000-0000-4000-8000-000000000001", "Fixture 日本語",
        "Independent Python backup\n😀", 7, 1700000000000)

    /** Independently produced with Python hashlib.pbkdf2_hmac + cryptography AESGCM. */
    fun archive(): ByteArray = Base64.getDecoder().decode(
        "R05PVEVTQVIAAAABAAknwAABAgMEBQYHCAkKCwwNDg8QERITFBUWFxgZGhsAAACD6rVjtNFTKgk4/lTHSG2/" +
        "DrZRt/ogwy5mx3G3iHqGJ7Qccca8m43bi5llk4QYIL4ipMpx8BQmRUsvpQirzYmGvusM5+LBr31U1hEOx" +
        "Aoz7RPEI8ZLEVvrJE4+JgKvBNTqgvN4zTRG1gbZQ5osJeg6ygRWotPNMhe3fWdKn+oPKnTFOdQ=")
}
