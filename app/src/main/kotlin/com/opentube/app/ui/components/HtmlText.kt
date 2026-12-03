package com.opentube.app.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.fromHtml

/**
 * Converts YouTube's HTML descriptions/comments (`<br>`, `<a href>`, `&amp;`…) into styled text
 * with tappable links instead of showing the raw markup.
 */
@Composable
fun rememberHtmlText(html: String): AnnotatedString {
  val linkColor = MaterialTheme.colorScheme.primary
  return remember(html, linkColor) {
    val parsed = AnnotatedString.fromHtml(
      htmlString = html,
      linkStyles = TextLinkStyles(style = SpanStyle(color = linkColor)),
    )
    val start = parsed.indexOfFirst { !it.isWhitespace() }
    if (start < 0) {
      AnnotatedString("")
    } else {
      val end = parsed.indexOfLast { !it.isWhitespace() }
      parsed.subSequence(start, end + 1)
    }
  }
}
