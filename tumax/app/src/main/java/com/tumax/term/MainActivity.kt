package com.tumax.term

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TermLine(val text: String, val isCmd: Boolean = false, val isError: Boolean = false)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { TumaxTerminalApp() }
    }
}

@Composable
fun TumaxTerminalApp() {
    val context = LocalContext.current
    val session = remember { ShellSession(context) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val history = remember { mutableStateListOf<String>() }
    var historyIndex by remember { mutableStateOf(-1) }
    var input by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }

    val lines = remember {
        mutableStateListOf(
            TermLine("tumax [Version 1.0.1] - Standalone CMD & Shell Terminal"),
            TermLine("Type 'help' for CMD & Shell commands. Workspace: ${session.currentDir.absolutePath}"),
            TermLine("======================================================================")
        )
    }

    LaunchedEffect(lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size - 1)
    }

    fun submit(raw: String) {
        val cmd = raw.trim()
        if (cmd.isEmpty() || running) return
        history.add(cmd)
        historyIndex = history.size
        lines.add(TermLine("${session.prompt()}$cmd", isCmd = true))
        input = ""
        running = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { session.execute(cmd) }
            if (res.clearScreen) {
                lines.clear()
            } else {
                res.lines.forEach { l -> lines.add(TermLine(l, isError = res.isError)) }
            }
            running = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0C0C0C))) {
        Row(
            modifier = Modifier.fillMaxWidth().background(Color(0xFF1F1F1F)).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (running) "tumax [RUNNING...]" else "tumax - Command Prompt",
                color = Color(0xFFCCCCCC),
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(modifier = Modifier.size(10.dp).background(Color(0xFF7EE787)))
                Box(modifier = Modifier.size(10.dp).background(Color(0xFFF2CC60)))
                Box(modifier = Modifier.size(10.dp).background(Color(0xFFFF6B6B)))
            }
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).background(Color(0xFF161616)).padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                KeyBtn("Ctrl+C", Color(0xFF8E1519)) {
                    session.cancelRunning()
                    lines.add(TermLine("^C", isError = true))
                }
                KeyBtn("PREV", Color(0xFF2B2B2B)) {
                    if (history.isNotEmpty()) {
                        historyIndex = (historyIndex - 1).coerceAtLeast(0)
                        input = history[historyIndex]
                    }
                }
                KeyBtn("NEXT", Color(0xFF2B2B2B)) {
                    if (history.isNotEmpty()) {
                        historyIndex = (historyIndex + 1).coerceAtMost(history.size - 1)
                        input = history[historyIndex]
                    }
                }
                KeyBtn("dir", Color(0xFF2B2B2B)) { submit("dir") }
                KeyBtn("ipconfig", Color(0xFF2B2B2B)) { submit("ipconfig") }
                KeyBtn("systeminfo", Color(0xFF2B2B2B)) { submit("systeminfo") }
                KeyBtn("ps", Color(0xFF2B2B2B)) { submit("ps") }
                KeyBtn("cls", Color(0xFF2B2B2B)) { submit("cls") }
                KeyBtn("COPY", Color(0xFF0078D4)) {
                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cb.setPrimaryClip(ClipData.newPlainText("tumax", lines.joinToString("\n") { it.text }))
                    lines.add(TermLine("[copied]"))
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            items(lines) { line ->
                val color = when {
                    line.isError -> Color(0xFFFF6B6B)
                    line.isCmd -> Color(0xFF58A6FF)
                    else -> Color(0xFFCCCCCC)
                }
                Text(
                    text = line.text,
                    color = color,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 1.dp)
                )
            }
        }

        HorizontalDivider(color = Color(0xFF2B2B2B), thickness = 1.dp)

        val focusRequester = remember { FocusRequester() }
        val keyboardController = LocalSoftwareKeyboardController.current

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .background(Color(0xFF121212))
                    .clickable {
                        focusRequester.requestFocus()
                        keyboardController?.show()
                    }
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = session.prompt(),
                    color = Color(0xFF7EE787),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .background(Color(0xFF0C0C0C))
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (input.isEmpty()) {
                        Text(
                            text = "type command...",
                            color = Color(0xFF555555),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp
                        )
                    }
                    BasicTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        enabled = !running,
                        textStyle = TextStyle(color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 13.sp),
                        cursorBrush = SolidColor(Color(0xFF7EE787)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submit(input) }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                }
                TextButton(onClick = { submit(input) }, enabled = !running) {
                    Text("ENTER", color = Color(0xFF7EE787), fontFamily = FontFamily.Monospace)
                }
            }
        }
    }
}

@Composable
fun KeyBtn(label: String, color: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 9.dp, vertical = 2.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color)
    ) {
        Text(label, fontSize = 11.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
    }
}
