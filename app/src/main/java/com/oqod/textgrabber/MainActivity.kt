package com.oqod.textgrabber

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.layout.Row
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.oqod.textgrabber.data.CopiedTextEntry
import com.oqod.textgrabber.data.CopiedTextStore
import com.oqod.textgrabber.ocr.OcrModelManager
import com.oqod.textgrabber.service.MyAccessibilityService
import com.oqod.textgrabber.ui.theme.TextGrabberTheme
import com.oqod.textgrabber.update.LatestRelease
import com.oqod.textgrabber.update.canInstallFromUnknownSources
import com.oqod.textgrabber.update.downloadAndInstallUpdate
import com.oqod.textgrabber.update.fetchLatestReleaseBlocking
import com.oqod.textgrabber.update.isNewerVersion
import com.oqod.textgrabber.update.requestInstallPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * الشاشة الرئيسية للتطبيق (Jetpack Compose).
 *
 * تعرض:
 * 1. حالة خدمة إمكانية الوصول (مفعلة / غير مفعلة)
 * 2. زر لفتح إعدادات إمكانية الوصول في النظام مباشرة
 * 3. قائمة بآخر 10 نصوص تم نسخها تلقائيا
 * 4. نافذة شرح (Dialog) تظهر عند أول فتح للتطبيق فقط، توضح للمستخدم
 *    بشفافية كاملة ماذا تفعل صلاحية إمكانية الوصول ولماذا يحتاجها التطبيق.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TextGrabberTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    TextGrabberApp()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextGrabberApp() {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("text_grabber_prefs", android.content.Context.MODE_PRIVATE)
    }

    // إظهار نافذة الشرح مرة واحدة فقط عند أول تشغيل للتطبيق
    var showExplanationDialog by remember {
        mutableStateOf(!prefs.getBoolean("explanation_shown", false))
    }

    // إعادة التحقق من حالة تفعيل الخدمة كل مرة تعود فيها الشاشة إلى المقدمة
    var isAccessibilityEnabled by remember {
        mutableStateOf(isAccessibilityServiceEnabled(context))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAccessibilityEnabled = isAccessibilityServiceEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val copiedTexts = CopiedTextStore.items

    // التحقق من وجود إصدار أحدث على GitHub مرة واحدة عند فتح التطبيق.
    var availableUpdate by remember { mutableStateOf<LatestRelease?>(null) }
    LaunchedEffect(Unit) {
        val release = withContext(Dispatchers.IO) { fetchLatestReleaseBlocking() }
        if (release != null && isNewerVersion(release.versionName, BuildConfig.VERSION_NAME)) {
            availableUpdate = release
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(id = R.string.app_name)) })
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                // الصفحة كلها تُمرَّر: بطاقاتها وسجل النصوص قد يتجاوزان الشاشة.
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            StatusCard(isEnabled = isAccessibilityEnabled)

            KeepAliveCard()

            if (isAccessibilityEnabled) {
                FloatingButtonToggleCard()
            }

            OcrModelCard()

            Button(
                onClick = {
                    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    context.startActivity(intent)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = stringResource(id = R.string.open_accessibility_settings))
            }

            Text(
                text = stringResource(id = R.string.recent_texts_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            if (copiedTexts.isEmpty()) {
                Text(
                    text = stringResource(id = R.string.no_texts_yet),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    copiedTexts.forEach { entry ->
                        CopiedTextItem(entry = entry)
                    }
                }
            }
        }
    }

    if (showExplanationDialog) {
        AccessibilityExplanationDialog(
            onDismiss = {
                showExplanationDialog = false
                prefs.edit().putBoolean("explanation_shown", true).apply()
            }
        )
    }

    availableUpdate?.let { release ->
        UpdateAvailableDialog(
            release = release,
            onConfirm = {
                availableUpdate = null
                if (canInstallFromUnknownSources(context)) {
                    downloadAndInstallUpdate(context, release.apkDownloadUrl)
                    Toast.makeText(
                        context,
                        context.getString(R.string.update_downloading_toast),
                        Toast.LENGTH_LONG
                    ).show()
                } else {
                    Toast.makeText(
                        context,
                        context.getString(R.string.update_permission_needed_toast),
                        Toast.LENGTH_LONG
                    ).show()
                    requestInstallPermission(context)
                }
            },
            onDismiss = { availableUpdate = null }
        )
    }
}

