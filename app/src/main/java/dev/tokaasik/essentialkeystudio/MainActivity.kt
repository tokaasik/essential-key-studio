package dev.tokaasik.essentialkeystudio

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF0A0B0C)
private val Panel = Color(0xFF17191B)
private val PanelRaised = Color(0xFF222222)
private val Red = Color(0xFFE63232)
private val SoftText = Color(0xFFA0A0A0)

class MainActivity : ComponentActivity() {
    private val serviceEnabled = mutableStateOf(false)
    private val learning = mutableStateOf(false)
    private val policyAccess = mutableStateOf(false)
    private val keyLearnedReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            learning.value = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        serviceEnabled.value = isServiceEnabled(this)
        learning.value = RemapPrefs.isLearning(this)
        policyAccess.value = hasPolicyAccess(this)
        ContextCompat.registerReceiver(
            this,
            keyLearnedReceiver,
            IntentFilter(EssentialKeyService.ACTION_KEY_LEARNED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        setContent {
            EssentialKeyStudio(
                serviceEnabled = serviceEnabled.value,
                learning = learning.value,
                policyAccess = policyAccess.value,
                onLearn = {
                    RemapPrefs.setLearning(this, true)
                    learning.value = true
                },
                onEnable = { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                onRequestPolicyAccess = {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        serviceEnabled.value = isServiceEnabled(this)
        learning.value = RemapPrefs.isLearning(this)
        policyAccess.value = hasPolicyAccess(this)
    }

    override fun onDestroy() {
        unregisterReceiver(keyLearnedReceiver)
        super.onDestroy()
    }
}

@Composable
private fun EssentialKeyStudio(
    serviceEnabled: Boolean,
    learning: Boolean,
    policyAccess: Boolean,
    onLearn: () -> Unit,
    onEnable: () -> Unit,
    onRequestPolicyAccess: () -> Unit
) {
    val context = LocalContext.current
    val actions = remember {
        mutableStateMapOf<PressGesture, String>().apply {
            PressGesture.entries.forEach { put(it, RemapPrefs.action(context, it)) }
        }
    }
    var pickerFor by remember { mutableStateOf<PressGesture?>(null) }
    val appChoices = remember { launcherApps(context) }
    var pendingTorchGesture by remember { mutableStateOf<PressGesture?>(null) }
    val saveAction: (PressGesture, String) -> Unit = { gesture, action ->
        RemapPrefs.setAction(context, gesture, action)
        actions[gesture] = action
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val gesture = pendingTorchGesture
        if (granted && gesture != null) {
            saveAction(gesture, "torch")
        } else if (!granted) {
            Toast.makeText(context, "Camera permission is needed for the torch shortcut.", Toast.LENGTH_LONG).show()
        }
        pendingTorchGesture = null
    }

    MaterialTheme(colorScheme = darkColorScheme(
        background = Ink,
        surface = Panel,
        primary = Red,
        onPrimary = Ink,
        onBackground = Color.White,
        onSurface = Color.White
    )) {
        Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Header()
                HeroCard()
                ServiceCard(
                    enabled = serviceEnabled,
                    learning = learning,
                    onEnable = onEnable,
                    onLearn = onLearn
                )
                SystemAccessCard(policyAccess, onRequestPolicyAccess)
                Text("YOUR SHORTCUTS", color = SoftText, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                PressGesture.entries.forEach { gesture ->
                    val action = actions[gesture] ?: "none"
                    val displayAction = appChoices.firstOrNull { action == "app:${it.second}" }?.first
                        ?: actionLabel(action)
                    GestureCard(gesture, displayAction, action) {
                        pickerFor = gesture
                    }
                }
                Text(
                    "On-device only. Screen-on remapping uses accessibility key events; screen content is never read. Nothing OS may keep Essential Space assigned to this key.",
                    color = SoftText,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(top = 2.dp, bottom = 18.dp)
                )
            }
        }
    }

    pickerFor?.let { gesture ->
        ActionPicker(
            gesture = gesture,
            apps = appChoices,
            onDismiss = { pickerFor = null },
            onSelect = { selected ->
                pickerFor = null
                if (
                    selected == "torch" &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
                ) {
                    pendingTorchGesture = gesture
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                } else {
                    saveAction(gesture, selected)
                    if ((selected == "dnd" || selected == "mute") && !policyAccess) {
                        onRequestPolicyAccess()
                    }
                }
            }
        )
    }
}

@Composable
private fun Header() {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f)) {
            Text("ESSENTIAL KEY", color = SoftText, fontSize = 10.sp, letterSpacing = 1.8.sp, fontFamily = FontFamily.Monospace)
            Text("STUDIO / 01", color = Color.White, fontSize = 19.sp, letterSpacing = 1.1.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Monospace)
        }
        Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(30.dp)) {
                val pitch = size.height / 8f
                val left = (size.width - pitch * 6f) / 2f
                val top = (size.height - pitch * 7f) / 2f
                for (row in 0..6) {
                    for (column in 0..4) {
                        if (column == 0 || column == 4 || row == column) {
                            drawCircle(
                                color = if (row == 0 && column == 4) Red else Color.White,
                                radius = pitch * 0.27f,
                                center = Offset(left + pitch * (column + 0.5f), top + pitch * (row + 0.5f))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard() {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(Color(0xFF262020), Panel, Panel)))
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(6.dp).background(Red, CircleShape))
                    Text("NOTHING PHONE  /  KEY MAPPER", color = SoftText, fontSize = 10.sp, letterSpacing = 0.5.sp, fontFamily = FontFamily.Monospace)
                }
                Text(
                    "ONE KEY.\nFOUR MOVES.",
                    color = Color.White,
                    fontSize = 31.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.6).sp,
                    fontFamily = FontFamily.Monospace
                )
                Text("Make the Essential Key yours.", color = SoftText, fontSize = 13.sp)
                Spacer(Modifier.height(1.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("1×", "2×", "3×", "HOLD").forEach { label ->
                        Box(
                            modifier = Modifier
                                .background(PanelRaised, RoundedCornerShape(5.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ServiceCard(enabled: Boolean, learning: Boolean, onEnable: () -> Unit, onLearn: () -> Unit) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (enabled) "READY TO REMAP" else "LET'S CONNECT YOUR KEY", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text(
                        if (enabled) "Screen-on key detection is active" else "Allow key detection in Android settings",
                        color = SoftText,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Text(if (enabled) "●" else "○", color = if (enabled) Red else SoftText, fontSize = 16.sp)
            }
            if (!enabled) {
                Button(
                    onClick = onEnable,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Ink),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Enable key access", fontWeight = FontWeight.Bold)
                }
            } else {
                Button(
                    onClick = onLearn,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (learning) PanelRaised else Color.White, contentColor = if (learning) Red else Ink),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (learning) "Press your Essential Key…" else "Find my Essential Key", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SystemAccessCard(policyAccess: Boolean, onRequestPolicyAccess: () -> Unit) {
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("SYSTEM CONTROLS", color = SoftText, fontSize = 10.sp, letterSpacing = 1.sp, fontFamily = FontFamily.Monospace)
                Text(
                    if (policyAccess) "DND + mute access ready" else "DND + mute need system access",
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            if (!policyAccess) {
                TextButton(onClick = onRequestPolicyAccess) {
                    Text("GRANT  ›", color = Red, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                }
            } else {
                Text("●", color = Red, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun GestureCard(gesture: PressGesture, displayAction: String, action: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(40.dp).background(PanelRaised, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when (gesture) {
                        PressGesture.SINGLE -> "●"
                        PressGesture.DOUBLE -> "●●"
                        PressGesture.TRIPLE -> "●●●"
                        PressGesture.HOLD -> "▬"
                    },
                    color = if (action == "none") SoftText else Red,
                    fontSize = if (gesture == PressGesture.TRIPLE) 9.sp else 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(Modifier.weight(1f).padding(start = 13.dp)) {
                Text(gesture.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(gesture.hint, color = SoftText, fontSize = 11.sp, modifier = Modifier.padding(top = 3.dp))
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(displayAction, color = if (action == "none") SoftText else Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("CHANGE  ›", color = SoftText, fontSize = 9.sp, letterSpacing = 1.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun ActionPicker(
    gesture: PressGesture,
    apps: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set ${gesture.title.lowercase()}", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                PickerRow("Do nothing", "none", onSelect)
                PickerRow("Toggle torch", "torch", onSelect)
                PickerRow("Toggle Do Not Disturb", "dnd", onSelect)
                PickerRow("Toggle ring mute", "mute", onSelect)
                PickerRow("Open camera", "camera", onSelect)
                PickerRow("Open browser", "browser", onSelect)
                if (apps.isNotEmpty()) {
                    Divider(color = Color(0xFF343638), modifier = Modifier.padding(vertical = 6.dp))
                    Text("YOUR APPS", color = SoftText, fontSize = 10.sp, letterSpacing = 1.2.sp, modifier = Modifier.padding(8.dp))
                }
                apps.forEach { (label, packageName) -> PickerRow(label, "app:$packageName", onSelect) }
                Text(
                    "Torch uses Camera access. DND and mute use Android's Do Not Disturb access.",
                    color = SoftText,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    modifier = Modifier.padding(8.dp)
                )
            }
        },
        confirmButton = {},
        containerColor = Panel,
        titleContentColor = Color.White,
        textContentColor = Color.White
    )
}

@Composable
private fun PickerRow(label: String, action: String, onSelect: (String) -> Unit) {
    TextButton(
        onClick = { onSelect(action) },
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, color = Color.White, modifier = Modifier.fillMaxWidth())
    }
}

private fun actionLabel(action: String): String = when (action) {
    "torch" -> "Torch"
    "dnd" -> "Do Not Disturb"
    "mute" -> "Ring mute"
    "camera" -> "Camera"
    "browser" -> "Browser"
    "none" -> "Not set"
    else -> action.removePrefix("app:").substringAfterLast('.')
}

private fun launcherApps(context: Context): List<Pair<String, String>> =
    context.packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
        0
    )
        .mapNotNull { info ->
            val packageName = info.activityInfo.packageName
            if (packageName == context.packageName) null
            else info.loadLabel(context.packageManager).toString() to packageName
        }
        .distinctBy { it.second }
        .sortedBy { it.first.lowercase() }

private fun isServiceEnabled(context: Context): Boolean {
    val manager = context.getSystemService(AccessibilityManager::class.java)
    return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any { it.resolveInfo.serviceInfo.packageName == context.packageName }
}

private fun hasPolicyAccess(context: Context): Boolean =
    context.getSystemService(NotificationManager::class.java).isNotificationPolicyAccessGranted
