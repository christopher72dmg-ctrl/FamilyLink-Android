package ca.grandlake.familylink

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF101820)
private val Panel = Color(0xFF1B2934)
private val Mint = Color(0xFF72D6B2)
private val Soft = Color(0xFFB8C7D1)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { FamilyLinkApp() }
    }
}

@Composable
fun FamilyLinkApp() {
    val context = LocalContext.current
    val store = remember { LocalMessageStore(context) }
    var messages by remember { mutableStateOf(store.load()) }
    var showChat by remember { mutableStateOf(false) }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Night) {
            if (showChat) {
                ChatScreen(
                    messages = messages,
                    onBack = { showChat = false },
                    onSend = { body ->
                        val updated = messages + FamilyMessage(body, System.currentTimeMillis())
                        store.save(updated)
                        messages = updated
                    }
                )
            } else {
                HomeScreen(
                    messageCount = messages.size,
                    onOpenChat = { showChat = true }
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(messageCount: Int, onOpenChat: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.FamilyRestroom, contentDescription = null, tint = Mint, modifier = Modifier.size(42.dp))
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text("FamilyLink", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                Text("Your family. Your private space.", color = Soft, fontSize = 13.sp)
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = Panel)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = Mint)
                    Text(" ON-DEVICE MESSAGE VAULT", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
                }
                Text("A little place for your family to stay connected.", color = Color.White, fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold)
                Text("This first working step stores your test messages on this device, encrypted with an Android Keystore key.", color = Soft, fontSize = 14.sp, lineHeight = 21.sp)
            }
        }
        Text("YOUR FAMILY SPACE", color = Soft, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = Panel),
            onClick = onOpenChat
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(17.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(46.dp).background(Mint.copy(alpha = 0.15f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Message, contentDescription = null, tint = Mint)
                }
                Column(modifier = Modifier.weight(1f).padding(start = 13.dp)) {
                    Text("Test conversation", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(if (messageCount == 0) "No messages yet" else "$messageCount saved message(s)", color = Soft, fontSize = 12.sp)
                }
                Text("OPEN  ›", color = Mint, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FeatureCard(Modifier.weight(1f), "Across homes", "Internet link planned", Icons.Rounded.Wifi)
            FeatureCard(Modifier.weight(1f), "Nearby", "Direct link planned", Icons.Rounded.Message)
        }
        Spacer(modifier = Modifier.weight(1f))
        Text("Messaging between devices is not connected yet. This is the local foundation.", color = Soft, fontSize = 12.sp, lineHeight = 18.sp)
        Text("EARLY BUILD  •  0.2.0", color = Color(0xFF71818D), fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
}

@Composable
private fun FeatureCard(modifier: Modifier, title: String, detail: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(18.dp)) {
        Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(icon, contentDescription = null, tint = Mint)
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(detail, color = Soft, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ChatScreen(messages: List<FamilyMessage>, onBack: () -> Unit, onSend: (String) -> Unit) {
    var draft by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().background(Panel).padding(horizontal = 14.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White) }
            Column(modifier = Modifier.padding(start = 6.dp)) {
                Text("Test conversation", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("This device only • encrypted storage", color = Mint, fontSize = 11.sp)
            }
        }
        Text(
            "LOCAL TEST — messages typed here are saved on this device only. They are not sent to another person.",
            color = Soft, fontSize = 12.sp, lineHeight = 17.sp,
            modifier = Modifier.fillMaxWidth().padding(14.dp)
        )
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
            contentPadding = PaddingValues(vertical = 8.dp)
        ) {
            items(messages) { message ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Surface(color = Panel, shape = RoundedCornerShape(16.dp)) {
                        Text(message.body, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp))
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().background(Panel).padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = draft,
                onValueChange = { draft = it },
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp),
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 15.sp),
                decorationBox = { inner ->
                    Box {
                        if (draft.isEmpty()) Text("Write a local test message…", color = Soft)
                        inner()
                    }
                }
            )
            IconButton(
                onClick = {
                    val text = draft.trim()
                    if (text.isNotEmpty()) {
                        onSend(text)
                        draft = ""
                    }
                },
                enabled = draft.isNotBlank()
            ) {
                Icon(Icons.Rounded.Send, contentDescription = "Save message", tint = Mint)
            }
        }
    }
}
