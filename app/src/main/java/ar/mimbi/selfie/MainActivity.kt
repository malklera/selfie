package ar.mimbi.selfie

import android.os.Bundle
import androidx.core.view.ViewCompat
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import android.os.Build
import android.graphics.Rect
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.CameraResolutionRepository
import ar.mimbi.selfie.data.ConfigSessionManager
import ar.mimbi.selfie.data.ConfigDataStore
import ar.mimbi.selfie.data.ConfigSessionState
import ar.mimbi.selfie.data.ErrorLogger
import ar.mimbi.selfie.data.NativeSizes
import ar.mimbi.selfie.data.UserActionTracker
import ar.mimbi.selfie.data.db.AppDatabase
import ar.mimbi.selfie.printing.queue.PrintQueueManager
import ar.mimbi.selfie.printing.queue.PrintQueueRepository
import ar.mimbi.selfie.printing.template.DefaultTemplates
import ar.mimbi.selfie.printing.ui.owner.PrinterConfigScreen
import ar.mimbi.selfie.printing.ui.owner.PrintingScreen
import ar.mimbi.selfie.printing.ui.owner.QueueManagementScreen
import ar.mimbi.selfie.printing.ui.owner.TemplateConfigScreen
import ar.mimbi.selfie.ui.components.AppLanguageProvider
import ar.mimbi.selfie.ui.components.EnforceAppOrientation
import ar.mimbi.selfie.ui.screens.CaptureScreen
import ar.mimbi.selfie.ui.screens.ConfigurationScreen
import ar.mimbi.selfie.ui.screens.ErrorHistoryScreen
import ar.mimbi.selfie.ui.screens.SplashScreen
import ar.mimbi.selfie.ui.theme.SelfieTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var configDataStore: ConfigDataStore

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().apply {
            setKeepOnScreenCondition { false }
        }
        super.onCreate(savedInstanceState)

        ErrorLogger.init(applicationContext)
        configDataStore = ConfigDataStore(applicationContext)

        // Keep screen on
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Allow drawing behind display cutouts (camera notch/hole)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        // Enable edge-to-edge and immersive mode
        enableEdgeToEdge()

        // Hide system bars
        hideSystemBars()

        // Set system gesture exclusion rects to prevent transient bars from peeking during scrolling
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ViewCompat.setOnApplyWindowInsetsListener(window.decorView) { view, windowInsets ->
                val navBarInsets = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars())
                val statusBarInsets = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars())

                if (view.width > 0 && view.height > 0) {
                    val exclusionRects = listOf(
                        Rect(0, 0, view.width, statusBarInsets.top.coerceAtLeast(1)),
                        Rect(0, view.height - navBarInsets.bottom.coerceAtLeast(1), view.width, view.height)
                    )
                    view.systemGestureExclusionRects = exclusionRects
                }
                windowInsets
            }
        }

        setContent {
            SelfieTheme(darkTheme = true) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    SelfieApp(configDataStore)
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }

    private fun hideSystemBars() {
        val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)
        windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
    }
}

fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
fun SelfieApp(configDataStore: ConfigDataStore) {
    val navController = rememberNavController()
    var configState by remember { mutableStateOf<AppConfig?>(null) }
    LaunchedEffect(configDataStore) {
        configDataStore.appConfigFlow.collect { updatedConfig ->
            if (updatedConfig != configState) configState = updatedConfig
        }
    }
    val config = configState
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val printQueueManager = remember(context, configDataStore) {
        val database = AppDatabase.getDatabase(context)
        val repository = PrintQueueRepository(database, configDataStore)
        PrintQueueManager(repository, context = context)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch {
                    printQueueManager.syncSentJobs(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val currentFacing = ConfigSessionManager.configSession?.cameraFacing ?: config?.cameraFacing ?: ar.mimbi.selfie.data.CameraFacing.FRONT
    var nativeSizes by remember {
        mutableStateOf(CameraResolutionRepository.getNativeSizesCached(currentFacing) ?: NativeSizes(4.0f / 3.0f, emptyList()))
    }
    LaunchedEffect(context, currentFacing) {
        nativeSizes = CameraResolutionRepository.getNativeSizes(context, currentFacing)
    }
    val defaultResKey = remember(nativeSizes) { nativeSizes.sizes.firstOrNull()?.key }

    @Composable
    fun getOrCreateSession(cfg: AppConfig): ConfigSessionState {
        val activeTemplate by printQueueManager.activeTemplateFlow.collectAsState(initial = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE)
        return ConfigSessionManager.getOrCreateSession(cfg, activeTemplate.id, defaultResKey)
    }

    val activeSession = config?.let { getOrCreateSession(it) }
    EnforceAppOrientation(activeSession?.appOrientation ?: config?.appOrientation)

    val activeLanguage = activeSession?.appLanguage
        ?: config?.appLanguage
        ?: ar.mimbi.selfie.data.AppLanguage.getDefault()

    AppLanguageProvider(appLanguage = activeLanguage) {
        // Listen to navigation changes to track screen
        LaunchedEffect(navController) {
            navController.currentBackStackEntryFlow.collect { entry ->
                val route = entry.destination.route ?: "Unknown"
                UserActionTracker.updateScreen(route)
                if (route == "main") {
                    ConfigSessionManager.configSession = null
                }
            }
        }

        // State to track if the main screen content (image) is ready
        var isMainContentReady by remember { mutableStateOf(false) }

        Box(modifier = Modifier.fillMaxSize()) {
            if (config != null) {
                NavHost(
                    navController = navController,
                    startDestination = "main",
                    modifier = Modifier.fillMaxSize()
                ) {
                    composable("main") {
                        val session = getOrCreateSession(config)
                        AppLanguageProvider(appLanguage = session.appLanguage) {
                            CaptureScreen(
                                config = config,
                                onNavigateToConfig = {
                                    navController.navigate("config")
                                },
                                onImageReady = { isMainContentReady = true },
                                onPrint = { photoUri, copies ->
                                    scope.launch {
                                        printQueueManager.enqueuePhoto(photoUri, copies)
                                        configDataStore.incrementPrintReq(copies)
                                    }
                                }
                            )
                        }
                    }
                    composable("config") {
                        val session = getOrCreateSession(config)
                        AppLanguageProvider(appLanguage = session.appLanguage) {
                            ConfigurationScreen(
                                initialConfig = config,
                                session = session,
                                onSave = { newConfig ->
                                    session.isSaved = true
                                    // Reflect the saved config immediately so the active
                                    // session/language doesn't fall back to the previous
                                    // persisted config while the save is still running.
                                    configState = newConfig
                                    ConfigSessionManager.configSession = null
                                    scope.launch {
                                        configDataStore.saveConfig(newConfig)
                                        if (session.wasResetToZero) {
                                            printQueueManager.clearPrintedItems()
                                        }
                                        printQueueManager.setActiveTemplate(session.selectedTemplateId)
                                    }
                                },
                                onClose = {
                                    session.isSaved = false
                                    ConfigSessionManager.configSession = null
                                    navController.popBackStack("main", false)
                                },
                                onNavigateToErrorHistory = { navController.navigate("error_history") },
                                onNavigateToPrinting = { navController.navigate("printing") }
                            )
                        }
                    }
                    composable("printing") {
                        val session = getOrCreateSession(config)
                        AppLanguageProvider(appLanguage = session.appLanguage) {
                            PrintingScreen(
                                initialConfig = config,
                                session = session,
                                onBack = { navController.popBackStack() },
                                onNavigateToPrinterConfig = {
                                    navController.navigate("printer_config")
                                },
                                onNavigateToTemplateConfig = {
                                    navController.navigate("template_config")
                                },
                                onNavigateToQueueManagement = {
                                    navController.navigate("queue_management")
                                }
                            )
                        }
                    }
                    composable("queue_management") {
                        val session = getOrCreateSession(config)
                        AppLanguageProvider(appLanguage = session.appLanguage) {
                            QueueManagementScreen(
                                queueManager = printQueueManager,
                                appOrientation = session.appOrientation,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                    composable("template_config") {
                        val session = getOrCreateSession(config)
                        AppLanguageProvider(appLanguage = session.appLanguage) {
                            TemplateConfigScreen(
                                queueManager = printQueueManager,
                                session = session,
                                appOrientation = session.appOrientation,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                    composable("printer_config") {
                        val session = getOrCreateSession(config)
                        AppLanguageProvider(appLanguage = session.appLanguage) {
                            PrinterConfigScreen(
                                appOrientation = session.appOrientation,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                    composable("error_history") {
                        val session = getOrCreateSession(config)
                        AppLanguageProvider(appLanguage = session.appLanguage) {
                            ErrorHistoryScreen(
                                appOrientation = session.appOrientation,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = config == null || !isMainContentReady,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                SplashScreen()
            }
        }
    }
}
