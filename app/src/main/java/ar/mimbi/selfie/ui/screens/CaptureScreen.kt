package ar.mimbi.selfie.ui.screens

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Rect as AndroidRect
import kotlin.math.roundToInt
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.app.Activity
import android.provider.Settings
import android.util.Log
import android.util.Size
import ar.mimbi.selfie.BuildConfig
import android.view.Surface
import android.view.View
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.CameraResolutionHelper
import ar.mimbi.selfie.data.CameraResolutionRepository
import ar.mimbi.selfie.data.DecorationFit
import ar.mimbi.selfie.data.ErrorLogger
import ar.mimbi.selfie.data.FixedAspect
import ar.mimbi.selfie.data.ImageGeometryHelper
import ar.mimbi.selfie.data.PreviewFit
import ar.mimbi.selfie.data.UserActionTracker
import ar.mimbi.selfie.ui.components.SecretSettingsButton
import coil.compose.AsyncImagePainter
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.Executor
import ar.mimbi.selfie.data.CameraExecutor
import kotlin.time.Duration.Companion.milliseconds
import androidx.core.net.toUri
import androidx.core.graphics.createBitmap

private const val MAX_CAPTURE_ATTEMPTS = 3

enum class KioskState {
    WELCOME,
    COUNTDOWN,
    CAPTURED
}

/**
 *
 */
