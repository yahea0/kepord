package com.kepord.ime.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kepord.ime.KepordApplication
import com.kepord.ime.accessibility.TouchpadController
import com.kepord.ime.ai.AiConfigState
import com.kepord.ime.ai.AiKeyStatus
import com.kepord.ime.ai.AiProvider
import com.kepord.ime.ai.KepordAiEngine
import com.kepord.ime.ai.KepordAiPrefs
import com.kepord.ime.clipboard.ClipEntry
import com.kepord.ime.clipboard.ClipboardStore
import com.kepord.ime.data.KepordPreferences
import com.kepord.ime.ime.ArabicFontEngine
import com.kepord.ime.ime.ArabicFontStyle
import com.kepord.ime.ime.MechanicalSoundEngine
import com.kepord.ime.ime.MechanicalSoundProfile
import com.kepord.ime.model.Background3DStyle
import com.kepord.ime.model.KepordConfig
import com.kepord.ime.model.LetterColorMode
import com.kepord.ime.model.WavePattern
import com.kepord.ime.ui.components.LiveKeyboardEnginePreview
import com.kepord.ime.ui.theme.KepordPalette
import com.kepord.ime.ui.theme.KepordTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {

    private val requestedTabState = mutableIntStateOf(0)
    private val requestedTabTrigger = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = AndroidColor.BLACK
        window.navigationBarColor = AndroidColor.BLACK
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        requestedTabState.intValue = intent?.getIntExtra("open_tab", 0) ?: 0
        requestedTabTrigger.intValue++

        val app = applicationContext as KepordApplication

        setContent {
            KepordTheme {
                KepordMainScreen(
                    preferences = app.preferences,
                    clipboardStore = app.clipboardStore,
                    aiPrefs = app.aiPrefs,
                    aiEngine = app.aiEngine,
                    soundEngine = app.soundEngine,
                    requestedTab = requestedTabState.intValue,
                    requestedTrigger = requestedTabTrigger.intValue
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        requestedTabState.intValue = intent.getIntExtra("open_tab", 0)
        requestedTabTrigger.intValue++
    }
}

private enum class KepordTab(val title: String, val icon: ImageVector) {
    HOME_TEST("تجربة", Icons.Rounded.Keyboard),
    LETTER_RGB("أحرف", Icons.Rounded.Palette),
    THREE_D("3D", Icons.Rounded.ViewInAr),
    FONTS_SYSTEM("نظام", Icons.Rounded.Tune),
    AI_CHAT("ذكاء", Icons.Rounded.AutoAwesome),
    CLIPBOARD("حافظة", Icons.Rounded.ContentPaste)
}

@Composable
private fun KepordMainScreen(
    preferences: KepordPreferences,
    clipboardStore: ClipboardStore,
    aiPrefs: KepordAiPrefs,
    aiEngine: KepordAiEngine,
    soundEngine: MechanicalSoundEngine,
    requestedTab: Int,
    requestedTrigger: Int
) {
    val context = LocalContext.current
    val config by preferences.config.collectAsState()
    val clips by clipboardStore.entries.collectAsState()
    val aiState by aiPrefs.state.collectAsState()
    var activeTab by remember { mutableIntStateOf(requestedTab.coerceIn(0, KepordTab.entries.lastIndex)) }

    LaunchedEffect(requestedTrigger) {
        if (requestedTrigger > 0) {
            activeTab = requestedTab.coerceIn(0, KepordTab.entries.lastIndex)
        }
    }

    var isImeEnabled by remember { mutableStateOf(false) }
    var isImeSelected by remember { mutableStateOf(false) }
    var isAccEnabled by remember { mutableStateOf(false) }

    fun refreshSystemStatus() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val enabledList = imm.enabledInputMethodList
        isImeEnabled = enabledList.any { it.packageName == context.packageName }
        val defaultIme = Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        isImeSelected = defaultIme?.startsWith(context.packageName) == true
        isAccEnabled = TouchpadController.isAccessibilityEnabled(context)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboardStore.captureFromSystemClipboard(cm)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshSystemStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    LaunchedEffect(Unit) { refreshSystemStatus() }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(KepordPalette.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        containerColor = KepordPalette.PureBlack,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(KepordPalette.PureBlack)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "KEPORD PRO",
                            color = KepordPalette.PureWhite,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.8.sp
                        )
                        Text(
                            text = "كيبورد 3D • ماوس شاشة • ذكاء بمفاتيح متعددة • حافظة لا نهائية",
                            color = KepordPalette.MutedGray,
                            fontSize = 11.sp
                        )
                    }
                    Surface(
                        color = KepordPalette.SurfaceElevated,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, if (isImeSelected) KepordPalette.PureWhite else KepordPalette.BorderStrong)
                    ) {
                        Text(
                            text = if (isImeSelected) "مفعّل ونشط" else if (isImeEnabled) "بانتظار الاختيار" else "غير مفعّل",
                            color = KepordPalette.PureWhite,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = KepordPalette.BorderHairline, thickness = 1.dp)
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = KepordPalette.SurfaceCard,
                tonalElevation = 0.dp
            ) {
                KepordTab.entries.forEachIndexed { idx, tab ->
                    val selected = activeTab == idx
                    NavigationBarItem(
                        selected = selected,
                        onClick = { activeTab = idx },
                        icon = { Icon(tab.icon, contentDescription = tab.title, modifier = Modifier.size(21.dp)) },
                        label = {
                            Text(
                                text = tab.title,
                                fontSize = 9.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = KepordPalette.PureBlack,
                            selectedTextColor = KepordPalette.PureWhite,
                            indicatorColor = KepordPalette.PureWhite,
                            unselectedIconColor = KepordPalette.MutedGray,
                            unselectedTextColor = KepordPalette.MutedGray
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(KepordPalette.PureBlack)
        ) {
            when (KepordTab.entries[activeTab]) {
                KepordTab.HOME_TEST -> HomeAndLiveTestTab(
                    config = config,
                    clipsCount = clips.size,
                    isImeEnabled = isImeEnabled,
                    isImeSelected = isImeSelected,
                    isAccEnabled = isAccEnabled,
                    onOpenImeSettings = {
                        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                    },
                    onShowImePicker = {
                        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                        imm.showInputMethodPicker()
                    },
                    onOpenAccessibilitySettings = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onGoToFonts = { activeTab = KepordTab.FONTS_SYSTEM.ordinal },
                    onCopyToClipboard = { txt ->
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("kepord_test", txt))
                        clipboardStore.saveTextAsync(txt)
                        Toast.makeText(context, "تم النسخ إلى الحافظة الدائمة بنجاح", Toast.LENGTH_SHORT).show()
                    }
                )

                KepordTab.LETTER_RGB -> LetterLightingTab(
                    config = config,
                    onUpdate = { preferences.update(it) }
                )

                KepordTab.THREE_D -> ThreeDBackgroundTab(
                    config = config,
                    onUpdate = { preferences.update(it) }
                )

                KepordTab.FONTS_SYSTEM -> FontsAndSystemTab(
                    config = config,
                    isAccEnabled = isAccEnabled,
                    soundEngine = soundEngine,
                    onUpdate = { preferences.update(it) },
                    onOpenAccessibilitySettings = {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    },
                    onTestTouchpad = {
                        if (!TouchpadController.requestOpenTouchpad(context)) {
                            Toast.makeText(context, "يرجى تفعيل خدمة الماوس في إمكانية الوصول أولاً", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onResetDefaults = {
                        preferences.resetDefaults()
                        Toast.makeText(context, "تمت استعادة الإعدادات الافتراضية", Toast.LENGTH_SHORT).show()
                    }
                )

                KepordTab.AI_CHAT -> AiConfigurationTab(
                    aiState = aiState,
                    aiPrefs = aiPrefs,
                    aiEngine = aiEngine
                )

                KepordTab.CLIPBOARD -> ClipboardVaultTab(
                    config = config,
                    clips = clips,
                    clipboardStore = clipboardStore,
                    onUpdateConfig = { transform ->
                        preferences.update(transform)
                        clipboardStore.enforceLimitAsync()
                    }
                )
            }
        }
    }
}

@Composable
private fun HomeAndLiveTestTab(
    config: KepordConfig,
    clipsCount: Int,
    isImeEnabled: Boolean,
    isImeSelected: Boolean,
    isAccEnabled: Boolean,
    onOpenImeSettings: () -> Unit,
    onShowImePicker: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onGoToFonts: () -> Unit,
    onCopyToClipboard: (String) -> Unit
) {
    var testText by remember { mutableStateOf("") }
    var previewArabic by remember { mutableStateOf(config.defaultLanguageArabic) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        LuxuryCard(title = "حالة التفعيل (Android 13)") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (isImeSelected) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                    contentDescription = null,
                    tint = KepordPalette.PureWhite
                )
                Text(
                    text = when {
                        isImeSelected -> "كيبورد Kepord نشط الآن. جميع التعديلات تظهر فوراً في مربع التجربة."
                        isImeEnabled -> "التطبيق مفعّل بالنظام، اضغط (اختيار Kepord) لتنشيطه."
                        else -> "1: فعّل Kepord من إعدادات النظام، ثم 2: اختره كلوحة مفاتيح نشطة."
                    },
                    color = KepordPalette.SoftWhite,
                    fontSize = 12.sp
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenImeSettings,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, KepordPalette.PureWhite),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = KepordPalette.PureWhite)
                ) {
                    Text("1. تفعيل بالنظام", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onShowImePicker,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KepordPalette.PureWhite,
                        contentColor = KepordPalette.PureBlack
                    )
                ) {
                    Text("2. اختيار Kepord", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
            OutlinedButton(
                onClick = onOpenAccessibilitySettings,
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, if (isAccEnabled) KepordPalette.PureWhite else KepordPalette.BorderStrong),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = KepordPalette.PureWhite)
            ) {
                Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isAccEnabled) "خدمة الماوس الشامل على الشاشة مفعلة ✓" else "تفعيل لوحة اللمس ومؤشر الماوس (Accessibility)",
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        LuxuryCard(title = "استوديو التجربة المباشرة (Live Test Box)") {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onGoToFonts),
                shape = RoundedCornerShape(10.dp),
                color = KepordPalette.SurfaceElevated,
                border = BorderStroke(1.dp, KepordPalette.BorderStrong)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("الخط العربي النشط للكتابة:", color = KepordPalette.MutedGray, fontSize = 10.5.sp)
                        Text(config.arabicFontStyle.titleAr, color = KepordPalette.PureWhite, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("تغيير الخط ›", color = KepordPalette.PureWhite, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }

            OutlinedTextField(
                value = testText,
                onValueChange = { testText = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 260.dp),
                placeholder = {
                    Text(
                        "اضغط هنا لتجربة الكيبورد والضغط المطوّل والماوس والذكاء الاصطناعي والخطوط...",
                        color = KepordPalette.MutedGray
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = KepordPalette.PureWhite,
                    unfocusedBorderColor = KepordPalette.BorderStrong,
                    focusedTextColor = KepordPalette.PureWhite,
                    unfocusedTextColor = KepordPalette.PureWhite,
                    cursorColor = KepordPalette.PureWhite,
                    focusedContainerColor = KepordPalette.PureBlack,
                    unfocusedContainerColor = KepordPalette.PureBlack
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val lines = if (testText.isEmpty()) 0 else testText.count { it == '\n' } + 1
                Text(
                    text = "الأحرف: ${testText.length}  |  الأسطر: $lines",
                    color = KepordPalette.MutedGray,
                    fontSize = 11.5.sp
                )
                if (testText.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { testText = "" },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        border = BorderStroke(1.dp, KepordPalette.BorderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = KepordPalette.PureWhite)
                    ) {
                        Text("مسح حقل التجربة", fontSize = 11.sp)
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val sample = "مرحباً بك في كيبورد Kepord Pro 3D!\nنص جاهز لاختبار تحديد الماوس أو الترجمة الفورية بالذكاء الاصطناعي."
                        onCopyToClipboard(sample)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, KepordPalette.BorderStrong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = KepordPalette.PureWhite)
                ) {
                    Text("نسخ نص تجريبي للحافظة", fontSize = 11.5.sp)
                }

                OutlinedButton(
                    onClick = {
                        val sb = StringBuilder(95000)
                        for (i in 1..2000) {
                            sb.append("Line ").append(i).append(": val keycap_").append(i)
                                .append(" = Kepord3DEngine.render(depth = 4, glow = true)\n")
                        }
                        onCopyToClipboard(sb.toString())
                    },
                    modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(1.dp, KepordPalette.PureWhite),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = KepordPalette.PureWhite)
                ) {
                    Text("نسخ 2000 سطر برمجي لاختبار الحافظة", fontSize = 11.5.sp)
                }
            }
        }

        LuxuryCard(title = "معاينة حية لمحرك الرسم 3D الآن") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${config.letterColorMode.titleAr} • ${config.background3DStyle.titleAr}",
                    color = KepordPalette.MutedGray,
                    fontSize = 11.5.sp
                )
                OutlinedButton(
                    onClick = { previewArabic = !previewArabic },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    border = BorderStroke(1.dp, KepordPalette.BorderStrong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = KepordPalette.PureWhite)
                ) {
                    Text(if (previewArabic) "معاينة: عربي" else "معاينة: EN", fontSize = 11.sp)
                }
            }
            LiveKeyboardEnginePreview(config = config, arabicPreview = previewArabic)
            Text(
                text = "عناصر الحافظة المحفوظة الآن: $clipsCount عنصر",
                color = KepordPalette.MutedGray,
                fontSize = 11.5.sp
            )
        }
    }
}

