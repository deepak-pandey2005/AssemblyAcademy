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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Input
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Architecture
import com.example.simulator.CpuState
import com.example.ui.theme.*
import com.example.viewmodel.AssemblyViewModel
import kotlinx.coroutines.launch

@Composable
fun AlongsideRegistersView(
    cpuState: CpuState,
    rows: List<Int>,
    bytesPerRow: BytesPerRow,
    readByte: (Int) -> Int,
    getRegistersPointingTo: (Int) -> List<String>,
    modifiedMemoryAddresses: Set<Int>,
    selectedByteAddress: Int?,
    onSelectByte: (Int) -> Unit,
    onJumpToAddress: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        // --- Register Bank Strip ("Alongside" Header) ---
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TerminalDarkGray)
                .padding(8.dp)
                .testTag("memory_alongside_registers_panel")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CPU REGISTERS ALONGSIDE RAM POINTERS",
                    color = CyberCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "TAP REGISTER TO JUMP IN DUMP",
                    color = MutedText,
                    fontSize = 9.sp,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Horizontally scrollable register cards
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                items(cpuState.registers.toList()) { (reg, regVal) ->
                    val isStackPointer = reg in listOf("ESP", "SP", "RSP")
                    val isBasePointer = reg in listOf("EBP", "BP", "RBP")
                    val isIndexPointer = reg in listOf("ESI", "EDI", "SI", "DI")
                    val pointsToCurrentRow = rows.any { r -> regVal in r until (r + bytesPerRow.count) }

                    val badgeColor = when {
                        isStackPointer -> BrightPink
                        isBasePointer -> AlertOrange
                        isIndexPointer -> NeonGreen
                        pointsToCurrentRow -> CyberCyan
                        else -> TerminalLightGray
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (pointsToCurrentRow) badgeColor.copy(alpha = 0.2f) else TerminalBlack)
                            .border(BorderStroke(1.dp, badgeColor), RoundedCornerShape(4.dp))
                            .clickable { onJumpToAddress(regVal) }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = reg,
                                    color = badgeColor,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                                if (pointsToCurrentRow) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Points Here",
                                        tint = badgeColor,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                            Text(
                                text = "0x" + regVal.toUInt().toString(16).uppercase().padStart(4, '0'),
                                color = PureWhite,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "($regVal)",
                                color = MutedText,
                                fontSize = 8.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(1.dp))

        // Hex Dump Table underneath
        HexDumpTableView(
            rows = rows,
            bytesPerRow = bytesPerRow,
            readByte = readByte,
            getRegistersPointingTo = getRegistersPointingTo,
            modifiedMemoryAddresses = modifiedMemoryAddresses,
            selectedByteAddress = selectedByteAddress,
            onSelectByte = onSelectByte,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 240.dp, max = 320.dp)
        )
    }
}

/**
 * Interactive Hex Dump Table displaying addresses, hex bytes, and ASCII decoded text.
 */