@Composable
fun CaptureScreen(
    /**
     *
     */
    config: AppConfig,
    /**
     *
     */
    onNavigateToConfig: () -> Unit,
    /**
     *
     */
    onImageReady: () -> Unit = {},
    /**
     *
     */
    onPrint: (photoUri: String, copies: Int) -> Unit = { /**
                                                          *
                                                          */
                                                         _, /**
     *
     */
                                                         _ -> }
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /**
                                                                       *
                                                                       */
                                                                      isGranted ->
        cameraGranted = isGranted
    }

    LaunchedEffect(Unit) {
        if (!cameraGranted) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { /**
                                                 *
                                                 */
                                                _, /**
         *
         */
                                                event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                cameraGranted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var kioskState by rememberSaveable { mutableStateOf(KioskState.WELCOME) }
    var countdown by rememberSaveable { mutableIntStateOf(config.countdownSeconds) }
    var capturedUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isSaveFailed by remember { mutableStateOf(false) }
    var saveErrorMessage by remember { mutableStateOf<String?>(null) }
    var pendingPrintCopies by rememberSaveable { mutableStateOf<Int?>(null) }
    var captureBoxBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var captureAttempt by remember { mutableIntStateOf(0) }
    var captureErrorMessage by remember { mutableStateOf<String?>(null) }
    var isFolderCheckPassed by remember { mutableStateOf(false) }
    var folderErrorMessage by remember { mutableStateOf<String?>(null) }

    val saveMutex = remember { Mutex() }

    var selectedResolution by remember(config.inputResolution) {
        mutableStateOf(
            CameraResolutionHelper.parseResolution(config.inputResolution)
                ?: CameraResolutionRepository.getMaxResolutionCached(context)
        )
    }

    LaunchedEffect(config.inputResolution, context) {
        if (selectedResolution == null) {
            selectedResolution = CameraResolutionRepository.getMaxResolution(context)
        }
    }

    var realSensorSize by remember { mutableStateOf<Size?>(null) }

    // Pre-check folder access
    LaunchedEffect(config.destinationPath) {
        val result = checkDestinationWritable(context, config.destinationPath)
        if (result == null) {
            isFolderCheckPassed = true
            folderErrorMessage = null
        } else {
            isFolderCheckPassed = false
            folderErrorMessage = result
            ErrorLogger.log("Destination folder check failed: $result")
            Log.e("CaptureScreen", "Destination folder check failed: $result")
        }
    }

    // Reload bitmap if we have a saved URI, downsampled for screen bounds
    LaunchedEffect(capturedUriString) {
        capturedUriString?.let { /**
                                  *
                                  */
                                 uriString ->
            if (capturedBitmap == null) {
                val displayMetrics = resources.displayMetrics
                val maxScreenDim = maxOf(displayMetrics.widthPixels, displayMetrics.heightPixels)
                val bitmap = withContext(Dispatchers.IO) {
                    decodeFor(context, uriString, maxScreenDim, maxScreenDim)
                }
                capturedBitmap = bitmap
            }
        }
    }

    // Preload capture box bitmap into memory, downsampled for screen bounds
    LaunchedEffect(config.captureBoxPath) {
        config.captureBoxPath?.let { /**
                                      *
                                      */
                                     path ->
            val displayMetrics = resources.displayMetrics
            val maxScreenDim = maxOf(displayMetrics.widthPixels, displayMetrics.heightPixels)
            val bitmap = withContext(Dispatchers.IO) {
                decodeFor(context, path, maxScreenDim, maxScreenDim)
            }
            captureBoxBitmap?.let { if (!it.isRecycled) it.recycle() }
            captureBoxBitmap = bitmap
        } ?: run {
            captureBoxBitmap?.let { if (!it.isRecycled) it.recycle() }
            captureBoxBitmap = null
        }
    }

    val cameraExecutor = CameraExecutor
    var cameraProviderState by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    val imageCapture = remember(selectedResolution) {
        val resolutionSelectorBuilder = ResolutionSelector.Builder()
        val res = selectedResolution
        if (res != null) {
            val sensorSize = Size(
                maxOf(res.width, res.height),
                minOf(res.width, res.height)
            )
            resolutionSelectorBuilder.setResolutionStrategy(
                ResolutionStrategy(sensorSize, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
            )
            val aspectStrategy = if (res.is3To4) {
                AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
            } else {
                AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
            }
            resolutionSelectorBuilder.setAspectRatioStrategy(aspectStrategy)
        }

        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setJpegQuality(95)
            .setFlashMode(ImageCapture.FLASH_MODE_OFF)
            .setResolutionSelector(resolutionSelectorBuilder.build())
            .build()
    }

    var boundPreview by remember { mutableStateOf<Preview?>(null) }
    val configuration = LocalConfiguration.current

    // Observe display/configuration changes and update camera target rotations
    DisposableEffect(previewView, configuration.orientation, boundPreview) {
        fun updateTargetRotation() {
            val rotation = getDisplayRotation(previewView, context)
            imageCapture.targetRotation = rotation
            boundPreview?.targetRotation = rotation
            imageCapture.resolutionInfo?.resolution?.let { /**
                                                            *
                                                            */
                                                           res ->
                realSensorSize = res
            }
        }

        val listener = View.OnLayoutChangeListener { /**
                                                      *
                                                      */
                                                     _, /**
         *
         */
                                                     _, /**
         *
         */
                                                     _, /**
         *
         */
                                                     _, /**
         *
         */
                                                     _, /**
         *
         */
                                                     _, /**
         *
         */
                                                     _, /**
         *
         */
                                                     _, /**
         *
         */
                                                     _ ->
            updateTargetRotation()
        }
        previewView.addOnLayoutChangeListener(listener)
        updateTargetRotation()

        onDispose {
            previewView.removeOnLayoutChangeListener(listener)
        }
    }

    // Observe display/configuration changes and update camera target rotations

    // Bind CameraX Use Cases (runs upon composition, streams in background behind Welcome screen)
    LaunchedEffect(cameraGranted, selectedResolution, lifecycleOwner) {
        if (!cameraGranted) return@LaunchedEffect

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()
            cameraProviderState = cameraProvider
            val rotation = getDisplayRotation(previewView, context)
            imageCapture.targetRotation = rotation

            val displayMetrics = resources.displayMetrics
            val screenTargetSize = Size(
                maxOf(displayMetrics.widthPixels, displayMetrics.heightPixels),
                minOf(displayMetrics.widthPixels, displayMetrics.heightPixels)
            )

            val previewSelectorBuilder = ResolutionSelector.Builder()
            val res = selectedResolution
            if (res != null) {
                val aspectStrategy = if (res.is3To4) {
                    AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
                } else {
                    AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY
                }
                previewSelectorBuilder.setAspectRatioStrategy(aspectStrategy)
            }
            previewSelectorBuilder.setResolutionStrategy(
                ResolutionStrategy(screenTargetSize, ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
            )

            val preview = Preview.Builder()
                .setTargetRotation(rotation)
                .setResolutionSelector(previewSelectorBuilder.build())
                .build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
            boundPreview = preview

            val cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA

            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner, cameraSelector, preview, imageCapture
                )
                preview.resolutionInfo?.resolution?.let { /**
                                                           *
                                                           */
                                                          res ->
                    if (BuildConfig.DEBUG) Log.d("CaptureScreen", "Bound Preview real resolution: ${res.width}x${res.height}")
                }
                imageCapture.resolutionInfo?.resolution?.let { /**
                                                                *
                                                                */
                                                               res ->
                    realSensorSize = res
                    if (BuildConfig.DEBUG) Log.d("CaptureScreen", "Bound ImageCapture real resolution: ${res.width}x${res.height}")
                }
            } catch (exc: Exception) {
                ErrorLogger.log("Use case binding failed: ${exc.message}")
                Log.e("CaptureScreen", "Use case binding failed", exc)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    // Unbind camera use cases when this screen is disposed (e.g. entering ConfigurationScreen)
    DisposableEffect(Unit) {
        onDispose {
            if (BuildConfig.DEBUG) Log.d("CaptureScreen", "CaptureScreen disposed: Unbinding camera use cases and freeing bitmaps")
            capturedBitmap?.let { if (!it.isRecycled) it.recycle() }
            capturedBitmap = null
            captureBoxBitmap?.let { if (!it.isRecycled) it.recycle() }
            captureBoxBitmap = null
            try {
                val provider = cameraProviderState
                if (provider != null) {
                    boundPreview?.let { /**
                                         *
                                         */
                                        preview ->
                        provider.unbind(preview, imageCapture)
                    } ?: provider.unbindAll()
                }
            } catch (e: Exception) {
                Log.e("CaptureScreen", "Error unbinding camera on dispose", e)
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        val density = LocalDensity.current
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val containerHeightPx = with(density) { maxHeight.toPx() }
        val isPortraitScreen = containerWidthPx < containerHeightPx
        val containerAspect = if (containerHeightPx > 0f) containerWidthPx / containerHeightPx else 1.0f

        val rawW = realSensorSize?.width ?: selectedResolution?.width ?: 1920
        val rawH = realSensorSize?.height ?: selectedResolution?.height ?: 1080

        val frameW = if (isPortraitScreen) minOf(rawW, rawH) else maxOf(rawW, rawH)
        val frameH = if (isPortraitScreen) maxOf(rawW, rawH) else minOf(rawW, rawH)

        val outputRegion = remember(frameW, frameH, config.previewFit, config.fixedAspect, containerAspect) {
            ImageGeometryHelper.calculateOutputRegion(
                frameW = frameW,
                frameH = frameH,
                previewFit = config.previewFit,
                fixedAspect = config.fixedAspect,
                screenAspect = containerAspect
            )
        }

        val fittedSize = remember(containerWidthPx, containerHeightPx, outputRegion.aspect) {
            ImageGeometryHelper.fitSize(containerWidthPx, containerHeightPx, outputRegion.aspect)
        }

        val fittedWidthDp = with(density) { fittedSize.width.toDp() }
        val fittedHeightDp = with(density) { fittedSize.height.toDp() }

        // Load capture box bitmap bounded to outputRegion size
        LaunchedEffect(config.captureBoxPath, outputRegion.width, outputRegion.height) {
            config.captureBoxPath?.let { /**
                                          *
                                          */
                                         path ->
                val bitmap = withContext(Dispatchers.IO) {
                    decodeFor(context, path, outputRegion.width, outputRegion.height)
                }
                captureBoxBitmap?.let { if (!it.isRecycled) it.recycle() }
                captureBoxBitmap = bitmap
            }
        }

        // Trigger countdown and photo capture when state changes to COUNTDOWN
        LaunchedEffect(kioskState, captureAttempt, isFolderCheckPassed, cameraGranted) {
            if (kioskState == KioskState.COUNTDOWN) {
                if (!isFolderCheckPassed) {
                    ErrorLogger.log("Folder check failed while in COUNTDOWN state, returning to WELCOME")
                    Log.e("CaptureScreen", "Folder check failed while in COUNTDOWN state, returning to WELCOME")
                    captureAttempt = 0
                    kioskState = KioskState.WELCOME
                    return@LaunchedEffect
                }
                if (!cameraGranted) return@LaunchedEffect

                if (captureAttempt > 0) delay(2000.milliseconds)

                countdown = config.countdownSeconds
                while (countdown > 0) {
                    delay(1000.milliseconds)
                    countdown--
                }

                takePhoto(
                    context = context,
                    imageCapture = imageCapture,
                    captureBoxBitmap = captureBoxBitmap,
                    destinationPath = config.destinationPath,
                    previewFit = config.previewFit,
                    fixedAspect = config.fixedAspect,
                    screenAspect = containerAspect,
                    decorationFit = config.decorationFit,
                    executor = cameraExecutor,
                    scope = scope,
                    saveMutex = saveMutex,
                    onPhotoProcessed = { /**
                                          *
                                          */
                                         bitmap ->
                        ContextCompat.getMainExecutor(context).execute {
                            capturedBitmap?.let { /**
                                                   *
                                                   */
                                                  old ->
                                if (old != bitmap && !old.isRecycled) old.recycle()
                            }
                            capturedBitmap = bitmap
                            isSaveFailed = false
                            saveErrorMessage = null
                            capturedUriString = null
                            pendingPrintCopies = null
                            captureAttempt = 0
                            captureErrorMessage = null
                            kioskState = KioskState.CAPTURED
                        }
                    },
                    onPhotoSaved = { /**
                                      *
                                      */
                                     uri ->
                        ContextCompat.getMainExecutor(context).execute {
                            capturedUriString = uri.toString()
                            isSaveFailed = false
                            saveErrorMessage = null
                            pendingPrintCopies?.let { /**
                                                       *
                                                       */
                                                      copies ->
                                onPrint(uri.toString(), copies)
                                pendingPrintCopies = null
                            }
                        }
                    },
                    onSaveFailed = { /**
                                      *
                                      */
                                     error ->
                        ContextCompat.getMainExecutor(context).execute {
                            isSaveFailed = true
                            saveErrorMessage = error
                            pendingPrintCopies = null
                            showRedToast(context, error)
                        }
                    },
                    onError = { /**
                                 *
                                 */
                                error ->
                        ContextCompat.getMainExecutor(context).execute {
                            val currentAttempt = captureAttempt + 1
                            ErrorLogger.log("Intento $currentAttempt/$MAX_CAPTURE_ATTEMPTS de captura fallido: $error")
                            if (currentAttempt >= MAX_CAPTURE_ATTEMPTS) {
                                Log.e("CaptureScreen", "Max capture attempts ($MAX_CAPTURE_ATTEMPTS) reached: $error")
                                captureErrorMessage = "Error al tomar la foto tras $MAX_CAPTURE_ATTEMPTS intentos: $error"
                                captureAttempt = 0
                                kioskState = KioskState.WELCOME
                                Toast.makeText(context, "No se pudo tomar la foto. Volviendo al inicio.", Toast.LENGTH_LONG).show()
                            } else {
                                Log.w("CaptureScreen", "Capture error on attempt $currentAttempt of $MAX_CAPTURE_ATTEMPTS: $error. Retrying...")
                                captureAttempt = currentAttempt
                            }
                        }
                    }
                )
            }
        }

        // LAYER 1: Permanent Camera Preview Feed & Capture Box Overlay
        // AndroidView(previewView) is ALWAYS present in composition so SurfaceView is NEVER destroyed.
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(fittedWidthDp, fittedHeightDp)
                    .clipToBounds()
            ) {
                AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

                if (kioskState == KioskState.COUNTDOWN) {
                    captureBoxBitmap?.let { /**
                                             *
                                             */
                                            bmp ->
                        val contentScale = if (config.decorationFit == DecorationFit.COVER) {
                            ContentScale.Crop
                        } else {
                            ContentScale.FillBounds
                        }
                        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = contentScale
                        )
                    }
                }
            }
        }

        // LAYER 2: Welcome Overlay (Front image or default message covering camera preview)
        if (kioskState == KioskState.WELCOME) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clickable {
                        UserActionTracker.trackAction("Tocar para capturar")
                        captureErrorMessage = null
                        val checkResult = checkDestinationWritable(context, config.destinationPath)
                        if (checkResult != null) {
                            isFolderCheckPassed = false
                            folderErrorMessage = checkResult
                            ErrorLogger.log("Destination folder check failed on tap: $checkResult")
                            Log.e("CaptureScreen", "Destination folder check failed on tap: $checkResult")
                        } else {
                            isFolderCheckPassed = true
                            folderErrorMessage = null
                            captureAttempt = 0
                            kioskState = KioskState.COUNTDOWN
                        }
                    }
            ) {
                if (config.frontPath != null) {
                    SubcomposeAsyncImage(
                        model = config.frontPath,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    ) {
                        val state = painter.state
                        LaunchedEffect(state) {
                            if (state is AsyncImagePainter.State.Success || state is AsyncImagePainter.State.Error) {
                                onImageReady()
                            }
                        }
                        if (state is AsyncImagePainter.State.Error || state is AsyncImagePainter.State.Empty) {
                            KioskDefaultMessage()
                        } else {
                            SubcomposeAsyncImageContent()
                        }
                    }
                } else {
                    KioskDefaultMessage()
                    LaunchedEffect(Unit) {
                        onImageReady()
                    }
                }

                val errorMessage = folderErrorMessage ?: captureErrorMessage
                if (errorMessage != null) {
                    Surface(
                        color = Color(0xFFD32F2F),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 32.dp, start = 16.dp, end = 16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "⚠️ $errorMessage",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // LAYER 3: Countdown Text Overlay
        if (kioskState == KioskState.COUNTDOWN) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = countdown.toString(),
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 120.sp
                )
            }
        }

        // LAYER 4: Captured Result Overlay
        if (kioskState == KioskState.CAPTURED) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 48.dp, bottom = 48.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "¡TU FOTO ESTÁ LISTA!",
                        color = Color.Yellow,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 26.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (isSaveFailed) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            color = Color(0xFFD32F2F),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "⚠️ NO SE PUDO GUARDAR LA FOTO EN EL ALMACENAMIENTO\n(La impresión está deshabilitada)",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(32.dp))

                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        capturedBitmap?.let { /**
                                               *
                                               */
                                              bitmap ->
                            if (!bitmap.isRecycled) {
                                val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
                                val imageRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
                                val containerRatio = maxWidth.value / maxHeight.value

                                val (displayWidth, displayHeight) = if (imageRatio > containerRatio) {
                                    maxWidth to (maxWidth.value / imageRatio).dp
                                } else {
                                    (maxHeight.value * imageRatio).dp to maxHeight
                                }

                                Box(
                                    modifier = Modifier
                                        .size(displayWidth, displayHeight)
                                        .clip(RoundedCornerShape(32.dp))
                                ) {
                                    Image(
                                        bitmap = imageBitmap,
                                        contentDescription = null,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Fit
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(32.dp))

                    val remainingPrints = (config.maxPrintCount - config.printReq).coerceAtLeast(0)
                    if (config.showPrintButton && remainingPrints > 0) {
                        var showCopiesMenu by remember { mutableStateOf(false) }
                        var showRemainingPrintsDialog by remember { mutableStateOf(false) }
                        var selectedCopies by remember { mutableStateOf<Int?>(null) }
                        var showConfirmationDialog by remember { mutableStateOf(false) }

                        if (showRemainingPrintsDialog) {
                            AlertDialog(
                                onDismissRequest = { showRemainingPrintsDialog = false },
                                title = { Text("Impresiones restantes") },
                                text = { Text("Este es el número de impresiones restantes.") },
                                confirmButton = {
                                    TextButton(onClick = { showRemainingPrintsDialog = false }) {
                                        Text("Aceptar")
                                    }
                                }
                            )
                        }

                        if (showConfirmationDialog && selectedCopies != null) {
                            val copies = selectedCopies ?: return@Column
                            AlertDialog(
                                onDismissRequest = {
                                    showConfirmationDialog = false
                                    selectedCopies = null
                                    showCopiesMenu = true
                                },
                                title = { Text("Confirmar impresión") },
                                text = { Text("¿Desea imprimir $copies ${if (copies == 1) "copia" else "copias"}?") },
                                confirmButton = {
                                    Button(
                                        onClick = {
                                            showConfirmationDialog = false
                                            selectedCopies = null
                                            UserActionTracker.trackAction("Imprimir $copies copias")
                                            val currentUri = capturedUriString
                                            if (currentUri != null) {
                                                onPrint(currentUri, copies)
                                            } else {
                                                pendingPrintCopies = copies
                                            }
                                            Toast.makeText(
                                                context,
                                                "Foto agregada a la cola de impresión ($copies ${if (copies == 1) "copia" else "copias"})",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    ) {
                                        Text("Confirmar")
                                    }
                                },
                                dismissButton = {
                                    TextButton(
                                        onClick = {
                                            showConfirmationDialog = false
                                            selectedCopies = null
                                            showCopiesMenu = true
                                        }
                                    ) {
                                        Text("Cancelar")
                                    }
                                }
                            )
                        }

                        if (showCopiesMenu) {
                            Dialog(onDismissRequest = { showCopiesMenu = false }) {
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.padding(16.dp)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "Seleccionar cantidad de copias",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(modifier = Modifier.height(16.dp))

                                        for (row in 0..2) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.padding(vertical = 4.dp)
                                            ) {
                                                for (col in 1..3) {
                                                    val copies = row * 3 + col
                                                    val isEnabled = copies <= remainingPrints
                                                    OutlinedButton(
                                                        onClick = {
                                                            showCopiesMenu = false
                                                            selectedCopies = copies
                                                            showConfirmationDialog = true
                                                        },
                                                        enabled = isEnabled,
                                                        modifier = Modifier.size(56.dp),
                                                        contentPadding = PaddingValues(0.dp)
                                                    ) {
                                                        Text(
                                                            text = "$copies",
                                                            fontSize = 18.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(12.dp))
                                        TextButton(onClick = { showCopiesMenu = false }) {
                                            Text("Cancelar")
                                        }
                                    }
                                }
                            }
                        }

                        BoxWithConstraints(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            val showIconOnly = maxWidth < 380.dp

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Button 1: Another picture
                                Button(
                                    onClick = {
                                        UserActionTracker.trackAction("OTRA FOTO")
                                        capturedBitmap?.let { /**
                                                               *
                                                               */
                                                              old ->
                                            if (!old.isRecycled) old.recycle()
                                        }
                                        capturedBitmap = null
                                        capturedUriString = null
                                        isSaveFailed = false
                                        saveErrorMessage = null
                                        pendingPrintCopies = null
                                        kioskState = KioskState.WELCOME
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.Transparent,
                                        contentColor = Color.White
                                    ),
                                    border = BorderStroke(1.5.dp, Color.Gray),
                                    shape = RoundedCornerShape(24.dp),
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text(
                                        text = if (showIconOnly) "📸" else "📸 OTRA FOTO",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    )
                                }

                                // Button 2: Print & Counter
                                val isPrintEnabled = !isSaveFailed
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            UserActionTracker.trackAction("Tocar botón de imprimir")
                                            showCopiesMenu = true
                                        },
                                        enabled = isPrintEnabled,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color.Transparent,
                                            contentColor = Color.White,
                                            disabledContainerColor = Color.Transparent,
                                            disabledContentColor = Color.Gray
                                        ),
                                        border = BorderStroke(1.5.dp, if (isPrintEnabled) Color.Gray else Color.DarkGray),
                                        shape = RoundedCornerShape(24.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Text(
                                            text = if (showIconOnly) "🖨️" else "🖨️ IMPRIMIR",
                                            color = if (isPrintEnabled) Color.White else Color.Gray,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 18.sp
                                        )
                                    }

                                    // Counter badge to the right of printing button
                                    Surface(
                                        onClick = {
                                            UserActionTracker.trackAction("Ver impresiones restantes")
                                            showRemainingPrintsDialog = true
                                        },
                                        shape = CircleShape,
                                        color = Color.DarkGray.copy(alpha = 0.8f),
                                        border = BorderStroke(1.dp, Color.Gray),
                                        modifier = Modifier.height(36.dp)
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 10.dp)
                                        ) {
                                            Text(
                                                text = "$remainingPrints",
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        Button(
                            onClick = {
                                UserActionTracker.trackAction("OTRA FOTO")
                                capturedBitmap?.let { /**
                                                       *
                                                       */
                                                      old ->
                                    if (!old.isRecycled) old.recycle()
                                }
                                capturedBitmap = null
                                capturedUriString = null
                                isSaveFailed = false
                                saveErrorMessage = null
                                pendingPrintCopies = null
                                kioskState = KioskState.WELCOME
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Transparent,
                                contentColor = Color.White
                            ),
                            border = BorderStroke(1.5.dp, Color.Gray),
                            shape = RoundedCornerShape(24.dp)
                        ) {
                            Text(
                                text = "📸 OTRA FOTO",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                        }
                    }
                }
            }
        }

        // LAYER 5: Permission Denied Overlay
        if (!cameraGranted) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "📷",
                        fontSize = 64.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Permiso de cámara requerido",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "La aplicación necesita acceso a la cámara para tomar fotos.",
                        color = Color.LightGray,
                        fontSize = 16.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(28.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Text(
                                text = "Conceder permiso",
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                    data = Uri.fromParts("package", context.packageName, null)
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }
                        ) {
                            Text(
                                text = "Abrir ajustes",
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Settings button on top (available on Welcome, Captured, or Permission screens)
        if (kioskState == KioskState.WELCOME || kioskState == KioskState.CAPTURED || !cameraGranted) {
            SecretSettingsButton(
                onNavigateToConfig = onNavigateToConfig,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp)
                    .size(58.dp)
            )
        }
    }
}

@Composable
private fun KioskDefaultMessage() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = "Toca aqui para foto",
            color = Color.White,
            fontSize = 32.sp
        )
    }
}

private data class ProcessedImageResult(
    val bitmap: Bitmap,
    val exif: ExifInterface?
)

private fun loadProcessAndDecorateImageProxy(
    /**
     *
     */
    imageProxy: ImageProxy,
    /**
     *
     */
    previewFit: PreviewFit,
    /**
     *
     */
    fixedAspect: FixedAspect,
    /**
     *
     */
    screenAspect: Float,
    /**
     *
     */
    decorationFit: DecorationFit,
    /**
     *
     */
    overlay: Bitmap? = null
): ProcessedImageResult? {
    try {
        val buffer = imageProxy.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)

        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null

        val exif = try {
            ExifInterface(java.io.ByteArrayInputStream(bytes))
        } catch (e: Exception) {
            Log.w("CaptureScreen", "Failed to parse EXIF from image bytes: ${e.message}")
            null
        }
        val orientation = exif?.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        ) ?: ExifInterface.ORIENTATION_NORMAL

        if (BuildConfig.DEBUG) Log.d("CaptureScreen", "In-Memory EXIF Orientation: $orientation, Raw Size: ${bitmap.width}x${bitmap.height}")

        val orientMatrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> orientMatrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> orientMatrix.postRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                orientMatrix.postRotate(180f)
                orientMatrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                orientMatrix.postRotate(90f)
                orientMatrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> orientMatrix.postRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                orientMatrix.postRotate(270f)
                orientMatrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> orientMatrix.postRotate(270f)
        }

        val rawRect = RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat())
        val orientedBounds = RectF()
        orientMatrix.mapRect(orientedBounds, rawRect)
        orientMatrix.postTranslate(-orientedBounds.left, -orientedBounds.top)

        val orientedWidth = orientedBounds.width().roundToInt()
        val orientedHeight = orientedBounds.height().roundToInt()

        // Front camera mirroring around center
        val totalTransform = Matrix(orientMatrix)
        totalTransform.postScale(-1f, 1f, orientedWidth / 2f, orientedHeight / 2f)

        val outputRegion = ImageGeometryHelper.calculateOutputRegion(
            frameW = orientedWidth,
            frameH = orientedHeight,
            previewFit = previewFit,
            fixedAspect = fixedAspect,
            screenAspect = screenAspect
        )

        val outW = outputRegion.width
        val outH = outputRegion.height
        if (outW <= 0 || outH <= 0) {
            Log.e("CaptureScreen", "Calculated invalid output region dimensions: ${outW}x${outH}")
            return null
        }

        val srcCropRect = outputRegion.cropRect.toAndroidRect()

        // Clamp crop rect to oriented bounds
        srcCropRect.left = srcCropRect.left.coerceIn(0, orientedWidth)
        srcCropRect.top = srcCropRect.top.coerceIn(0, orientedHeight)
        srcCropRect.right = srcCropRect.right.coerceIn(srcCropRect.left, orientedWidth)
        srcCropRect.bottom = srcCropRect.bottom.coerceIn(srcCropRect.top, orientedHeight)

        if (BuildConfig.DEBUG) Log.d("CaptureScreen", "Output region R: ${outW}x${outH} (aspect ${outputRegion.aspect}) calculated from oriented frame ${orientedWidth}x${orientedHeight}")

        // Translate transform matrix so crop origin aligns with (0,0) of result bitmap
        totalTransform.postTranslate(-srcCropRect.left.toFloat(), -srcCropRect.top.toFloat())

        val resultBitmap = createBitmap(outW, outH)
        val canvas = Canvas(resultBitmap)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)

        canvas.drawBitmap(bitmap, totalTransform, paint)
        bitmap.recycle()

        if (overlay != null) {
            val dstRect = AndroidRect(0, 0, outW, outH)
            when (decorationFit) {
                DecorationFit.STRETCH -> {
                    val overlaySrc = AndroidRect(0, 0, overlay.width, overlay.height)
                    canvas.drawBitmap(overlay, overlaySrc, dstRect, paint)
                }
                DecorationFit.COVER -> {
                    val decoCrop = ImageGeometryHelper.coverCrop(
                        frameW = overlay.width,
                        frameH = overlay.height,
                        targetAspect = outputRegion.aspect
                    )
                    canvas.drawBitmap(overlay, decoCrop.toAndroidRect(), dstRect, paint)
                }
            }
        }

        if (BuildConfig.DEBUG) Log.d("CaptureScreen", "In-Memory Bitmap processed & decorated. Final size: ${resultBitmap.width}x${resultBitmap.height}")
        return ProcessedImageResult(resultBitmap, exif)
    } catch (e: Exception) {
        ErrorLogger.log("Error processing in-memory captured bitmap: ${e.message}")
        Log.e("CaptureScreen", "Error processing in-memory captured bitmap", e)
        return null
    }
}