@Composable
private fun StatusCard(isEnabled: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isEnabled) Color(0xFFE3F5E9) else Color(0xFFFCE8E6)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box {
                Icon(
                    imageVector = if (isEnabled) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                    contentDescription = null,
                    tint = if (isEnabled) Color(0xFF1E8E3E) else Color(0xFFD93025)
                )
            }
            Text(
                text = stringResource(
                    id = if (isEnabled) R.string.service_enabled else R.string.service_disabled
                ),
                fontWeight = FontWeight.Bold,
                color = if (isEnabled) Color(0xFF1E8E3E) else Color(0xFFD93025)
            )
            Text(
                text = stringResource(
                    id = if (isEnabled) R.string.service_enabled_desc else R.string.service_disabled_desc
                ),
                style = MaterialTheme.typography.bodySmall
            )
            if (!isEnabled) {
                val context = LocalContext.current
                val reason = remember { stopReasonRes(context) }
                if (reason != null) {
                    Text(
                        text = stringResource(id = reason),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * سبب توقف الخدمة كما سجّلته هي: إن كان آخر فصل منظَّم بعد آخر اتصال فقد
 * أُطفئت من الإعدادات أو أطفأها النظام، وإن اتصلت ولم تسجّل فصلا فقد قُتل
 * التطبيق نفسه. ولا شيء إن لم تتصل قط.
 */
private fun stopReasonRes(context: Context): Int? {
    val connectedAt = MyAccessibilityService.lastConnectedAt(context)
    if (connectedAt == 0L) return null
    val unboundAt = MyAccessibilityService.lastUnboundAt(context)
    return if (unboundAt >= connectedAt) R.string.stop_reason_turned_off else R.string.stop_reason_killed
}

private fun isXiaomiFamily(): Boolean {
    val maker = Build.MANUFACTURER.lowercase()
    return maker == "xiaomi" || maker == "redmi" || maker == "poco"
}

/** يفتح صفحة "التشغيل التلقائي" في أجهزة شاومي، وإلا صفحة معلومات التطبيق. */
private fun openKeepAliveSettings(context: Context) {
    val candidates = buildList {
        if (isXiaomiFamily()) {
            add(
                Intent().setComponent(
                    ComponentName(
                        "com.miui.securitycenter",
                        "com.miui.permcenter.autostart.AutoStartManagementActivity"
                    )
                )
            )
        }
        add(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", context.packageName, null))
        )
    }
    for (intent in candidates) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) return
    }
}

/**
 * إرشاد لإبقاء الخدمة تعمل: بعض الأجهزة (شاومي خاصة) توقف التطبيق في الخلفية
 * فتنطفئ خدمة إمكانية الوصول ويُطلب تفعيلها من جديد.
 */
@Composable
private fun KeepAliveCard() {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(id = R.string.keep_alive_title),
                fontWeight = FontWeight.Bold
            )
            Text(
                text = stringResource(
                    id = if (isXiaomiFamily()) R.string.keep_alive_desc_xiaomi else R.string.keep_alive_desc
                ),
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(
                onClick = { openKeepAliveSettings(context) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(
                        id = if (isXiaomiFamily()) R.string.keep_alive_open_autostart else R.string.keep_alive_open_app_info
                    )
                )
            }
        }
    }
}

@Composable
private fun FloatingButtonToggleCard() {
    val context = LocalContext.current
    var isFloatingButtonEnabled by remember {
        mutableStateOf(MyAccessibilityService.isFloatingButtonEnabled(context))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isFloatingButtonEnabled = MyAccessibilityService.isFloatingButtonEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(id = R.string.floating_button_toggle_title),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(id = R.string.floating_button_toggle_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = isFloatingButtonEnabled,
                onCheckedChange = { checked ->
                    isFloatingButtonEnabled = checked
                    MyAccessibilityService.setFloatingButtonEnabled(context, checked)
                }
            )
        }
    }
}