@Composable
private fun LetterLightingTab(
    config: KepordConfig,
    onUpdate: ((KepordConfig) -> KepordConfig) -> Unit
) {
    var editingStopIndex by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        LiveKeyboardEnginePreview(config = config, arabicPreview = config.defaultLanguageArabic)

        LuxuryCard(title = "نمط إضاءة الأحرف نفسها (وليس محيطها)") {
            LetterColorMode.entries.forEach { mode ->
                val selected = config.letterColorMode == mode
                SelectableRow(
                    title = mode.titleAr,
                    subtitle = mode.descAr,
                    selected = selected,
                    onClick = { onUpdate { it.copy(letterColorMode = mode) } }
                )
            }
        }

        if (config.letterColorMode == LetterColorMode.STATIC ||
            config.letterColorMode == LetterColorMode.CUSTOM_GRADIENT_WAVE
        ) {
            LuxuryCard(
                title = if (config.letterColorMode == LetterColorMode.STATIC)
                    "اختيار لون الحرف الثابت"
                else
                    "تخصيص ألوان التدرج الثلاثي"
            ) {
                if (config.letterColorMode == LetterColorMode.CUSTOM_GRADIENT_WAVE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val stops = listOf(
                            1 to config.gradientColor1,
                            2 to config.gradientColor2,
                            3 to config.gradientColor3
                        )
                        stops.forEach { (idx, col) ->
                            val isEditing = (editingStopIndex == idx) || (editingStopIndex == 0 && idx == 1)
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { editingStopIndex = idx },
                                shape = RoundedCornerShape(10.dp),
                                color = KepordPalette.SurfaceElevated,
                                border = BorderStroke(
                                    if (isEditing) 2.dp else 1.dp,
                                    if (isEditing) KepordPalette.PureWhite else KepordPalette.BorderHairline
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(Color(col))
                                            .border(1.dp, Color.White, CircleShape)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("لون $idx", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                val targetColor = when {
                    config.letterColorMode == LetterColorMode.STATIC -> config.staticLetterColor
                    editingStopIndex == 2 -> config.gradientColor2
                    editingStopIndex == 3 -> config.gradientColor3
                    else -> config.gradientColor1
                }

                val updateTargetColor: (Int) -> Unit = { newCol ->
                    onUpdate { c ->
                        when {
                            c.letterColorMode == LetterColorMode.STATIC -> c.copy(staticLetterColor = newCol)
                            editingStopIndex == 2 -> c.copy(gradientColor2 = newCol)
                            editingStopIndex == 3 -> c.copy(gradientColor3 = newCol)
                            else -> c.copy(gradientColor1 = newCol)
                        }
                    }
                }

                ColorPickerControls(selectedColor = targetColor, onColorChange = updateTargetColor)
            }
        }

        if (config.letterColorMode != LetterColorMode.STATIC) {
            LuxuryCard(title = "شكل التموج وسرعته") {
                WavePattern.entries.forEach { wp ->
                    SelectableRow(
                        title = wp.titleAr,
                        subtitle = null,
                        selected = config.wavePattern == wp,
                        onClick = { onUpdate { it.copy(wavePattern = wp) } }
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))
                LuxurySlider(
                    label = "سرعة التموج",
                    valueText = String.format("%.1fx", config.waveSpeed),
                    value = config.waveSpeed,
                    range = 0.1f..4.0f,
                    onValueChange = { v -> onUpdate { it.copy(waveSpeed = v) } }
                )
            }
        }

        LuxuryCard(title = "توهج الحرف وتفاعل اللمس") {
            LuxurySlider(
                label = "قوة توهج إضاءة الحرف",
                valueText = "${(config.letterGlow * 100).roundToInt()}%",
                value = config.letterGlow,
                range = 0f..1f,
                onValueChange = { v -> onUpdate { it.copy(letterGlow = v) } }
            )
            LuxurySwitchRow(
                title = "موجة تفاعلية عند لمس أي حرف",
                subtitle = "نبضة ضوئية تنتشر على الأحرف المجاورة فور الضغط",
                checked = config.reactiveTouchRipple,
                onCheckedChange = { b -> onUpdate { it.copy(reactiveTouchRipple = b) } }
            )
        }
    }
}

@Composable
private fun ColorPickerControls(
    selectedColor: Int,
    onColorChange: (Int) -> Unit
) {
    val presets = listOf(
        0xFFFFFFFF.toInt(),
        0xFF00F0FF.toInt(),
        0xFF00E676.toInt(),
        0xFFFFEA00.toInt(),
        0xFFFF5252.toInt(),
        0xFFFF007F.toInt(),
        0xFFAA00FF.toInt(),
        0xFF448AFF.toInt()
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        presets.forEach { preset ->
            val active = preset == selectedColor
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Color(preset))
                    .border(
                        width = if (active) 3.dp else 1.dp,
                        color = if (active) Color.White else Color.Gray,
                        shape = CircleShape
                    )
                    .clickable { onColorChange(preset) }
            )
        }
    }

    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(selectedColor, hsv)

    LuxurySlider(
        label = "درجة اللون (Hue)",
        valueText = "${hsv[0].roundToInt()}°",
        value = hsv[0],
        range = 0f..360f,
        onValueChange = { h ->
            hsv[0] = h
            onColorChange(AndroidColor.HSVToColor(hsv))
        }
    )
    LuxurySlider(
        label = "تشبع اللون (Saturation)",
        valueText = "${(hsv[1] * 100).roundToInt()}%",
        value = hsv[1],
        range = 0f..1f,
        onValueChange = { s ->
            hsv[1] = s
            onColorChange(AndroidColor.HSVToColor(hsv))
        }
    )
    LuxurySlider(
        label = "سطوع اللون (Brightness)",
        valueText = "${(hsv[2] * 100).roundToInt()}%",
        value = hsv[2],
        range = 0.25f..1f,
        onValueChange = { v ->
            hsv[2] = v
            onColorChange(AndroidColor.HSVToColor(hsv))
        }
    )
}

@Composable
private fun ThreeDBackgroundTab(
    config: KepordConfig,
    onUpdate: ((KepordConfig) -> KepordConfig) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        LiveKeyboardEnginePreview(config = config, arabicPreview = config.defaultLanguageArabic)

        LuxuryCard(title = "خلفية الكيبورد ثلاثية الأبعاد (أسود وأبيض)") {
            Background3DStyle.entries.forEach { style ->
                SelectableRow(
                    title = style.titleAr,
                    subtitle = style.descAr,
                    selected = config.background3DStyle == style,
                    onClick = { onUpdate { it.copy(background3DStyle = style) } }
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            LuxurySlider(
                label = "وضوح وقوة خطوط الخلفية 3D",
                valueText = "${(config.bg3DIntensity * 100).roundToInt()}%",
                value = config.bg3DIntensity,
                range = 0.15f..1.0f,
                onValueChange = { v -> onUpdate { it.copy(bg3DIntensity = v) } }
            )
        }

        LuxuryCard(title = "عزل الأزرار وبروز الأحرف 3D") {
            LuxurySlider(
                label = "درجة عتامة غطاء الزر (لحماية وضوح الأحرف فوق الخلفية 3D)",
                valueText = "${(config.keycapOpacity * 100).roundToInt()}%",
                value = config.keycapOpacity,
                range = 0.72f..1.0f,
                onValueChange = { v -> onUpdate { it.copy(keycapOpacity = v) } }
            )
            LuxurySlider(
                label = "بروز الأحرف ثلاثي الأبعاد (3D Letter Extrusion)",
                valueText = "مستوى ${config.letter3DDepth}",
                value = config.letter3DDepth.toFloat(),
                range = 0f..6f,
                steps = 5,
                onValueChange = { v -> onUpdate { it.copy(letter3DDepth = v.roundToInt()) } }
            )
            LuxurySlider(
                label = "عمق وارتفاع الزر 3D (Keycap Bevel)",
                valueText = "${config.keyBevelDepth} dp",
                value = config.keyBevelDepth.toFloat(),
                range = 0f..5f,
                steps = 4,
                onValueChange = { v -> onUpdate { it.copy(keyBevelDepth = v.roundToInt()) } }
            )
            LuxurySlider(
                label = "استدارة زوايا الأزرار",
                valueText = "${config.keyCornerRadiusDp.roundToInt()} dp",
                value = config.keyCornerRadiusDp,
                range = 3f..16f,
                onValueChange = { v -> onUpdate { it.copy(keyCornerRadiusDp = v) } }
            )
            LuxurySwitchRow(
                title = "إظهار حدود الأزرار الدقيقة",
                subtitle = "يزيد فصل كل مفتاح بوضوح عن الخلفية ثلاثية الأبعاد",
                checked = config.showKeyBorders,
                onCheckedChange = { b -> onUpdate { it.copy(showKeyBorders = b) } }
            )
            LuxurySwitchRow(
                title = "إظهار التلميحات الثانوية على الزر",
                subtitle = "عرض الحركات أو الأرقام الصغيرة أعلى يمين الزر",
                checked = config.showSecondaryHints,
                onCheckedChange = { b -> onUpdate { it.copy(showSecondaryHints = b) } }
            )
        }
    }
}

@Composable
private fun FontsAndSystemTab(
    config: KepordConfig,
    isAccEnabled: Boolean,
    soundEngine: MechanicalSoundEngine,
    onUpdate: ((KepordConfig) -> KepordConfig) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onTestTouchpad: () -> Unit,
    onResetDefaults: () -> Unit
) {
    val samplePhrase = "القرآن الكريم — مرحبا بكم في كيبورد Kepord"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        LuxuryCard(title = "الخطوط العربية الاحترافية (10 خطوط حقيقية)") {
            Text(
                text = "بما فيها الخط العثماني وخط الرقعة وخط اليد؛ يبقى الخط فعالاً في جميع التطبيقات حتى تغيره هنا:",
                color = KepordPalette.MutedGray,
                fontSize = 11.5.sp
            )

            ArabicFontStyle.entries.forEach { font ->
                val selected = config.arabicFontStyle == font
                val preview = remember(font) { ArabicFontEngine.transformFullText(samplePhrase, font) }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdate { it.copy(arabicFontStyle = font) } },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) KepordPalette.SurfaceElevated else KepordPalette.PureBlack,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) KepordPalette.PureWhite else KepordPalette.BorderHairline
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(font.titleAr, color = KepordPalette.PureWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text(font.descAr, color = KepordPalette.MutedGray, fontSize = 10.5.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = preview,
                                color = KepordPalette.SoftWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(if (selected) KepordPalette.PureWhite else Color.Transparent)
                                .border(1.5.dp, KepordPalette.PureWhite, CircleShape)
                        )
                    }
                }
            }
        }

        LuxuryCard(title = "صوت السويتشات الميكانيكية الحقيقي") {
            LuxurySwitchRow(
                title = "تفعيل الصوت الميكانيكي أثناء الكتابة",
                subtitle = "صوت سويتشات حقيقية منخفض الكمون (بدلاً من صوت النظام العادي)",
                checked = config.keySoundEnabled,
                onCheckedChange = { b -> onUpdate { it.copy(keySoundEnabled = b) } }
            )
            MechanicalSoundProfile.entries.forEach { prof ->
                SelectableRow(
                    title = prof.titleAr,
                    subtitle = prof.descAr,
                    selected = config.mechanicalSoundProfile == prof,
                    onClick = {
                        onUpdate { it.copy(mechanicalSoundProfile = prof) }
                        soundEngine.preloadProfileAsync(prof)
                        soundEngine.playKeyClick(prof, config.keySoundVolume)
                    }
                )
            }
            LuxurySlider(
                label = "مستوى صوت السويتش الميكانيكي",
                valueText = "${(config.keySoundVolume * 100).roundToInt()}%",
                value = config.keySoundVolume,
                range = 0.1f..1.0f,
                onValueChange = { v -> onUpdate { it.copy(keySoundVolume = v) } }
            )
            OutlinedButton(
                onClick = { soundEngine.playKeyClick(config.mechanicalSoundProfile, config.keySoundVolume) },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, KepordPalette.PureWhite),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = KepordPalette.PureWhite)
            ) {
                Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("اختبار صوت السويتش الميكانيكي الآن", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        LuxuryCard(title = "لوحة اللمس المحمولة ومؤشر الماوس الشامل") {
            Text(
                text = if (isAccEnabled) {
                    "خدمة الماوس مفعلة ✓. اضغط «🖱 ماوس» من أعلى الكيبورد لإظهار الماوس ولوحة اللمس."
                } else {
                    "ملاحظة لـ Realme Android 13: عند تفعيل خدمة إمكانية الوصول، إن ظهر الخيار مقيداً افتح معلومات التطبيق ← ⋮ ← السماح بالإعدادات المقيدة."
                },
                color = KepordPalette.MutedGray,
                fontSize = 11.5.sp
            )
            LuxurySlider(
                label = "سرعة وحساسية مؤشر الماوس",
                valueText = String.format("%.2fx", config.touchpadSensitivity),
                value = config.touchpadSensitivity,
                range = 0.8f..3.5f,
                onValueChange = { v -> onUpdate { it.copy(touchpadSensitivity = v) } }
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, KepordPalette.PureWhite),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = KepordPalette.PureWhite)
                ) {
                    Text("إعدادات الخدمة", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = onTestTouchpad,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                ) {
                    Text("تجربة الماوس الآن", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        LuxuryCard(title = "التخطيط واللغة والأبعاد والاهتزاز") {
            LuxurySwitchRow(
                title = "لغة البدء الافتراضية: العربية",
                subtitle = "زر الكرة الأرضية 🌐 داخل الكيبورد يبدّل اللغة فوراً في أي وقت",
                checked = config.defaultLanguageArabic,
                onCheckedChange = { b -> onUpdate { it.copy(defaultLanguageArabic = b) } }
            )
            LuxurySwitchRow(
                title = "صف الأرقام الدائم في الأعلى",
                subtitle = "صف أرقام ثابت أعلى لوحة الحروف مع بدائل بالضغط المطوّل",
                checked = config.showNumberRow,
                onCheckedChange = { b -> onUpdate { it.copy(showNumberRow = b) } }
            )
            LuxurySlider(
                label = "ارتفاع لوحة المفاتيح",
                valueText = "${(config.keyboardHeightScale * 100).roundToInt()}%",
                value = config.keyboardHeightScale,
                range = 0.80f..1.25f,
                onValueChange = { v -> onUpdate { it.copy(keyboardHeightScale = v) } }
            )
            LuxurySlider(
                label = "حجم خط الأحرف",
                valueText = "${(config.letterSizeScale * 100).roundToInt()}%",
                value = config.letterSizeScale,
                range = 0.80f..1.35f,
                onValueChange = { v -> onUpdate { it.copy(letterSizeScale = v) } }
            )
            LuxurySlider(
                label = "قوة الاهتزاز عند الضغط (Haptics)",
                valueText = if (config.hapticStrengthMs == 0) "مغلق" else "${config.hapticStrengthMs} ms",
                value = config.hapticStrengthMs.toFloat(),
                range = 0f..45f,
                onValueChange = { v -> onUpdate { it.copy(hapticStrengthMs = v.roundToInt()) } }
            )
            LuxurySwitchRow(
                title = "نافذة تكبير الحرف عند اللمس (Popup)",
                subtitle = "إظهار الحرف 3D بوضوح فوق الشريط العلوي أثناء النقر",
                checked = config.keyPopupEnabled,
                onCheckedChange = { b -> onUpdate { it.copy(keyPopupEnabled = b) } }
            )
            LuxurySwitchRow(
                title = "تحريك المؤشر بالسحب على المسافة",
                subtitle = "اسحب يميناً أو يساراً على زر المسافة لتحريك مؤشر الكتابة بدقة",
                checked = config.spacebarCursorSwipe,
                onCheckedChange = { b -> onUpdate { it.copy(spacebarCursorSwipe = b) } }
            )
            LuxurySwitchRow(
                title = "حرف كبير تلقائي في الإنجليزية (Auto-Caps)",
                subtitle = "تفعيل Shift تلقائياً في بداية الجمل الإنجليزية",
                checked = config.autoCapsEnglish,
                onCheckedChange = { b -> onUpdate { it.copy(autoCapsEnglish = b) } }
            )
            LuxurySwitchRow(
                title = "نقطة عند الضغط مرتين على المسافة",
                subtitle = "تحويل المسافتين السريعتين إلى نقطة ومسافة",
                checked = config.doubleSpacePeriod,
                onCheckedChange = { b -> onUpdate { it.copy(doubleSpacePeriod = b) } }
            )
        }

        OutlinedButton(
            onClick = onResetDefaults,
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, KepordPalette.PureWhite),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = KepordPalette.PureWhite)
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("استعادة جميع الإعدادات الافتراضية", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AiConfigurationTab(
    aiState: AiConfigState,
    aiPrefs: KepordAiPrefs,
    aiEngine: KepordAiEngine
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var bulkKeysInput by remember { mutableStateOf("") }
    var customBaseUrlInput by remember { mutableStateOf(aiState.customBaseUrl) }
    var manualModelInput by remember { mutableStateOf(aiState.selectedModel) }
    var systemPromptInput by remember { mutableStateOf(aiState.systemPrompt) }
    var testPromptInput by remember { mutableStateOf("ما هو سعر صرف الدولار مقابل اليورو والريال اليوم؟") }
    var testReplyOutput by remember { mutableStateOf("") }
    var statusBanner by remember { mutableStateOf("") }
    var isFetchingModels by remember { mutableStateOf(false) }
    var isTestingChat by remember { mutableStateOf(false) }

    LaunchedEffect(aiState.customBaseUrl) {
        if (customBaseUrlInput != aiState.customBaseUrl) {
            customBaseUrlInput = aiState.customBaseUrl
        }
    }
    LaunchedEffect(aiState.selectedModel) {
        if (manualModelInput.trim() != aiState.selectedModel) {
            manualModelInput = aiState.selectedModel
        }
    }
    LaunchedEffect(aiState.systemPrompt) {
        if (systemPromptInput != aiState.systemPrompt) {
            systemPromptInput = aiState.systemPrompt
        }
    }

    val providerKeys = aiState.keys.filter { it.provider == aiState.provider }

    fun commitPendingKeysIfAny(): Boolean {
        if (bulkKeysInput.isBlank()) return false
        val res = aiPrefs.addKeysBulk(aiState.provider, bulkKeysInput)
        bulkKeysInput = ""
        val msg = when {
            res.addedCount > 0 && res.skippedLimitCount > 0 ->
                "تمت إضافة ${res.addedCount} مفتاح (وصلت للحد الأقصى ${KepordAiPrefs.MAX_KEYS_PER_PROVIDER})"
            res.addedCount > 0 ->
                "تمت إضافة ${res.addedCount} مفتاح (الإجمالي: ${res.totalCount}/${KepordAiPrefs.MAX_KEYS_PER_PROVIDER})"
            res.skippedLimitCount > 0 ->
                "تم بلوغ الحد الأقصى (${KepordAiPrefs.MAX_KEYS_PER_PROVIDER} مفتاح)"
            else ->
                "لم يتم العثور على مفاتيح جديدة صالحة"
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        return res.addedCount > 0
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        LuxuryCard(title = "مزود الذكاء الاصطناعي وبحث الإنترنت المباشر") {
            AiProvider.entries.forEach { prov ->
                SelectableRow(
                    title = prov.titleAr,
                    subtitle = prov.defaultBaseUrl,
                    selected = aiState.provider == prov,
                    onClick = {
                        aiPrefs.update { cur ->
                            cur.copy(
                                provider = prov,
                                selectedModel = aiPrefs.loadSelectedModelForProvider(prov),
                                fetchedModels = aiPrefs.loadModelsForProvider(prov)
                            )
                        }
                    }
                )
            }

            if (aiState.provider == AiProvider.CUSTOM_OPENAI) {
                OutlinedTextField(
                    value = customBaseUrlInput,
                    onValueChange = {
                        customBaseUrlInput = it
                        aiPrefs.update { cur -> cur.copy(customBaseUrl = it) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("رابط Base URL (متوافق مع OpenAI)", color = KepordPalette.MutedGray) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = KepordPalette.BorderStrong,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    )
                )
            }

            LuxurySwitchRow(
                title = "تفعيل بحث الإنترنت المباشر (Live Web Search)",
                subtitle = "يجيب عن أسعار الصرف والأخبار والأسئلة الحديثة مباشرة من الويب",
                checked = aiState.webSearchEnabled,
                onCheckedChange = { b -> aiPrefs.update { it.copy(webSearchEnabled = b) } }
            )
        }

        LuxuryCard(title = "مفاتيح API والتبديل الذكي (${providerKeys.size} / ${KepordAiPrefs.MAX_KEYS_PER_PROVIDER})") {
            Text(
                text = "يدعم حتى 100 مفتاح لكل مزود (سطر أو فاصلة أو مسافة بين كل مفتاح). يتم تنقية المفاتيح تلقائياً والتبديل عند نفاد الحصة دون توقف:",
                color = KepordPalette.MutedGray,
                fontSize = 11.5.sp
            )

            OutlinedTextField(
                value = bulkKeysInput,
                onValueChange = { bulkKeysInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 86.dp, max = 160.dp),
                placeholder = {
                    Text("الصق مفتاحاً أو حتى 100 مفتاح هنا (سطر لكل مفتاح)...", color = KepordPalette.MutedGray, fontSize = 12.sp)
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = KepordPalette.BorderStrong,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color.Black,
                    unfocusedContainerColor = Color.Black
                )
            )

            Button(
                onClick = { commitPendingKeysIfAny() },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text("إضافة المفاتيح إلى القائمة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        aiPrefs.resetKeyStatuses(aiState.provider)
                        Toast.makeText(context, "تم تصفير وإعادة تنشيط كل مفاتيح المزود", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, KepordPalette.BorderStrong),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                ) {
                    Text("إعادة تنشيط الكل", fontSize = 11.sp)
                }

                if (providerKeys.isNotEmpty()) {
                    OutlinedButton(
                        onClick = {
                            aiPrefs.clearProviderKeys(aiState.provider)
                            Toast.makeText(context, "تم حذف جميع مفاتيح هذا المزود", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f),
                        border = BorderStroke(1.dp, KepordPalette.BorderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        Text("حذف كل المفاتيح", fontSize = 11.sp)
                    }
                }
            }

            if (providerKeys.isEmpty()) {
                Text(
                    text = "لا توجد مفاتيح مضافة بعد لهذا المزود.",
                    color = KepordPalette.MutedGray,
                    fontSize = 12.sp
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(providerKeys, key = { it.id }) { k ->
                        val now = System.currentTimeMillis()
                        val statusLabel = if (k.status == AiKeyStatus.COOLDOWN && k.cooldownUntilMs > now) {
                            val sec = ((k.cooldownUntilMs - now) / 1000L).coerceAtLeast(1L)
                            "استراحة مؤقتة (${sec}s)"
                        } else if (k.status == AiKeyStatus.COOLDOWN) {
                            AiKeyStatus.ACTIVE.titleAr
                        } else {
                            k.status.titleAr
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = KepordPalette.PureBlack,
                            border = BorderStroke(1.dp, if (k.status == AiKeyStatus.ACTIVE) KepordPalette.BorderStrong else Color.White)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${k.label}  •  ${KepordAiPrefs.maskKey(k.apiKey)}",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (k.lastError.isNotBlank() && k.status != AiKeyStatus.ACTIVE) "$statusLabel • ${k.lastError}" else statusLabel,
                                        color = KepordPalette.MutedGray,
                                        fontSize = 10.5.sp
                                    )
                                }
                                IconButton(
                                    onClick = { aiPrefs.removeKey(k.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "حذف المفتاح", tint = KepordPalette.MutedGray, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        LuxuryCard(title = "النماذج المتاحة (استجلاب حي من المزود)") {
            OutlinedTextField(
                value = manualModelInput,
                onValueChange = {
                    manualModelInput = it
                    aiPrefs.update { cur -> cur.copy(selectedModel = it.trim()) }
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("معرّف النموذج النشط", color = KepordPalette.MutedGray) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = KepordPalette.BorderStrong,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )

            Button(
                onClick = {
                    if (isFetchingModels) return@Button
                    commitPendingKeysIfAny()
                    isFetchingModels = true
                    statusBanner = "جاري الاتصال وجلب النماذج المتاحة..."
                    scope.launch {
                        try {
                            val res = aiEngine.fetchAvailableModels()
                            statusBanner = res.message
                        } finally {
                            isFetchingModels = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isFetchingModels) "جاري الاستجلاب..." else "استجلاب النماذج المتاحة من API",
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                )
            }

            if (statusBanner.isNotBlank()) {
                Text(statusBanner, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }

            if (aiState.fetchedModels.isNotEmpty()) {
                Text("اختر نموذجاً من القائمة (${aiState.fetchedModels.size}):", color = KepordPalette.MutedGray, fontSize = 11.5.sp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    aiState.fetchedModels.forEach { m ->
                        SelectableRow(
                            title = m.displayName,
                            subtitle = m.id,
                            selected = aiState.selectedModel == m.id,
                            onClick = {
                                aiPrefs.update { cur -> cur.copy(selectedModel = m.id) }
                                manualModelInput = m.id
                            }
                        )
                    }
                }
            }
        }

        LuxuryCard(title = "توجيه المساعد واختبار المحادثة والبحث") {
            OutlinedTextField(
                value = systemPromptInput,
                onValueChange = {
                    systemPromptInput = it
                    aiPrefs.update { cur -> cur.copy(systemPrompt = it) }
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("تعليمات النظام (System Prompt)", color = KepordPalette.MutedGray) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = KepordPalette.BorderStrong,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )

            OutlinedTextField(
                value = testPromptInput,
                onValueChange = { testPromptInput = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("جرّب سؤالاً للذكاء + بحث الويب هنا", color = KepordPalette.MutedGray) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = KepordPalette.BorderStrong,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )

            OutlinedButton(
                onClick = {
                    if (isTestingChat || testPromptInput.isBlank()) return@OutlinedButton
                    commitPendingKeysIfAny()
                    isTestingChat = true
                    testReplyOutput = "جاري الإرسال والتبديل الذكي للمفاتيح..."
                    scope.launch {
                        try {
                            val res = aiEngine.sendChat(emptyList(), testPromptInput)
                            val meta = buildList {
                                if (res.usedKeyLabel.isNotBlank()) add(res.usedKeyLabel)
                                if (res.switchedKeysCount > 0) add("تبديل ×${res.switchedKeysCount}")
                                if (res.usedWebSearch) add("بحث ويب ✓")
                                if (res.sourcesText.isNotBlank()) add(res.sourcesText)
                            }.joinToString(" • ")
                            testReplyOutput = if (meta.isNotBlank()) "${res.text}\n\n[$meta]" else res.text
                        } finally {
                            isTestingChat = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, Color.White),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
            ) {
                Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isTestingChat) "جاري الرد..." else "اختبار الإرسال الآن", fontWeight = FontWeight.Bold)
            }

            if (testReplyOutput.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black,
                    border = BorderStroke(1.dp, KepordPalette.BorderStrong)
                ) {
                    Text(
                        text = testReplyOutput,
                        color = KepordPalette.SoftWhite,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ClipboardVaultTab(
    config: KepordConfig,
    clips: List<ClipEntry>,
    clipboardStore: ClipboardStore,
    onUpdateConfig: ((KepordConfig) -> KepordConfig) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var inspectedEntry by remember { mutableStateOf<ClipEntry?>(null) }
    var inspectedLines by remember { mutableStateOf<List<String>>(emptyList()) }

    val filtered = remember(clips, searchQuery) {
        if (searchQuery.isBlank()) clips
        else clips.filter { it.preview.contains(searchQuery, ignoreCase = true) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            LuxuryCard(title = "إعدادات الحافظة اللانهائية (تبقى بعد إعادة تشغيل الهاتف)") {
                LuxurySlider(
                    label = "عدد العناصر غير المثبتة المحفوظة تلقائياً",
                    valueText = "${config.clipboardMaxUnpinned} عنصر",
                    value = config.clipboardMaxUnpinned.toFloat(),
                    range = 20f..200f,
                    onValueChange = { v -> onUpdateConfig { it.copy(clipboardMaxUnpinned = v.roundToInt()) } }
                )
                LuxurySwitchRow(
                    title = "المراقبة التلقائية لكل ما يتم نسخه",
                    subtitle = "يحفظ آلاف الأسطر البرمجية والنصوص بدون قص أي حرف",
                    checked = config.clipboardMonitorEnabled,
                    onCheckedChange = { b -> onUpdateConfig { it.copy(clipboardMonitorEnabled = b) } }
                )
                LuxurySwitchRow(
                    title = "حماية كلمات المرور في Android 13",
                    subtitle = "تجاهل المحتوى الموسوم كحساس (IS_SENSITIVE) تلقائياً",
                    checked = config.clipboardSkipSensitive,
                    onCheckedChange = { b -> onUpdateConfig { it.copy(clipboardSkipSensitive = b) } }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val totalBytes = clips.sumOf { it.byteSize }
                    Text(
                        text = "المحفوظ: ${clips.size} عنصر (${String.format("%.1f KB", totalBytes / 1024.0)})",
                        color = KepordPalette.MutedGray,
                        fontSize = 11.5.sp
                    )
                    OutlinedButton(
                        onClick = { clipboardStore.clearUnpinnedAsync() },
                        border = BorderStroke(1.dp, KepordPalette.BorderStrong),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = KepordPalette.PureWhite)
                    ) {
                        Text("مسح غير المثبت", fontSize = 11.sp)
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White) },
                placeholder = { Text("ابحث داخل الحافظة...", color = KepordPalette.MutedGray) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = KepordPalette.PureWhite,
                    unfocusedBorderColor = KepordPalette.BorderStrong,
                    focusedTextColor = KepordPalette.PureWhite,
                    unfocusedTextColor = KepordPalette.PureWhite,
                    cursorColor = KepordPalette.PureWhite,
                    focusedContainerColor = KepordPalette.SurfaceCard,
                    unfocusedContainerColor = KepordPalette.SurfaceCard
                )
            )
        }

        if (filtered.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "لا توجد عناصر مطابقة في الحافظة الآن.",
                        color = KepordPalette.MutedGray,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { entry ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = KepordPalette.SurfaceCard,
                    border = BorderStroke(1.dp, if (entry.isPinned) KepordPalette.PureWhite else KepordPalette.BorderHairline)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = entry.preview,
                            color = KepordPalette.PureWhite,
                            fontSize = 13.sp,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${entry.lineCount} سطر • ${entry.charCount} حرف • ${String.format("%.1f KB", entry.byteSize / 1024.0)}",
                                color = KepordPalette.MutedGray,
                                fontSize = 11.sp
                            )
                            Row {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val full = clipboardStore.readFullText(entry)
                                            inspectedLines = full.split('\n').chunked(35).map { it.joinToString("\n") }
                                            inspectedEntry = entry
                                        }
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Visibility, contentDescription = "معاينة كاملة", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val full = clipboardStore.readFullText(entry)
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("kepord_clip", full))
                                            Toast.makeText(context, "تم نسخ النص كاملاً (${entry.lineCount} سطر)", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "نسخ", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { clipboardStore.togglePinAsync(entry.id) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.PushPin,
                                        contentDescription = "تثبيت",
                                        tint = if (entry.isPinned) Color.White else KepordPalette.MutedGray,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { clipboardStore.deleteEntryAsync(entry) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "حذف", tint = KepordPalette.MutedGray, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val currentInspect = inspectedEntry
    if (currentInspect != null) {
        Dialog(
            onDismissRequest = { inspectedEntry = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(14.dp),
                shape = RoundedCornerShape(16.dp),
                color = KepordPalette.PureBlack,
                border = BorderStroke(1.dp, KepordPalette.PureWhite)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("المحتوى الكامل (بدون قص)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                "${currentInspect.lineCount} سطر • ${currentInspect.charCount} حرف",
                                color = KepordPalette.MutedGray,
                                fontSize = 11.5.sp
                            )
                        }
                        IconButton(onClick = { inspectedEntry = null }) {
                            Icon(Icons.Rounded.Close, contentDescription = "إغلاق", tint = Color.White)
                        }
                    }
                    HorizontalDivider(color = KepordPalette.BorderHairline, modifier = Modifier.padding(vertical = 8.dp))
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .background(KepordPalette.SurfaceCard, RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        items(inspectedLines) { block ->
                            Text(
                                text = block,
                                color = KepordPalette.SoftWhite,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                val full = clipboardStore.readFullText(currentInspect)
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("kepord_full", full))
                                Toast.makeText(context, "تم النسخ كاملاً!", Toast.LENGTH_SHORT).show()
                                inspectedEntry = null
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                    ) {
                        Text("نسخ النص كاملاً الآن", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LuxuryCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = KepordPalette.SurfaceCard,
        border = BorderStroke(1.dp, KepordPalette.BorderHairline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                color = KepordPalette.PureWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
            HorizontalDivider(color = KepordPalette.BorderHairline)
            content()
        }
    }
}

@Composable
private fun SelectableRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) KepordPalette.SurfaceElevated else KepordPalette.PureBlack,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) KepordPalette.PureWhite else KepordPalette.BorderHairline
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = KepordPalette.PureWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, color = KepordPalette.MutedGray, fontSize = 11.sp)
                }
            }
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(if (selected) KepordPalette.PureWhite else Color.Transparent)
                    .border(1.5.dp, KepordPalette.PureWhite, CircleShape)
            )
        }
    }
}

@Composable
private fun LuxurySlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = KepordPalette.SoftWhite, fontSize = 12.5.sp)
            Text(valueText, color = KepordPalette.PureWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = KepordPalette.PureWhite,
                activeTrackColor = KepordPalette.PureWhite,
                inactiveTrackColor = KepordPalette.BorderStrong
            )
        )
    }
}

@Composable
private fun LuxurySwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, color = KepordPalette.SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = KepordPalette.MutedGray, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = KepordPalette.PureBlack,
                checkedTrackColor = KepordPalette.PureWhite,
                uncheckedThumbColor = KepordPalette.PureWhite,
                uncheckedTrackColor = KepordPalette.SurfaceElevated,
                uncheckedBorderColor = KepordPalette.BorderStrong
            )
        )
    }
}