@Suppress("DEPRECATION")
private fun showRedToast(
    /**
     *
     */
    context: Context,/**
 *
 */
message: String) {
    ContextCompat.getMainExecutor(context).execute {
        try {
            val textView = android.widget.TextView(context).apply {
                text = message
                setTextColor(android.graphics.Color.WHITE)
                setBackgroundColor(0xFFD32F2F.toInt())
                setPadding(32, 24, 32, 24)
                textSize = 16f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            val toast = Toast(context.applicationContext).apply {
                duration = Toast.LENGTH_LONG
                view = textView
            }
            toast.show()
        } catch (_: Exception) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
}

private fun takePhoto(
    /**
     *
     */
    context: Context,
    /**
     *
     */
    imageCapture: ImageCapture,
    /**
     *
     */
    captureBoxBitmap: Bitmap?,
    /**
     *
     */
    destinationPath: String,
    /**
     *
     */
    previewFit: PreviewFit,
    /**
     *
     */
    fixedAspect: FixedAspect,
    /**
     *
     */
    screenAspect: Float,
    /**
     *
     */
    decorationFit: DecorationFit,
    /**
     *
     */
    executor: Executor,
    /**
     *
     */
    scope: kotlinx.coroutines.CoroutineScope,
    /**
     *
     */
    saveMutex: Mutex,
    /**
     *
     */
    onPhotoProcessed: (Bitmap) -> Unit,
    /**
     *
     */
    onPhotoSaved: (Uri) -> Unit,
    /**
     *
     */
    onSaveFailed: (String) -> Unit,
    /**
     *
     */
    onError: (String) -> Unit
) {
    if (BuildConfig.DEBUG) Log.d("CaptureScreen", "Paso 1: Iniciando captura en memoria (RAM)")
    try {
        imageCapture.takePicture(
            executor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureStarted() {
                    super.onCaptureStarted()
                    if (BuildConfig.DEBUG) Log.d("CaptureScreen", "Obturador activado en el sensor de la cámara")
                }

                override fun onCaptureSuccess(
                    /**
                     *
                     */
                    image: ImageProxy) {
                try {
                    if (BuildConfig.DEBUG) Log.d("CaptureScreen", "Paso 2: Foto capturada en RAM. Procesando, recortando y decorando...")
                    val processedResult = loadProcessAndDecorateImageProxy(
                        imageProxy = image,
                        previewFit = previewFit,
                        fixedAspect = fixedAspect,
                        screenAspect = screenAspect,
                        decorationFit = decorationFit,
                        overlay = captureBoxBitmap
                    )
                    image.close()

                    if (processedResult == null) {
                        Log.e("CaptureScreen", "Paso 2: Falló el procesamiento de la imagen en memoria")
                        onError("Paso 2: Falló el procesamiento de la imagen en memoria")
                        return
                    }

                    val processedBitmap = processedResult.bitmap
                    val originalExif = processedResult.exif

                    // Show result screen immediately!
                    onPhotoProcessed(processedBitmap)

                    // Save to disk asynchronously in background without blocking UI, serialized via saveMutex
                    scope.launch(Dispatchers.IO) {
                        saveMutex.withLock {
                            if (BuildConfig.DEBUG) Log.d("CaptureScreen", "Paso 3: Guardando imagen final en destino (en segundo plano)...")
                            val finalUri = saveBitmapToDestination(context, processedBitmap, originalExif, destinationPath)
                            if (finalUri != null) {
                                val savedSizeBytes = getSavedFileSize(context, finalUri)
                                if (BuildConfig.DEBUG) {
                                    Log.d("CaptureScreen", "Saved JPEG: ${processedBitmap.width}x${processedBitmap.height}, $savedSizeBytes bytes")
                                    Log.d("CaptureScreen", "Paso 3: Guardado completado con éxito")
                                }
                                onPhotoSaved(finalUri)
                            } else {
                                ErrorLogger.log("Paso 3: Falló la creación del archivo final")
                                onSaveFailed("Paso 3: Falló la creación del archivo final")
                            }
                        }
                    }
                } catch (e: Exception) {
                    image.close()
                    ErrorLogger.log("Paso 3: Error de sistema al procesar/guardar (${e.localizedMessage})")
                    Log.e("CaptureScreen", "Error saving file from RAM", e)
                    onSaveFailed("Paso 3: Error de sistema al procesar/guardar (${e.localizedMessage})")
                }
            }

                override fun onError(
                    /**
                     *
                     */
                    exception: ImageCaptureException) {
                    Log.e("CaptureScreen", "Photo capture failed: ${exception.message}", exception)
                    val msg = when (exception.imageCaptureError) {
                        ImageCapture.ERROR_FILE_IO -> "Paso 1: Error de disco"
                        ImageCapture.ERROR_CAMERA_CLOSED -> "Paso 1: Cámara cerrada"
                        else -> "Paso 1: Falló el obturador (Error ${exception.imageCaptureError})"
                    }
                    onError(msg)
                }
            }
        )
    } catch (e: Exception) {
        Log.e("CaptureScreen", "Failed to initiate takePicture: ${e.message}", e)
        onError("Paso 1: Error al iniciar obturador (${e.localizedMessage})")
    }
}

private fun getSavedFileSize(
    /**
     *
     */
    context: Context,/**
 *
 */
uri: Uri): Long {
    return try {
        if (uri.scheme == "content") {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { /**
                                                                         *
                                                                         */
                                                                        pfd ->
                pfd.statSize
            } ?: 0L
        } else {
            File(uri.path ?: "").length()
        }
    } catch (_: Exception) {
        0L
    }
}

private fun saveBitmapToDestination(
    /**
     *
     */
    context: Context,
    /**
     *
     */
    bitmap: Bitmap,
    /**
     *
     */
    originalExif: ExifInterface?,
    /**
     *
     */
    destinationPath: String
): Uri? {
    val checkError = checkDestinationWritable(context, destinationPath)
    if (checkError != null) {
        ErrorLogger.log("Paso 3: Verificación de carpeta falló antes de guardar: $checkError")
        Log.e("CaptureScreen", "Paso 3: Verificación de carpeta falló antes de guardar: $checkError")
        return null
    }

    val name = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US)
        .format(System.currentTimeMillis()) + ".jpg"

    val destUri = try { destinationPath.toUri() } catch (e: Exception) { null }

    if (destUri?.scheme == "content") {
        val documentFile = DocumentFile.fromTreeUri(context, destUri)
        if (documentFile == null || !documentFile.exists()) {
            ErrorLogger.log("Paso 3: SAF - Carpeta no existe")
            Log.e("CaptureScreen", "Paso 3: SAF - Carpeta no existe")
            return null
        }

        val newFile = documentFile.createFile("image/jpeg", name) ?: run {
            ErrorLogger.log("Paso 3: SAF - No se pudo crear archivo")
            Log.e("CaptureScreen", "Paso 3: SAF - No se pudo crear archivo")
            return null
        }

        var writeSuccess = false
        try {
            context.contentResolver.openFileDescriptor(newFile.uri, "rw")?.use { /**
                                                                                  *
                                                                                  */
                                                                                 pfd ->
                FileOutputStream(pfd.fileDescriptor).use { /**
                                                            *
                                                            */
                                                           output ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)) {
                        ErrorLogger.log("Paso 3: SAF - Falló compresión de bitmap")
                        Log.e("CaptureScreen", "Paso 3: SAF - Falló compresión de bitmap")
                        return@use
                    }
                    output.flush()
                    pfd.fileDescriptor.sync()
                    writeSuccess = true
                }
            } ?: run {
                ErrorLogger.log("Paso 3: SAF - No se pudo abrir descriptor de archivo")
                Log.e("CaptureScreen", "Paso 3: SAF - No se pudo abrir descriptor de archivo")
            }

            if (!writeSuccess) {
                newFile.delete()
                return null
            }

            writeExifMetadata(context, newFile.uri, bitmap, originalExif)
            return newFile.uri
        } catch (e: Exception) {
            ErrorLogger.log("Paso 3: SAF - Error al escribir archivo: ${e.message}")
            Log.e("CaptureScreen", "Paso 3: SAF - Error al escribir archivo", e)
            newFile.delete()
            return null
        }
    } else {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relativePath = if (destinationPath.contains("Pictures/")) {
                val sub = destinationPath.substringAfter("Pictures/").trim('/')
                if (sub.isNotEmpty()) "${Environment.DIRECTORY_PICTURES}/$sub" else Environment.DIRECTORY_PICTURES
            } else if (destinationPath.startsWith(Environment.DIRECTORY_PICTURES)) {
                destinationPath
            } else {
                "${Environment.DIRECTORY_PICTURES}/selfie"
            }

            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, relativePath)
                put(MediaStore.Images.Media.IS_PENDING, 1)
                put(MediaStore.Images.Media.DATE_ADDED, System.currentTimeMillis() / 1000)
                put(MediaStore.Images.Media.DATE_TAKEN, System.currentTimeMillis())
            }

            val imageUri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: run {
                    ErrorLogger.log("Paso 3: MediaStore - Falló inserción")
                    Log.e("CaptureScreen", "Paso 3: MediaStore - Falló inserción")
                    return null
                }

            var writeSuccess = false
            try {
                context.contentResolver.openFileDescriptor(imageUri, "rw")?.use { /**
                                                                                   *
                                                                                   */
                                                                                  pfd ->
                    FileOutputStream(pfd.fileDescriptor).use { /**
                                                                *
                                                                */
                                                               output ->
                        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)) {
                            ErrorLogger.log("Paso 3: MediaStore - Falló compresión de bitmap")
                            Log.e("CaptureScreen", "Paso 3: MediaStore - Falló compresión de bitmap")
                            return@use
                        }
                        output.flush()
                        pfd.fileDescriptor.sync()
                        writeSuccess = true
                    }
                } ?: run {
                    ErrorLogger.log("Paso 3: MediaStore - No se pudo abrir descriptor de archivo")
                    Log.e("CaptureScreen", "Paso 3: MediaStore - No se pudo abrir descriptor de archivo")
                }

                if (!writeSuccess) {
                    try { context.contentResolver.delete(imageUri, null, null) } catch (_: Exception) {}
                    return null
                }

                writeExifMetadata(context, imageUri, bitmap, originalExif)
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(imageUri, values, null, null)
                return imageUri
            } catch (e: Exception) {
                ErrorLogger.log("Paso 3: MediaStore - Error al escribir archivo: ${e.message}")
                Log.e("CaptureScreen", "Paso 3: MediaStore - Error al escribir archivo", e)
                try { context.contentResolver.delete(imageUri, null, null) } catch (_: Exception) {}
                return null
            }
        } else {
            val fullPath = if (!destinationPath.startsWith("/")) {
                "${Environment.getExternalStorageDirectory().path}/$destinationPath"
            } else {
                destinationPath
            }
            val dir = File(fullPath)
            if (!dir.exists() && !dir.mkdirs()) {
                Log.e("CaptureScreen", "Paso 3: File - No se pudo crear carpeta")
                return null
            }

            val tempFile = File(dir, "$name.tmp")
            val targetFile = File(dir, name)
            var writeSuccess = false

            try {
                FileOutputStream(tempFile).use { /**
                                                  *
                                                  */
                                                 output ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)) {
                        Log.e("CaptureScreen", "Paso 3: File - Falló compresión de bitmap")
                        return@use
                    }
                    output.flush()
                    output.fd.sync()
                    writeSuccess = true
                }

                if (!writeSuccess) {
                    tempFile.delete()
                    return null
                }

                val tempUri = Uri.fromFile(tempFile)
                writeExifMetadata(context, tempUri, bitmap, originalExif)

                if (!tempFile.renameTo(targetFile)) {
                    Log.e("CaptureScreen", "Paso 3: File - Falló cambio de nombre de archivo temporal")
                    tempFile.delete()
                    return null
                }

                return Uri.fromFile(targetFile)
            } catch (e: Exception) {
                Log.e("CaptureScreen", "Paso 3: File - Error al escribir archivo", e)
                if (tempFile.exists()) {
                    tempFile.delete()
                }
                return null
            }
        }
    }
}

