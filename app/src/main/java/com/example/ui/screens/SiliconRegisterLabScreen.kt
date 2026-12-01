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

/**
 * SiliconRegisterLabScreen: A ground-level interactive laboratory where users can
 * directly manipulate register values, flip bits, and follow guided experiments
 * to see how changing values fundamentally shifts CPU execution pathways, ALU gates,
 * and computer behavior.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiliconRegisterLabScreen(
    viewModel: AssemblyViewModel,
    onNavigateToDebugger: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var selectedLabTab by remember { mutableIntStateOf(0) } // 0: Guided Missions, 1: Hardware Sandbox

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        // --- Lab Header ---
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(TerminalDarkGray)
                .drawBehind {
                    drawLine(
                        color = NeonGreen,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = 2f
                    )
                }
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = NeonGreen.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, NeonGreen.copy(alpha = 0.4f)),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.DeveloperBoard,
                                    contentDescription = "Silicon Lab",
                                    tint = NeonGreen,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "SILICON REGISTER LAB",
                                color = PureWhite,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "Transistor Bits, ALU Logic & Cause-Effect",
                                color = MutedText,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    // Live Circuit Indicator
                    Surface(
                        color = TerminalBlack,
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, TerminalLightGray)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(NeonGreen)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "LIVE ALU",
                                color = NeonGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Mode Tabs
                TabRow(
                    selectedTabIndex = selectedLabTab,
                    containerColor = TerminalDarkGray,
                    contentColor = PureWhite,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            Modifier.tabIndicatorOffset(tabPositions[selectedLabTab]),
                            color = NeonGreen
                        )
                    }
                ) {
                    Tab(
                        selected = selectedLabTab == 0,
                        onClick = { selectedLabTab = 0 },
                        text = {
                            Text(
                                "GUIDED MISSIONS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        icon = {
                            Icon(Icons.Default.School, contentDescription = "Missions", modifier = Modifier.size(16.dp))
                        },
                        selectedContentColor = NeonGreen,
                        unselectedContentColor = MutedText,
                        modifier = Modifier.testTag("tab_guided_missions")
                    )
                    Tab(
                        selected = selectedLabTab == 1,
                        onClick = { selectedLabTab = 1 },
                        text = {
                            Text(
                                "GROUND-LEVEL SANDBOX",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        },
                        icon = {
                            Icon(Icons.Default.Tune, contentDescription = "Sandbox", modifier = Modifier.size(16.dp))
                        },
                        selectedContentColor = CyberCyan,
                        unselectedContentColor = MutedText,
                        modifier = Modifier.testTag("tab_silicon_sandbox")
                    )
                }
            }
        }

        // --- Main Content Area ---
        when (selectedLabTab) {
            0 -> GuidedMissionsView(onNavigateToDebugger = onNavigateToDebugger)
            1 -> GroundLevelSandboxView(onNavigateToDebugger = onNavigateToDebugger)
        }
    }
}

// -------------------------------------------------------------------------------------------------
// TAB 0: GUIDED MISSIONS
// -------------------------------------------------------------------------------------------------
