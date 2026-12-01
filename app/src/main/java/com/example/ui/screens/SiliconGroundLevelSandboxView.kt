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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.example.viewmodel.AssemblyViewModel

// -------------------------------------------------------------------------------------------------
// TAB 1: GROUND-LEVEL HARDWARE SANDBOX
// -------------------------------------------------------------------------------------------------

data class AluComputationResult(
    val resultVal: Long,
    val zf: Boolean,
    val cf: Boolean,
    val sf: Boolean,
    val of: Boolean,
    val pf: Boolean
)

@Composable
fun GroundLevelSandboxView(
    onNavigateToDebugger: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val registerNames = remember { listOf("EAX", "EBX", "ECX", "EDX", "ESI", "EDI", "ESP", "EBP") }
    var activeRegIndex by remember { mutableIntStateOf(0) }
    val activeReg = registerNames[activeRegIndex]

    // Active 32-bit register value
    var regValue by remember { mutableLongStateOf(0x0000002AL) } // 42 in hex
    var operandBValue by remember { mutableLongStateOf(5L) }
    var selectedOp by remember { mutableStateOf("ADD") }
    var liveAutoEval by remember { mutableStateOf(true) }

    // Calculate ALU micro-operation
    val (resultVal, zf, cf, sf, of, pf) = remember(regValue, operandBValue, selectedOp) {
        val a = regValue.toInt()
        val b = operandBValue.toInt()
        var r = 0
        var carry = false
        var overflow = false

        when (selectedOp) {
            "ADD" -> {
                val longRes = regValue + operandBValue
                r = a + b
                carry = (longRes and 0x100000000L) != 0L
                overflow = ((a xor r) and (b xor r) and 0x80000000.toInt()) != 0
            }
            "SUB" -> {
                r = a - b
                carry = (regValue.toULong() < operandBValue.toULong())
                overflow = ((a xor b) and (a xor r) and 0x80000000.toInt()) != 0
            }
            "CMP" -> {
                r = a - b
                carry = (regValue.toULong() < operandBValue.toULong())
                overflow = ((a xor b) and (a xor r) and 0x80000000.toInt()) != 0
            }
            "AND" -> {
                r = a and b
                carry = false
                overflow = false
            }
            "OR" -> {
                r = a or b
                carry = false
                overflow = false
            }
            "XOR" -> {
                r = a xor b
                carry = false
                overflow = false
            }
            "NOT" -> {
                r = a.inv()
                carry = false
                overflow = false
            }
            "SHL" -> {
                val shift = b and 0x1F
                r = a shl shift
                carry = if (shift > 0) ((a ushr (32 - shift)) and 1) != 0 else false
                overflow = false
            }
            "SHR" -> {
                val shift = b and 0x1F
                r = a ushr shift
                carry = if (shift > 0) ((a ushr (shift - 1)) and 1) != 0 else false
                overflow = false
            }
            "INC" -> {
                r = a + 1
                carry = false // x86 INC does not modify CF!
                overflow = (a == 0x7FFFFFFF)
            }
            "DEC" -> {
                r = a - 1
                carry = false
                overflow = (a == 0x80000000.toInt())
            }
            else -> {
                r = a
                carry = false
                overflow = false
            }
        }

        val zero = (r == 0)
        val sign = (r and 0x80000000.toInt()) != 0
        val lowByte = r and 0xFF
        var parityCount = 0
        for (i in 0 until 8) {
            if (((lowByte ushr i) and 1) == 1) parityCount++
        }
        val parity = (parityCount % 2 == 0)

        AluComputationResult(r.toLong() and 0xFFFFFFFFL, zero, carry, sign, overflow, parity)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // --- Register Selector Chips ---
        item {
            Text(
                text = "TARGET REGISTER",
                color = MutedText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(registerNames.size) { index ->
                    val name = registerNames[index]
                    val isSelected = index == activeRegIndex
                    FilterChip(
                        selected = isSelected,
                        onClick = { activeRegIndex = index },
                        label = {
                            Text(
                                text = name,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonGreen,
                            selectedLabelColor = TerminalBlack,
                            containerColor = TerminalDarkGray,
                            labelColor = PureWhite
                        ),
                        border = BorderStroke(1.dp, if (isSelected) NeonGreen else TerminalLightGray),
                        modifier = Modifier.testTag("reg_chip_$name")
                    )
                }
            }
        }

        // --- Ground-Level 32-Bit Transistor Bit Strip (Interactive Flip) ---
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = TerminalDarkGray),
                border = BorderStroke(1.5.dp, CyberCyan)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.TouchApp,
                                contentDescription = "Bit Strip",
                                tint = CyberCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "$activeReg TRANSISTOR BIT CELLS",
                                color = CyberCyan,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Text(
                            text = "TAP BIT TO FLIP (0 ↔ 1)",
                            color = NeonGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Current Value Monospace Banner
                    Surface(
                        color = TerminalBlack,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, TerminalLightGray),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "HEX: 0x" + regValue.toInt().toUInt().toString(16).uppercase().padStart(8, '0'),
                                color = NeonGreen,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "DEC: ${regValue.toInt()}",
                                color = PureWhite,
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "UINT: ${regValue.toInt().toUInt()}",
                                color = MutedText,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 32-bit Interactive Bit Buttons (Bits 31 to 0)
                    Text(
                        text = "UPPER 16 BITS (Bits 31 .. 16):",
                        color = MutedText,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    BitCellRow(
                        startBit = 31,
                        endBit = 16,
                        currentValue = regValue,
                        onBitFlipped = { bitIdx ->
                            val mask = 1L shl bitIdx
                            regValue = regValue xor mask
                        }
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "LOWER 16 BITS (Bits 15 .. 0) [Sub-Registers AH / AL]:",
                        color = MutedText,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    BitCellRow(
                        startBit = 15,
                        endBit = 0,
                        currentValue = regValue,
                        onBitFlipped = { bitIdx ->
                            val mask = 1L shl bitIdx
                            regValue = regValue xor mask
                        }
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Quick Value Presets
                    Text(
                        text = "QUICK LOAD PRESETS:",
                        color = MutedText,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PresetChip("ZERO (0)") { regValue = 0L }
                        PresetChip("ONE (1)") { regValue = 1L }
                        PresetChip("MAX INT (0x7FFFFFFF)") { regValue = 0x7FFFFFFFL }
                        PresetChip("MIN INT (0x80000000)") { regValue = 0x80000000L }
                        PresetChip("ALL 1s (0xFFFFFFFF)") { regValue = 0xFFFFFFFFL }
                        PresetChip("CODE (0x00401000)") { regValue = 0x00401000L }
                        PresetChip("STACK (0x0012FF48)") { regValue = 0x0012FF48L }
                    }
                }
            }
        }

        // --- Hardware Micro-Operation Engine (ALU) ---
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = TerminalDarkGray),
                border = BorderStroke(1.dp, TerminalLightGray)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Bolt,
                                contentDescription = "ALU Op",
                                tint = AlertOrange,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ALU MICRO-OPERATION ENGINE",
                                color = AlertOrange,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "AUTO-EVAL",
                                color = MutedText,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Switch(
                                checked = liveAutoEval,
                                onCheckedChange = { liveAutoEval = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = NeonGreen,
                                    checkedTrackColor = TerminalBlack
                                )
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Operation Picker
                    val ops = listOf("ADD", "SUB", "CMP", "AND", "OR", "XOR", "SHL", "SHR", "INC", "DEC", "NOT")
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(ops.size) { idx ->
                            val op = ops[idx]
                            val isSel = op == selectedOp
                            FilterChip(
                                selected = isSel,
                                onClick = { selectedOp = op },
                                label = { Text(op, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AlertOrange,
                                    selectedLabelColor = TerminalBlack,
                                    containerColor = TerminalDarkGray,
                                    labelColor = PureWhite
                                ),
                                border = BorderStroke(1.dp, if (isSel) AlertOrange else TerminalLightGray),
                                modifier = Modifier.testTag("op_chip_$op")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Operand B Controller (for binary ops)
                    if (selectedOp !in listOf("NOT", "INC", "DEC")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "OPERAND B (Value: ${operandBValue.toInt()} / 0x${operandBValue.toInt().toUInt().toString(16).uppercase()}):",
                                color = MutedText,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }

                        Slider(
                            value = operandBValue.toFloat(),
                            onValueChange = { operandBValue = it.toLong() },
                            valueRange = 0f..100f,
                            colors = SliderDefaults.colors(
                                thumbColor = CyberCyan,
                                activeTrackColor = CyberCyan,
                                inactiveTrackColor = TerminalLightGray
                            ),
                            modifier = Modifier.testTag("slider_operand_b")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = { operandBValue = 0L },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, TerminalLightGray)
                            ) { Text("0", fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                            OutlinedButton(
                                onClick = { operandBValue = 1L },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, TerminalLightGray)
                            ) { Text("1", fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                            OutlinedButton(
                                onClick = { operandBValue = 10L },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, TerminalLightGray)
                            ) { Text("10", fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                            OutlinedButton(
                                onClick = { operandBValue = 0x80L },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, TerminalLightGray)
                            ) { Text("0x80", fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // ALU Operation Result Box
                    Surface(
                        color = TerminalBlack,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.5.dp, NeonGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "ALU COMPUTED OUTPUT ($selectedOp):",
                                color = NeonGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (selectedOp == "CMP") "(Flags only, no write)" else "RESULT -> $activeReg",
                                    color = MutedText,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    text = "0x" + resultVal.toInt().toUInt().toString(16).uppercase().padStart(8, '0'),
                                    color = PureWhite,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Signed Decimal: ${resultVal.toInt()} | Unsigned: ${resultVal.toInt().toUInt()}",
                                color = MutedText,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )

                            if (selectedOp != "CMP") {
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = { regValue = resultVal },
                                    modifier = Modifier.fillMaxWidth().testTag("btn_commit_alu_result"),
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        "WRITE RESULT INTO $activeReg",
                                        color = TerminalBlack,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // EFLAGS Status Bar
                    Text(
                        text = "EFLAGS REGISTER WIRE OUTPUTS:",
                        color = MutedText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        EflagLedItem("ZF", "Zero", zf, Modifier.weight(1f))
                        EflagLedItem("CF", "Carry", cf, Modifier.weight(1f))
                        EflagLedItem("SF", "Sign", sf, Modifier.weight(1f))
                        EflagLedItem("OF", "Overflow", of, Modifier.weight(1f))
                        EflagLedItem("PF", "Parity", pf, Modifier.weight(1f))
                    }
                }
            }
        }

        // --- Branch Divergence Table ("How this changes the computer") ---
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = TerminalDarkGray),
                border = BorderStroke(1.dp, TerminalLightGray)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.AltRoute,
                            contentDescription = "Branches",
                            tint = CyberCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "HOW INSTRUCTION BRANCHES REACT IN SILICON",
                            color = CyberCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Depending on the flags above, here is how conditional jump instructions decide whether to alter the Instruction Pointer (EIP):",
                        color = MutedText,
                        fontSize = 11.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    BranchDecisionRow("JE / JZ", "Jump if Equal / Zero", zf, "Requires ZF == 1")
                    BranchDecisionRow("JNE / JNZ", "Jump if Not Equal", !zf, "Requires ZF == 0")
                    BranchDecisionRow("JS", "Jump if Sign / Negative", sf, "Requires SF == 1")
                    BranchDecisionRow("JO", "Jump if Overflow", of, "Requires OF == 1")
                    BranchDecisionRow("JC / JB", "Jump if Carry / Below", cf, "Requires CF == 1")
                    BranchDecisionRow("JG / JNLE", "Jump if Greater", !zf && (sf == of), "Requires ZF == 0 and SF == OF")
                }
            }
        }
    }
}


