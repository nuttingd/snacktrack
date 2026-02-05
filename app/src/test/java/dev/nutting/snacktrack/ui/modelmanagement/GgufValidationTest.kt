package dev.nutting.snacktrack.ui.modelmanagement

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GgufValidationTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `given file with valid GGUF magic when validated then returns true`() {
        val file = tempFolder.newFile("model.gguf")
        // GGUF magic: 'G' 'G' 'U' 'F' = 0x47 0x47 0x55 0x46 little-endian = 0x46555747
        file.writeBytes(byteArrayOf(0x47, 0x47, 0x55, 0x46) + ByteArray(100))

        assertTrue(ModelManagementViewModel.isValidGguf(file))
    }

    @Test
    fun `given file with invalid magic bytes when validated then returns false`() {
        val file = tempFolder.newFile("not-gguf.bin")
        file.writeBytes(byteArrayOf(0x00, 0x00, 0x00, 0x00) + ByteArray(100))

        assertFalse(ModelManagementViewModel.isValidGguf(file))
    }

    @Test
    fun `given empty file when validated then returns false`() {
        val file = tempFolder.newFile("empty.gguf")

        assertFalse(ModelManagementViewModel.isValidGguf(file))
    }

    @Test
    fun `given file smaller than 4 bytes when validated then returns false`() {
        val file = tempFolder.newFile("tiny.gguf")
        file.writeBytes(byteArrayOf(0x47, 0x47))

        assertFalse(ModelManagementViewModel.isValidGguf(file))
    }

    @Test
    fun `given file with exactly 4 valid bytes when validated then returns true`() {
        val file = tempFolder.newFile("minimal.gguf")
        file.writeBytes(byteArrayOf(0x47, 0x47, 0x55, 0x46))

        assertTrue(ModelManagementViewModel.isValidGguf(file))
    }

    @Test
    fun `given file with reversed magic bytes when validated then returns false`() {
        val file = tempFolder.newFile("reversed.gguf")
        // Big-endian order instead of little-endian
        file.writeBytes(byteArrayOf(0x46, 0x55, 0x47, 0x47))

        assertFalse(ModelManagementViewModel.isValidGguf(file))
    }
}
