package dev.rickd.gnotes.data

import android.content.ContentResolver
import android.net.Uri
import java.io.IOException

class AndroidRecoveryDocument(private val resolver: ContentResolver, private val uri: Uri) : RecoveryDocument {
    override fun read() = resolver.openInputStream(uri) ?: throw IOException("Document cannot be read")

    override fun write(archive: ByteArray) {
        val output = resolver.openOutputStream(uri, "wt") ?: throw IOException("Document cannot be written")
        output.use { it.write(archive); it.flush() }
    }
}
