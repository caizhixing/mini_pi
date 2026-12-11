package com.mini.pi.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import com.mini.pi.ui.common.PiIconButton
import com.mini.pi.ui.common.PiIcons
import com.mini.pi.ui.common.PiTextButton
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun AssistantMessageContent(content: String, modifier: Modifier = Modifier) {
    val colors = LocalMiniPiColors.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MiniPiSpacing.sm)) {
        parseMessageSegments(content).forEach { segment ->
            when (segment) {
                is MessageSegment.Text -> SelectionContainer {
                    Text(
                        text = segment.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                is MessageSegment.Code -> CodeBlock(language = segment.language, code = segment.code)
            }
        }
    }
}

@Composable
private fun CodeBlock(language: String?, code: String) {
    val colors = LocalMiniPiColors.current
    val lines = remember(code) { code.lines() }
    var expanded by remember(code) { mutableStateOf(lines.size <= MiniPiSizes.codeFoldThreshold) }
    var copied by remember(code) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MiniPiShapes.md)
            .border(MiniPiSizes.border, colors.border, MiniPiShapes.md)
            .background(colors.surfaceMuted),
    ) {
        CodeBlockHeader(
            language = language,
            copied = copied,
            onCopy = {
                clipboard.setText(AnnotatedString(code))
                copied = true
                scope.launch {
                    delay(2_000)
                    copied = false
                }
            },
        )
        Row(Modifier.fillMaxWidth().height(MiniPiSizes.border).background(colors.border)) {}
        CodeText(
            code = if (expanded) code else lines.take(MiniPiSizes.codeFoldLines).joinToString("\n"),
        )
        if (!expanded) {
            PiTextButton(
                text = "展开全部（${lines.size} 行）",
                onClick = { expanded = true },
                modifier = Modifier.padding(start = MiniPiSpacing.sm, bottom = MiniPiSpacing.xs),
                color = colors.accent,
            )
        }
    }
}

@Composable
private fun CodeBlockHeader(
    language: String?,
    copied: Boolean,
    onCopy: () -> Unit,
) {
    val colors = LocalMiniPiColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .height(MiniPiSizes.codeHeaderHeight)
            .padding(start = MiniPiSpacing.md, end = MiniPiSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = language?.takeIf { it.isNotBlank() } ?: "代码",
            style = MaterialTheme.typography.labelMedium,
            color = colors.textSecondary,
        )
        Spacer(Modifier.weight(1f))
        PiIconButton(
            icon = if (copied) PiIcons.Check else PiIcons.Copy,
            contentDescription = if (copied) "已复制代码" else "复制代码",
            onClick = onCopy,
            tint = if (copied) colors.accent else colors.textSecondary,
        )
    }
}

@Composable
private fun CodeText(code: String) {
    val colors = LocalMiniPiColors.current
    Column(
        Modifier
            .horizontalScroll(rememberScrollState())
            .padding(MiniPiSpacing.md),
    ) {
        Text(
            text = code,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = colors.textPrimary,
            modifier = Modifier.semantics { contentDescription = "代码块" },
        )
    }
}
