package dev.rickd.gnotes.testing

import dev.rickd.gnotes.data.LocalNote
import dev.rickd.gnotes.sync.*
import java.security.MessageDigest

/** Compiled into the isolated instrumentation APKs only. */
object UpgradeFixtures {
    const val PACKAGE = "dev.rickd.gnotes.preview.upgradedrill"
    const val MARKER = "synthetic-apk-upgrade.ready"
    const val CURRENT_VERSION_CODE = 0L // Filled from the exported build by prepare.py.
    val scope = AccountScope("85000000-0000-4000-8000-000000000001", "86000000-0000-4000-8000-000000000002")
    val earlier = AccountScope(scope.accountId, "86000000-0000-4000-8000-000000000003")
    val note = LocalNote("87000000-0000-4000-8000-000000000004", "Synthetic APK upgrade 東京",
        "Committed synthetic notebook Markdown", 7, 123456789)
    val base = DraftText("Synthetic base", "Original synthetic text", listOf("kept", "東京"))
    val draft = AccountDraft("88000000-0000-4000-8000-000000000005", 3, 1,
        DraftText("Newest synthetic draft", "Newer than the frozen request", base.tags), 9, base)
    val restricted = draft.copy(noteId = "88000000-0000-4000-8000-000000000006", status = "restricted", pauseReason = "access_denied")
    val operation = UploadOperation(scope, "89000000-0000-4000-8000-000000000007", draft.noteId, 2, 9,
        DraftText("Frozen synthetic payload", "Keep this exact pending request", base.tags))
    val control = UploadControlRow(scope.key, "retry", 123456789, 4)
    fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}
