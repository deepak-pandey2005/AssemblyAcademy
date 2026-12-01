package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Architecture
import com.example.simulator.WatchCondition
import com.example.ui.editor.X86AssemblyEditor
import com.example.ui.theme.*
import com.example.viewmodel.AssemblyViewModel
import kotlinx.coroutines.launch

@Composable
fun PlaygroundScreen(
    viewModel: AssemblyViewModel,
    onOpenReactiveDashboard: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val currentArch by viewModel.selectedArchitecture.collectAsState()
    val playgroundCode by viewModel.playgroundCode.collectAsState()
    val cpuState by viewModel.cpuState.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val breakpoints by viewModel.breakpoints.collectAsState()
    val canStepBackward by viewModel.canStepBackward.collectAsState()
    val historyDepth by viewModel.historyDepth.collectAsState()
    val watchpoints by viewModel.watchpoints.collectAsState()
    val lastPauseReason by viewModel.lastPauseReason.collectAsState()
    
    val aiLoading by viewModel.aiTutorLoading.collectAsState()
    val aiResponse by viewModel.aiTutorResponse.collectAsState()

    var showSaveDialog by remember { mutableStateOf(false) }
    var programTitle by remember { mutableStateOf("") }
    var showWatchpointDialog by remember { mutableStateOf(false) }
    var watchReg by remember { mutableStateOf("EAX") }
    var watchCondition by remember { mutableStateOf(WatchCondition.EQUALS) }
    var watchValueText by remember { mutableStateOf("15") }
    
    var editingRegisterName by remember { mutableStateOf<String?>(null) }
    var editingRegisterValue by remember { mutableStateOf("") }
    var challengeFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    val coroutineScope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf("registers") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        // --- Header Section ---
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(TerminalDarkGray)
                .drawBehind {
                    drawLine(
                        color = CyberCyan,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, size.height),
                        strokeWidth = 2f
                    )
                }
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(NeonGreen.copy(alpha = 0.15f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = currentArch.displayName,
                            color = NeonGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "VM COMPILER DEBUGGER",
                        color = PureWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 1.sp
                    )
                }

                // File operations
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    onOpenReactiveDashboard?.let { openDash ->
                        IconButton(onClick = openDash) {
                            Icon(
                                imageVector = Icons.Default.Dashboard,
                                contentDescription = "Reactive Register Dashboard",
                                tint = NeonGreen,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            programTitle = "Prog_${currentArch.codeName}_" + (System.currentTimeMillis() % 1000)
                            showSaveDialog = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Save,
                            contentDescription = "Save Source",
                            tint = CyberCyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.resetCpu(currentArch) }
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = "Reset State",
                            tint = BrightPink,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // --- Split Screen Layout ---
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            
            // PANEL 1: Interactive Code Workspace with x86 Syntax Highlighting
            X86AssemblyEditor(
                value = playgroundCode,
                onValueChange = { viewModel.updatePlaygroundCode(it) },
                activeLineIndex = cpuState.ip,
                breakpoints = breakpoints,
                onToggleBreakpoint = { viewModel.toggleBreakpoint(it) },
                architecture = currentArch,
                height = 250.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            )

            // PANEL 2: Action Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalDarkGray)
                    .drawBehind {
                        drawLine(
                            color = TerminalLightGray,
                            start = Offset(0f, size.height),
                            end = Offset(size.width, size.height),
                            strokeWidth = 2f
                        )
                    }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // ⏮ Reset
                TextButton(onClick = { viewModel.resetCpu() }) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Reset", tint = BrightPink, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("RESET", color = BrightPink, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }

                // ◀ Backward (Time-Travel Undo)
                TextButton(
                    onClick = { viewModel.stepBackward() },
                    enabled = canStepBackward && !isPlaying
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Undo,
                        contentDescription = "Step Back",
                        tint = if (canStepBackward && !isPlaying) CyberCyan else MutedText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = if (historyDepth > 0) "UNDO($historyDepth)" else "UNDO",
                        color = if (canStepBackward && !isPlaying) CyberCyan else MutedText,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // ▶ Auto Loop Run
                Button(
                    onClick = { viewModel.togglePlay() },
                    colors = ButtonDefaults.buttonColors(containerColor = if (isPlaying) BrightPink else NeonGreen),
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "Play",
                        tint = TerminalBlack,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isPlaying) "PAUSE" else "RUN",
                        color = TerminalBlack,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }

                // ⏩ Fast-Forward to Breakpoint / Watchpoint
                TextButton(onClick = { viewModel.runToBreakpoint() }, enabled = !isPlaying) {
                    Icon(
                        Icons.Default.FastForward,
                        contentDescription = "Run to Breakpoint",
                        tint = if (isPlaying) MutedText else AlertOrange,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("JUMP", color = if (isPlaying) MutedText else AlertOrange, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }

                // ⏭ Step Forward
                TextButton(onClick = { viewModel.stepForward() }, enabled = !isPlaying) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Step", tint = if (isPlaying) MutedText else NeonGreen, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("STEP", color = if (isPlaying) MutedText else NeonGreen, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }

                // 🤖 Ask AI
                Button(
                    onClick = { viewModel.askAiToExplain() },
                    colors = ButtonDefaults.buttonColors(containerColor = TerminalLightGray),
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.height(30.dp)
                ) {
                    Icon(Icons.Default.SmartToy, contentDescription = "AI", tint = CyberCyan, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("AI", color = CyberCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }

            // PANEL 2A: Breakpoints & Watchpoints Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalBlack.copy(alpha = 0.85f))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "BPs: ${breakpoints.size}",
                    color = if (breakpoints.isNotEmpty()) BrightPink else MutedText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
                if (breakpoints.isNotEmpty()) {
                    Text(
                        text = "CLEAR",
                        color = BrightPink,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(BrightPink.copy(alpha = 0.15f))
                            .clickable { viewModel.clearBreakpoints() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }

                watchpoints.forEach { wp ->
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(AlertOrange.copy(alpha = 0.15f))
                            .clickable { viewModel.removeWatchpoint(wp) }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "👁 ${wp.label()} ×",
                            color = AlertOrange,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Text(
                    text = "+ WATCH",
                    color = CyberCyan,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(CyberCyan.copy(alpha = 0.15f))
                        .clickable { showWatchpointDialog = true }
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                )

                if (lastPauseReason != null) {
                    Text(
                        text = "⏸ $lastPauseReason",
                        color = NeonGreen,
                        fontSize = 10.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }

            // PANEL 2B: Context-Aware AI Diagnosis & Challenge Auto-Grader Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalDarkGray.copy(alpha = 0.7f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { viewModel.askAiToDiagnoseState() },
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("DIAGNOSE STEP", color = CyberCyan, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
                OutlinedButton(
                    onClick = { challengeFeedback = viewModel.gradePlaygroundChallenge("EAX", 15) },
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("VERIFY EAX=15", color = NeonGreen, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
                OutlinedButton(
                    onClick = { viewModel.askAiForChallengeHint("Make EAX equal 15") },
                    shape = RoundedCornerShape(4.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(26.dp)
                ) {
                    Text("HINT", color = AlertOrange, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }

            challengeFeedback?.let { (passed, msg) ->
                Text(
                    text = msg,
                    color = if (passed) NeonGreen else BrightPink,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (passed) NeonGreen.copy(alpha = 0.1f) else BrightPink.copy(alpha = 0.1f))
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            // PANEL 3: Running Step Explanation Console
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalBlack)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = "Console Log",
                        tint = CyberCyan,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "CPU BUS CONTROLLER LOG:",
                            color = MutedText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = cpuState.explanation,
                            color = PureWhite,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        if (cpuState.consoleOutput.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "SYSCALL STDOUT:",
                                color = NeonGreen,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            cpuState.consoleOutput.forEach { line ->
                                Text(
                                    text = "> $line",
                                    color = CyberCyan,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }

            // PANEL 4: State Inspectors Tabs Layout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TerminalDarkGray)
            ) {
                val tabs = mutableListOf("registers", "memory", "stack")
                if (currentArch == Architecture.GPU_DEV) tabs.add("canvas")
                if (currentArch == Architecture.OS_DEV) tabs.add("terminal")
                
                tabs.forEach { tab ->
                    val isSelected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clickable { activeTab = tab }
                            .drawBehind {
                                if (isSelected) {
                                    drawLine(
                                        color = if (tab == "canvas") BrightPink else if (tab == "terminal") AlertOrange else if (tab == "memory") NeonGreen else CyberCyan,
                                        start = Offset(0f, size.height),
                                        end = Offset(size.width, size.height),
                                        strokeWidth = 6f
                                    )
                                }
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.uppercase(),
                            color = if (isSelected) PureWhite else MutedText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }

            // State tabs rendering
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 240.dp)
                    .background(DarkBackground)
                    .padding(16.dp)
            ) {
                when (activeTab) {
                    "registers" -> {
                        VisualRegisterMonitorView(
                            viewModel = viewModel,
                            onOpenDashboard = onOpenReactiveDashboard,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    
                    "memory" -> {
                        MemoryHexDumpViewer(
                            viewModel = viewModel,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    
                    "stack" -> {
                        // Call stack visualization
                        CallStackVisualizer(cpuState = cpuState)
                    }

                    "canvas" -> {
                        // GPU RENDER CANVAS
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "SIMD SHADER FRAMEBUFFER (8x8)",
                                color = BrightPink,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            
                            // 8x8 pixels grid representation
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(8),
                                modifier = Modifier
                                    .size(160.dp)
                                    .background(TerminalBlack)
                                    .border(2.dp, TerminalLightGray)
                            ) {
                                items(cpuState.gpuPixels) { pixelColor ->
                                    Box(
                                        modifier = Modifier
                                            .aspectRatio(1f)
                                            .background(Color(pixelColor))
                                            .border(0.5.dp, Color.Black.copy(alpha = 0.3f))
                                    )
                                }
                            }
                            
                            if (cpuState.gpuActiveOutput) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "✔ GPU SIMD Lanes rendering gradient loop.",
                                    color = NeonGreen,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    "terminal" -> {
                        // OS MOCK BIOS TERMINAL
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "BIOS SERIAL MONITOR TEXT BUFFER (INT 0x10)",
                                color = AlertOrange,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black)
                                    .border(2.dp, TerminalLightGray)
                                    .padding(12.dp)
                            ) {
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    items(cpuState.biosTerminal) { line ->
                                        Text(
                                            text = "> $line",
                                            color = Color.Green,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            lineHeight = 15.sp
                                        )
                                    }
                                }
                            }
                            
                            if (cpuState.cr0ProtectedBit) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(AlertOrange.copy(alpha = 0.15f))
                                        .border(1.dp, AlertOrange, RoundedCornerShape(4.dp))
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = "CPU ALERT: Entered 32-bit Protected Mode. Segment paging registers enabled.",
                                        color = AlertOrange,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- AI TUTOR CONSOLE SHEET overlay ---
    if (aiLoading || aiResponse != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.75f))
                .clickable { if (!aiLoading) viewModel.clearAiResponse() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.65f)
                    .clickable(enabled = false) {}, // Prevent dismiss click inside card
                colors = CardDefaults.cardColors(containerColor = TerminalDarkGray),
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                border = BorderStroke(2.dp, CyberCyan)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    // Title Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.SmartToy, "AI Tutor", tint = CyberCyan, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "PROF. GEMINI: ASSEMBLY INSIGHTS",
                                color = CyberCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        
                        if (!aiLoading) {
                            IconButton(onClick = { viewModel.clearAiResponse() }) {
                                Icon(Icons.Default.Close, "Close", tint = PureWhite)
                            }
                        }
                    }

                    HorizontalDivider(color = TerminalLightGray, modifier = Modifier.padding(vertical = 12.dp))

                    if (aiLoading) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = CyberCyan, modifier = Modifier.size(40.dp))
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "ANALYZING REGISTERS & BUS CYCLES...",
                                    color = CyberCyan,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Calling server-side Gemini tutor",
                                    color = MutedText,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    } else if (aiResponse != null) {
                        // Scrollable response text
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = aiResponse!!,
                                color = PureWhite,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontFamily = FontFamily.SansSerif
                            )
                        }
                    }
                }
            }
        }
    }

    // --- Save File Dialog ---
    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = {
                Text(
                    "SAVE SOURCE PROGRAM",
                    color = CyberCyan,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            },
            text = {
                Column {
                    Text(
                        "Store this program to your local custom library. Access and compile it anytime in your Profile tab.",
                        color = MutedText,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    OutlinedTextField(
                        value = programTitle,
                        onValueChange = { programTitle = it },
                        label = { Text("Program Title", color = MutedText) },
                        textStyle = TextStyle(color = PureWhite, fontFamily = FontFamily.Monospace),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NeonGreen,
                            unfocusedBorderColor = TerminalLightGray,
                            cursorColor = NeonGreen
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveProgram(programTitle)
                        showSaveDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonGreen)
                ) {
                    Text("SAVE TO LIBRARY", color = TerminalBlack, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("CANCEL", color = BrightPink)
                }
            },
            containerColor = TerminalDarkGray
        )
    }

    // --- Modify Register Dialog ---
    if (editingRegisterName != null) {
        AlertDialog(
            onDismissRequest = { editingRegisterName = null },
            title = {
                Text(
                    "MODIFY REGISTER: ${editingRegisterName}",
                    color = CyberCyan,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            },
            text = {
                Column {
                    Text(
                        "Input a new integer value (supports decimal or hex prefix '0x'):",
                        color = MutedText,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    OutlinedTextField(
                        value = editingRegisterValue,
                        onValueChange = { editingRegisterValue = it },
                        textStyle = TextStyle(color = PureWhite, fontFamily = FontFamily.Monospace),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = TerminalLightGray,
                            cursorColor = CyberCyan
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsedVal = if (editingRegisterValue.lowercase().startsWith("0x")) {
                            editingRegisterValue.substring(2).toIntOrNull(16) ?: 0
                        } else {
                            editingRegisterValue.toIntOrNull() ?: 0
                        }
                        viewModel.updateRegisterValue(editingRegisterName!!, parsedVal)
                        editingRegisterName = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyberCyan)
                ) {
                    Text("WRITE REGISTER", color = TerminalBlack, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingRegisterName = null }) {
                    Text("CANCEL", color = BrightPink)
                }
            },
            containerColor = TerminalDarkGray
        )
    }

    if (showWatchpointDialog) {
        AlertDialog(
            onDismissRequest = { showWatchpointDialog = false },
            title = {
                Text(
                    "ADD REGISTER WATCHPOINT",
                    color = AlertOrange,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = watchReg,
                        onValueChange = { watchReg = it.uppercase() },
                        label = { Text("Register (e.g. EAX, ECX, R0)", color = MutedText, fontSize = 11.sp) },
                        singleLine = true,
                        textStyle = TextStyle(color = PureWhite, fontFamily = FontFamily.Monospace),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = TerminalLightGray,
                            cursorColor = CyberCyan
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WatchCondition.entries.forEach { cond ->
                            val selected = watchCondition == cond
                            Text(
                                text = cond.symbol,
                                color = if (selected) TerminalBlack else PureWhite,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(if (selected) AlertOrange else TerminalLightGray)
                                    .clickable { watchCondition = cond }
                                    .padding(horizontal = 8.dp, vertical = 5.dp)
                            )
                        }
                    }
                    if (watchCondition != WatchCondition.ON_CHANGE) {
                        OutlinedTextField(
                            value = watchValueText,
                            onValueChange = { watchValueText = it },
                            label = { Text("Target Value (int)", color = MutedText, fontSize = 11.sp) },
                            singleLine = true,
                            textStyle = TextStyle(color = PureWhite, fontFamily = FontFamily.Monospace),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CyberCyan,
                                unfocusedBorderColor = TerminalLightGray,
                                cursorColor = CyberCyan
                            )
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = if (watchCondition == WatchCondition.ON_CHANGE) null else (watchValueText.toIntOrNull() ?: 0)
                        if (watchReg.isNotBlank()) {
                            viewModel.addWatchpoint(watchReg, watchCondition, target)
                        }
                        showWatchpointDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertOrange)
                ) {
                    Text("ADD WATCHPOINT", color = TerminalBlack, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showWatchpointDialog = false }) {
                    Text("CANCEL", color = BrightPink)
                }
            },
            containerColor = TerminalDarkGray
        )
    }
}
