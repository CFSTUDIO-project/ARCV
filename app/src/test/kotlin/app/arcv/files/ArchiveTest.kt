package app.arcv.files

import androidx.compose.foundation.layout.size
import app.arcv.files.archive.ArchiveError
import app.arcv.files.archive.ArchiveExtractor
import app.arcv.files.archive.ArchiveFormat
import app.arcv.files.archive.ArchiveTester
import app.arcv.files.archive.ArchiveWriter
import app.arcv.files.archive.Archives
import app.arcv.files.archive.ExtractOptions
import app.arcv.files.archive.Formats
import app.arcv.files.archive.Level
import app.arcv.files.archive.Splitter
import app.arcv.files.core.FixedConflicts
import app.arcv.files.core.NoProgress
import app.arcv.files.core.Resolution
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArchiveTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun sample(): File {
        val d = tmp.newFolder("data")
        File(d, "hello.txt").writeText("Hello, ARCV!")
        File(d, "sub").mkdirs()
        File(d, "sub/numbers.txt").writeText((1..2000).joinToString("\n"))
        File(d, "empty").mkdirs()
        return d
    }

    private fun roundTrip(fmt: ArchiveFormat, pw: CharArray? = null, openPw: CharArray? = pw) {
        val src = sample()
        val arc = File(tmp.root, "out." + fmt.defaultExt)
        val res = ArchiveWriter.create(listOf(src), arc, fmt, Level.NORMAL, pw, true, NoProgress)
        assertTrue(res.ok)
        assertTrue(arc.length() > 0)
        assertEquals(fmt, Formats.detect(arc))
        val s = Archives.open(arc, openPw, NoProgress)
        s.verifyPassword()
        assertTrue(s.entries.any { it.path == "data/hello.txt" })
        assertTrue(s.entries.any { it.path == "data/sub/numbers.txt" })
        val dest = tmp.newFolder("extract-" + fmt.name)
        val r = ArchiveExtractor.extract(s, dest, ExtractOptions(), FixedConflicts(Resolution.REPLACE), NoProgress)
        assertTrue(r.failures.toString(), r.ok)
        assertEquals("Hello, ARCV!", File(dest, "data/hello.txt").readText())
        assertEquals((1..2000).joinToString("\n"), File(dest, "data/sub/numbers.txt").readText())
        assertTrue(File(dest, "data/empty").isDirectory)
        val t = ArchiveTester.test(s, NoProgress)
        assertTrue(t.failures.toString(), t.ok)
    }

    @Test fun zip() = roundTrip(ArchiveFormat.ZIP)
    @Test fun sevenZ() = roundTrip(ArchiveFormat.SEVEN_Z)
    @Test fun tar() = roundTrip(ArchiveFormat.TAR)
    @Test fun tarGz() = roundTrip(ArchiveFormat.TAR_GZ)
    @Test fun tarBz2() = roundTrip(ArchiveFormat.TAR_BZ2)
    @Test fun tarXz() = roundTrip(ArchiveFormat.TAR_XZ)
    @Test fun tarLz4() = roundTrip(ArchiveFormat.TAR_LZ4)

    @Test fun zipWithAesPassword() {
        roundTrip(ArchiveFormat.ZIP, "s3cret".toCharArray())
    }

    @Test fun zipPasswordIsRequiredAndChecked() {
        val src = sample()
        val arc = File(tmp.root, "locked.zip")
        ArchiveWriter.create(listOf(src), arc, ArchiveFormat.ZIP, Level.FAST, "right".toCharArray(), true, NoProgress)
        val noPw = Archives.open(arc, null, NoProgress)
        assertTrue(noPw.encrypted)
        try { noPw.verifyPassword(); fail("expected PasswordRequired") } catch (e: ArchiveError.PasswordRequired) { }
        val wrong = Archives.open(arc, "wrong".toCharArray(), NoProgress)
        try { wrong.verifyPassword(); fail("expected WrongPassword") } catch (e: ArchiveError.WrongPassword) { }
    }

    @Test fun singleStreamCompressors() {
        val f = tmp.newFile("notes.txt")
        f.writeText("plain text ".repeat(500))
        for (fmt in listOf(ArchiveFormat.GZ, ArchiveFormat.BZ2, ArchiveFormat.XZ, ArchiveFormat.LZ4)) {
            val arc = File(tmp.root, "notes.txt." + fmt.defaultExt)
            ArchiveWriter.create(listOf(f), arc, fmt, Level.NORMAL, null, true, NoProgress)
            val s = Archives.open(arc, null, NoProgress)
            assertEquals(1, s.entries.size)
            assertEquals("notes.txt", s.entries[0].path)
            val dest = tmp.newFolder("single-" + fmt.name)
            ArchiveExtractor.extract(s, dest, ExtractOptions(), FixedConflicts(Resolution.REPLACE), NoProgress)
            assertEquals(f.readText(), File(dest, "notes.txt").readText())
        }
    }

    @Test fun maliciousZipSlipEntriesAreBlocked() {
        val evil = File(tmp.root, "evil.zip")
        ZipOutputStream(FileOutputStream(evil)).use { z ->
            z.putNextEntry(ZipEntry("../escaped.txt")); z.write("pwned".toByteArray()); z.closeEntry()
            z.putNextEntry(ZipEntry("ok/fine.txt")); z.write("fine".toByteArray()); z.closeEntry()
        }
        val dest = tmp.newFolder("safe-dest")
        val s = Archives.open(evil, null, NoProgress)
        val r = ArchiveExtractor.extract(s, dest, ExtractOptions(), FixedConflicts(Resolution.REPLACE), NoProgress)
        assertFalse(File(dest.parentFile, "escaped.txt").exists())
        assertTrue(r.failures.any { it.contains("Blocked") })
        assertEquals("fine", File(dest, "ok/fine.txt").readText())
    }

    @Test fun selectiveExtractionWithPrefix() {
        val src = sample()
        val arc = File(tmp.root, "sel.zip")
        ArchiveWriter.create(listOf(src), arc, ArchiveFormat.ZIP, Level.NORMAL, null, true, NoProgress)
        val s = Archives.open(arc, null, NoProgress)
        val dest = tmp.newFolder("sel-dest")
        ArchiveExtractor.extract(s, dest, ExtractOptions(setOf("data/sub"), "data"), FixedConflicts(Resolution.REPLACE), NoProgress)
        assertTrue(File(dest, "sub/numbers.txt").exists())
        assertFalse(File(dest, "hello.txt").exists())
    }

    @Test fun splitAndJoinVolumes() {
        val f = tmp.newFile("big.bin")
        f.writeBytes(ByteArray(300_000) { (it % 251).toByte() })
        val original = f.readBytes()
        val parts = Splitter.split(f, 100_000, NoProgress)
        assertEquals(3, parts.size)
        assertFalse(f.exists())
        val first = parts[0]
        val found = Splitter.partsOf(first)!!
        assertEquals(3, found.size)
        val joined = File(tmp.root, "joined.bin")
        Splitter.join(found, joined, NoProgress)
        assertArrayEquals(original, joined.readBytes())
    }

    @Test fun corruptArchiveIsReportedNotAccepted() {
        val src = sample()
        val arc = File(tmp.root, "bad.tar.gz")
        ArchiveWriter.create(listOf(src), arc, ArchiveFormat.TAR_GZ, Level.NORMAL, null, true, NoProgress)
        val bytes = arc.readBytes()
        arc.writeBytes(bytes.copyOf(bytes.size / 2))
        try {
            val s = Archives.open(arc, null, NoProgress)
            val t = ArchiveTester.test(s, NoProgress)
            assertFalse(t.ok)
        } catch (e: java.io.IOException) {
            // also acceptable: damaged archives may be rejected when opened
        }
    }
}
