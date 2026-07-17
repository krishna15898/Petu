package com.example.petu.feature.notes.ui.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/**
 * Small in-house renderer for the markdown subset a note body actually uses
 * (see 04-feature-specs/notes.md): headings, bold/italic, bullet lists, checkbox
 * lines (rendered only - toggling is v1.1), and link text (shown, not clickable -
 * no reason to add an UriHandler dependency for v1). Not a general CommonMark parser.
 */
@Composable
fun MarkdownText(markdown: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        markdown.lines().forEach { rawLine ->
            when {
                rawLine.isBlank() -> Spacer(modifier = Modifier.height(8.dp))
                rawLine.startsWith("### ") ->
                    Text(inlineMarkdown(rawLine.removePrefix("### ")), style = MaterialTheme.typography.titleMedium)
                rawLine.startsWith("## ") ->
                    Text(inlineMarkdown(rawLine.removePrefix("## ")), style = MaterialTheme.typography.titleLarge)
                rawLine.startsWith("# ") ->
                    Text(inlineMarkdown(rawLine.removePrefix("# ")), style = MaterialTheme.typography.headlineSmall)
                rawLine.startsWith("- [ ] ") ->
                    Text(inlineMarkdown("☐ " + rawLine.removePrefix("- [ ] ")), style = MaterialTheme.typography.bodyMedium)
                rawLine.startsWith("- [x] ", ignoreCase = true) ->
                    Text(inlineMarkdown("☑ " + rawLine.drop(6)), style = MaterialTheme.typography.bodyMedium)
                rawLine.startsWith("- ") || rawLine.startsWith("* ") ->
                    Text(inlineMarkdown("•  " + rawLine.drop(2)), style = MaterialTheme.typography.bodyMedium)
                else ->
                    Text(inlineMarkdown(rawLine), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

private val INLINE_PATTERN = Regex("""\*\*(.+?)\*\*|\*(.+?)\*|\[(.+?)]\((.+?)\)""")

/** Inline spans within a single line: **bold**, *italic*, [link text](url) (url not clickable in v1). */
private fun inlineMarkdown(line: String): AnnotatedString = buildAnnotatedString {
    var lastIndex = 0
    for (match in INLINE_PATTERN.findAll(line)) {
        append(line.substring(lastIndex, match.range.first))
        val (bold, italic, linkText) = Triple(match.groupValues[1], match.groupValues[2], match.groupValues[3])
        when {
            bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold) }
            italic.isNotEmpty() -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(italic) }
            else -> withStyle(SpanStyle(fontWeight = FontWeight.Medium)) { append(linkText) }
        }
        lastIndex = match.range.last + 1
    }
    append(line.substring(lastIndex))
}
