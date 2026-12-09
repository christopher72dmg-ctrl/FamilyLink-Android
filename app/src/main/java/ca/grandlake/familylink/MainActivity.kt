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
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Night = Color(0xFF101820)
private val Panel = Color(0xFF1B2934)
private val Mint = Color(0xFF72D6B2)
private val Soft = Color(0xFFB8C7D1)
private val family = listOf("Mom", "Grandma", "John", "Sarah")

private enum class ConnectionMode { ONLINE, LOCAL, LORA, OFFLINE }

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
    var expandedPerson by remember { mutableStateOf<String?>(null) }
    var nearbyDevices by remember { mutableStateOf<List<NearbyFamilyDevice>>(emptyList()) }
    val peerDiscovery = remember(context) {
        LocalPeerDiscovery(context, DeviceIdentityStore(context)) { devices ->
            nearbyDevices = devices
        }
    }
    DisposableEffect(peerDiscovery) {
        peerDiscovery.start()
        onDispose { peerDiscovery.stop() }
    }
    // Discovery is not a connected messaging session, so keep this honest.
    val connectionMode = ConnectionMode.OFFLINE

    val orderedPeople = family.sortedByDescending { person ->
        messages.filter { it.person == person }.maxOfOrNull { it.createdAt } ?: 0L
    }

    MaterialTheme {
        Surface(modifier = Modifier.fillMaxSize(), color = Night) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().background(Panel).padding(horizontal = 18.dp, vertical = 17.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "FamilyLink",
                        modifier = Modifier.weight(1f),
                        color = Color.White,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Bold
                    )
                    ConnectionIndicator(connectionMode)
                    Spacer(Modifier.width(12.dp))
                    Icon(Icons.Rounded.Lock, contentDescription = "Encrypted on this device", tint = Mint)
                }
                Text(
                    "Newest conversations first",
                    color = Soft,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(start = 18.dp, top = 15.dp, bottom = 8.dp)
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        NearbyDevicesPanel(nearbyDevices)
                    }
                    items(orderedPeople, key = { it }) { person ->
                        val personMessages = messages.filter { it.person == person }.sortedBy { it.createdAt }
                        val latest = personMessages.lastOrNull()
                        ConversationCard(
                            person = person,
                            latest = latest?.body ?: "No messages yet",
                            expanded = expandedPerson == person,
                            messages = personMessages,
                            onExpand = {
                                expandedPerson = if (expandedPerson == person) null else person
                            },
                            onSend = { body ->
                                val updated = messages + FamilyMessage(body, System.currentTimeMillis(), person)
                                store.save(updated)
                                messages = updated
                            }
                        )
                    }
                    item {
                        Text(
                            "Local preview only — messages are saved on this device and are not sent to family yet.",
                            color = Soft,
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NearbyDevicesPanel(devices: List<NearbyFamilyDevice>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Wifi, contentDescription = null, tint = Mint, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Nearby FamilyLink phones", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            if (devices.isEmpty()) {
                Text(
                    "Looking for other FamilyLink phones on this Wi-Fi…",
                    color = Soft,
                    fontSize = 12.sp
                )
            } else {
                devices.forEach { device ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(device.displayName, color = Mint, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        Text("Found nearby • messaging connection not active yet", color = Soft, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionIndicator(mode: ConnectionMode) {
    val (label, tint) = when (mode) {
        ConnectionMode.ONLINE -> "ONLINE" to Color(0xFF72D6B2)
        ConnectionMode.LOCAL -> "LOCAL" to Color(0xFF69B7F2)
        ConnectionMode.LORA -> "LoRa" to Color(0xFFE0AD55)
        ConnectionMode.OFFLINE -> "OFFLINE" to Color(0xFFE0AD55)
    }
    val icon = when (mode) {
        ConnectionMode.ONLINE -> Icons.Rounded.Cloud
        ConnectionMode.LOCAL -> Icons.Rounded.Wifi
        ConnectionMode.LORA -> Icons.Rounded.Radio
        ConnectionMode.OFFLINE -> Icons.Rounded.CloudOff
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, color = tint, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ConversationCard(
    person: String,
    latest: String,
    expanded: Boolean,
    messages: List<FamilyMessage>,
    onExpand: () -> Unit,
    onSend: (String) -> Unit
) {
    var draft by remember(person) { mutableStateOf("") }
    Card(
        modifier = Modifier.fillMaxWidth(),
        onClick = onExpand,
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Column(modifier = Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(42.dp).background(Mint.copy(alpha = 0.16f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(person.take(1).uppercase(), color = Mint, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                    Text(person, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(latest, color = Soft, fontSize = 13.sp, maxLines = 1)
                }
                Text(if (expanded) "−" else "+", color = Mint, fontSize = 23.sp)
            }
            if (expanded) {
                HorizontalDivider(color = Color(0xFF354653))
                if (messages.isEmpty()) {
                    Text("No messages in this conversation yet.", color = Soft, fontSize = 13.sp)
                } else {
                    messages.forEach { message ->
                        Surface(color = Night, shape = RoundedCornerShape(13.dp)) {
                            Text(message.body, color = Color.White, fontSize = 14.sp, modifier = Modifier.fillMaxWidth().padding(11.dp))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().background(Night, RoundedCornerShape(14.dp)).padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BasicTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        modifier = Modifier.weight(1f).padding(vertical = 13.dp),
                        textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                        decorationBox = { inner ->
                            Box {
                                if (draft.isEmpty()) Text("Write a reply…", color = Soft, fontSize = 14.sp)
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
                        Icon(Icons.Rounded.Send, contentDescription = "Save reply locally", tint = Mint)
                    }
                }
            }
        }
    }
}
