package dev.nutting.snacktrack.domain

import dev.nutting.snacktrack.data.remote.model.NutritionExtraction
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class NutritionExtractorTest {

    @Test
    fun `given valid image when extraction called then result parsed correctly`() = runTest {
        val fakeProvider = object : InferenceProvider {
            override suspend fun extractNutrition(
                imageBytes: ByteArray,
                prompt: String,
            ): NutritionExtraction = NutritionExtraction(
                productName = "Cheerios",
                servingSize = "1 cup (28g)",
                calories = 100,
                proteinGrams = 3.0,
                carbsGrams = 20.0,
                fatGrams = 2.0,
            )
        }
        val extractor = NutritionExtractor(fakeProvider)
        val result = extractor.extract(byteArrayOf(0x01, 0x02))

        assertTrue(result.isSuccess)
        assertEquals("Cheerios", result.getOrNull()?.productName)
        assertEquals(100, result.getOrNull()?.calories)
    }

    @Test
    fun `given provider throws parse error when extraction called then result is failure`() = runTest {
        val fakeProvider = object : InferenceProvider {
            override suspend fun extractNutrition(
                imageBytes: ByteArray,
                prompt: String,
            ): NutritionExtraction {
                throw kotlinx.serialization.SerializationException("Unexpected token")
            }
        }
        val extractor = NutritionExtractor(fakeProvider)
        val result = extractor.extract(byteArrayOf(0x01, 0x02))

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is ExtractionException.ParseFailure)
    }

    @Test
    fun `given provider returns all null fields when extraction called then result indicates no data found`() = runTest {
        val fakeProvider = object : InferenceProvider {
            override suspend fun extractNutrition(
                imageBytes: ByteArray,
                prompt: String,
            ): NutritionExtraction = NutritionExtraction()
        }
        val extractor = NutritionExtractor(fakeProvider)
        val result = extractor.extract(byteArrayOf(0x01, 0x02))

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is ExtractionException.NoDataFound)
    }

    @Test
    fun `given provider throws extraction exception when extraction called then error propagated`() = runTest {
        val fakeProvider = object : InferenceProvider {
            override suspend fun extractNutrition(
                imageBytes: ByteArray,
                prompt: String,
            ): NutritionExtraction {
                throw ExtractionException.ServerUnreachable()
            }
        }
        val extractor = NutritionExtractor(fakeProvider)
        val result = extractor.extract(byteArrayOf(0x01, 0x02))

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is ExtractionException.ServerUnreachable)
    }
}
