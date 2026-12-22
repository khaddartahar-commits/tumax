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
    var output by remember {
        mutableStateOf(
            "tumax [Version 1.0.1]\n" +
            "Type 'help' | 'search <query>' | 'search-tools <keyword>'\n" +
            "=====================================================\n"
        )
    }

    fun submit() {
        val cmd = input.trim()
        if (cmd.isEmpty()) return
        input = ""
        if (cmd.equals("cls", ignoreCase = true) || cmd.equals("clear", ignoreCase = true)) {
            output = ""
            return
        }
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
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(
                onClick = {
                    clipboardManager.setText(AnnotatedString(output))
                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                }
            ) {
                Text("Copy", fontFamily = FontFamily.Monospace)
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = { output = "" }
            ) {
                Text("Clear", fontFamily = FontFamily.Monospace)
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
                onValueChange = { input = it },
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
