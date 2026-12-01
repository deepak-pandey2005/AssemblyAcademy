package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.Architecture
import com.example.ui.theme.*
import com.example.viewmodel.AssemblyViewModel
import kotlinx.coroutines.delay

private data class SpeedDrillQuestion(
    val snippet: String,
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int
)

private data class IsaRefEntry(
    val arch: Architecture,
    val opcode: String,
    val syntax: String,
    val flags: String,
    val summary: String,
    val example: String
)

private val SPEED_DRILLS = listOf(
    SpeedDrillQuestion(
        snippet = "MOV EAX, 5\nSUB EAX, 5",
        prompt = "What is ZF after SUB?",
        options = listOf("ZF = 1", "ZF = 0", "CF = 1", "OF = 1"),
        correctIndex = 0
    ),
    SpeedDrillQuestion(
        snippet = "MOV EDX, 0\nSUB EDX, 1",
        prompt = "What are EDX and CF?",
        options = listOf("EDX=-1, CF=1", "EDX=1, CF=0", "EDX=0, CF=1", "EDX=-1, CF=0"),
        correctIndex = 0
    ),
    SpeedDrillQuestion(
        snippet = "MOV EAX, 0x7FFFFFFF\nADD EAX, 1",
        prompt = "Which signed flag triggers?",
        options = listOf("OF = 1, SF = 1", "ZF = 1", "CF = 1 only", "No flags change"),
        correctIndex = 0
    ),
    SpeedDrillQuestion(
        snippet = "MOV EAX, 0x12345678\nMOV AL, 0x00",
        prompt = "What is EAX now?",
        options = listOf("0x12345600", "0x00000000", "0x12340078", "0x00345678"),
        correctIndex = 0
    )
)

private val ISA_REFERENCE = listOf(
    IsaRefEntry(Architecture.X86, "MOV", "MOV dst, src", "None", "Copies src into dst (no mem-to-mem).", "MOV EAX, 42\nHLT"),
    IsaRefEntry(Architecture.X86, "ADD", "ADD dst, src", "CF, PF, AF, ZF, SF, OF", "Adds src to dst and stores in dst.", "MOV EAX, 10\nADD EAX, 5\nHLT"),
    IsaRefEntry(Architecture.X86, "CMP", "CMP a, b", "CF, PF, AF, ZF, SF, OF", "Computes a - b for flags without modifying a.", "MOV EAX, 5\nCMP EAX, 5\nHLT"),
    IsaRefEntry(Architecture.X86, "LEA", "LEA reg, [expr]", "None", "Computes effective address without reading RAM.", "MOV EBX, 100\nLEA EAX, [EBX + 8]\nHLT"),
    IsaRefEntry(Architecture.X86, "INT 0x80", "INT 0x80", "None", "Linux x86 syscall (EAX=1 exit, EAX=4 write).", "MOV EAX, 4\nMOV EBX, 1\nMOV ECX, 100\nINT 0x80\nHLT"),
    IsaRefEntry(Architecture.ARM, "SUBS", "SUBS Rd, Rn, Op2", "N, Z, C, V", "Subtracts and updates CPSR condition flags.", "MOV R0, #3\nSUBS R0, R0, #3\nHLT"),
    IsaRefEntry(Architecture.ARM, "LDR", "LDR Rd, [Rn]", "None", "Loads 32-bit word from memory address in Rn.", "MOV R1, #100\nLDR R0, [R1]\nHLT")
)

@Composable
fun CacheAndDrillsScreen(
    viewModel: AssemblyViewModel,
    onBack: () -> Unit,
    onLaunchInDebugger: (String, Architecture) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("L1 CACHE", "SPEED DRILL", "ISA REF")

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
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
                text = "CACHE, SPEED DRILL & ISA REF",
                color = PureWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                fontFamily = FontFamily.Monospace
            )
        }

        TabRow(selectedTabIndex = selectedTab, containerColor = TerminalDarkGray, contentColor = NeonGreen) {
            tabs.forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace) }
                )
            }
        }

        when (selectedTab) {
            0 -> L1CacheSimulatorTab()
            1 -> SpeedDrillTab(viewModel = viewModel)
            2 -> IsaReferenceTab(onLaunchInDebugger = onLaunchInDebugger)
        }
    }
}

