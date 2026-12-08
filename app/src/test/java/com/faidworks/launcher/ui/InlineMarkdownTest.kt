package com.faidworks.launcher.ui

import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Test

class InlineMarkdownTest {
    @Test
    fun keepsPlainText() {
        assertEquals("Nothing (special) here.", parseInlineMarkdown("Nothing (special) here.", SpanStyle()).text)
    }

    @Test
    fun replacesMarkup() {
        val parsed = parseInlineMarkdown("**Bold**: `code`, [a link](https://example.com).", SpanStyle())
        assertEquals("Bold: code, a link.", parsed.text)
        val bold = parsed.spanStyles.single()
        assertEquals(FontWeight.Bold, bold.item.fontWeight)
        assertEquals("Bold", parsed.text.substring(bold.start, bold.end))
        val link = parsed.getLinkAnnotations(0, parsed.length).single()
        assertEquals("https://example.com", (link.item as LinkAnnotation.Url).url)
        assertEquals("a link", parsed.text.substring(link.start, link.end))
    }
}
