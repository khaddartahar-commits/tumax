package com.tumax.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val engine = TerminalEngine(applicationContext)

        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    TerminalScreen(engine)
                }
            }
        }
    }
}

@Composable
fun TerminalScreen(engine: TerminalEngine) {
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    var input by remember { mutableStateOf("") }
    var historyCursor by remember { mutableIntStateOf(-1) }
    var output by remember {
        mutableStateOf(
            "tumax [Version 1.0.3]\n" +
            "Type 'help' | 'history' | 'termux-tools'\n" +
            "=====================================================\n"
        )
    }

    fun moveHistory(delta: Int) {
        val list = engine.getHistory()
        if (list.isEmpty()) return
        val nextCursor = when {
            historyCursor == -1 && delta < 0 -> list.lastIndex
            historyCursor == -1 -> -1
            else -> (historyCursor + delta).coerceIn(-1, list.lastIndex)
        }
        historyCursor = nextCursor
        input = if (nextCursor in list.indices) list[nextCursor] else ""
    }

    fun submit() {
        val raw = input.trim()
        if (raw.isEmpty()) return
        input = ""
        historyCursor = -1

        val resolved = engine.resolveHistoryShortcut(raw)
        if (raw.startsWith("!") && resolved == null) {
            output += "\nC:\\tumax> $raw\nHistory entry not found.\n"
            return
        }
        val cmd = resolved ?: raw

        if (cmd.equals("cls", ignoreCase = true) || cmd.equals("clear", ignoreCase = true)) {
            output = ""
            return
        }

        engine.recordCommand(cmd)
        output += "\nC:\\tumax> $cmd\n"
        scope.launch {
            val result = engine.execute(cmd)
            if (result.isNotBlank()) output += "$result\n"
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D1117))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row {
                OutlinedButton(onClick = { moveHistory(-1) }) {
                    Text("Prev", fontFamily = FontFamily.Monospace)
                }
                Spacer(Modifier.width(6.dp))
                OutlinedButton(onClick = { moveHistory(1) }) {
                    Text("Next", fontFamily = FontFamily.Monospace)
                }
            }
            Row {
                OutlinedButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(output))
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Copy", fontFamily = FontFamily.Monospace)
                }
                Spacer(Modifier.width(6.dp))
                OutlinedButton(onClick = { output = "" }) {
                    Text("Clear", fontFamily = FontFamily.Monospace)
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        Text(
            text = output,
            color = Color(0xFF58A6FF),
            fontFamily = FontFamily.Monospace,
            fontSize = 13.sp,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scrollState)
        )

        Spacer(Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = input,
                onValueChange = {
                    input = it
                    historyCursor = -1
                },
                placeholder = { Text("Enter command...", fontFamily = FontFamily.Monospace) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { submit() }),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { submit() }) {
                Text("Run")
            }
        }
    }
}
