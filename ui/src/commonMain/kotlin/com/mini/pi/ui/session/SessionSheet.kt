package com.mini.pi.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mini.pi.ui.theme.LocalMiniPiColors
import com.mini.pi.ui.theme.MiniPiShapes
import com.mini.pi.ui.theme.MiniPiSizes
import com.mini.pi.ui.theme.MiniPiSpacing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (!visible) return
    val colors = LocalMiniPiColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface,
        contentColor = colors.textPrimary,
        scrimColor = colors.scrim.copy(alpha = 0.5f),
        dragHandle = {
            Box(Modifier.padding(top = MiniPiSpacing.sm, bottom = MiniPiSpacing.xs)) {
                Box(
                    Modifier
                        .size(width = MiniPiSizes.sheetHandle, height = 4.dp)
                        .clip(MiniPiShapes.full)
                        .background(colors.borderStrong),
                )
            }
        },
    ) {
        Box(Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
            content()
        }
    }
}

@Composable
internal fun SessionDrawerOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    if (!visible) return
    val colors = LocalMiniPiColors.current
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(colors.scrim.copy(alpha = 0.5f))
                .clickable(onClick = onDismiss)
                .semantics {
                    contentDescription = "关闭会话列表"
                    role = Role.Button
                },
        )
        Box(
            Modifier
                .fillMaxHeight()
                .width(MiniPiSizes.drawerWidth)
                .background(colors.surface),
        ) {
            content()
        }
    }
}