private fun writeExifMetadata(
    /**
     *
     */
    context: Context,
    /**
     *
     */
    uri: Uri,
    /**
     *
     */
    bitmap: Bitmap,
    /**
     *
     */
    originalExif: ExifInterface? = null
) {
    try {
        if (uri.scheme == "file") {
            val path = uri.path ?: return
            val exif = ExifInterface(File(path))
            applyExifAttributes(exif, bitmap, originalExif)
            exif.saveAttributes()
            try {
                FileOutputStream(path, true).use { /**
                                                    *
                                                    */
                                                   fos ->
                    fos.fd.sync()
                }
            } catch (_: Exception) {}
        } else {
            context.contentResolver.openFileDescriptor(uri, "rw")?.use { /**
                                                                          *
                                                                          */
                                                                         pfd ->
                val exif = ExifInterface(pfd.fileDescriptor)
                applyExifAttributes(exif, bitmap, originalExif)
                exif.saveAttributes()
                pfd.fileDescriptor.sync()
            }
        }
    } catch (e: Exception) {
        Log.w("CaptureScreen", "Failed to write EXIF metadata to $uri: ${e.message}", e)
    }
}

@Suppress("DEPRECATION")
private fun applyExifAttributes(
    /**
     *
     */
    exif: ExifInterface,
    /**
     *
     */
    bitmap: Bitmap,
    /**
     *
     */
    originalExif: ExifInterface?
) {
    if (originalExif != null) {
        val tagsToCopy = arrayOf(
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_FLASH,
            ExifInterface.TAG_FOCAL_LENGTH,
            ExifInterface.TAG_WHITE_BALANCE,
            ExifInterface.TAG_EXPOSURE_TIME,
            ExifInterface.TAG_F_NUMBER,
            ExifInterface.TAG_ISO_SPEED_RATINGS,
            ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_TIMESTAMP
        )
        for (tag in tagsToCopy) {
            val value = originalExif.getAttribute(tag)
            if (!value.isNullOrEmpty()) {
                exif.setAttribute(tag, value)
            }
        }
    }

    exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
    exif.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, bitmap.width.toString())
    exif.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, bitmap.height.toString())

    val nowFormatted = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).format(Date())
    if (exif.getAttribute(ExifInterface.TAG_DATETIME).isNullOrEmpty()) {
        exif.setAttribute(ExifInterface.TAG_DATETIME, nowFormatted)
    }
    if (exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL).isNullOrEmpty()) {
        exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, nowFormatted)
    }
    if (exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED).isNullOrEmpty()) {
        exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, nowFormatted)
    }
}

