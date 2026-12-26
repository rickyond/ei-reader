package dev.eireader.app.features.reader.data

import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderAssetStoreCopyTest {
    private fun tempDir(): File = Files.createTempDirectory("reader-asset-copy").toFile()

    @Test
    fun `copy writes a renamed asset and leaves no temp file`() = runTest {
        val dir = tempDir()
        try {
            val asset = copyPickedAsset(
                directory = dir,
                prefix = "font",
                displayName = "My Cool Font.ttf",
                extension = "ttf",
                openInput = { ByteArrayInputStream("font-bytes".toByteArray()) },
            )

            assertNotNull(asset)
            assertEquals("My Cool Font.ttf", asset?.displayName)
            val file = File(asset!!.path)
            assertTrue(file.isFile)
            assertEquals("font-bytes", file.readText())
            assertEquals(listOf(file.name), dir.list()?.toList())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `empty input returns null and removes the temp file`() = runTest {
        val dir = tempDir()
        try {
            val asset = copyPickedAsset(dir, "background", "empty.png", "png") {
                ByteArrayInputStream(ByteArray(0))
            }

            assertNull(asset)
            assertTrue(dir.list().orEmpty().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `cancellation mid-copy rethrows and deletes the partial file`() = runTest {
        val dir = tempDir()
        try {
            val job = Job()
            val scope = CoroutineScope(job + StandardTestDispatcher(testScheduler))
            var caught: Throwable? = null
            scope.launch {
                try {
                    copyPickedAsset(dir, "font", "Lilita.ttf", "ttf") {
                        object : InputStream() {
                            override fun read(): Int = error("unused")
                            override fun read(b: ByteArray, off: Int, len: Int): Int {
                                // Cancel while the copy runs; the next
                                // ensureActive() must abort and clean up.
                                job.cancel()
                                b[off] = 1
                                return 1
                            }
                        }
                    }
                } catch (e: Throwable) {
                    caught = e
                    throw e
                }
            }
            testScheduler.advanceUntilIdle()

            assertTrue(caught is CancellationException)
            assertTrue(dir.list().orEmpty().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `read failure returns null and leaves no files behind`() = runTest {
        val dir = tempDir()
        try {
            val asset = copyPickedAsset(dir, "font", "broken.ttf", "ttf") {
                object : InputStream() {
                    override fun read(): Int = error("boom")
                    override fun read(b: ByteArray, off: Int, len: Int): Int = error("boom")
                }
            }

            assertNull(asset)
            assertTrue(dir.list().orEmpty().isEmpty())
        } finally {
            dir.deleteRecursively()
        }
    }
}
