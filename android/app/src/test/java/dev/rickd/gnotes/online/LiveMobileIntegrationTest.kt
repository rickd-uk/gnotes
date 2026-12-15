package dev.rickd.gnotes.online

import dev.rickd.gnotes.sync.*
import dev.rickd.gnotes.ui.TodoPriority
import dev.rickd.gnotes.ui.markdownTodos
import dev.rickd.gnotes.ui.updateTodo
import java.util.UUID
import java.io.ByteArrayInputStream
import java.net.URL
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.util.Base64
import javax.net.ssl.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test

class LiveMobileIntegrationTest {
    @Test fun realGoServerSupportsMfaRecoveryCodesAndSafePaginatedDownloads() {
        val origin = System.getenv("GNOTES_ANDROID_TEST_URL")
        assumeTrue("Run through TestAndroidClientIntegration", origin != null)
        require(origin!!.startsWith("https://127.0.0.1:"))
        val certificate = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(
            Base64.getDecoder().decode(System.getenv("GNOTES_ANDROID_TEST_CERT"))))
        val trust = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null); setCertificateEntry("synthetic-fixture", certificate) }
        val managers = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(trust) }
        val tls = SSLContext.getInstance("TLS").apply { init(null, managers.trustManagers, null) }
        val transport = MobileTransport { method, path, body, cookie, csrf ->
            // Test-only origin and trust context; never modifies global TLS validation.
            val connection = URL(origin + path).openConnection() as HttpsURLConnection
            connection.sslSocketFactory = tls.socketFactory
            connection.instanceFollowRedirects = false
            connection.requestMethod = method
            connection.connectTimeout = 10000; connection.readTimeout = 10000
            if (cookie != null) connection.setRequestProperty("Cookie", "gnotes_session=$cookie")
            if (csrf != null) connection.setRequestProperty("X-CSRF-Token", csrf)
            try {
                if (body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(body) }
                }
                val status = connection.responseCode
                val input = if (status in 200..299) connection.inputStream else connection.errorStream
                HttpReply(status, connection.headerFields.filterKeys { it != null }, input?.use { it.readBytes() } ?: byteArrayOf())
            } finally { connection.disconnect() }
        }
        val saved = object : SessionStore {
            var value: SavedSession? = null
            override fun load() = value
            override fun save(session: SavedSession) { value = session }
            override fun clear() { value = null }
        }
        var api = MobileApi(transport, saved)
        val password = "Synthetic Android password".toCharArray()
        assertFalse(api.login("rick", password, charArrayOf()))
        val code = MobileProtocol.objectFrom(transport.request("GET", "/__fixture/totp", null, null, null).body)
            .getValue("code").jsonPrimitive.content
        assertTrue(api.login("rick", password, code.toCharArray()))
        val session = api.session()
        assertNotNull(saved.value)
        api = MobileApi(transport, saved)
        assertTrue(api.restoreSession())
        assertEquals(session, api.session())
        val snapshot = api.snapshot(session)
        val notes = snapshot.notes
        assertEquals(205, notes.size)
        assertEquals(2, notes.count { it.kind == "private" })
        assertTrue(notes.filter { it.kind == "private" }.all { it.title == null && it.markdown == null && it.tags.isEmpty() })
        assertTrue(notes.any { it.title == "After snapshot boundary" && it.markdown == "Catch-up works" })
        assertTrue(notes.any { it.state == "archived" })
        assertTrue(notes.any { it.state == "trashed" })
        assertFalse(notes.any { it.title == "Synthetic 2" || it.markdown?.contains("OTHER ACCOUNT SECRET") == true })
        val readable = notes.first { it.kind == "note" }
        assertEquals(readable, api.readNote(session, readable.id))
        transport.request("POST", "/__fixture/change-after-load", "{}".toByteArray(), null, null)
        val page = api.changes(session, checkNotNull(snapshot.cursor))
        assertFalse(page.hasMore)
        val updated = mergeOnlineRecords(notes, page.records)
        assertEquals("Edited after initial load", updated.single { it.title == "Synthetic 3" }.markdown)
        assertFalse(updated.any { it.title == "Synthetic 4" || it.title == "Synthetic 5" })
        assertEquals(3, updated.count { it.kind == "private" })
        assertTrue(updated.any { it.title == "New after foreground poll" && it.markdown == "Incremental update works" })
        assertTrue(api.changes(session, page.cursor).records.isEmpty())
        val scope = AccountScope.from(session)
        val emptyCreate = UploadOperation(scope, UUID.randomUUID().toString(), UUID.randomUUID().toString(), 1, null,
            DraftText("", "", emptyList()))
        val emptyFailure = assertThrows(OnlineFailure::class.java) { api.submit(session, emptyCreate) }
        assertEquals(400, emptyFailure.status); assertEquals("invalid_request", emptyFailure.code)
        val corrected = emptyCreate.copy(operationId = UUID.randomUUID().toString(), generation = 2,
            text = DraftText("First meaningful save", "Valid create after rejected empty request", emptyList()))
        api.submit(session, corrected)
        assertEquals(corrected.text.markdown, api.readNote(session, corrected.noteId).markdown)
        val create = UploadOperation(scope, UUID.randomUUID().toString(), UUID.randomUUID().toString(), 1, null,
            DraftText("Android upload 東京", "Durable retry ".repeat(2000), listOf("android")))
        var loseResponse = true
        val lossy = MobileApi(MobileTransport { method, path, body, cookie, csrf ->
            val response = transport.request(method, path, body, cookie, csrf)
            if (path == "/api/mobile/v1/operations" && loseResponse) {
                loseResponse = false
                throw java.io.IOException("Synthetic lost committed response")
            }
            response
        }, saved)
        assertTrue(lossy.restoreSession())
        assertThrows(java.io.IOException::class.java) { lossy.submit(session, create) }
        val receipt = lossy.submit(session, create)
        assertEquals(receipt, lossy.submit(session, create))
        val created = lossy.readNote(session, create.noteId)
        assertEquals(create.text.markdown, created.markdown)
        val checklist = "Context from Android\n\n- [ ] Send draft\n"
        val task = markdownTodos(checklist).single()
        val taskDetails = updateTodo(checklist, task, due = "2026-12-31T08:30Z", priority = TodoPriority.HIGH)
        val completedTask = updateTodo(taskDetails, markdownTodos(taskDetails).single(), checked = true)
        val edit = UploadOperation(scope, UUID.randomUUID().toString(), create.noteId, 2, created.version,
            DraftText("Android edited", completedTask, listOf("updated")))
        val editReceipt = lossy.submit(session, edit)
        assertEquals(editReceipt, lossy.submit(session, edit))
        assertEquals(receipt, lossy.submit(session, create)) // Receipt stays historical after a later edit.
        val stale = edit.copy(operationId = UUID.randomUUID().toString(), text = DraftText("Stale", "Must not overwrite", emptyList()))
        assertEquals("version_conflict", assertThrows(OnlineFailure::class.java) { lossy.submit(session, stale) }.code)
        val savedTaskBody = checkNotNull(lossy.readNote(session, create.noteId).markdown)
        assertEquals("Context from Android\n\n- [x] Send draft `todo:2026-12-31T08:30Z;high`\n", savedTaskBody)
        val savedTask = markdownTodos(savedTaskBody).single()
        assertEquals("2026-12-31T08:30Z", savedTask.due)
        assertEquals(TodoPriority.HIGH, savedTask.priority)
        assertTrue(savedTask.checked)
        val reused = create.copy(text = DraftText("Changed payload", "Must not execute", emptyList()))
        assertEquals("operation_id_reused", assertThrows(OnlineFailure::class.java) { lossy.submit(session, reused) }.code)
        assertEquals(1, lossy.snapshot(session).notes.count { it.id == create.noteId })
        kotlinx.coroutines.runBlocking {
            var loseControllerResponse = true
            val controllerApi = MobileApi(MobileTransport { method, path, body, cookie, csrf ->
                val response = transport.request(method, path, body, cookie, csrf)
                if (path == "/api/mobile/v1/operations" && loseControllerResponse) {
                    loseControllerResponse = false
                    throw java.io.IOException("Controller lost committed response")
                }
                response
            }, saved)
            assertTrue(controllerApi.restoreSession())
            val work = MemoryWorkStore()
            val remoteBase = controllerApi.readNote(session, create.noteId)
            val controllerText = DraftText("Controller upload", "Recovered through uploader retry", emptyList())
            work.seed(scope, AccountDraft(create.noteId, 1, 0, controllerText, remoteBase.version, DraftText.from(remoteBase)))
            val frozen = work.pending(scope, create.noteId)
            var clock = 100000L
            assertEquals("retry", AccountUploader(work, MobileUploadClient(controllerApi), { clock }).synchronize(scope).state)
            assertEquals(frozen, work.pending(scope, create.noteId))
            clock += 5000
            val controller = AccountUploader(work, MobileUploadClient(controllerApi), { clock })
            assertEquals(1, controller.synchronize(scope).committed)
            assertEquals(controllerText.markdown, controllerApi.readNote(session, create.noteId).markdown)
            assertEquals(0, work.summary(scope).dirty)
            val beforeConflict = controllerApi.readNote(session, create.noteId)
            val mine = DraftText("My conflict choice", "Preserve the phone version", emptyList())
            work.seed(scope, AccountDraft(create.noteId, 1, 0, mine, beforeConflict.version, DraftText.from(beforeConflict)))
            controllerApi.submit(session, UploadOperation(scope, UUID.randomUUID().toString(), create.noteId, 1,
                beforeConflict.version, DraftText("Concurrent remote edit", "Website equivalent update", emptyList())))
            val uncertain = work.operations.toMap()
            assertEquals(1, controller.reconcile(scope).checked)
            assertEquals(mine, work.draft(scope, create.noteId)!!.text)
            assertEquals("conflict", work.draft(scope, create.noteId)!!.status)
            assertNull(work.draft(scope, create.noteId)!!.pauseReason) // A read cannot prove rejection of a lost write.
            assertEquals(uncertain, work.operations)
            assertEquals(1, controller.synchronize(scope).paused)
            val review = checkNotNull(controller.reviewConflict(scope, create.noteId))
            assertEquals("Website equivalent update", review.remote.markdown)
            assertEquals(mine, review.local)
            var preservedConflict: AccountRecoveryBundle? = null
            assertEquals("resolved", controller.resolveConflict(review, ConflictChoice.USE_LOCAL) { draft ->
                val evidence = AccountRecoveryBundle(scope, "active", listOf(draft),
                    work.operations.values.filter { it.scope == scope && it.noteId == draft.noteId }, work.control(scope))
                var bytes = ByteArray(0)
                val document = object : dev.rickd.gnotes.data.RecoveryDocument {
                    override fun read() = ByteArrayInputStream(bytes)
                    override fun write(archive: ByteArray) { bytes = archive.copyOf() }
                }
                try {
                    AccountRecoveryController(AccountRecoverySource { evidence }, MobileUploadClient(controllerApi))
                        .export(scope, document, "Synthetic conflict passphrase".toCharArray())
                    preservedConflict = AccountRecoveryArchive.decrypt(bytes, "Synthetic conflict passphrase".toCharArray())
                } finally { bytes.fill(0) }
            })
            assertEquals(mine, preservedConflict!!.drafts.single().text)
            assertEquals(review.remote, preservedConflict!!.drafts.single().remote)
            assertEquals(1, preservedConflict!!.operations.size)
            assertEquals(1, controller.synchronize(scope).committed)
            assertEquals(mine.markdown, controllerApi.readNote(session, create.noteId).markdown)
            work.edit(scope, create.noteId, DraftText("Recovery draft", "Keep offline phone edits", emptyList()))
            val recoveryBundle = AccountRecoveryBundle(scope, "active", listOf(checkNotNull(work.draft(scope, create.noteId))),
                emptyList(), work.control(scope))
            val recovery = AccountRecoveryController(AccountRecoverySource { recoveryBundle }, MobileUploadClient(controllerApi))
            val recoveryDocument = object : dev.rickd.gnotes.data.RecoveryDocument {
                var bytes = ByteArray(0)
                override fun read() = ByteArrayInputStream(bytes)
                override fun write(archive: ByteArray) { bytes = archive.copyOf() }
            }
            recovery.export(scope, recoveryDocument, "Synthetic recovery passphrase".toCharArray())
            assertEquals(recoveryBundle.drafts, recovery.openForAccount(scope.accountId, recoveryDocument,
                "Synthetic recovery passphrase".toCharArray()).drafts)
            assertEquals(mine.markdown, controllerApi.readNote(session, create.noteId).markdown)
            val privateId = notes.first { it.kind == "private" }.id
            val restricted = AccountRecoveryBundle(scope, "active", listOf(AccountDraft(privateId, 1, 0,
                mine, 1, mine, status = "restricted")), emptyList(), UploadControl())
            val restrictedRecovery = AccountRecoveryController(AccountRecoverySource { restricted }, MobileUploadClient(controllerApi))
            val previousArchive = recoveryDocument.bytes.copyOf()
            assertTrue(runCatching { restrictedRecovery.export(scope, recoveryDocument,
                "Synthetic recovery passphrase".toCharArray()) }.isFailure)
            assertArrayEquals(previousArchive, recoveryDocument.bytes)
        }
        val recoveryIds = MobileProtocol.objectFrom(transport.request("GET", "/__fixture/recovery-context", null, null, null).body)
        val privateRecoveryId = recoveryIds.getValue("private").jsonPrimitive.content
        val deletedRecoveryId = recoveryIds.getValue("deleted").jsonPrimitive.content
        val otherRecoveryId = recoveryIds.getValue("other").jsonPrimitive.content
        val recoveryCheck = LocalRecoveryCheck(scope, "copy", "a".repeat(64), listOf(privateRecoveryId, deletedRecoveryId))
        fun recoveryProof(code: String, privacy: String = "123456") = LocalRecoveryProof("Synthetic Android password".toCharArray(), code.toCharArray(), privacy.toCharArray())
        val wrongPrivacy = recoveryProof("b".repeat(32), "999999")
        assertEquals("recovery_proof_invalid", assertThrows(OnlineFailure::class.java) {
            api.authorizeLocalRecovery(session, recoveryCheck, wrongPrivacy)
        }.code)
        assertTrue(wrongPrivacy.password.all { it == '\u0000' } && wrongPrivacy.privacyCode.all { it == '\u0000' })
        api.authorizeLocalRecovery(session, recoveryCheck, recoveryProof("b".repeat(32)))
        assertEquals("mfa_proof_required", assertThrows(OnlineFailure::class.java) {
            api.authorizeLocalRecovery(session, recoveryCheck, recoveryProof("b".repeat(32)))
        }.code)
        assertEquals("private", api.readAccountNote(session, privateRecoveryId).kind)
        assertEquals("deleted", api.readAccountNote(session, deletedRecoveryId).kind)
        val deniedRecovery = LocalRecoveryCheck(scope, "review", "a".repeat(64), listOf(privateRecoveryId, otherRecoveryId))
        assertEquals("note_unavailable", assertThrows(OnlineFailure::class.java) {
            api.authorizeLocalRecovery(session, deniedRecovery, recoveryProof("c".repeat(32)))
        }.code)
        api.authorizeLocalRecovery(session, recoveryCheck, recoveryProof("c".repeat(32))) // Denied batch did not spend proof.
        kotlinx.coroutines.runBlocking {
            val preserved = DraftText("Preserved private phone draft", "Synthetic recovery text kept on the phone", listOf("tag"))
            val retainedWork = MemoryWorkStore()
            for (id in listOf(privateRecoveryId, deletedRecoveryId, otherRecoveryId))
                retainedWork.seed(scope, AccountDraft(id, 1, 0, preserved, 1, preserved))
            val frozenRequests = retainedWork.operations.toMap()
            assertEquals(3, AccountUploader(retainedWork, MobileUploadClient(api)).reconcile(scope).checked)
            assertEquals("restricted", retainedWork.draft(scope, privateRecoveryId)!!.status)
            assertEquals("unavailable", retainedWork.draft(scope, deletedRecoveryId)!!.status)
            assertEquals("unavailable", retainedWork.draft(scope, otherRecoveryId)!!.status)
            assertEquals(frozenRequests, retainedWork.operations)
            assertTrue(retainedWork.drafts.values.all { it.text == preserved })
            val retainedBuffer = EditorBuffer(scope, privateRecoveryId, UUID.randomUUID().toString(), 1, 1, preserved,
                DraftText("Portable private buffer", "Newest private buffer from actual Kotlin client", listOf("kept-buffer-tag")))
            val proofBundle = AccountRecoveryBundle(scope, "quarantined", listOf(privateRecoveryId, deletedRecoveryId).map {
                AccountDraft(it, 1, 0, preserved, 1, preserved, status = "restricted")
            }, emptyList(), UploadControl(), listOf(retainedBuffer))
            val proofArchive = AccountRecoveryArchive.encrypt(proofBundle, "Synthetic archive passphrase".toCharArray())
            val document = object : dev.rickd.gnotes.data.RecoveryDocument {
                override fun read() = ByteArrayInputStream(proofArchive)
                override fun write(archive: ByteArray) = error("No output during proof review")
            }
            val controller = AccountRecoveryController(AccountRecoverySource { proofBundle }, MobileUploadClient(api))
            val required = runCatching { controller.openForAccount(scope.accountId, document, "Synthetic archive passphrase".toCharArray()) }
                .exceptionOrNull() as LocalRecoveryProofRequired
            val opened = controller.openForAccount(scope.accountId, document, "Synthetic archive passphrase".toCharArray(),
                LocalRecoveryAuthorization(required.check, recoveryProof("d".repeat(32))))
            assertEquals(proofBundle.drafts, opened.drafts)
            assertEquals(retainedBuffer.json(), opened.editorBuffers.single().json())
            val copyRequired = runCatching {
                controller.withOpenedArchive(scope.accountId, document, "Synthetic archive passphrase".toCharArray(), action = "copy",
                    selectedNoteId = privateRecoveryId, expectedGeneration = 1, selectedBuffer = retainedBuffer.token) { _, _ -> error("Proof was not supplied") }
            }.exceptionOrNull() as LocalRecoveryProofRequired
            assertEquals(listOf(privateRecoveryId), copyRequired.check.noteIds)
            var copied: DraftText? = null
            controller.withOpenedArchive(scope.accountId, document, "Synthetic archive passphrase".toCharArray(), action = "copy",
                authorization = LocalRecoveryAuthorization(copyRequired.check, recoveryProof("e".repeat(32))),
                selectedNoteId = privateRecoveryId, expectedGeneration = 1, selectedBuffer = retainedBuffer.token) { recovered, _ -> copied = recovered.editorBuffers.single { it.token == retainedBuffer.token }.text }
            assertEquals(retainedBuffer.text, copied)
            assertEquals("private", api.readAccountNote(session, privateRecoveryId).kind)
            assertEquals("deleted", api.readAccountNote(session, deletedRecoveryId).kind)
        }
        api.logout(session)
        assertNull(saved.value)
        assertThrows(OnlineFailure::class.java) { api.session() }
        assertTrue(api.login("rick", password, "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa".toCharArray()))
        val reauthenticated = api.session()
        assertEquals(receipt, api.submit(reauthenticated, create))
        api.logout(reauthenticated)
    }
}
