package com.faidworks.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/** Shows PRIVACY.md, which the build copies into the app, so that it can be read offline. */
@Composable
internal fun PrivacyPolicyPage() {
    val context = LocalContext.current
    val lines = remember(context) {
        context.assets.open("PRIVACY.md").bufferedReader().use { it.readLines() }
            // The page already has a title.
            .filter { it.isNotBlank() && !it.startsWith("# ") }
    }
    val linkStyle = SpanStyle(MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline)
    Column(
        modifier = Modifier.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        lines.forEach { line ->
            when {
                line.startsWith("## ") -> Text(
                    text = line.removePrefix("## "),
                    modifier = Modifier.padding(top = 12.dp).semantics { heading() },
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium,
                )
                line.startsWith("- ") -> Row {
                    Text("•", Modifier.padding(end = 12.dp))
                    Text(parseInlineMarkdown(line.removePrefix("- "), linkStyle))
                }
                else -> Text(parseInlineMarkdown(line, linkStyle))
            }
        }
    }
}

private val InlineMarkdown = Regex("""\*\*(.+?)\*\*|`(.+?)`|\[(.+?)]\((.+?)\)""")

/** Supports only what the privacy policy uses: bold text, code and links, not inside each other. */
internal fun parseInlineMarkdown(text: String, linkStyle: SpanStyle): AnnotatedString = buildAnnotatedString {
    var end = 0
    InlineMarkdown.findAll(text).forEach { match ->
        append(text.substring(end, match.range.first))
        val (bold, code, label, url) = match.destructured
        when {
            bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold) }
            code.isNotEmpty() -> append(code)
            else -> withLink(LinkAnnotation.Url(url, TextLinkStyles(linkStyle))) { append(label) }
        }
        end = match.range.last + 1
    }
    append(text.substring(end))
}
