package dev.aasim.bootstick

import org.junit.Assert.*
import org.junit.Test

class RegressionTest {
    @Test fun sameDriveFromPickerDownloadsAndScan() {
        for (prefix in listOf("/storage/emulated/0", "/sdcard", "/storage/self/primary",
            "/mnt/runtime/default/emulated/0", "/mnt/user/0/emulated/0", "/mnt/pass_through/0/emulated/0", "/data/media/0")) {
            assertEquals("/data/media/0/Download/My ISO.iso", storagePath("$prefix/Download/My ISO.iso"))
        }
        for (prefix in listOf("/storage", "/mnt/user/0", "/mnt/pass_through/0")) {
            assertEquals("/mnt/media_rw/AB12-CD34/a.img", storagePath("$prefix/AB12-CD34/a.img"))
        }
        assertEquals("/storage/emulated/10/a.img", storagePath("/storage/emulated/10/a.img"))
    }

    @Test fun successfulExitAloneDoesNotProveMount() {
        val expected = listOf(Mount("/a.iso", "ro"), Mount("/b.img", "disk"))
        val info = "root=1\nlinked=1\nbound=1\nlun1=disk:/b.img\nlun0=ro:/a.iso"
        assertTrue(Output(0, info).matchesDrives(expected))
        for (bad in listOf("linked=1", "bound=1", "root=1", "/b.img", "ro:", "/a.iso")) {
            assertFalse(Output(0, info.replace(bad, "")).matchesDrives(expected))
        }
        assertFalse(Output(1, info).matchesDrives(expected))
        assertFalse(Output(0, info).matchesDrives(expected.reversed()))
    }

    @Test fun checksumsBelongToWholeFilenames() {
        val a = "a".repeat(64)
        val b = "b".repeat(64)
        val sums = "$a  old-linux.iso\n$a  linux.iso.sig\n$b *linux.iso"
        assertEquals(b, namedChecksum(sums, "linux.iso"))
        assertEquals(b, namedChecksum("SHA256 (linux.iso) = $b", "linux.iso"))
        assertEquals(b, namedChecksum("$b  ./a[2].iso", "a[2].iso"))
        assertNull(namedChecksum("$a  old-linux.iso", "linux.iso"))
        assertNull(namedChecksum("$a linux.iso $b other.iso", "linux.iso"))
    }

    @Test fun opticalImagesAndLegacyDevices() {
        for (marker in listOf("BEA01", "NSR02", "NSR03")) {
            val header = ByteArray(HEAD_SIZE)
            marker.toByteArray().copyInto(header, 32769)
            assertEquals("iso", kindOf(header))
        }
        val legacy = Output(0, "supports_cdrom=0\nsupports_ro=1")
        assertEquals(listOf("ro"), availableModes("windows.iso", legacy))
        assertEquals(listOf("ro", "disk"), availableModes("save.img", legacy))
        assertTrue(availableModes("demo.iso", Output(0, "supports_cdrom=0\nsupports_ro=0")).isEmpty())
    }

    @Test fun exactRangeRequired() {
        assertTrue(matchesRange("bytes 2-4/8", 2, 4, 8))
        for (header in listOf(null, "bytes 1-4/8", "bytes 2-5/8", "bytes 2-4/10", "bytes 2-4/*"))
            assertFalse(matchesRange(header, 2, 4, 8))
    }

    @Test fun incompleteOrInconsistentPartsRestart() {
        val plan = listOf(Seg(0, 3), Seg(4, 7))
        val saved = listOf(Seg(0, 3, 4), Seg(4, 7, 2))
        assertTrue(canResume(saved, plan, 6))
        assertFalse(canResume(saved, plan, 5))
        assertFalse(canResume(saved, listOf(Seg(0, 7)), 8))
        assertFalse(canResume(listOf(Seg(0, 3, 5), Seg(4, 7)), plan, 8))
        assertFalse(canResume(listOf(Seg(0, 3, -1), Seg(4, 7)), plan, 8))
    }
}
