package ar.mimbi.selfie.printing.model

import ar.mimbi.selfie.printing.template.DefaultTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PrintTemplateSnapshotTest {

    // ==========================================
    // 1. ROUND-TRIP SERIALIZATION & DESERIALIZATION
    // ==========================================

    @Test
    fun testRoundTripDefaultTemplates() {
        val templates = DefaultTemplates.ALL_TEMPLATES

        for (template in templates) {
            val json = PrintTemplateSnapshot.serialize(template)
            val parsed = PrintTemplateSnapshot.deserialize(json)

            assertNotNull("Failed for template id=${template.id}", parsed)
            val result = parsed!!
            assertEquals(template.id, result.id)
            assertEquals(template.description, result.description)
            assertEquals(template.version, result.version)
            assertEquals(template.quality, result.quality)
            assertEquals(template.dpi, result.dpi)
            assertEquals(template.colorMode, result.colorMode)
            assertEquals(template.mediaSize, result.mediaSize)
            assertEquals(template.widthCm, result.widthCm, 0.001f)
            assertEquals(template.heightCm, result.heightCm, 0.001f)
            assertEquals(template.pageType, result.pageType)
            assertEquals(template.slots.size, result.slots.size)

            for (i in template.slots.indices) {
                assertEquals("Slot $i left mismatch", template.slots[i].left, result.slots[i].left, 0.0001f)
                assertEquals("Slot $i top mismatch", template.slots[i].top, result.slots[i].top, 0.0001f)
                assertEquals("Slot $i width mismatch", template.slots[i].width, result.slots[i].width, 0.0001f)
                assertEquals("Slot $i height mismatch", template.slots[i].height, result.slots[i].height, 0.0001f)
            }
        }
    }

    @Test
    fun testRoundTripAllMediaSizesAndColorModes() {
        var idCounter = 100
        for (mediaSize in MediaSize.entries) {
            for (colorMode in ColorMode.entries) {
                val template = PrintTemplate(
                    id = idCounter++,
                    description = "Test ${mediaSize.name} ${colorMode.name}",
                    slots = listOf(PhotoSlot(0.1f, 0.1f, 0.8f, 0.8f)),
                    version = 2,
                    quality = "Standard",
                    dpi = 300,
                    colorMode = colorMode,
                    mediaSize = mediaSize,
                    widthCm = mediaSize.widthCm,
                    heightCm = mediaSize.heightCm,
                    pageType = mediaSize.label
                )

                val json = PrintTemplateSnapshot.serialize(template)
                val parsed = PrintTemplateSnapshot.deserialize(json)

                assertNotNull(parsed)
                assertEquals(mediaSize, parsed?.mediaSize)
                assertEquals(colorMode, parsed?.colorMode)
            }
        }
    }

    @Test
    fun testRoundTripCustomDpi() {
        val dpis = listOf(150, 300, 600, 1200)
        for (dpi in dpis) {
            val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE.copy(dpi = dpi)
            val json = PrintTemplateSnapshot.serialize(template)
            val parsed = PrintTemplateSnapshot.deserialize(json)

            assertNotNull(parsed)
            assertEquals(dpi, parsed?.dpi)
        }
    }

    // ==========================================
    // 2. ESCAPING & UNICODE TEST CASES
    // ==========================================

    @Test
    fun testEscapingQuotesAndBackslashes() {
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE.copy(
            description = "Template with \"quotes\" and \\backslash\\ path"
        )

        val json = PrintTemplateSnapshot.serialize(template)
        val parsed = PrintTemplateSnapshot.deserialize(json)

        assertNotNull(parsed)
        assertEquals(template.description, parsed?.description)
    }

    @Test
    fun testEscapingNewlinesTabsAndControlChars() {
        val descriptionWithControlChars = "Line1\nLine2\rLine3\tTabbed\bBack\u000CFormFeed\u0001Control"
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE.copy(
            description = descriptionWithControlChars,
            quality = "Alta\n(300 DPI)\tExtra"
        )

        val json = PrintTemplateSnapshot.serialize(template)
        val parsed = PrintTemplateSnapshot.deserialize(json)

        assertNotNull(parsed)
        assertEquals(descriptionWithControlChars, parsed?.description)
        assertEquals("Alta\n(300 DPI)\tExtra", parsed?.quality)
    }

    @Test
    fun testUnicodeEscapeSequencesInJson() {
        // Constructing raw JSON with \uXXXX escape sequences
        val rawJson = """
            {
              "id": 42,
              "description": "\u0041\u0042\u0043 - \u00f1\u00e1\u00e9 - \u2605",
              "version": 1,
              "quality": "Alta (300 DPI)",
              "dpi": 300,
              "colorMode": "Color",
              "mediaSize": "ISO_A4",
              "widthCm": 21.0,
              "heightCm": 29.7,
              "pageType": "A4",
              "slots": []
            }
        """.trimIndent()

        val parsed = PrintTemplateSnapshot.deserialize(rawJson)
        assertNotNull(parsed)
        assertEquals("ABC - ñáé - ★", parsed?.description)
    }

    @Test
    fun testNonAsciiAndMultabyteCharacters() {
        val description = "Impresión de alta calidad 4x6\" - テンプレート 📸"
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE.copy(description = description)

        val json = PrintTemplateSnapshot.serialize(template)
        val parsed = PrintTemplateSnapshot.deserialize(json)

        assertNotNull(parsed)
        assertEquals(description, parsed?.description)
    }

    @Test
    fun testMixedEscapedStrings() {
        val complexDescription = "Complex:\n\"Quote\"\t\\Backslash\\\r\u0005End"
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE.copy(description = complexDescription)

        val json = PrintTemplateSnapshot.serialize(template)
        val parsed = PrintTemplateSnapshot.deserialize(json)

        assertNotNull(parsed)
        assertEquals(complexDescription, parsed?.description)
    }

    // ==========================================
    // 3. MALFORMED / TRUNCATED / INVALID JSON
    // ==========================================

    @Test
    fun testDeserializeEmptyAndBlankStrings() {
        assertNull(PrintTemplateSnapshot.deserialize(""))
        assertNull(PrintTemplateSnapshot.deserialize("   "))
        assertNull(PrintTemplateSnapshot.deserialize("\n\t  \r"))
    }

    @Test
    fun testDeserializeMalformedJsonSyntax() {
        val malformedCases = listOf(
            "{\"id\": 1, \"description\": \"test\"", // unclosed object
            "{\"id\": 1, \"description\": \"test", // unclosed string
            "{\"id\": 1, \"slots\": [", // unclosed array
            "{id: 1}", // unquoted key
            "{\"id\" 1}", // missing colon
            "{'id': 1}", // single quotes
            "{\"id\": 1,}", // trailing comma in object
            "{\"id\": 1, \"slots\": [{},]}", // trailing comma in array
            "{\"id\": 1, \"description\": \"\\u00ZZ\"}", // invalid hex in unicode escape
            "{\"id\": 1, \"description\": \"\\u00\"}", // truncated unicode escape
            "{\"id\": 1, \"description\": \"abc\\\"}", // trailing backslash escape
            "\"just a string\"", // string primitive at root
            "12345", // number primitive at root
            "true", // boolean primitive at root
            "[1, 2, 3]", // array at root
            "{", // single brace
            "}", // closing brace only
            "{]", // mismatched bracket
            "{\"id\": 1, \"description\": " // missing value
        )

        for (case in malformedCases) {
            assertNull("Expected null for malformed case: $case", PrintTemplateSnapshot.deserialize(case))
        }
    }

    @Test
    fun testDeserializeTrailingContent() {
        val validJson = PrintTemplateSnapshot.serialize(DefaultTemplates.TEMPLATE_4_PHOTOS)
        val jsonWithTrailingContent = "$validJson extra"

        assertNull(PrintTemplateSnapshot.deserialize(jsonWithTrailingContent))
    }

    @Test
    fun testDeserializeUnknownTopLevelField() {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        val validJson = PrintTemplateSnapshot.serialize(template)
        val jsonWithUnknownField = validJson.dropLast(1) + ",\"removedField\":\"value\"}"

        assertNull(PrintTemplateSnapshot.deserialize(jsonWithUnknownField))
    }

    @Test
    fun testDeserializeUnknownSlotField() {
        val jsonWithUnknownSlotField = """
            {
              "id": 1,
              "description": "A4",
              "version": 1,
              "quality": "Alta (300 DPI)",
              "colorMode": "Color",
              "mediaSize": "ISO_A4",
              "widthCm": 21.0,
              "heightCm": 29.7,
              "pageType": "A4",
              "slots": [{"left":0.0,"top":0.0,"width":1.0,"height":1.0,"extraSlotField":123}]
            }
        """.trimIndent()

        assertNull(PrintTemplateSnapshot.deserialize(jsonWithUnknownSlotField))
    }

    @Test
    fun testDeserializeMissingRequiredFieldsAndWrongTypes() {
        val missingId = """{"description":"A4","version":1,"slots":[]}"""
        assertNull(PrintTemplateSnapshot.deserialize(missingId))

        val wrongTypeId = """{"id":"one","description":"A4","version":1,"slots":[]}"""
        assertNull(PrintTemplateSnapshot.deserialize(wrongTypeId))

        val wrongTypeSlots = """{"id":1,"slots":"not-a-list"}"""
        assertNull(PrintTemplateSnapshot.deserialize(wrongTypeSlots))

        val slotMissingField = """{"id":1,"slots":[{"left":0.0,"top":0.0,"width":1.0}]}"""
        assertNull(PrintTemplateSnapshot.deserialize(slotMissingField))

        val slotWrongTypeField = """{"id":1,"slots":[{"left":"zero","top":0.0,"width":1.0,"height":1.0}]}"""
        assertNull(PrintTemplateSnapshot.deserialize(slotWrongTypeField))

        val slotNonMapElement = """{"id":1,"slots":[123]}"""
        assertNull(PrintTemplateSnapshot.deserialize(slotNonMapElement))
    }

    // ==========================================
    // 4. OUT OF RANGE SLOT VALUES
    // ==========================================

    @Test
    fun testDeserializeOutOfRangeSlotValues() {
        val negativeLeft = """{"id":1,"slots":[{"left":-0.1,"top":0.0,"width":0.5,"height":0.5}]}"""
        assertNull(PrintTemplateSnapshot.deserialize(negativeLeft))

        val negativeTop = """{"id":1,"slots":[{"left":0.0,"top":-0.1,"width":0.5,"height":0.5}]}"""
        assertNull(PrintTemplateSnapshot.deserialize(negativeTop))

        val zeroWidth = """{"id":1,"slots":[{"left":0.0,"top":0.0,"width":0.0,"height":0.5}]}"""
        assertNull(PrintTemplateSnapshot.deserialize(zeroWidth))

        val overflowWidth = """{"id":1,"slots":[{"left":0.5,"top":0.0,"width":0.6,"height":0.5}]}"""
        assertNull(PrintTemplateSnapshot.deserialize(overflowWidth))

        val overflowHeight = """{"id":1,"slots":[{"left":0.0,"top":0.5,"width":0.5,"height":0.6}]}"""
        assertNull(PrintTemplateSnapshot.deserialize(overflowHeight))
    }

    // ==========================================
    // 5. DUPLICATE KEYS
    // ==========================================

    @Test
    fun testDeserializeDuplicateKeys() {
        val jsonWithDuplicateKeys = """
            {
              "id": 1,
              "id": 2,
              "description": "First",
              "description": "Second",
              "version": 1,
              "quality": "Alta (300 DPI)",
              "colorMode": "Color",
              "mediaSize": "ISO_A4",
              "widthCm": 21.0,
              "heightCm": 29.7,
              "pageType": "A4",
              "slots": []
            }
        """.trimIndent()

        val parsed = PrintTemplateSnapshot.deserialize(jsonWithDuplicateKeys)
        assertNotNull(parsed)
        assertEquals(2, parsed?.id)
        assertEquals("Second", parsed?.description)
    }

    // ==========================================
    // 6. DEFAULTS & PRECEDENCE
    // ==========================================

    @Test
    fun testDeserializeFallbackDefaultDpiWhenMissingInJson() {
        val jsonWithoutDpi = "{\"id\":1,\"description\":\"A4\",\"version\":1,\"quality\":\"Alta (300 DPI)\",\"colorMode\":\"Color\",\"widthCm\":21.0,\"heightCm\":29.7,\"pageType\":\"A4\",\"slots\":[]}"
        val parsed = PrintTemplateSnapshot.deserialize(jsonWithoutDpi)

        assertNotNull(parsed)
        assertEquals(300, parsed?.dpi)
    }

    @Test
    fun testDeserializeDefaultsForOptionalFields() {
        val minimalJson = "{\"id\":10}"
        val parsed = PrintTemplateSnapshot.deserialize(minimalJson)

        assertNotNull(parsed)
        assertEquals(10, parsed?.id)
        assertEquals("", parsed?.description)
        assertEquals(1, parsed?.version)
        assertEquals("Alta (300 DPI)", parsed?.quality)
        assertEquals(300, parsed?.dpi)
        assertEquals(ColorMode.COLOR, parsed?.colorMode)
        assertEquals(MediaSize.ISO_A4, parsed?.mediaSize)
        assertEquals(MediaSize.ISO_A4.widthCm, parsed?.widthCm ?: 0f, 0.01f)
        assertEquals(MediaSize.ISO_A4.heightCm, parsed?.heightCm ?: 0f, 0.01f)
        assertEquals(MediaSize.ISO_A4.label, parsed?.pageType)
        assertEquals(0, parsed?.slots?.size)
    }

    @Test
    fun testDeserializeMediaSizeAndPageTypePrecedence() {
        // 1. When mediaSize is missing, fallback to pageType
        val jsonPageTypeOnly = "{\"id\":1,\"pageType\":\"A3\"}"
        val parsed1 = PrintTemplateSnapshot.deserialize(jsonPageTypeOnly)
        assertNotNull(parsed1)
        assertEquals(MediaSize.ISO_A3, parsed1?.mediaSize)
        assertEquals("A3", parsed1?.pageType)

        // 2. When mediaSize is explicitly given, it overrides pageType for mediaSize resolving
        val jsonBoth = "{\"id\":1,\"mediaSize\":\"ISO_A4\",\"pageType\":\"CustomLabel\"}"
        val parsed2 = PrintTemplateSnapshot.deserialize(jsonBoth)
        assertNotNull(parsed2)
        assertEquals(MediaSize.ISO_A4, parsed2?.mediaSize)
        assertEquals("CustomLabel", parsed2?.pageType)
    }

    // ==========================================
    // 7. DEEPLY NESTED STRUCTURE STRESS TEST
    // ==========================================

    @Test
    fun testDeserializeDeeplyNestedJsonDoesNotCrash() {
        val nestedJson = "{".repeat(500) + "}"
        val parsed = PrintTemplateSnapshot.deserialize(nestedJson)
        assertNull(parsed)
    }
}
