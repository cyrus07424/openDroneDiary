package utils

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertEquals

class AllDataExporterTest {
    private fun unzip(bytes: ByteArray): Map<String, String> {
        val result = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes), Charsets.UTF_8).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                result[entry.name] = zip.readBytes().toString(Charsets.UTF_8)
                zip.closeEntry()
            }
        }
        return result
    }

    @Test
    fun bundlesEachCsvUnderItsFileName() {
        val files = linkedMapOf(
            "aircraft.csv" to "機体\nA\n",
            "pilots.csv" to "パイロット\nB\n"
        )
        assertEquals(files, unzip(AllDataExporter.zip(files)))
    }

    @Test
    fun emptyInputProducesValidEmptyZip() {
        assertEquals(emptyMap(), unzip(AllDataExporter.zip(emptyMap())))
    }
}