/**
 * بطاقة نموذج العربية الدقيق للتعرّف الضوئي: تنزيله مرة واحدة عند الحاجة
 * بدل تضمينه في APK لكل المستخدمين (انظر [OcrModelManager]).
 */
@Composable
private fun OcrModelCard() {
    val context = LocalContext.current
    val state by OcrModelManager.state.collectAsState()

    LaunchedEffect(Unit) { OcrModelManager.refresh(context) }

    val sizeLabel = String.format(
        Locale.US,
        "%.1f",
        OcrModelManager.BEST_ARABIC_SIZE_BYTES / 1_000_000f
    )

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(id = R.string.ocr_model_title),
                fontWeight = FontWeight.Bold
            )

            when (val current = state) {
                OcrModelManager.State.NotInstalled -> {
                    Text(
                        text = stringResource(id = R.string.ocr_model_not_installed_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { OcrModelManager.startDownload(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = stringResource(id = R.string.ocr_model_download, sizeLabel))
                    }
                }

                is OcrModelManager.State.Downloading -> {
                    Text(
                        text = stringResource(
                            id = R.string.ocr_model_downloading,
                            (current.progress * 100).toInt()
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    LinearProgressIndicator(
                        progress = { current.progress },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OcrModelManager.State.Installed -> {
                    Text(
                        text = stringResource(id = R.string.ocr_model_installed_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { OcrModelManager.delete(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = stringResource(id = R.string.ocr_model_delete, sizeLabel))
                    }
                }

                is OcrModelManager.State.Failed -> {
                    Text(
                        text = stringResource(
                            id = when (current.reason) {
                                OcrModelManager.Reason.NETWORK -> R.string.ocr_model_failed_network
                                OcrModelManager.Reason.VERIFICATION -> R.string.ocr_model_failed_verification
                                OcrModelManager.Reason.STORAGE -> R.string.ocr_model_failed_storage
                            }
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    Button(
                        onClick = { OcrModelManager.startDownload(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(text = stringResource(id = R.string.ocr_model_retry))
                    }
                }
            }
        }
    }
}

@Composable
private fun CopiedTextItem(entry: CopiedTextEntry) {
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = entry.text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3
            )
            Text(
                text = timeFormatter.format(Date(entry.timestampMillis)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AccessibilityExplanationDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(id = R.string.explanation_title)) },
        text = { Text(stringResource(id = R.string.explanation_body)) },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(id = R.string.explanation_understood))
            }
        }
    )
}

@Composable
private fun UpdateAvailableDialog(
    release: LatestRelease,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(id = R.string.update_available_title)) },
        text = {
            Text(
                stringResource(
                    id = R.string.update_available_message,
                    release.versionName,
                    release.releaseNotes.ifBlank { "-" }
                )
            )
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(id = R.string.update_now))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(id = R.string.update_later))
            }
        }
    )
}

/**
 * يتحقق من كون خدمة إمكانية الوصول الخاصة بنا مفعلة فعليا من إعدادات النظام.
 * هذه هي الطريقة الرسمية الموصى بها من أندرويد للتحقق (بدلا من الاعتماد فقط
 * على متغير داخلي في الخدمة، الذي قد لا يعكس الحالة الحقيقية دائما).
 */
private fun isAccessibilityServiceEnabled(context: android.content.Context): Boolean {
    val expectedComponentName = context.packageName + "/" + MyAccessibilityService::class.java.name

    val enabledServicesSetting = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false

    val colonChar = ':'
    val colonSplitter = TextUtils.SimpleStringSplitter(colonChar)
    colonSplitter.setString(enabledServicesSetting)
    while (colonSplitter.hasNext()) {
        val componentName = colonSplitter.next()
        if (componentName.equals(expectedComponentName, ignoreCase = true)) {
            return true
        }
    }
    return false
}
