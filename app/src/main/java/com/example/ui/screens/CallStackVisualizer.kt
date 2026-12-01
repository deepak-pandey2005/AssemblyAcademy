package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.simulator.CpuState
import com.example.ui.theme.*

/**
 * Visualizes the hardware Call Stack growing downward from high memory to ESP.
 */
@Composable
fun CallStackVisualizer(
    cpuState: CpuState,
    modifier: Modifier = Modifier
) {
    val esp = cpuState.registers["ESP"] ?: cpuState.registers["SP"] ?: 1000
    val ebp = cpuState.registers["EBP"] ?: 1000
    val stackItems = cpuState.stack

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = TerminalDarkGray,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, TerminalLightGray)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CALL STACK & FRAME (GROWS DOWNWARD ↓)",
                    color = PureWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "ESP=$esp | EBP=$ebp",
                    color = CyberCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (stackItems.isEmpty()) {
                Text(
                    text = "Stack is empty. Use PUSH, CALL, or POP to inspect stack frames.",
                    color = MutedText,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            } else {
                stackItems.reversed().forEachIndexed { idx, value ->
                    val addr = esp + idx * 4
                    val isEsp = idx == 0
                    val isEbp = addr == ebp
                    Surface(
                        color = if (isEsp) CyberCyan.copy(alpha = 0.12f) else TerminalBlack,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, if (isEsp) CyberCyan else TerminalLightGray),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "0x${addr.toString(16).uppercase().padStart(4, '0')}",
                                color = MutedText,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "$value (0x${value.toString(16).uppercase()})",
                                color = PureWhite,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (isEsp) {
                                    Text("← ESP", color = CyberCyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                }
                                if (isEbp) {
                                    Text("← EBP", color = AlertOrange, fontSize = 10.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
