package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Architecture
import com.example.ui.theme.*
import com.example.viewmodel.AssemblyViewModel

private data class CompilerSample(
    val title: String,
    val cCode: String,
    val x86Asm: String,
    val armAsm: String,
    val notes: String
)

private data class CodingChallengeItem(
    val id: String,
    val title: String,
    val difficulty: String,
    val prompt: String,
    val starterCode: String,
    val expectedReg: String,
    val expectedVal: Int,
    val xpReward: Int
)

private val COMPILER_SAMPLES = listOf(
    CompilerSample(
        title = "For Loop Sum",
        cCode = """
            int sum = 0;
            for (int i = 1; i <= 4; i++) {
                sum += i;
            }
            return sum;
        """.trimIndent(),
        x86Asm = """
            MOV EAX, 0
            MOV ECX, 4
            loop_start:
            ADD EAX, ECX
            LOOP loop_start
            HLT
        """.trimIndent(),
        armAsm = """
            MOV R0, #0
            MOV R1, #4
            loop_start:
            ADD R0, R0, R1
            SUBS R1, R1, #1
            BNE loop_start
            HLT
        """.trimIndent(),
        notes = "Compilers lower counted loops into a down-counter (ECX/R1) + conditional branch."
    ),
    CompilerSample(
        title = "If / Else Branch",
        cCode = """
            int a = 10, b = 10;
            if (a == b) {
                return 1;
            } else {
                return 0;
            }
        """.trimIndent(),
        x86Asm = """
            MOV EAX, 10
            MOV EBX, 10
            CMP EAX, EBX
            JE equal_branch
            MOV EAX, 0
            JMP done
            equal_branch:
            MOV EAX, 1
            done:
            HLT
        """.trimIndent(),
        armAsm = """
            MOV R0, #10
            MOV R1, #10
            CMP R0, R1
            BEQ equal_branch
            MOV R0, #0
            B done
            equal_branch:
            MOV R0, #1
            done:
            HLT
        """.trimIndent(),
        notes = "CMP performs a non-destructive subtraction to set ZF/SF/CF, followed by JE/BEQ."
    ),
    CompilerSample(
        title = "XOR Swap",
        cCode = """
            int a = 42, b = 99;
            a ^= b;
            b ^= a;
            a ^= b;
        """.trimIndent(),
        x86Asm = """
            MOV EAX, 42
            MOV EBX, 99
            XOR EAX, EBX
            XOR EBX, EAX
            XOR EAX, EBX
            HLT
        """.trimIndent(),
        armAsm = """
            MOV R0, #42
            MOV R1, #99
            EOR R0, R0, R1
            EOR R1, R1, R0
            EOR R0, R0, R1
            HLT
        """.trimIndent(),
        notes = "Swaps two registers in-place without a temporary register or stack spill."
    )
)

private val CODING_CHALLENGES = listOf(
    CodingChallengeItem(
        id = "chal_sum15",
        title = "Accumulator 15",
        difficulty = "EASY",
        prompt = "Write x86 assembly so EAX ends with 15.",
        starterCode = "MOV EAX, 10\nADD EAX, 5\nHLT",
        expectedReg = "EAX",
        expectedVal = 15,
        xpReward = 50
    ),
    CodingChallengeItem(
        id = "chal_loop10",
        title = "Gaussian Loop",
        difficulty = "MEDIUM",
        prompt = "Compute 4 + 3 + 2 + 1 into EAX using LOOP.",
        starterCode = "MOV EAX, 0\nMOV ECX, 4\ntop:\nADD EAX, ECX\nLOOP top\nHLT",
        expectedReg = "EAX",
        expectedVal = 10,
        xpReward = 100
    ),
    CodingChallengeItem(
        id = "chal_stack",
        title = "Stack Roundtrip",
        difficulty = "MEDIUM",
        prompt = "Push 77 onto the stack and pop it into EBX.",
        starterCode = "MOV EAX, 77\nPUSH EAX\nPOP EBX\nHLT",
        expectedReg = "EBX",
        expectedVal = 77,
        xpReward = 120
    )
)

@Composable
fun CompilerAndPipelineScreen(
    viewModel: AssemblyViewModel,
    onBack: () -> Unit,
    onLaunchInDebugger: (String, Architecture) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("COMPILER", "PIPELINE", "CHALLENGES")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(TerminalDarkGray)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = PureWhite)
            }
            Text(
                text = "COMPILER, PIPELINE & CHALLENGES",
                color = PureWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = TerminalDarkGray,
            contentColor = NeonGreen
        ) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = {
                        Text(
                            text = title,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                )
            }
        }

        when (selectedTab) {
            0 -> CompilerExplorerTab(onLaunchInDebugger = onLaunchInDebugger)
            1 -> PipelineVisualizerTab()
            2 -> ChallengesTab(viewModel = viewModel, onLaunchInDebugger = onLaunchInDebugger)
        }
    }
}

