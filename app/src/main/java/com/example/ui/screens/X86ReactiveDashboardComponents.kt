package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.simulator.X86RegisterSnapshot
import com.example.simulator.X86RegisterStateManager
import com.example.simulator.X86ScenarioPreset
import com.example.ui.theme.*
import com.example.viewmodel.AssemblyViewModel

@Composable
fun ReactiveRegisterCard(
    regName: String,
    regValue: Int,
    roleDescription: String,
    displayFormat: DashboardDisplayFormat,
    isModified: Boolean,
    isSelectedForMatrix: Boolean,
    isExpanded: Boolean,
    pulseAlpha: Float,
    snapshot: X86RegisterSnapshot,
    onSelectForMatrix: () -> Unit,
    onToggleExpand: () -> Unit,
    onQuickSet: (Int) -> Unit,
    onZero: () -> Unit,
    onNot: () -> Unit,
    onEdit: () -> Unit,
    onSubRegisterEdit: (String, Int) -> Unit
) {
    val borderColor = when {
        isModified -> AlertOrange.copy(alpha = pulseAlpha)
        isSelectedForMatrix -> CyberCyan
        else -> TerminalLightGray
    }

    val containerBg = when {
        isModified -> TerminalDarkGray
        isSelectedForMatrix -> TerminalDarkGray.copy(alpha = 0.8f)
        else -> TerminalBlack
    }

    val formattedMain = when (displayFormat) {
        DashboardDisplayFormat.HEX -> "0x" + regValue.toUInt().toString(16).uppercase().padStart(8, '0')
        DashboardDisplayFormat.DEC_SIGNED -> if (regValue >= 0) "+$regValue" else "$regValue"
        DashboardDisplayFormat.DEC_UNSIGNED -> regValue.toUInt().toString()
        DashboardDisplayFormat.BINARY -> {
            val bin = regValue.toUInt().toString(2).padStart(32, '0')
            bin.chunked(8).joinToString(" ")
        }
        DashboardDisplayFormat.ASCII -> {
            val b0 = (regValue and 0xFF).toChar().let { if (it in ' '..'~') it else '.' }
            val b1 = ((regValue ushr 8) and 0xFF).toChar().let { if (it in ' '..'~') it else '.' }
            val b2 = ((regValue ushr 16) and 0xFF).toChar().let { if (it in ' '..'~') it else '.' }
            val b3 = ((regValue ushr 24) and 0xFF).toChar().let { if (it in ' '..'~') it else '.' }
            "'$b3 $b2 $b1 $b0'"
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("reactive_card_$regName"),
        colors = CardDefaults.cardColors(containerColor = containerBg),
        border = BorderStroke(if (isModified || isSelectedForMatrix) 1.5.dp else 1.dp, borderColor)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            // Card Top Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = regName,
                        color = if (isModified) AlertOrange else if (isSelectedForMatrix) CyberCyan else NeonGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = roleDescription,
                        color = MutedText,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 180.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    // Bit-matrix selector button
                    IconButton(
                        onClick = onSelectForMatrix,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridOn,
                            contentDescription = "Matrix Focus",
                            tint = if (isSelectedForMatrix) CyberCyan else MutedText,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    // Edit button
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit Value",
                            tint = CyberCyan,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    // Expand sub-registers
                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = "Expand Sub-registers",
                            tint = PureWhite,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Main Value Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = formattedMain,
                    color = PureWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )

                // Secondary Hex / Dec Summary
                Text(
                    text = "DEC: $regValue  HEX: 0x${regValue.toUInt().toString(16).uppercase()}",
                    color = CyberCyan,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            // Quick Micro-actions Row (+1, -1, ZERO, ~NOT)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SmallActionBtn("+1") { onQuickSet(1) }
                SmallActionBtn("-1") { onQuickSet(-1) }
                SmallActionBtn("ZERO") { onZero() }
                SmallActionBtn("~NOT") { onNot() }
            }

            // Sub-Registers Hierarchy (Expanded View)
            if (isExpanded) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = TerminalLightGray, thickness = 0.5.dp)
                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "HARDWARE SUB-REGISTER SLICES",
                    color = MutedText,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))

                when (regName) {
                    "EAX" -> SubRegisterFamilyRow(
                        name16 = "AX", val16 = snapshot.ax,
                        name8H = "AH", val8H = snapshot.ah,
                        name8L = "AL", val8L = snapshot.al,
                        onSubRegisterEdit = onSubRegisterEdit
                    )
                    "EBX" -> SubRegisterFamilyRow(
                        name16 = "BX", val16 = snapshot.bx,
                        name8H = "BH", val8H = snapshot.bh,
                        name8L = "BL", val8L = snapshot.bl,
                        onSubRegisterEdit = onSubRegisterEdit
                    )
                    "ECX" -> SubRegisterFamilyRow(
                        name16 = "CX", val16 = snapshot.cx,
                        name8H = "CH", val8H = snapshot.ch,
                        name8L = "CL", val8L = snapshot.cl,
                        onSubRegisterEdit = onSubRegisterEdit
                    )
                    "EDX" -> SubRegisterFamilyRow(
                        name16 = "DX", val16 = snapshot.dx,
                        name8H = "DH", val8H = snapshot.dh,
                        name8L = "DL", val8L = snapshot.dl,
                        onSubRegisterEdit = onSubRegisterEdit
                    )
                    "ESI" -> SubRegister16OnlyRow("SI", snapshot.si, onSubRegisterEdit)
                    "EDI" -> SubRegister16OnlyRow("DI", snapshot.di, onSubRegisterEdit)
                    "ESP" -> SubRegister16OnlyRow("SP", snapshot.sp, onSubRegisterEdit)
                    "EBP" -> SubRegister16OnlyRow("BP", snapshot.bp, onSubRegisterEdit)
                }
            }
        }
    }
}

