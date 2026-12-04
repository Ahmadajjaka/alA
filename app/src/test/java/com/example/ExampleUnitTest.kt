package com.example

import com.example.ai.document.ContextChunker
import com.example.scanner.crop.DocumentQuad
import com.example.scanner.crop.EdgeDetector
import com.example.scanner.crop.NormalizedPoint
import com.example.utils.ArabicNormalizer
import com.example.utils.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `arabic normalizer strips tashkeel tatweel and unifies variants`() {
        val input = "أَوْرَاقِي الإِلِكْترُونِيَّةُ — حَسَبَ الْإِصْدَارِ ٢"
        val normalized = ArabicNormalizer.normalizeForSearch(input)
        assertTrue(normalized.contains("اوراقي"))
        assertTrue(normalized.contains("الالكترونيه"))
        assertTrue(normalized.contains("الاصدار 2"))
        assertTrue(ArabicNormalizer.containsArabic(input))
        assertFalse(ArabicNormalizer.containsArabic("MAMO Documents 2026"))
    }

    @Test
    fun `formatters sanitize file names and format sizes`() {
        assertEquals("Contract_2026_1__", Formatters.sanitizeFileName("Contract/2026:1*?"))
        assertEquals("fallback", Formatters.sanitizeFileName("   ", "fallback"))
        assertEquals("512 B", Formatters.formatBytes(512))
        assertTrue(Formatters.formatBytes(2048).contains("KB"))
    }

    @Test
    fun `context chunker splits oversized document with overlap`() {
        val line = "Clause number item details for contract verification and archive audit.\n"
        val hugeText = buildString {
            repeat(120) { append(line) }
        }
        val chunks = ContextChunker.chunkText(hugeText, modelContextTokens = 1024)
        assertTrue("Expected multiple chunks for long document", chunks.size >= 2)
        assertTrue(chunks.all { it.isNotBlank() && it.length <= 2600 })
    }

    @Test
    fun `document quad validates ordering list`() {
        val quad = DocumentQuad(
            topLeft = NormalizedPoint(0.1f, 0.1f),
            topRight = NormalizedPoint(0.9f, 0.1f),
            bottomRight = NormalizedPoint(0.9f, 0.9f),
            bottomLeft = NormalizedPoint(0.1f, 0.9f)
        )
        assertEquals(4, quad.asList().size)
    }

    @Test
    fun `edge detector checks quad stability and smooth interpolation`() {
        val q1 = DocumentQuad(
            topLeft = NormalizedPoint(0.10f, 0.10f),
            topRight = NormalizedPoint(0.90f, 0.10f),
            bottomRight = NormalizedPoint(0.90f, 0.90f),
            bottomLeft = NormalizedPoint(0.10f, 0.90f)
        )
        val q2 = DocumentQuad(
            topLeft = NormalizedPoint(0.12f, 0.11f),
            topRight = NormalizedPoint(0.89f, 0.10f),
            bottomRight = NormalizedPoint(0.91f, 0.89f),
            bottomLeft = NormalizedPoint(0.11f, 0.90f)
        )
        assertTrue(EdgeDetector.areQuadsClose(q1, q2))
        val lerped = EdgeDetector.lerpQuad(q1, q2, 0.5f)
        assertEquals(0.11f, lerped.topLeft.x, 0.001f)
    }
}
