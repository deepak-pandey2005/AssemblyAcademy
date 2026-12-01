package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun EflagLedItem(
    name: String,
    label: String,
    isHigh: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (isHigh) TerminalBlack else DarkBackground,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, if (isHigh) NeonGreen else TerminalLightGray),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (isHigh) NeonGreen else TerminalLightGray)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = name,
                color = if (isHigh) NeonGreen else MutedText,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace
            )
            Text(
                text = if (isHigh) "1 (HIGH)" else "0 (LOW)",
                color = if (isHigh) PureWhite else MutedText,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}

@Composable
fun BitCellRow(
    startBit: Int,
    endBit: Int,
    currentValue: Long,
    onBitFlipped: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        for (bitIdx in startBit downTo endBit) {
            val mask = 1L shl bitIdx
            val isHigh = (currentValue and mask) != 0L
            val isSign = bitIdx == 31

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onBitFlipped(bitIdx) }
                    .testTag("bit_cell_$bitIdx")
            ) {
                Text(
                    text = "$bitIdx",
                    fontSize = 8.sp,
                    color = MutedText,
                    fontFamily = FontFamily.Monospace
                )
                Spacer(modifier = Modifier.height(2.dp))
                Box(
                    modifier = Modifier
                        .size(width = 18.dp, height = 28.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(
                            when {
                                isHigh && isSign -> AlertOrange
                                isHigh -> NeonGreen
                                else -> DarkBackground
                            }
                        )
                        .border(
                            1.dp,
                            if (isSign) AlertOrange else TerminalLightGray,
                            RoundedCornerShape(3.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isHigh) "1" else "0",
                        color = if (isHigh) TerminalBlack else MutedText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
fun PresetChip(
    text: String,
    onClick: () -> Unit
) {
    Surface(
        color = TerminalBlack,
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, TerminalLightGray),
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .clickable { onClick() }
    ) {
        Text(
            text = text,
            color = PureWhite,
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun BranchDecisionRow(
    opcode: String,
    meaning: String,
    isTaken: Boolean,
    condition: String
) {
    Surface(
        color = TerminalBlack,
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, TerminalLightGray),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = opcode,
                    color = PureWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
                Text(
                    text = "$meaning ($condition)",
                    color = MutedText,
                    fontSize = 10.sp
                )
            }

            Surface(
                color = if (isTaken) NeonGreen.copy(alpha = 0.15f) else TerminalLightGray.copy(alpha = 0.2f),
                shape = RoundedCornerShape(4.dp),
                border = BorderStroke(1.dp, if (isTaken) NeonGreen else TerminalLightGray)
            ) {
                Text(
                    text = if (isTaken) "BRANCH TAKEN" else "NOT TAKEN",
                    color = if (isTaken) NeonGreen else MutedText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }
    }
}