private fun checkDestinationWritable(
    /**
     *
     */
    context: Context,/**
 *
 */
path: String): String? {
    try {
        val uri = try { path.toUri() } catch (e: Exception) { null }
        if (uri?.scheme == "content") {
            val documentFile = DocumentFile.fromTreeUri(context, uri)
            if (documentFile == null || !documentFile.exists()) {
                ErrorLogger.log("Configuración: La carpeta elegida ya no existe ($path)")
                Log.e("CaptureScreen", "Configuración: La carpeta elegida ya no existe ($path)")
                return "Configuración: La carpeta elegida ya no existe"
            }
            if (!documentFile.canWrite()) {
                ErrorLogger.log("Configuración: No tiene permiso para escribir en esa carpeta ($path)")
                Log.e("CaptureScreen", "Configuración: No tiene permiso para escribir en esa carpeta ($path)")
                return "Configuración: No tiene permiso para escribir en la carpeta seleccionada"
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                return null
            } else {
                val fullPath = if (!path.startsWith("/")) {
                    "${Environment.getExternalStorageDirectory().path}/$path"
                } else {
                    path
                }
                val dir = File(fullPath)
                if (!dir.exists() && !dir.mkdirs()) {
                    ErrorLogger.log("Configuración: No se puede crear la carpeta en $fullPath")
                    Log.e("CaptureScreen", "Configuración: No se puede crear la carpeta en $fullPath")
                    return "Configuración: No se puede crear la carpeta de destino"
                }
                if (!dir.canWrite()) {
                    ErrorLogger.log("Configuración: Sin permiso de escritura en $fullPath")
                    Log.e("CaptureScreen", "Configuración: Sin permiso de escritura en $fullPath")
                    return "Configuración: Sin permiso de escritura en la carpeta de destino"
                }
            }
        }
    } catch (e: Exception) {
        ErrorLogger.log("Error al verificar carpeta $path: ${e.localizedMessage}")
        Log.e("CaptureScreen", "Error al verificar carpeta $path", e)
        return "Error al verificar la carpeta de destino"
    }
    return null
}

