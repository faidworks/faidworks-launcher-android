package com.faidworks.launcher.apps

import java.io.StringReader
import org.junit.Assert.assertEquals
import org.junit.Test
import org.kxml2.io.KXmlParser

class AppFilterTest {
    private fun parse(xml: String) =
        parseAppFilter(KXmlParser().apply { setInput(StringReader(xml)) })

    @Test
    fun readsItemsAndSkipsTheRest() {
        val result = parse(
            """
            <resources>
              <iconback img1="back" /><scale factor="0.8" />
              <item component="ComponentInfo{com.a/com.a.Main}" drawable="a" />
              <item component="ComponentInfo{com.b/.Main}" drawable="b" />
              <item component=":BROWSER" drawable="browser" />
              <item component="ComponentInfo{com.c/com.c.Main}" />
              <item component="ComponentInfo{com.a/com.a.Main}" drawable="duplicate" />
            </resources>
            """,
        )
        assertEquals(mapOf("com.a/com.a.Main" to "a", "com.b/com.b.Main" to "b"), result)
    }

    @Test
    fun keepsItemsBeforeAnError() {
        val result = parse(
            """<resources><item component="ComponentInfo{com.a/com.a.Main}" drawable="a" /><item component=""",
        )
        assertEquals(mapOf("com.a/com.a.Main" to "a"), result)
    }
}
