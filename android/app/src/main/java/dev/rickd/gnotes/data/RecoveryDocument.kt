package dev.rickd.gnotes.data

import java.io.InputStream

/** Access only to the document explicitly selected through Android's system picker. */
interface RecoveryDocument {
    fun read(): InputStream
    fun write(archive: ByteArray)
}