@Composable
internal fun FlagIndicatorChip(
    flagName: String,
    isActive: Boolean,
    title: String,
    pulseAlpha: Float,
    onClick: () -> Unit
) {
    val activeColor = if (flagName == "ZF") NeonGreen else if (flagName in listOf("CF", "OF", "SF")) AlertOrange else CyberCyan

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (isActive) activeColor.copy(alpha = 0.2f) else TerminalBlack)
                .border(
                    BorderStroke(1.dp, if (isActive) activeColor else TerminalLightGray),
                    RoundedCornerShape(4.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = flagName,
                color = if (isActive) activeColor else MutedText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = if (isActive) "1" else "0",
            color = if (isActive) activeColor else MutedText,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
internal fun SubRegisterFamilyRow(
    name16: String,
    val16: Int,
    name8H: String,
    val8H: Int,
    name8L: String,
    val8L: Int,
    onSubRegisterEdit: (String, Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SubRegChip(name16, "0x" + val16.toString(16).uppercase().padStart(4, '0'), "16-bit", CyberCyan, Modifier.weight(1.2f)) {
            onSubRegisterEdit(name16, (val16 + 1) and 0xFFFF)
        }
        SubRegChip(name8H, "0x" + val8H.toString(16).uppercase().padStart(2, '0'), "High 8-bit", AlertOrange, Modifier.weight(1f)) {
            onSubRegisterEdit(name8H, (val8H + 1) and 0xFF)
        }
        SubRegChip(name8L, "0x" + val8L.toString(16).uppercase().padStart(2, '0'), "Low 8-bit", NeonGreen, Modifier.weight(1f)) {
            onSubRegisterEdit(name8L, (val8L + 1) and 0xFF)
        }
    }
}

@Composable
internal fun SubRegister16OnlyRow(
    name16: String,
    val16: Int,
    onSubRegisterEdit: (String, Int) -> Unit
) {
    SubRegChip(
        name16,
        "0x" + val16.toString(16).uppercase().padStart(4, '0'),
        "16-bit Sub-Register (Bits 0..15)",
        CyberCyan,
        Modifier.fillMaxWidth()
    ) {
        onSubRegisterEdit(name16, (val16 + 1) and 0xFFFF)
    }
}

@Composable
internal fun SubRegChip(
    title: String,
    valueStr: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        color = TerminalBlack,
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(0.5.dp, accent),
        modifier = modifier.clickable { onClick() }
    ) {
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, color = accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                Text(valueStr, color = PureWhite, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
            Text(subtitle, color = MutedText, fontSize = 8.sp, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
internal fun SmallActionBtn(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(TerminalDarkGray)
            .border(BorderStroke(0.5.dp, TerminalLightGray), RoundedCornerShape(3.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = PureWhite,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
internal fun MicroOpChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(TerminalBlack)
            .border(BorderStroke(1.dp, AlertOrange.copy(alpha = 0.7f)), RoundedCornerShape(4.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = AlertOrange,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
    }
}
