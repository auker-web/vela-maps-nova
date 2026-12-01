package app.vela.core.voice

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The installer's marker: a voice dir is only trusted when every file has its recorded size. */
class VelaPiperMarkerTest {
    private fun voiceDir(): File {
        val d = Files.createTempDirectory("voice").toFile()
        File(d, "v.onnx").writeBytes(ByteArray(1000))
        File(d, "tokens.txt").writeText("a 1\n")
        File(d, "espeak-ng-data").mkdirs()
        File(d, "espeak-ng-data/phontab").writeBytes(ByteArray(50))
        return d
    }

    @Test fun noMarkerIsNotTrusted() {
        val d = voiceDir()
        assertFalse(VelaPiper.markerOk(d, full = true))
        assertFalse(VelaPiper.markerOk(d, full = false, only = setOf("v.onnx", "tokens.txt")))
    }

    @Test fun markedDirIsTrusted() {
        val d = voiceDir()
        VelaPiper.writeMarker(d)
        assertTrue(VelaPiper.markerOk(d, full = true))
        assertTrue(VelaPiper.markerOk(d, full = false, only = setOf("v.onnx", "tokens.txt")))
    }

    @Test fun cutOffModelIsNotTrusted() {
        val d = voiceDir()
        VelaPiper.writeMarker(d)
        java.io.RandomAccessFile(File(d, "v.onnx"), "rw").use { it.setLength(400) }
        assertFalse(VelaPiper.markerOk(d, full = false, only = setOf("v.onnx", "tokens.txt")))
        assertFalse(VelaPiper.markerOk(d, full = true))
    }

    @Test fun missingDataFileFailsTheFullCheck() {
        val d = voiceDir()
        VelaPiper.writeMarker(d)
        File(d, "espeak-ng-data/phontab").delete()
        assertTrue(VelaPiper.markerOk(d, full = false, only = setOf("v.onnx", "tokens.txt")))
        assertFalse(VelaPiper.markerOk(d, full = true))
    }
}
