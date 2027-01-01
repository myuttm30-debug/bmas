package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Global Full Company Name Display — guarantees "বন্ধু মহল আস্থা সমিতি" is ALWAYS shown completely
 * with natural multi-line wrapping and ZERO ellipsis truncation on every screen size.
 */
@Composable
fun FullCompanyNameText(
    name: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLarge,
    fontWeight: FontWeight = FontWeight.Bold,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null
) {
    Text(
        text = name,
        style = style,
        fontWeight = fontWeight,
        color = color,
        textAlign = textAlign,
        softWrap = true,
        overflow = TextOverflow.Clip,
        modifier = modifier
    )
}

/**
 * Global Full Person Name Display — guarantees Member Name, Admin Name, and Customer Name are
 * ALWAYS visible in full across mobile, tablet, and desktop layouts without "..." truncation.
 */
@Composable
fun FullPersonNameText(
    name: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleSmall,
    fontWeight: FontWeight = FontWeight.Bold,
    color: Color = Color.Unspecified,
    textAlign: TextAlign? = null
) {
    Text(
        text = name,
        style = style,
        fontWeight = fontWeight,
        color = color,
        textAlign = textAlign,
        softWrap = true,
        overflow = TextOverflow.Clip,
        modifier = modifier
    )
}

/**
 * Expandable Detail Text — shows multi-line content cleanly and offers an inline "আরও দেখুন" /
 * "সংক্ষিপ্ত করুন" toggle when content exceeds [collapsedLines], ensuring no important text is
 * ever permanently hidden.
 */
@Composable
fun ExpandableDetailText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodySmall,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    collapsedLines: Int = 4,
    toggleColor: Color = MaterialTheme.colorScheme.primary
) {
    var expanded by remember(text) { mutableStateOf(false) }
    var hasOverflow by remember(text) { mutableStateOf(false) }

    Column(modifier = modifier.animateContentSize()) {
        Text(
            text = text,
            style = style,
            color = color,
            softWrap = true,
            maxLines = if (expanded) Int.MAX_VALUE else collapsedLines,
            onTextLayout = { layoutResult ->
                if (!expanded) {
                    hasOverflow = layoutResult.hasVisualOverflow
                }
            }
        )
        if (hasOverflow || expanded) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = if (expanded) "সংক্ষিপ্ত করুন ▲" else "সম্পূর্ণ পড়ুন ▼",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = toggleColor,
                modifier = Modifier.clickable { expanded = !expanded }
            )
        }
    }
}
