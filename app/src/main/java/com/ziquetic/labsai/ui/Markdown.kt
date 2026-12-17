package com.ziquetic.labsai.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private sealed interface Block {
    data class Heading(val level: Int, val text: String) : Block
    data class Para(val text: String) : Block
    data class Bullet(val marker: String, val text: String, val indent: Int) : Block
    data class Code(val lang: String, val code: String) : Block
    data class Quote(val text: String) : Block
    data object Rule : Block
}

private val headingRe = Regex("^(#{1,6})\\s+(.*)$")
private val bulletRe = Regex("^(\\s*)([-*+]|\\d+[.)])\\s+(.*)$")
private val ruleRe = Regex("^(-{3,}|\\*{3,}|_{3,})$")

private fun parseBlocks(src: String): List<Block> {
    val out = mutableListOf<Block>()
    val lines = src.replace("\r", "").split("\n")
    val para = StringBuilder()
    fun flush() {
        if (para.isNotEmpty()) {
            out += Block.Para(para.toString().trimEnd())
            para.clear()
        }
    }
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val t = line.trim()
        if (t.startsWith("```")) {
            flush()
            val lang = t.removePrefix("```").trim()
            val code = StringBuilder()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                code.append(lines[i]).append('\n')
                i++
            }
            out += Block.Code(lang, code.toString().trimEnd('\n'))
        } else if (t.isEmpty()) {
            flush()
        } else {
            val h = headingRe.find(t)
            val b = bulletRe.find(line)
            when {
                h != null -> {
                    flush()
                    out += Block.Heading(h.groupValues[1].length, h.groupValues[2])
                }
                ruleRe.matches(t) -> {
                    flush()
                    out += Block.Rule
                }
                b != null -> {
                    flush()
                    out += Block.Bullet(b.groupValues[2], b.groupValues[3], b.groupValues[1].length / 2)
                }
                t.startsWith(">") -> {
                    flush()
                    out += Block.Quote(t.removePrefix(">").trim())
                }
                else -> {
                    if (para.isNotEmpty()) para.append('\n')
                    para.append(line)
                }
            }
        }
        i++
    }
    flush()
    return out
}

private val codeBg = SoftPanel

private fun inlineStyled(text: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(text.substring(i + 2, end)) }
                    i = end + 2
                } else {
                    append(c); i++
                }
            }
            c == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, color = Accent)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(c); i++
                }
            }
            c == '*' && i + 1 < text.length && text[i + 1] != ' ' && text[i + 1] != '*' -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1 && text[end - 1] != ' ') {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(text.substring(i + 1, end)) }
                    i = end + 1
                } else {
                    append(c); i++
                }
            }
            else -> {
                append(c); i++
            }
        }
    }
}

private val bodyStyle = TextStyle(color = White, fontSize = 15.5.sp, lineHeight = 23.sp)

@Composable
fun MarkdownText(text: String, modifier: Modifier = Modifier) {
    val blocks = remember(text) { parseBlocks(text) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            when (block) {
                is Block.Heading -> Text(
                    inlineStyled(block.text),
                    style = bodyStyle.copy(
                        fontSize = when (block.level) { 1 -> 21.sp; 2 -> 19.sp; 3 -> 17.sp; else -> 16.sp },
                        fontWeight = FontWeight.Bold
                    )
                )
                is Block.Para -> Text(inlineStyled(block.text), style = bodyStyle)
                is Block.Bullet -> Row(Modifier.padding(start = (block.indent * 16).dp)) {
                    Text(
                        if (block.marker.first().isDigit()) block.marker else "•",
                        style = bodyStyle, modifier = Modifier.width(24.dp)
                    )
                    Text(inlineStyled(block.text), style = bodyStyle, modifier = Modifier.weight(1f))
                }
                is Block.Quote -> Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.width(2.dp).height(20.dp).background(Muted))
                    Spacer(Modifier.width(10.dp))
                    Text(inlineStyled(block.text), style = bodyStyle.copy(color = Muted))
                }
                Block.Rule -> HorizontalDivider(color = Line)
                is Block.Code -> CodeBlock(block.lang, block.code)
            }
        }
    }
}

@Composable
private fun CodeBlock(lang: String, code: String) {
    val clipboard = LocalClipboardManager.current
    Column(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp))
    ) {
        Row(
            Modifier.fillMaxWidth().background(SoftPanel, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                .padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(lang.ifBlank { "code" }, color = Muted, fontSize = 12.sp)
            IconButton(onClick = { clipboard.setText(AnnotatedString(code)) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.ContentCopy, "Copy code", tint = Muted, modifier = Modifier.size(16.dp))
            }
        }
        Text(
            code,
            style = TextStyle(color = White, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 19.sp),
            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp)
        )
    }
}
