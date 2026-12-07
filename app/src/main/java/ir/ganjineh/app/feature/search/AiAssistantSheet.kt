package ir.ganjineh.app.feature.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import ir.ganjineh.app.core.designsystem.component.GanjineIconButton
import ir.ganjineh.app.core.designsystem.component.GanjineSurface
import ir.ganjineh.app.core.designsystem.theme.GanjinehColors
import ir.ganjineh.app.core.designsystem.theme.GanjinehShapes
import ir.ganjineh.app.core.designsystem.theme.GanjinehTextTokens
import ir.ganjineh.app.core.model.AiChatMessage
import ir.ganjineh.app.core.model.AiInterpretationPreview
import ir.ganjineh.app.core.model.AiStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantSheetContent(
    aiStatus: AiStatus,
    messages: List<AiChatMessage>,
    preview: AiInterpretationPreview?,
    errorMessage: String?,
    onSendQuery: (String) -> Unit,
    onRemoveChip: (String) -> Unit,
    onApplyPreview: () -> Unit,
    onSavePreviewAsSearch: () -> Unit = {},
    onCancelPreview: () -> Unit,
    onClearConversation: () -> Unit,
    onDismiss: () -> Unit,
) {
    var inputText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Handle
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .size(width = 40.dp, height = 4.dp)
                .clip(GanjinehShapes.Full)
                .background(GanjinehColors.OutlineVariant),
        )

        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = GanjinehColors.Success,
                    modifier = Modifier.size(20.dp),
                )
                Column {
                    Text(
                        text = "دستیار جستجوی هوشمند",
                        style = GanjinehTextTokens.TitleLg,
                        color = GanjinehColors.OnSurface,
                    )
                    Text(
                        text = aiStatus.labelFa,
                        style = GanjinehTextTokens.LabelSm,
                        color = GanjinehColors.OnSurfaceVariant,
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (messages.isNotEmpty()) {
                    Text(
                        text = "شروع مجدد",
                        style = GanjinehTextTokens.LabelMd,
                        color = GanjinehColors.OnSurfaceVariant,
                        modifier = Modifier.clickable(onClick = onClearConversation),
                    )
                }
                GanjineIconButton(
                    icon = Icons.Outlined.Close,
                    contentDescription = "بستن",
                    containerColor = GanjinehColors.SurfaceContainerLow,
                    size = 36.dp,
                    onClick = onDismiss,
                )
            }
        }

        // Conversation History
        if (messages.isNotEmpty()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(messages, key = { it.id }) { msg ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = if (msg.isUser) Arrangement.Start else Arrangement.End,
                    ) {
                        Surface(
                            shape = GanjinehShapes.Md,
                            color = if (msg.isUser) GanjinehColors.Primary else GanjinehColors.AccentSoft,
                            border = if (msg.isUser) null else BorderStroke(1.dp, GanjinehColors.Accent),
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                if (msg.isAiGenerated) {
                                    Text(
                                        text = "تفسیر هوش مصنوعی",
                                        style = GanjinehTextTokens.LabelSm,
                                        color = GanjinehColors.OnSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = msg.text,
                                    style = GanjinehTextTokens.BodyMd,
                                    color = if (msg.isUser) GanjinehColors.OnPrimary else GanjinehColors.OnAccentSoft,
                                )
                            }
                        }
                    }
                }
            }
        } else {
            Text(
                text = "مثلاً بنویسید: «یه آپارتمان دو خوابه تو گلسار زیر ۸ میلیارد می‌خوام»",
                style = GanjinehTextTokens.BodyMd,
                color = GanjinehColors.OnSurfaceVariant,
            )
        }

        // Loading Indicator
        if (aiStatus == AiStatus.INTERPRETING) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = GanjinehColors.Primary,
                )
                Text(
                    text = "در حال تبدیل درخواست به فیلترهای دقیق...",
                    style = GanjinehTextTokens.LabelMd,
                    color = GanjinehColors.OnSurfaceVariant,
                )
            }
        }

        // Error & Deterministic Fallback Notice
        errorMessage?.let { err ->
            GanjineSurface(
                shape = GanjinehShapes.Md,
                color = GanjinehColors.SurfaceContainerLow,
                borderColor = GanjinehColors.Error,
            ) {
                Text(
                    text = err,
                    style = GanjinehTextTokens.BodyMd,
                    color = GanjinehColors.Error,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }

        // Interpreted Filter Preview Card
        preview?.let { p ->
            GanjineSurface(
                modifier = Modifier.fillMaxWidth(),
                shape = GanjinehShapes.Lg,
                color = GanjinehColors.AccentSoft,
                borderColor = GanjinehColors.Accent,
                shadowElevation = 0.dp,
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "جستجوی شما (پیش‌نمایش فیلترها):",
                        style = GanjinehTextTokens.TitleMd,
                        color = GanjinehColors.OnAccentSoft,
                    )

                    if (p.chips.isEmpty()) {
                        Text(
                            text = "فیلتر مشخصی استخراج نشد. لطفاً جزئیات بیشتری وارد کنید.",
                            style = GanjinehTextTokens.BodyMd,
                            color = GanjinehColors.OnSurfaceVariant,
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            p.chips.forEach { chip ->
                                Surface(
                                    onClick = { onRemoveChip(chip.key) },
                                    shape = GanjinehShapes.Sm,
                                    color = GanjinehColors.Surface,
                                    border = BorderStroke(1.dp, GanjinehColors.Outline),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            text = chip.label,
                                            style = GanjinehTextTokens.LabelMd,
                                            color = GanjinehColors.OnSurface,
                                        )
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "حذف فیلتر",
                                            tint = GanjinehColors.OnSurfaceVariant,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (p.unsupportedRequirements.isNotEmpty()) {
                        Text(
                            text = "موارد نیازمند بررسی دستی: ${p.unsupportedRequirements.joinToString("، ")}",
                            style = GanjinehTextTokens.LabelSm,
                            color = GanjinehColors.OnSurfaceVariant,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            onClick = onApplyPreview,
                            shape = GanjinehShapes.Md,
                            color = GanjinehColors.Primary,
                            modifier = Modifier.weight(1f),
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "اعمال فیلترها",
                                    style = GanjinehTextTokens.LabelLg,
                                    color = GanjinehColors.OnPrimary,
                                )
                            }
                        }
                        GanjineSurface(
                            onClick = onSavePreviewAsSearch,
                            shape = GanjinehShapes.Md,
                            color = GanjinehColors.AccentSoft,
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "ذخیره جستجو",
                                    style = GanjinehTextTokens.LabelLg,
                                    color = GanjinehColors.OnAccentSoft,
                                )
                            }
                        }
                        GanjineSurface(
                            onClick = onCancelPreview,
                            shape = GanjinehShapes.Md,
                            color = GanjinehColors.Surface,
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "لغو",
                                    style = GanjinehTextTokens.LabelLg,
                                    color = GanjinehColors.OnSurface,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Input Box
        GanjineSurface(
            modifier = Modifier.fillMaxWidth(),
            shape = GanjinehShapes.Md,
            color = GanjinehColors.SurfaceContainerLow,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    if (inputText.isEmpty()) {
                        Text(
                            text = "درخواست خود را به فارسی بنویسید...",
                            style = GanjinehTextTokens.BodyMd,
                            color = GanjinehColors.OnSurfaceVariant,
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        singleLine = true,
                        textStyle = GanjinehTextTokens.BodyMd.copy(color = GanjinehColors.OnSurface),
                        cursorBrush = SolidColor(GanjinehColors.Primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (inputText.isNotBlank()) {
                                    onSendQuery(inputText)
                                    inputText = ""
                                }
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                GanjineIconButton(
                    icon = Icons.AutoMirrored.Outlined.Send,
                    contentDescription = "ارسال",
                    containerColor = GanjinehColors.Primary,
                    iconTint = GanjinehColors.OnPrimary,
                    size = 36.dp,
                    iconSize = 18.dp,
                    onClick = {
                        if (inputText.isNotBlank()) {
                            onSendQuery(inputText)
                            inputText = ""
                        }
                    },
                )
            }
        }
    }
}