@Composable
private fun CompilerExplorerTab(
    onLaunchInDebugger: (String, Architecture) -> Unit
) {
    var selectedIdx by remember { mutableIntStateOf(0) }
    var targetArch by remember { mutableStateOf(Architecture.X86) }
    val sample = COMPILER_SAMPLES[selectedIdx]
    val asmCode = if (targetArch == Architecture.X86) sample.x86Asm else sample.armAsm

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(COMPILER_SAMPLES) { idx, item ->
                    FilterChip(
                        selected = selectedIdx == idx,
                        onClick = { selectedIdx = idx },
                        label = { Text(item.title, fontSize = 11.sp, fontFamily = FontFamily.Monospace) }
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = targetArch == Architecture.X86,
                    onClick = { targetArch = Architecture.X86 },
                    label = { Text("x86-32", fontFamily = FontFamily.Monospace) }
                )
                FilterChip(
                    selected = targetArch == Architecture.ARM,
                    onClick = { targetArch = Architecture.ARM },
                    label = { Text("ARMv7", fontFamily = FontFamily.Monospace) }
                )
            }
        }

        item {
            CodePaneCard(title = "C SOURCE", code = sample.cCode, accent = AlertOrange)
        }

        item {
            CodePaneCard(
                title = "GENERATED ${if (targetArch == Architecture.X86) "x86" else "ARM"} ASSEMBLY",
                code = asmCode,
                accent = CyberCyan
            )
        }

        item {
            Text(text = sample.notes, color = MutedText, fontSize = 12.sp)
        }

        item {
            Button(
                onClick = { onLaunchInDebugger(asmCode, targetArch) },
                colors = ButtonDefaults.buttonColors(containerColor = NeonGreen),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = TerminalBlack)
                Spacer(modifier = Modifier.width(6.dp))
                Text("LOAD IN DEBUGGER", color = TerminalBlack, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun CodePaneCard(title: String, code: String, accent: Color) {
    Surface(
        color = Color(0xFF0F172A),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFF334155)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                color = accent,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = code,
                color = Color(0xFFECEFF1),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                lineHeight = 18.sp
            )
        }
    }
}

@Composable
private fun PipelineVisualizerTab() {
    val instructions = remember {
        listOf(
            "MOV EAX, [100]",
            "ADD EBX, EAX  ; RAW hazard -> forwarded",
            "CMP EBX, 50",
            "JNE target    ; Control hazard",
            "MOV ECX, 1"
        )
    }
    val stages = listOf("IF", "ID", "EX", "MEM", "WB")
    var cycle by remember { mutableIntStateOf(1) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Memory, contentDescription = null, tint = NeonGreen)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "5-STAGE PIPELINE (CYCLE $cycle)",
                    color = PureWhite,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { cycle = 1 }) { Text("RESET", fontSize = 11.sp) }
                Button(onClick = { cycle = (cycle % 9) + 1 }) { Text("NEXT CYCLE", fontSize = 11.sp) }
            }
        }

        instructions.forEachIndexed { instIdx, instr ->
            Surface(
                color = TerminalDarkGray,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, TerminalLightGray),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Text(
                        text = instr,
                        color = PureWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val activeStageIdx = cycle - 1 - instIdx
                        stages.forEachIndexed { sIdx, stage ->
                            val isActive = sIdx == activeStageIdx
                            val isDone = sIdx < activeStageIdx
                            Surface(
                                color = when {
                                    isActive -> NeonGreen
                                    isDone -> CyberCyan.copy(alpha = 0.2f)
                                    else -> TerminalBlack
                                },
                                shape = RoundedCornerShape(4.dp),
                                border = BorderStroke(1.dp, if (isActive) NeonGreen else TerminalLightGray)
                            ) {
                                Text(
                                    text = stage,
                                    color = if (isActive) TerminalBlack else PureWhite,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChallengesTab(
    viewModel: AssemblyViewModel,
    onLaunchInDebugger: (String, Architecture) -> Unit
) {
    val results = remember { mutableStateMapOf<String, Pair<Boolean, String>>() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        itemsIndexed(CODING_CHALLENGES) { _, item ->
            val res = results[item.id]
            Surface(
                color = TerminalDarkGray,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, if (res?.first == true) NeonGreen else TerminalLightGray),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = AlertOrange, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(item.title, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Text(
                            text = "+${item.xpReward} XP | ${item.difficulty}",
                            color = NeonGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(item.prompt, color = MutedText, fontSize = 12.sp)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                viewModel.updatePlaygroundCode(item.starterCode)
                                results[item.id] = viewModel.gradePlaygroundChallenge(item.expectedReg, item.expectedVal)
                            }
                        ) {
                            Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("GRADE STARTER", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        Button(onClick = { onLaunchInDebugger(item.starterCode, Architecture.X86) }) {
                            Text("SOLVE IN DEBUGGER", fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                    res?.let { (passed, msg) ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = msg,
                            color = if (passed) NeonGreen else BrightPink,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}