@Composable
fun HexDumpTableView(
    rows: List<Int>,
    bytesPerRow: BytesPerRow,
    readByte: (Int) -> Int,
    getRegistersPointingTo: (Int) -> List<String>,
    modifiedMemoryAddresses: Set<Int>,
    selectedByteAddress: Int?,
    onSelectByte: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val count = bytesPerRow.count

    Column(
        modifier = modifier
            .background(DarkBackground)
    ) {
        // --- Table Header ---
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(TerminalDarkGray)
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Address header
                Text(
                    text = "OFFSET",
                    color = CyberCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.width(72.dp)
                )

                Spacer(modifier = Modifier.width(6.dp))

                // Byte columns header
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    for (i in 0 until count) {
                        Text(
                            text = i.toString(16).uppercase().padStart(2, '0'),
                            color = MutedText,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                        if (i == (count / 2) - 1) {
                            Spacer(modifier = Modifier.width(4.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.width(10.dp))

                // ASCII header
                Text(
                    text = "ASCII",
                    color = NeonGreen,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.width(if (count == 8) 64.dp else 110.dp),
                    textAlign = TextAlign.Center
                )
            }
        }

        // --- Table Rows ---
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 8.dp)
        ) {
            items(rows) { rowAddr ->
                // Check if any register points to this entire row
                val rowRegs = mutableListOf<String>()
                for (offset in 0 until count) {
                    val regs = getRegistersPointingTo(rowAddr + offset)
                    regs.forEach { if (!rowRegs.contains(it)) rowRegs.add(it) }
                }

                val isRowActive = rowRegs.isNotEmpty()
                val rowBg = if (isRowActive) TerminalDarkGray.copy(alpha = 0.5f) else Color.Transparent

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(rowBg)
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Address Offset (e.g., 0x0060)
                    Text(
                        text = "0x" + rowAddr.toString(16).uppercase().padStart(4, '0'),
                        color = if (isRowActive) CyberCyan else MutedText,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = if (isRowActive) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier.width(52.dp)
                    )

                    // Small pointer badge if any register points to this line
                    Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                        if (rowRegs.isNotEmpty()) {
                            Text(
                                text = rowRegs.first(),
                                color = BrightPink,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    // Hex Bytes block
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (offset in 0 until count) {
                            val byteAddr = rowAddr + offset
                            val byteVal = readByte(byteAddr)
                            val isSelected = selectedByteAddress == byteAddr
                            val isModified = modifiedMemoryAddresses.contains(byteAddr)
                            val hasRegPointer = getRegistersPointingTo(byteAddr).isNotEmpty()

                            // Byte cell styling
                            val cellTextColor = when {
                                isSelected -> TerminalBlack
                                isModified -> AlertOrange
                                hasRegPointer -> BrightPink
                                byteVal != 0 -> PureWhite
                                else -> MutedText.copy(alpha = 0.45f)
                            }

                            val cellBg = when {
                                isSelected -> CyberCyan
                                isModified -> AlertOrange.copy(alpha = 0.25f)
                                hasRegPointer -> BrightPink.copy(alpha = 0.15f)
                                else -> Color.Transparent
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(cellBg)
                                    .border(
                                        BorderStroke(
                                            width = if (isSelected || isModified) 1.dp else 0.dp,
                                            color = if (isSelected) CyberCyan else if (isModified) AlertOrange else Color.Transparent
                                        ),
                                        RoundedCornerShape(2.dp)
                                    )
                                    .clickable { onSelectByte(byteAddr) }
                                    .padding(vertical = 2.dp)
                                    .testTag("memory_byte_cell_$byteAddr"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = byteVal.toString(16).uppercase().padStart(2, '0'),
                                    color = cellTextColor,
                                    fontSize = 10.sp,
                                    fontWeight = if (isSelected || isModified || byteVal != 0) FontWeight.Bold else FontWeight.Normal,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            // Midline gap for 8-byte group readability
                            if (offset == (count / 2) - 1) {
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    // ASCII Decoded Representation
                    Box(
                        modifier = Modifier
                            .width(if (count == 8) 64.dp else 110.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(TerminalBlack)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            for (offset in 0 until count) {
                                val byteAddr = rowAddr + offset
                                val byteVal = readByte(byteAddr)
                                val isSelected = selectedByteAddress == byteAddr
                                val charRep = if (byteVal in 32..126) byteVal.toChar().toString() else "."

                                Text(
                                    text = charRep,
                                    color = when {
                                        isSelected -> CyberCyan
                                        byteVal in 32..126 -> NeonGreen
                                        else -> MutedText.copy(alpha = 0.4f)
                                    },
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Radar view listing all CPU registers and their targeted memory contents.
 */
@Composable
fun PointerRadarView(
    cpuState: CpuState,
    readDword: (Int) -> Long,
    onJumpToAddress: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(12.dp)
    ) {
        Text(
            text = "HARDWARE REGISTER POINTER RADAR",
            color = CyberCyan,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Active CPU registers holding pointers and values at target RAM addresses:",
            color = MutedText,
            fontSize = 10.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 240.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(cpuState.registers.toList()) { (reg, regVal) ->
                val targetDword = readDword(regVal)
                val isStackPointer = reg in listOf("ESP", "SP", "RSP")
                val isBasePointer = reg in listOf("EBP", "BP", "RBP")
                val isIndexPointer = reg in listOf("ESI", "EDI", "SI", "DI")

                val accentColor = when {
                    isStackPointer -> BrightPink
                    isBasePointer -> AlertOrange
                    isIndexPointer -> NeonGreen
                    else -> CyberCyan
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(TerminalDarkGray)
                        .border(BorderStroke(1.dp, TerminalLightGray), RoundedCornerShape(4.dp))
                        .clickable { onJumpToAddress(regVal) }
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(accentColor.copy(alpha = 0.2f))
                                .border(BorderStroke(1.dp, accentColor), RoundedCornerShape(3.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = reg,
                                color = accentColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column {
                            Text(
                                text = "ADDR: 0x" + regVal.toUInt().toString(16).uppercase().padStart(4, '0') + " ($regVal)",
                                color = PureWhite,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "RAM Value at [$reg]: 0x" + targetDword.toString(16).uppercase().padStart(8, '0'),
                                color = MutedText,
                                fontSize = 9.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Button(
                        onClick = { onJumpToAddress(regVal) },
                        colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                        shape = RoundedCornerShape(4.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("INSPECT", color = TerminalBlack, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
