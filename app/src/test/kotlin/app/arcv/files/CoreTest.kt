package app.arcv.files

import androidx.compose.foundation.layout.size
import app.arcv.files.archive.ArchiveFormat
import app.arcv.files.archive.Formats
import app.arcv.files.core.FixedConflicts
import app.arcv.files.core.Fmt
import app.arcv.files.core.Names
import app.arcv.files.core.NoProgress
import app.arcv.files.core.Resolution
import app.arcv.files.fs.FileOps
import app.arcv.files.fs.Sorter
import app.arcv.files.fs.Trash
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CoreTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun validateNames() {
        assertNull(Names.validate("report.pdf"))
        assertNotNull(Names.validate(""))
        assertNotNull(Names.validate(".."))
        assertNotNull(Names.validate("a/b"))
        assertNotNull(Names.validate("what?"))
        assertNotNull(Names.validate("x".repeat(300)))
    }

    @Test fun uniqueNames() {
        val d = tmp.newFolder()
        File(d, "a.txt").writeText("x")
        assertEquals("a (1).txt", Names.uniqueIn(d, "a.txt"))
        File(d, "a (1).txt").writeText("x")
        assertEquals("a (2).txt", Names.uniqueIn(d, "a.txt"))
        File(d, "b.tar.gz").writeText("x")
        assertEquals("b (1).tar.gz", Names.uniqueIn(d, "b.tar.gz"))
    }

    @Test fun zipSlipPathsAreBlocked() {
        val root = tmp.newFolder("dest")
        assertNull(Names.safeResolve(root, "../evil.txt"))
        assertNull(Names.safeResolve(root, "a/../../evil.txt"))
        assertNull(Names.safeResolve(root, "..\\evil.txt"))
        assertNull(Names.safeResolve(root, "C:\\Windows\\x"))
        assertNull(Names.safeResolve(root, ""))
        val ok = Names.safeResolve(root, "/abs/inside.txt")
        assertNotNull(ok)
        assertTrue(ok!!.path.startsWith(root.canonicalPath))
        assertNotNull(Names.safeResolve(root, "dir/sub/file.txt"))
    }

    @Test fun globMatching() {
        val g = Names.glob("*.zip")!!
        assertTrue(g.matches("backup.ZIP"))
        assertFalse(g.matches("backup.zip.txt"))
        assertNull(Names.glob("plain"))
        assertTrue(Names.glob("rep??t.pdf")!!.matches("report.pdf"))
    }

    @Test fun naturalSort() {
        val l = listOf("file10", "file2", "File1", "file02").sortedWith(Comparator { a, b -> Sorter.natural(a, b) })
        assertEquals(listOf("File1", "file2", "file02", "file10"), l)
    }

    @Test fun sizeFormatting() {
        assertEquals("0 B", Fmt.size(0))
        assertEquals("1.00 KiB", Fmt.size(1024))
        assertEquals("1.00 kB", Fmt.size(1000, true))
        assertEquals("—", Fmt.size(-1))
    }

    @Test fun formatDetection() {
        assertEquals(ArchiveFormat.TAR_GZ, Formats.byName("x.tar.gz"))
        assertEquals(ArchiveFormat.GZ, Formats.byName("x.gz"))
        assertEquals(ArchiveFormat.ZIP, Formats.byName("app.APK"))
        assertEquals(ArchiveFormat.ZIP, Formats.byName("x.zip.001"))
        assertNull(Formats.byName("notes.txt"))
        val fake = tmp.newFile("fake.zip")
        fake.writeText("this is not a zip")
        assertNull(Formats.detect(fake))
    }

    @Test fun copyKeepBothAndMove() {
        val src = tmp.newFolder("src")
        val dst = tmp.newFolder("dst")
        File(src, "a.txt").writeText("one")
        File(dst, "a.txt").writeText("existing")
        val r = FileOps.copy(listOf(File(src, "a.txt")), dst, false, FixedConflicts(Resolution.KEEP_BOTH), NoProgress)
        assertTrue(r.ok)
        assertEquals("existing", File(dst, "a.txt").readText())
        assertEquals("one", File(dst, "a (1).txt").readText())
        val m = FileOps.copy(listOf(File(src, "a.txt")), dst, true, FixedConflicts(Resolution.REPLACE), NoProgress)
        assertTrue(m.ok)
        assertFalse(File(src, "a.txt").exists())
        assertEquals("one", File(dst, "a.txt").readText())
    }

    @Test fun cannotCopyFolderIntoItself() {
        val d = tmp.newFolder("outer")
        val inner = File(d, "inner").also { it.mkdirs() }
        val r = FileOps.copy(listOf(d), inner, false, FixedConflicts(Resolution.SKIP), NoProgress)
        assertFalse(r.ok)
    }

    @Test fun trashRoundTrip() {
        val root = tmp.newFolder("vol")
        val trash = Trash { listOf(root) }
        val f = File(root, "doc.txt").also { it.writeText("hello") }
        val item = trash.moveToTrash(f, NoProgress)
        assertFalse(f.exists())
        assertEquals(1, trash.list().size)
        val back = trash.restore(item)
        assertEquals("hello", back.readText())
        assertEquals(0, trash.list().size)
    }
}
