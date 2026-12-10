package com.mochyy.mochymusic.backup.drive

import java.io.IOException
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GoogleDriveBackupTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val server = MockWebServer()
    private val drive = GoogleDriveBackup({ "test-authorization" }, OkHttpClient(), server.url("/"))

    @After
    fun closeServer() = server.shutdown()

    @Test
    fun uploadStoresZipInPrivateAppFolder() {
        val zip = temp.newFile().apply { writeText("zip payload") }
        val progress = mutableListOf<Float>()
        server.enqueue(MockResponse().setResponseCode(201).setBody(metadata))

        assertEquals("backup_id", drive.upload(zip, "backup.zip") { progress.add(it) }.id)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/upload/drive/v3/files", request.requestUrl!!.encodedPath)
        assertEquals("multipart", request.requestUrl!!.queryParameter("uploadType"))
        assertEquals("Bearer test-authorization", request.getHeader("Authorization"))
        assertTrue(request.getHeader("Content-Type")!!.startsWith("multipart/related;"))
        val payload = request.body.readUtf8()
        assertTrue(payload.contains(""""parents":["appDataFolder"]"""))
        assertTrue(payload.contains(""""mochyBackup":"zip""""))
        assertTrue(payload.contains("zip payload"))
        assertEquals(listOf(0f, 1f), progress)
    }

    @Test
    fun listFollowsPageTokenEvenWhenFirstPageIsEmpty() {
        server.enqueue(MockResponse().setBody("""{"nextPageToken":"more +&","files":[]}"""))
        server.enqueue(MockResponse().setBody("""{"files":[$metadata]}"""))

        val backup = drive.list().single()
        assertEquals("backup.zip", backup.name)
        assertEquals(6L, backup.bytes)
        assertEquals(1_704_067_200_000L, backup.modifiedAt)
        val first = server.takeRequest().requestUrl!!
        val second = server.takeRequest().requestUrl!!
        assertEquals("appDataFolder", first.queryParameter("spaces"))
        assertTrue(first.queryParameter("q")!!.contains("key='mochyBackup'"))
        assertEquals("more +&", second.queryParameter("pageToken"))
    }

    @Test
    fun downloadReplacesDestinationAfterCompleteTransfer() {
        val destination = temp.newFile().apply { writeText("old copy") }
        server.enqueue(MockResponse().setBody("abcdef"))
        drive.download(GoogleDriveBackupFile("backup_id", "backup.zip", 6, 0), destination)

        assertEquals("abcdef", destination.readText())
        assertEquals("/drive/v3/files/backup_id?alt=media", server.takeRequest().path)
        assertEquals(listOf(destination), destination.parentFile!!.listFiles()!!.toList())
    }

    @Test
    fun incompleteDownloadPreservesDestination() {
        val destination = temp.newFile().apply { writeText("old copy") }
        server.enqueue(MockResponse().setBody("too short"))
        assertThrows(IOException::class.java) {
            drive.download(GoogleDriveBackupFile("backup_id", "backup.zip", 20, 0), destination)
        }
        assertEquals("old copy", destination.readText())
        assertEquals(listOf(destination), destination.parentFile!!.listFiles()!!.toList())
    }

    @Test
    fun deleteUsesPermanentDeleteAndAcceptsAlreadyMissingFile() {
        val backup = GoogleDriveBackupFile("backup_id", "backup.zip", 6, 0)
        for (status in listOf(204, 404)) {
            server.enqueue(MockResponse().setResponseCode(status))
            drive.delete(backup)
            val request = server.takeRequest()
            assertEquals("DELETE", request.method)
            assertEquals("/drive/v3/files/backup_id", request.path)
        }
    }

    @Test
    fun failedRequestExposesStatusWithoutLeakingResponse() {
        server.enqueue(MockResponse().setResponseCode(401).setBody("private error body"))
        val failure = assertThrows(GoogleDriveBackupException::class.java) { drive.list() }
        assertEquals(401, failure.statusCode)
        assertFalse(failure.message!!.contains("private error body"))
    }

    @Test
    fun fullDriveKeepsTheGoogleErrorReasonWithoutLeakingResponse() {
        val zip = temp.newFile().apply { writeText("zip payload") }
        server.enqueue(MockResponse().setResponseCode(403).setBody(
            """{"error":{"errors":[{"reason":"storageQuotaExceeded"}],"message":"private error body"}}""",
        ))

        val failure = assertThrows(GoogleDriveBackupException::class.java) { drive.upload(zip, "backup.zip") }
        assertEquals(403, failure.statusCode)
        assertEquals("storageQuotaExceeded", failure.reason)
        assertFalse(failure.message!!.contains("private error body"))
    }

    @Test
    fun deleteRejectsInvalidFileIdBeforeSendingARequest() {
        for (id in listOf("../", ".", "some/id", "")) {
            assertThrows(IllegalArgumentException::class.java) {
                drive.delete(GoogleDriveBackupFile(id, "backup.zip", 6, 0))
            }
        }
        assertEquals(0, server.requestCount)
    }

    private val metadata =
        """{"id":"backup_id","name":"backup.zip","size":"6","modifiedTime":"2024-01-01T00:00:00.000Z"}"""
}