private fun getDisplayRotation(
    /**
     *
     */
    previewView: PreviewView,/**
 *
 */
context: Context): Int {
    return previewView.display?.rotation
        ?: if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display.rotation
        } else {
            @Suppress("DEPRECATION")
            (context as? Activity)?.windowManager?.defaultDisplay?.rotation
        }
        ?: Surface.ROTATION_0
}

private fun decodeFor(
    /**
     *
     */
    context: Context,/**
 *
 */
pathOrUriStr: String,/**
 *
 */
minW: Int,/**
 *
 */
minH: Int): Bitmap? {
    return try {
        val uri = pathOrUriStr.toUri()
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }

        fun openStream(): java.io.InputStream? = if (uri.scheme == "content" || uri.scheme == "file") {
            context.contentResolver.openInputStream(uri)
        } else {
            try {
                java.io.FileInputStream(pathOrUriStr)
            } catch (_: Exception) {
                context.contentResolver.openInputStream(uri)
            }
        }

        openStream()?.use { /**
                             *
                             */
                            input ->
            BitmapFactory.decodeStream(input, null, options)
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) return null

        var sample = 1
        val targetMax = maxOf(minW, minH)
        if (targetMax > 0) {
            while (options.outWidth / (sample * 2) >= targetMax && options.outHeight / (sample * 2) >= targetMax) {
                sample *= 2
            }
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        openStream()?.use { /**
                             *
                             */
                            input ->
            BitmapFactory.decodeStream(input, null, decodeOptions)
        }
    } catch (e: Exception) {
        ErrorLogger.log("Error in decodeFor ($pathOrUriStr): ${e.message}")
        null
    }
}