@Composable
private fun L1CacheSimulatorTab() {
    // 4-set direct-mapped cache, 16-byte cache lines (offset = 4 bits, index = 2 bits)
    val cacheTags = remember { mutableStateListOf<Int?>(null, null, null, null) }
    var hits by remember { mutableIntStateOf(0) }
    var misses by remember { mutableIntStateOf(0) }
    var lastEvent by remember { mutableStateOf("Tap Sequential or Strided access to simulate L1 cache.") }
    var seqAddr by remember { mutableIntStateOf(0) }
    var strideAddr by remember { mutableIntStateOf(0) }

    fun accessAddress(addr: Int) {
        val setIdx = (addr shr 4) and 0x3
        val tag = addr shr 6
        if (cacheTags[setIdx] == tag) {
            hits++
            lastEvent = "HIT  @ 0x${addr.toString(16).uppercase()} (Set $setIdx, Tag $tag)"
        } else {
            misses++
            cacheTags[setIdx] = tag
            lastEvent = "MISS @ 0x${addr.toString(16).uppercase()} -> Loaded line into Set $setIdx (Tag $tag)"
        }
    }

    val total = (hits + misses).coerceAtLeast(1)
    val hitRate = (hits * 100) / total

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "4-SET DIRECT-MAPPED L1 CACHE (16B LINES)",
            color = PureWhite,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp
        )
        Text(
            text = "Hits: $hits | Misses: $misses | Hit Rate: $hitRate%",
            color = NeonGreen,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp
        )
        Text(text = lastEvent, color = CyberCyan, fontSize = 11.sp, fontFamily = FontFamily.Monospace)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { accessAddress(seqAddr); seqAddr += 4 }) {
                Text("SEQ +4", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            OutlinedButton(onClick = { accessAddress(strideAddr); strideAddr += 64 }) {
                Text("STRIDE +64", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
            }
            TextButton(onClick = {
                for (i in 0..3) cacheTags[i] = null
                hits = 0; misses = 0; seqAddr = 0; strideAddr = 0
                lastEvent = "Cache flushed."
            }) {
                Text("FLUSH", fontSize = 11.sp, color = BrightPink)
            }
        }

        cacheTags.forEachIndexed { idx, tag ->
            Surface(
                color = TerminalDarkGray,
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, if (tag != null) CyberCyan else TerminalLightGray),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("SET $idx", color = PureWhite, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                    Text(
                        text = if (tag != null) "VALID | TAG=$tag" else "EMPTY",
                        color = if (tag != null) NeonGreen else MutedText,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun SpeedDrillTab(viewModel: AssemblyViewModel) {
    var timeLeft by remember { mutableIntStateOf(60) }
    var running by remember { mutableStateOf(false) }
    var qIdx by remember { mutableIntStateOf(0) }
    var score by remember { mutableIntStateOf(0) }

    LaunchedEffect(running) {
        while (running && timeLeft > 0) {
            delay(1000L)
            timeLeft--
            if (timeLeft == 0) {
                running = false
                if (score > 0) viewModel.recordCurriculumCompletion("speed_drill", score * 20)
            }
        }
    }

    val q = SPEED_DRILLS[qIdx % SPEED_DRILLS.size]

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
                Icon(Icons.Default.Timer, contentDescription = null, tint = AlertOrange)
                Spacer(modifier = Modifier.width(6.dp))
                Text("${timeLeft}s", color = PureWhite, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, fontSize = 16.sp)
            }
            Text("SCORE: $score", color = NeonGreen, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
            Button(onClick = {
                timeLeft = 60
                score = 0
                qIdx = 0
                running = true
            }) {
                Text(if (running) "RESTART" else "START DRILL", fontSize = 11.sp)
            }
        }

        Surface(
            color = androidx.compose.ui.graphics.Color(0xFF0F172A),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = q.snippet,
                color = androidx.compose.ui.graphics.Color(0xFFECEFF1),
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
                modifier = Modifier.padding(14.dp)
            )
        }

        Text(q.prompt, color = PureWhite, fontWeight = FontWeight.Bold, fontSize = 14.sp)

        q.options.forEachIndexed { idx, opt ->
            OutlinedButton(
                onClick = {
                    if (running) {
                        if (idx == q.correctIndex) score++
                        qIdx++
                    }
                },
                enabled = running,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(opt, fontFamily = FontFamily.Monospace)
            }
        }
    }
}

@Composable
private fun IsaReferenceTab(onLaunchInDebugger: (String, Architecture) -> Unit) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        if (query.isBlank()) ISA_REFERENCE
        else ISA_REFERENCE.filter {
            it.opcode.contains(query, ignoreCase = true) ||
                it.summary.contains(query, ignoreCase = true)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            placeholder = { Text("Search opcode (MOV, CMP, INT, LDR...)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered) { item ->
                Surface(
                    color = TerminalDarkGray,
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, TerminalLightGray),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${item.opcode} (${item.arch.tag})", color = CyberCyan, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                            Text("Flags: ${item.flags}", color = MutedText, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(item.syntax, color = PureWhite, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        Text(item.summary, color = MutedText, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(onClick = { onLaunchInDebugger(item.example, item.arch) }) {
                            Text("TRY IN DEBUGGER →", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}
