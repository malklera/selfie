package ar.mimbi.selfie.ui.screens

import android.content.pm.ActivityInfo
import android.content.ClipData
import android.content.Context
import android.content.Intent
import java.io.File
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Log
import android.widget.Toast
import ar.mimbi.selfie.R
import ar.mimbi.selfie.ui.components.AppLanguageProvider
import ar.mimbi.selfie.ui.components.showErrorToast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import ar.mimbi.selfie.ui.icons.AppIcons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import ar.mimbi.selfie.BuildConfig
import ar.mimbi.selfie.findActivity
import ar.mimbi.selfie.util.PasswordUtils
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.AppLanguage
import ar.mimbi.selfie.data.AppOrientation
import ar.mimbi.selfie.data.CameraFacing
import ar.mimbi.selfie.data.CameraResolution
import ar.mimbi.selfie.data.CameraResolutionHelper
import ar.mimbi.selfie.data.CameraResolutionRepository
import ar.mimbi.selfie.data.ConfigSessionState
import ar.mimbi.selfie.data.CoverFit
import ar.mimbi.selfie.data.DecorationFit
import ar.mimbi.selfie.data.ErrorLogger
import ar.mimbi.selfie.data.FixedAspect
import ar.mimbi.selfie.data.ImageGeometryHelper
import ar.mimbi.selfie.data.NativeSizes
import ar.mimbi.selfie.data.PreviewFit
import ar.mimbi.selfie.data.UserActionTracker
import ar.mimbi.selfie.util.AppVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds
import coil.compose.AsyncImagePainter
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import kotlinx.coroutines.launch
import androidx.core.net.toUri

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigurationScreen(
    initialConfig: AppConfig,
    onSave: (AppConfig) -> Unit,
    onClose: () -> Unit,
    onNavigateToErrorHistory: () -> Unit,
    onNavigateToPrinting: () -> Unit = {},
    session: ConfigSessionState? = null
) {
    val context = LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboard.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val isKeyboardVisible = WindowInsets.ime.getBottom(density) > 0

    var scrollContainerWindowY by remember { mutableFloatStateOf(0f) }
    var securityTitleWindowY by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isKeyboardVisible) {
        if (!isKeyboardVisible) {
            focusManager.clearFocus()
        }
    }

    val countdownFocusRequester = remember { BringIntoViewRequester() }
    var countdownFocused by remember { mutableStateOf(false) }

    LaunchedEffect(isKeyboardVisible, countdownFocused) {
        if (isKeyboardVisible && countdownFocused) {
            countdownFocusRequester.bringIntoView()
        }
    }

    val autoReturnFocusRequester = remember { BringIntoViewRequester() }
    var autoReturnFocused by remember { mutableStateOf(false) }

    LaunchedEffect(isKeyboardVisible, autoReturnFocused) {
        if (isKeyboardVisible && autoReturnFocused) {
            autoReturnFocusRequester.bringIntoView()
        }
    }

    val activeSession = session ?: remember(initialConfig) {
        ConfigSessionState(initialConfig, 0, null)
    }

    AppLanguageProvider(appLanguage = activeSession.appLanguage) {

    var nativeSizes by remember {
        mutableStateOf(CameraResolutionRepository.getNativeSizesCached(activeSession.cameraFacing) ?: NativeSizes(4.0f / 3.0f, emptyList()))
    }
    LaunchedEffect(context, activeSession.cameraFacing) {
        nativeSizes = CameraResolutionRepository.getNativeSizes(context, activeSession.cameraFacing)
    }

    LaunchedEffect(activeSession.cameraFacing, nativeSizes) {
        if (nativeSizes.sizes.isNotEmpty() && nativeSizes.sizes.none { it.key == activeSession.pictureResolution }) {
            activeSession.pictureResolution = nativeSizes.sizes.firstOrNull()?.key
        }
    }

    DisposableEffect(activeSession.appOrientation) {
        val activity = context.findActivity()
        if (activity != null) {
            val targetOrientation = when (activeSession.appOrientation) {
                AppOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                AppOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                AppOrientation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
            }
            if (activity.requestedOrientation != targetOrientation) {
                if (BuildConfig.DEBUG) Log.d("ConfigScreen", "Applying live requestedOrientation=$targetOrientation for ${activeSession.appOrientation}")
                activity.requestedOrientation = targetOrientation
            }
        }
        onDispose {
            if (!activeSession.isSaved) {
                val activity = context.findActivity()
                if (activity != null) {
                    val initialTarget = when (initialConfig.appOrientation) {
                        AppOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                        AppOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                        AppOrientation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR
                    }
                    if (activity.requestedOrientation != initialTarget) {
                        activity.requestedOrientation = initialTarget
                    }
                }
            }
        }
    }

    var showUnsavedDialog by rememberSaveable { mutableStateOf(false) }

    val configErrSaveCover = stringResource(R.string.config_err_save_cover)
    val configErrSaveBox = stringResource(R.string.config_err_save_box)
    val configErrSaveFolder = stringResource(R.string.config_err_save_folder)
    val configSavedToast = stringResource(R.string.config_saved_toast)

    val containerSize = LocalWindowInfo.current.containerSize
    val screenW = containerSize.width
    val screenH = containerSize.height
    val screenAspect = if (screenH > 0) screenW.toFloat() / screenH.toFloat() else 1.0f
    val screenAspectFormatted = ImageGeometryHelper.formatAspectRatio(screenW, screenH)

    val frontDimensions by produceState<Pair<Int, Int>?>(initialValue = null, key1 = activeSession.frontPath) {
        value = withContext(Dispatchers.IO) {
            getImageDimensions(context, activeSession.frontPath)
        }
    }

    val captureBoxDimensions by produceState<Pair<Int, Int>?>(initialValue = null, key1 = activeSession.captureBoxPath) {
        value = withContext(Dispatchers.IO) {
            getImageDimensions(context, activeSession.captureBoxPath)
        }
    }

    val hasChanges = activeSession.hasChanges()

    BackHandler(enabled = true) {
        focusManager.clearFocus()
        UserActionTracker.trackAction("Cerrar configuración (atrás físico/gesto)")
        if (hasChanges) {
            showUnsavedDialog = true
        } else {
            onClose()
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        UserActionTracker.trackAction("Seleccionar imagen de portada")
        uri?.let {
            val applied = updatePersistableUriPermission(
                context = context,
                newUri = it,
                modeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION,
                label = "imagen de portada",
                pathsToKeep = referencedConfigPaths(initialConfig, activeSession, it)
            )
            if (applied) {
                activeSession.frontPath = it.toString()
            } else {
                showErrorToast(context, configErrSaveCover, isLongDuration = false)
            }
        }
    }

    val captureBoxPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        UserActionTracker.trackAction("Seleccionar cuadro de captura")
        uri?.let {
            val applied = updatePersistableUriPermission(
                context = context,
                newUri = it,
                modeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION,
                label = "cuadro de captura",
                pathsToKeep = referencedConfigPaths(initialConfig, activeSession, it)
            )
            if (applied) {
                activeSession.captureBoxPath = it.toString()
            } else {
                showErrorToast(context, configErrSaveBox, isLongDuration = false)
            }
        }
    }

    val directoryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        UserActionTracker.trackAction("Seleccionar carpeta de destino")
        uri?.let {
            val applied = updatePersistableUriPermission(
                context = context,
                newUri = it,
                modeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                label = "carpeta",
                pathsToKeep = referencedConfigPaths(initialConfig, activeSession, it)
            )
            if (applied) {
                activeSession.destinationPath = it.toString()
            } else {
                showErrorToast(context, configErrSaveFolder, isLongDuration = false)
            }
        }
    }

    SelectionContainer {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                DisableSelection {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.Black)
                            .statusBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.config_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        focusManager.clearFocus()
                                        UserActionTracker.trackAction("Guardar configuración")
                                        activeSession.isSaved = true
                                        onSave(activeSession.toAppConfig())
                                        Toast.makeText(context, configSavedToast, Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Save,
                                        contentDescription = stringResource(R.string.btn_save),
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        focusManager.clearFocus()
                                        UserActionTracker.trackAction("Cerrar configuración")
                                        if (hasChanges) {
                                            showUnsavedDialog = true
                                        } else {
                                            onClose()
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Close,
                                        contentDescription = stringResource(R.string.btn_close),
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        ) { padding ->
            val scrollState = rememberScrollState()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                focusManager.clearFocus()
                            }
                        )
                    }
                    .padding(padding)
                    .onGloballyPositioned { coordinates ->
                        scrollContainerWindowY = coordinates.positionInWindow().y
                    }
                    .imePadding()
                    .padding(16.dp)
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                DisableSelection {
                    // Front
                    Column {
                        Text(stringResource(R.string.config_cover_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))
                        activeSession.frontPath?.let { path ->
                            SubcomposeAsyncImage(
                                model = path,
                                contentDescription = stringResource(R.string.config_cover_preview_desc),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .background(Color.Gray.copy(alpha = 0.2f)),
                                contentScale = ContentScale.Fit
                            ) {
                                val state = painter.state
                                if (state is AsyncImagePainter.State.Error || state is AsyncImagePainter.State.Empty) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(stringResource(R.string.config_image_load_error), color = Color.Red)
                                    }
                                } else {
                                    SubcomposeAsyncImageContent()
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))

                            frontDimensions?.let { (w, h) ->
                                val frontAspect = w.toFloat() / h.toFloat()
                                val frontAspectFormatted = ImageGeometryHelper.formatAspectRatio(w, h)
                                if (abs(frontAspect - screenAspect) / screenAspect > 0.02f) {
                                    Text(
                                        text = stringResource(R.string.config_cover_aspect_warning, frontAspectFormatted, screenAspectFormatted),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            }

                            Text(
                                stringResource(R.string.config_path_format, formatPathForDisplay(context, path)),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        } ?: Text(stringResource(R.string.config_no_image_selected))

                        Button(onClick = {
                            focusManager.clearFocus()
                            imagePicker.launch(arrayOf("image/*"))
                        }) {
                            Text(stringResource(R.string.config_select_image))
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(stringResource(R.string.config_cover_fit_title), style = MaterialTheme.typography.titleMedium)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = activeSession.coverFit == CoverFit.STRETCH,
                                    onClick = {
                                        UserActionTracker.trackAction("Ajuste de la portada: STRETCH")
                                        activeSession.coverFit = CoverFit.STRETCH
                                    }
                                )
                                Text(stringResource(R.string.config_fit_stretch), Modifier.clickable { activeSession.coverFit = CoverFit.STRETCH })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = activeSession.coverFit == CoverFit.COVER,
                                    onClick = {
                                        UserActionTracker.trackAction("Ajuste de la portada: COVER")
                                        activeSession.coverFit = CoverFit.COVER
                                    }
                                )
                                Text(stringResource(R.string.config_fit_cover), Modifier.clickable { activeSession.coverFit = CoverFit.COVER })
                            }
                        }
                        Text(
                            text = stringResource(R.string.config_fit_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Capture frame
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(stringResource(R.string.config_capture_box_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))
                        activeSession.captureBoxPath?.let { path ->
                            SubcomposeAsyncImage(
                                model = path,
                                contentDescription = stringResource(R.string.config_capture_box_preview_desc),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .background(Color.Gray.copy(alpha = 0.2f)),
                                contentScale = ContentScale.Fit
                            ) {
                                val state = painter.state
                                if (state is AsyncImagePainter.State.Error || state is AsyncImagePainter.State.Empty) {
                                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(stringResource(R.string.config_image_load_error), color = Color.Red)
                                    }
                                } else {
                                    SubcomposeAsyncImageContent()
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))

                            captureBoxDimensions?.let { (w, h) ->
                                val captureBoxAspect = w.toFloat() / h.toFloat()
                                val captureBoxAspectFormatted = ImageGeometryHelper.formatAspectRatio(w, h)
                                if (abs(captureBoxAspect - screenAspect) / screenAspect > 0.02f) {
                                    Text(
                                        text = stringResource(R.string.config_box_aspect_warning, captureBoxAspectFormatted, screenAspectFormatted),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                }
                            }

                            Text(
                                stringResource(R.string.config_path_format, formatPathForDisplay(context, path)),
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        } ?: Text(stringResource(R.string.config_no_image_selected))

                        Button(onClick = {
                            focusManager.clearFocus()
                            captureBoxPicker.launch(arrayOf("image/*"))
                        }) {
                            Text(stringResource(R.string.config_select_image))
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(stringResource(R.string.config_box_fit_title), style = MaterialTheme.typography.titleMedium)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = activeSession.decorationFit == DecorationFit.STRETCH,
                                    onClick = {
                                        UserActionTracker.trackAction("Ajuste del cuadro: STRETCH")
                                        activeSession.decorationFit = DecorationFit.STRETCH
                                    }
                                )
                                Text(stringResource(R.string.config_fit_stretch), Modifier.clickable { activeSession.decorationFit = DecorationFit.STRETCH })
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = activeSession.decorationFit == DecorationFit.COVER,
                                    onClick = {
                                        UserActionTracker.trackAction("Ajuste del cuadro: COVER")
                                        activeSession.decorationFit = DecorationFit.COVER
                                    }
                                )
                                Text(stringResource(R.string.config_fit_cover), Modifier.clickable { activeSession.decorationFit = DecorationFit.COVER })
                            }
                        }
                        Text(
                            text = stringResource(R.string.config_fit_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Count down
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.config_countdown_title),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedTextField(
                                value = activeSession.countdownSeconds,
                                onValueChange = {
                                    if (it.all { char -> char.isDigit() }) activeSession.countdownSeconds =
                                        it
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center),
                                modifier = Modifier
                                    .width(80.dp)
                                    .bringIntoViewRequester(countdownFocusRequester)
                                    .onFocusChanged { focusState ->
                                        countdownFocused = focusState.isFocused
                                        if (focusState.isFocused) {
                                            coroutineScope.launch {
                                                countdownFocusRequester.bringIntoView()
                                            }
                                            if (activeSession.countdownSeconds == "0") {
                                                activeSession.countdownSeconds = ""
                                            }
                                        }
                                    }
                            )
                        }
                    }

                    // Destiny
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(stringResource(R.string.config_dest_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(stringResource(R.string.config_path_format, formatPathForDisplay(context, activeSession.destinationPath)))
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(onClick = {
                                focusManager.clearFocus()
                                directoryPicker.launch(null)
                            }) {
                                Text(
                                    text = stringResource(R.string.config_select_folder),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            Button(onClick = {
                                focusManager.clearFocus()
                                openFolder(context, activeSession.destinationPath)
                            }) {
                                Text(
                                    text = stringResource(R.string.btn_open),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Camera selection
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(stringResource(R.string.config_camera_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = activeSession.cameraFacing == CameraFacing.FRONT,
                                onClick = {
                                    UserActionTracker.trackAction("Cámara: Frontal (Selfie)")
                                    activeSession.cameraFacing = CameraFacing.FRONT
                                }
                            )
                            Text(
                                stringResource(R.string.config_camera_front),
                                Modifier.clickable {
                                    UserActionTracker.trackAction("Cámara: Frontal (Selfie)")
                                    activeSession.cameraFacing = CameraFacing.FRONT
                                }
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = activeSession.cameraFacing == CameraFacing.BACK,
                                onClick = {
                                    UserActionTracker.trackAction("Cámara: Principal (Trasera)")
                                    activeSession.cameraFacing = CameraFacing.BACK
                                }
                            )
                            Text(
                                stringResource(R.string.config_camera_back),
                                Modifier.clickable {
                                    UserActionTracker.trackAction("Cámara: Principal (Trasera)")
                                    activeSession.cameraFacing = CameraFacing.BACK
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val newValue = !activeSession.showCameraSwitchButton
                                    activeSession.showCameraSwitchButton = newValue
                                    UserActionTracker.trackAction("Mostrar botón cambiar cámara: $newValue")
                                }
                        ) {
                            Switch(
                                checked = activeSession.showCameraSwitchButton,
                                onCheckedChange = { checked ->
                                    activeSession.showCameraSwitchButton = checked
                                    UserActionTracker.trackAction("Mostrar botón cambiar cámara: $checked")
                                }
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.config_show_switch_camera),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    // Image size
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(stringResource(R.string.config_image_size_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))

                        var dropdownExpanded by remember { mutableStateOf(false) }
                        val menuScrollState = rememberScrollState()

                        val currentResolutionObj = remember(activeSession.pictureResolution, nativeSizes) {
                            nativeSizes.sizes.firstOrNull { it.key == activeSession.pictureResolution }
                                ?: CameraResolutionHelper.parseResolution(activeSession.pictureResolution)
                                ?: nativeSizes.sizes.firstOrNull()
                        }

                        @Composable
                        fun getResolutionDisplayText(res: CameraResolution): String {
                            val isMax = nativeSizes.sizes.firstOrNull()?.key == res.key
                            return if (isMax) {
                                stringResource(R.string.config_max_quality_format, res.width, res.height)
                            } else {
                                "${res.width} x ${res.height}"
                            }
                        }

                        val displayText = currentResolutionObj?.let { getResolutionDisplayText(it) }
                            ?: (activeSession.pictureResolution ?: stringResource(R.string.config_max_quality_default))

                        ExposedDropdownMenuBox(
                            expanded = dropdownExpanded,
                            onExpandedChange = { dropdownExpanded = it },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = displayText,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                            )

                            ExposedDropdownMenu(
                                expanded = dropdownExpanded,
                                onDismissRequest = { dropdownExpanded = false },
                                scrollState = menuScrollState,
                                modifier = Modifier.heightIn(max = 280.dp)
                            ) {
                                if (nativeSizes.sizes.isEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.config_no_resolutions_found)) },
                                        onClick = { dropdownExpanded = false }
                                    )
                                } else {
                                    nativeSizes.sizes.forEach { res ->
                                        val isSelected = res.key == currentResolutionObj?.key
                                        val itemText = getResolutionDisplayText(res)
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = itemText,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            trailingIcon = {
                                                if (isSelected) {
                                                    Icon(
                                                        AppIcons.Check,
                                                        contentDescription = stringResource(R.string.config_selected),
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            },
                                            modifier = if (isSelected) {
                                                Modifier.background(
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                                )
                                            } else Modifier,
                                            onClick = {
                                                UserActionTracker.trackAction("Seleccionar resolución ${res.displayText}")
                                                activeSession.pictureResolution = res.key
                                                dropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Preview
                    Column {
                        Text(stringResource(R.string.config_preview_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = activeSession.previewFit == PreviewFit.FILL,
                                onClick = {
                                    UserActionTracker.trackAction("Vista previa: Rellenar")
                                    activeSession.previewFit = PreviewFit.FILL
                                }
                            )
                            Text(stringResource(R.string.config_preview_fill), Modifier.clickable { activeSession.previewFit = PreviewFit.FILL })
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = activeSession.previewFit == PreviewFit.FIT,
                                onClick = {
                                    UserActionTracker.trackAction("Vista previa: Ajustar")
                                    activeSession.previewFit = PreviewFit.FIT
                                }
                            )
                            Text(stringResource(R.string.config_preview_fit), Modifier.clickable { activeSession.previewFit = PreviewFit.FIT })
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = activeSession.previewFit == PreviewFit.FIXED_ASPECT,
                                onClick = {
                                    UserActionTracker.trackAction("Vista previa: Relación fija")
                                    activeSession.previewFit = PreviewFit.FIXED_ASPECT
                                }
                            )
                            Text(stringResource(R.string.config_preview_fixed_aspect), Modifier.clickable { activeSession.previewFit = PreviewFit.FIXED_ASPECT })
                        }

                        if (activeSession.previewFit == PreviewFit.FIXED_ASPECT) {
                            var aspectDropdownExpanded by remember { mutableStateOf(false) }
                            val aspectMenuScrollState = rememberScrollState()

                            fun getAspectDisplayText(
                                aspect: FixedAspect): String = when (aspect) {
                                FixedAspect.R3_4 -> "3:4"
                                FixedAspect.R9_16 -> "9:16"
                                FixedAspect.R4_3 -> "4:3"
                                FixedAspect.R16_9 -> "16:9"
                            }

                            ExposedDropdownMenuBox(
                                expanded = aspectDropdownExpanded,
                                onExpandedChange = { aspectDropdownExpanded = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 32.dp, top = 8.dp)
                            ) {
                                OutlinedTextField(
                                    value = getAspectDisplayText(activeSession.fixedAspect),
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(stringResource(R.string.config_aspect_ratio_label)) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = aspectDropdownExpanded) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                                )

                                ExposedDropdownMenu(
                                    expanded = aspectDropdownExpanded,
                                    onDismissRequest = { aspectDropdownExpanded = false },
                                    scrollState = aspectMenuScrollState,
                                    modifier = Modifier.heightIn(max = 280.dp)
                                ) {
                                    FixedAspect.entries.forEach { aspect ->
                                        val isSelected = aspect == activeSession.fixedAspect
                                        val itemText = getAspectDisplayText(aspect)
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = itemText,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                                )
                                            },
                                            trailingIcon = {
                                                if (isSelected) {
                                                    Icon(
                                                        AppIcons.Check,
                                                        contentDescription = stringResource(R.string.config_selected),
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            },
                                            modifier = if (isSelected) {
                                                Modifier.background(
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                                )
                                            } else Modifier,
                                            onClick = {
                                                UserActionTracker.trackAction("Relación fija: $itemText")
                                                activeSession.fixedAspect = aspect
                                                aspectDropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // App orientation
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(stringResource(R.string.config_app_orientation_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = activeSession.appOrientation == AppOrientation.PORTRAIT,
                                onClick = {
                                    UserActionTracker.trackAction("Orientación: Vertical")
                                    activeSession.appOrientation = AppOrientation.PORTRAIT
                                }
                            )
                            Text(stringResource(R.string.config_orientation_portrait), Modifier.clickable {
                                UserActionTracker.trackAction("Orientación: Vertical")
                                activeSession.appOrientation = AppOrientation.PORTRAIT
                            })
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = activeSession.appOrientation == AppOrientation.LANDSCAPE,
                                onClick = {
                                    UserActionTracker.trackAction("Orientación: Horizontal")
                                    activeSession.appOrientation = AppOrientation.LANDSCAPE
                                }
                            )
                            Text(stringResource(R.string.config_orientation_landscape), Modifier.clickable {
                                UserActionTracker.trackAction("Orientación: Horizontal")
                                activeSession.appOrientation = AppOrientation.LANDSCAPE
                            })
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(
                                selected = activeSession.appOrientation == AppOrientation.AUTO,
                                onClick = {
                                    UserActionTracker.trackAction("Orientación: Automática")
                                    activeSession.appOrientation = AppOrientation.AUTO
                                }
                            )
                            Text(stringResource(R.string.config_orientation_auto), Modifier.clickable {
                                UserActionTracker.trackAction("Orientación: Automática")
                                activeSession.appOrientation = AppOrientation.AUTO
                            })
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.config_orientation_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Image diagnostic
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(stringResource(R.string.config_image_diag_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))

                        val containerSize = LocalWindowInfo.current.containerSize
                        val screenW = containerSize.width
                        val screenH = containerSize.height
                        val screenAspect = if (screenH > 0) screenW.toFloat() / screenH.toFloat() else 1.0f
                        val screenAspectFormatted = ImageGeometryHelper.formatAspectRatio(screenW, screenH)

                        val currentRes = nativeSizes.sizes.firstOrNull { it.key == activeSession.pictureResolution }
                            ?: nativeSizes.sizes.firstOrNull()

                        val inputW = currentRes?.width ?: 1920
                        val inputH = currentRes?.height ?: 1080
                        val inputAspectFormatted = ImageGeometryHelper.formatAspectRatio(inputW, inputH)

                        val frameW = if (screenW >= screenH) maxOf(inputW, inputH) else minOf(inputW, inputH)
                        val frameH = if (screenW >= screenH) minOf(inputW, inputH) else maxOf(inputW, inputH)

                        val outRegion = ImageGeometryHelper.calculateOutputRegion(
                            frameW = frameW,
                            frameH = frameH,
                            previewFit = activeSession.previewFit,
                            fixedAspect = activeSession.fixedAspect,
                            screenAspect = screenAspect
                        )

                        val outputW = outRegion.width
                        val outputH = outRegion.height
                        val outputAspectFormatted = ImageGeometryHelper.formatAspectRatio(outputW, outputH)

                        val screenText = stringResource(R.string.config_diag_screen, screenW, screenH, screenAspectFormatted)
                        val entradaText = stringResource(R.string.config_diag_input, inputW, inputH, inputAspectFormatted)
                        val salidaText = stringResource(R.string.config_diag_output, outputW, outputH, outputAspectFormatted)

                        Text(
                            screenText,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    copyToClipboard(clipboard, coroutineScope, context, screenText)
                                }
                                .padding(vertical = 4.dp)
                        )
                        Text(
                            entradaText,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    copyToClipboard(clipboard, coroutineScope, context, entradaText)
                                }
                                .padding(vertical = 4.dp)
                        )
                        Text(
                            salidaText,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    copyToClipboard(clipboard, coroutineScope, context, salidaText)
                                }
                                .padding(vertical = 4.dp)
                        )
                    }

                    // Printing
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    focusManager.clearFocus()
                                    UserActionTracker.trackAction("Ir a pantalla de impresión")
                                    onNavigateToPrinting()
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(12.dp)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(stringResource(R.string.config_printing_section), fontWeight = FontWeight.Bold)
                                    Text(stringResource(R.string.config_printing_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    // Auto Return to Welcome Screen
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            stringResource(R.string.config_welcome_screen_section),
                            style = MaterialTheme.typography.titleLarge
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeSession.autoReturnToWelcome = !activeSession.autoReturnToWelcome
                                }
                        ) {
                            Switch(
                                checked = activeSession.autoReturnToWelcome,
                                onCheckedChange = { isChecked ->
                                    activeSession.autoReturnToWelcome = isChecked
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.config_auto_return_welcome))
                        }

                        if (activeSession.autoReturnToWelcome) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(R.string.config_time_seconds),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedTextField(
                                    value = activeSession.autoReturnSeconds,
                                    onValueChange = { newValue ->
                                        if (newValue.all { char -> char.isDigit() }) {
                                            activeSession.autoReturnSeconds = newValue
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    textStyle = LocalTextStyle.current.copy(textAlign = TextAlign.Center),
                                    modifier = Modifier
                                        .width(80.dp)
                                        .bringIntoViewRequester(autoReturnFocusRequester)
                                        .onFocusChanged { focusState ->
                                            autoReturnFocused = focusState.isFocused
                                            if (focusState.isFocused) {
                                                coroutineScope.launch {
                                                    autoReturnFocusRequester.bringIntoView()
                                                }
                                                if (activeSession.autoReturnSeconds == "0") {
                                                    activeSession.autoReturnSeconds = ""
                                                }
                                            }
                                        }
                                )
                            }
                        }
                    }

                    // Security / Password Protection
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            stringResource(R.string.config_security_section),
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.onGloballyPositioned { coordinates ->
                                securityTitleWindowY = coordinates.positionInWindow().y
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    activeSession.isPasswordProtected = !activeSession.isPasswordProtected
                                    if (!activeSession.isPasswordProtected) {
                                        activeSession.passwordHash = null
                                        activeSession.passwordSalt = null
                                    }
                                }
                        ) {
                            Switch(
                                checked = activeSession.isPasswordProtected,
                                onCheckedChange = { isChecked ->
                                    activeSession.isPasswordProtected = isChecked
                                    if (!isChecked) {
                                        activeSession.passwordHash = null
                                        activeSession.passwordSalt = null
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.config_protect_password))
                        }

                        if (activeSession.isPasswordProtected) {
                            Spacer(modifier = Modifier.height(8.dp))
                            var inputPassword by rememberSaveable { mutableStateOf("") }
                            var confirmPassword by rememberSaveable { mutableStateOf("") }
                            var isPasswordVisible by rememberSaveable { mutableStateOf(false) }
                            var passwordSavedMsg by remember { mutableStateOf(false) }

                            var isInputFocused by remember { mutableStateOf(false) }
                            var isConfirmFocused by remember { mutableStateOf(false) }
                            var inputHasBeenFocused by remember { mutableStateOf(false) }
                            var inputDebounceTriggered by remember { mutableStateOf(false) }
                            var confirmHasBeenFocused by remember { mutableStateOf(false) }
                            var confirmDebounceTriggered by remember { mutableStateOf(false) }

                            val inputPasswordBringIntoViewRequester = remember { BringIntoViewRequester() }
                            val confirmPasswordBringIntoViewRequester = remember { BringIntoViewRequester() }

                            LaunchedEffect(isInputFocused) {
                                if (isInputFocused) {
                                    delay(250.milliseconds)
                                    inputPasswordBringIntoViewRequester.bringIntoView()
                                }
                            }

                            LaunchedEffect(isConfirmFocused) {
                                if (isConfirmFocused) {
                                    delay(250.milliseconds)
                                    confirmPasswordBringIntoViewRequester.bringIntoView()
                                }
                            }

                            LaunchedEffect(inputPassword) {
                                if (inputPassword.isNotEmpty()) {
                                    inputDebounceTriggered = false
                                    delay(900.milliseconds)
                                    inputDebounceTriggered = true
                                } else {
                                    inputDebounceTriggered = false
                                }
                            }

                            LaunchedEffect(confirmPassword) {
                                if (confirmPassword.isNotEmpty()) {
                                    confirmDebounceTriggered = false
                                    delay(900.milliseconds)
                                    confirmDebounceTriggered = true
                                } else {
                                    confirmDebounceTriggered = false
                                }
                            }

                            val hasSetPassword = !activeSession.passwordHash.isNullOrEmpty()
                            val isInputMaxLimit = inputPassword.length >= 10
                            val isConfirmMaxLimit = confirmPassword.length >= 10

                            val isActualCorrect = hasSetPassword && PasswordUtils.verifyPassword(
                                inputPassword,
                                activeSession.passwordSalt,
                                activeSession.passwordHash
                            )
                            val isActualIncorrect = hasSetPassword && inputPassword.isNotEmpty() && !isActualCorrect
                            val isInputFocusLost = inputHasBeenFocused && !isInputFocused
                            val showActualIncorrectError = isActualIncorrect && (isInputFocusLost || inputDebounceTriggered)

                            val isMismatch = !hasSetPassword && confirmPassword.isNotEmpty() && (confirmPassword != inputPassword)
                            val isConfirmFocusLost = confirmHasBeenFocused && !isConfirmFocused
                            val showMismatchError = isMismatch && (isConfirmFocusLost || confirmDebounceTriggered)

                            Text(
                                if (!hasSetPassword)
                                    stringResource(R.string.config_set_password_instruction)
                                else
                                    stringResource(R.string.config_change_password_instruction),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            val currentVisualTransformation = if (isPasswordVisible) VisualTransformation.None else PasswordVisualTransformation()

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewRequester(inputPasswordBringIntoViewRequester)
                            ) {
                                val isInputError = isInputMaxLimit || showActualIncorrectError
                                OutlinedTextField(
                                    value = inputPassword,
                                    onValueChange = { newValue ->
                                        if (newValue.all { char -> char.isDigit() }) {
                                            if (newValue.length <= 10) {
                                                inputPassword = newValue
                                                passwordSavedMsg = false
                                            }
                                        }
                                    },
                                    label = { Text(if (hasSetPassword) stringResource(R.string.config_current_password_label) else stringResource(R.string.password_field_label)) },
                                    singleLine = true,
                                    visualTransformation = currentVisualTransformation,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    isError = isInputError,
                                    trailingIcon = {
                                        IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                            Icon(
                                                imageVector = if (isPasswordVisible) AppIcons.VisibilityOff else AppIcons.Visibility,
                                                contentDescription = if (isPasswordVisible) stringResource(R.string.password_hide_desc) else stringResource(R.string.password_show_desc)
                                            )
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        errorContainerColor = Color.Transparent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { focusState ->
                                            if (focusState.isFocused) {
                                                inputHasBeenFocused = true
                                            }
                                            isInputFocused = focusState.isFocused
                                        }
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(24.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (isInputMaxLimit) {
                                        Text(
                                            stringResource(R.string.password_limit_reached),
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    } else if (showActualIncorrectError) {
                                        Text(
                                            stringResource(R.string.config_current_password_incorrect),
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewRequester(confirmPasswordBringIntoViewRequester)
                            ) {
                                val isConfirmError = showMismatchError || isConfirmMaxLimit
                                val isConfirmEnabled = if (hasSetPassword) {
                                    !isInputMaxLimit && isActualCorrect
                                } else {
                                    !isInputMaxLimit && inputPassword.isNotEmpty()
                                }
                                OutlinedTextField(
                                    value = confirmPassword,
                                    onValueChange = { newValue ->
                                        if (newValue.all { char -> char.isDigit() }) {
                                            if (newValue.length <= 10) {
                                                confirmPassword = newValue
                                                passwordSavedMsg = false
                                            }
                                        }
                                    },
                                    enabled = isConfirmEnabled,
                                    label = { Text(if (hasSetPassword) stringResource(R.string.config_new_password_label) else stringResource(R.string.config_confirm_password_label)) },
                                    singleLine = true,
                                    visualTransformation = currentVisualTransformation,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                    trailingIcon = {
                                        IconButton(onClick = { isPasswordVisible = !isPasswordVisible }) {
                                            Icon(
                                                imageVector = if (isPasswordVisible) AppIcons.VisibilityOff else AppIcons.Visibility,
                                                contentDescription = if (isPasswordVisible) stringResource(R.string.password_hide_desc) else stringResource(R.string.password_show_desc)
                                            )
                                        }
                                    },
                                    isError = isConfirmError,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = Color.Transparent,
                                        unfocusedContainerColor = Color.Transparent,
                                        errorContainerColor = Color.Transparent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { focusState ->
                                            if (focusState.isFocused) {
                                                confirmHasBeenFocused = true
                                            }
                                            isConfirmFocused = focusState.isFocused
                                        }
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(24.dp),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    if (isConfirmMaxLimit) {
                                        Text(
                                            stringResource(R.string.password_limit_reached),
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    } else if (showMismatchError) {
                                        Text(
                                            stringResource(R.string.config_passwords_do_not_match),
                                            color = MaterialTheme.colorScheme.error,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                val isButtonEnabled = if (hasSetPassword) {
                                    isActualCorrect && confirmPassword.isNotEmpty()
                                } else {
                                    inputPassword.isNotEmpty() && confirmPassword.isNotEmpty() && inputPassword == confirmPassword
                                }

                                Button(
                                    onClick = {
                                        if (hasSetPassword) {
                                            if (isActualCorrect && confirmPassword.isNotEmpty()) {
                                                val newSalt = PasswordUtils.generateSalt()
                                                val newHash = PasswordUtils.hashPassword(confirmPassword, newSalt)
                                                activeSession.passwordSalt = newSalt
                                                activeSession.passwordHash = newHash
                                                inputPassword = ""
                                                confirmPassword = ""
                                                passwordSavedMsg = true
                                                inputHasBeenFocused = false
                                                inputDebounceTriggered = false
                                                confirmHasBeenFocused = false
                                                confirmDebounceTriggered = false
                                            }
                                        } else {
                                            if (inputPassword.isNotEmpty() && inputPassword == confirmPassword) {
                                                val newSalt = PasswordUtils.generateSalt()
                                                val newHash = PasswordUtils.hashPassword(inputPassword, newSalt)
                                                activeSession.passwordSalt = newSalt
                                                activeSession.passwordHash = newHash
                                                inputPassword = ""
                                                confirmPassword = ""
                                                passwordSavedMsg = true
                                                inputHasBeenFocused = false
                                                inputDebounceTriggered = false
                                                confirmHasBeenFocused = false
                                                confirmDebounceTriggered = false
                                                coroutineScope.launch {
                                                    delay(50.milliseconds)
                                                    val deltaY = securityTitleWindowY - scrollContainerWindowY
                                                    val targetScroll = (scrollState.value + deltaY).toInt().coerceAtLeast(0)
                                                    scrollState.animateScrollTo(targetScroll)
                                                }
                                            }
                                        }
                                    },
                                    enabled = isButtonEnabled,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(if (hasSetPassword) stringResource(R.string.config_btn_change) else stringResource(R.string.btn_save))
                                }

                                if (passwordSavedMsg) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        stringResource(R.string.config_password_updated_toast),
                                        color = MaterialTheme.colorScheme.primary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                    }

                    // Maintenance
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(stringResource(R.string.config_maintenance_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                UserActionTracker.trackAction("Ver historial de errores")
                                onNavigateToErrorHistory()
                            }
                        ) {
                            Text(stringResource(R.string.config_view_error_history))
                        }
                    }

                    // Language
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(stringResource(R.string.config_language_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))

                        AppLanguage.entries.forEach { language ->
                            val isSelected = activeSession.appLanguage == language
                            val languageName = stringResource(language.nameResId)
                            val itemText = "${language.flagEmoji} $languageName"
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = {
                                        UserActionTracker.trackAction("Seleccionar idioma ${language.displayName}")
                                        activeSession.appLanguage = language
                                    }
                                )
                                Text(
                                    text = itemText,
                                    modifier = Modifier.clickable {
                                        UserActionTracker.trackAction("Seleccionar idioma ${language.displayName}")
                                        activeSession.appLanguage = language
                                    }
                                )
                            }
                        }
                    }

                    // About
                    Column {
                        HorizontalDivider()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(stringResource(R.string.config_about_title), style = MaterialTheme.typography.titleLarge)
                        Spacer(modifier = Modifier.height(8.dp))

                        val versionText = AppVersion.getVersionText()
                        val fullVersionStr = stringResource(R.string.config_version_format, versionText)
                        val fullLicenseStr = stringResource(R.string.config_license)
                        val fullAuthorStr = stringResource(R.string.config_author)

                        Text(
                            fullVersionStr,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    copyToClipboard(clipboard, coroutineScope, context, fullVersionStr)
                                }
                                .padding(vertical = 4.dp)
                        )
                        Text(
                            fullLicenseStr,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    copyToClipboard(clipboard, coroutineScope, context, fullLicenseStr)
                                }
                                .padding(vertical = 4.dp)
                        )
                        Text(
                            fullAuthorStr,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    copyToClipboard(clipboard, coroutineScope, context, fullAuthorStr)
                                }
                                .padding(vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(48.dp))
            }
        }

        if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text(stringResource(R.string.config_unsaved_changes_title)) },
            text = { Text(stringResource(R.string.config_unsaved_changes_text)) },
            confirmButton = {
                TextButton(onClick = {
                    focusManager.clearFocus()
                    if (BuildConfig.DEBUG) Log.d("ConfigScreen", "Dialog Save clicked")
                    activeSession.isSaved = true
                    onSave(activeSession.toAppConfig())
                    Toast.makeText(context, configSavedToast, Toast.LENGTH_SHORT).show()
                    showUnsavedDialog = false
                }) {
                    Text(stringResource(R.string.btn_save))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        focusManager.clearFocus()
                        if (BuildConfig.DEBUG) Log.d("ConfigScreen", "Dialog Discard clicked")
                        showUnsavedDialog = false
                        onClose()
                    }) {
                        Text(stringResource(R.string.btn_discard))
                    }
                    TextButton(onClick = {
                        focusManager.clearFocus()
                        showUnsavedDialog = false
                    }) {
                        Text(stringResource(R.string.btn_cancel))
                    }
                }
            }
        )
    }
    }
}

private fun isProviderCategoryOrNumeric(volume: String, path: String): Boolean {
    val categories = setOf("image", "video", "audio", "document", "msf", "media")
    if (categories.contains(volume.lowercase())) return true
    if (path.all { it.isDigit() }) return true
    return false
}

private fun isRandomIdString(str: String): Boolean {
    val s = str.trim()
    if (s.isEmpty()) return true
    if (s.all { it.isDigit() }) return true
    if (s.contains(':') || s.contains('/')) {
        val parts = s.split(':', '/')
        if (parts.size == 2 && setOf("image", "video", "audio", "document", "msf", "media").contains(parts[0].lowercase()) && parts[1].all { it.isDigit() }) {
            return true
        }
    }
    return false
}

private fun formatStoragePath(context: Context, path: String): String {
    val internalStorageLabel = context.getString(R.string.config_internal_storage)
    val externalStoragePath = Environment.getExternalStorageDirectory().path
    val externalStorageAbsPath = Environment.getExternalStorageDirectory().absolutePath
    var clean = path
    if (clean.startsWith(externalStoragePath)) {
        clean = internalStorageLabel + clean.substring(externalStoragePath.length)
    } else if (clean.startsWith(externalStorageAbsPath)) {
        clean = internalStorageLabel + clean.substring(externalStorageAbsPath.length)
    } else if (clean.startsWith("/storage/emulated/0")) {
        clean = internalStorageLabel + clean.substring("/storage/emulated/0".length)
    } else if (clean.startsWith("0/")) {
        clean = "$internalStorageLabel/" + clean.substring(2)
    }
    return clean.replace("//", "/")
}

internal fun formatPathForDisplay(
    context: Context,
    uriString: String?
): String {
    if (uriString.isNullOrEmpty()) return context.getString(R.string.none)

    val internalStorageLabel = context.getString(R.string.config_internal_storage)

    val directPath = if (uriString.startsWith("file://")) {
        try { uriString.toUri().path ?: uriString.substringAfter("file://") } catch (_: Exception) { uriString.substringAfter("file://") }
    } else {
        uriString
    }

    if (!directPath.startsWith("content:")) {
        return formatStoragePath(context, directPath)
    }

    try {
        val uri = uriString.toUri()
        var displayName: String? = null

        // Safe query for DISPLAY_NAME
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx != -1) {
                        displayName = cursor.getString(idx)
                    }
                }
            }
        } catch (_: Exception) {}

        var resolvedUri = uri
        if (DocumentsContract.isDocumentUri(context, uri)) {
            if ("com.android.providers.media.documents" == uri.authority) {
                try {
                    val docId = DocumentsContract.getDocumentId(uri)
                    val split = docId.split(":")
                    if (split.size >= 2) {
                        val type = split[0]
                        val id = split[1]
                        val baseUri = when (type) {
                            "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                            "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                            else -> null
                        }
                        if (baseUri != null) resolvedUri = Uri.withAppendedPath(baseUri, id)
                    }
                } catch (_: Exception) {}
            }
        }

        if (displayName.isNullOrEmpty() && resolvedUri != uri) {
            try {
                context.contentResolver.query(resolvedUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx != -1) {
                            displayName = cursor.getString(idx)
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        var dataPath: String? = null
        var relativePath: String? = null

        try {
            context.contentResolver.query(resolvedUri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    if (idx != -1) {
                        dataPath = cursor.getString(idx)
                    }
                }
            }
        } catch (_: Exception) {}

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                context.contentResolver.query(resolvedUri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                        if (idx != -1) {
                            relativePath = cursor.getString(idx)
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        if (!dataPath.isNullOrEmpty()) {
            return formatStoragePath(context, dataPath)
        }

        if (!relativePath.isNullOrEmpty()) {
            val cleanRel = formatStoragePath(context, relativePath.trim('/'))
            return if (!displayName.isNullOrEmpty()) {
                "$cleanRel/$displayName".replace("//", "/")
            } else {
                cleanRel
            }
        }

        var docId: String? = null
        try {
            if (DocumentsContract.isDocumentUri(context, uri)) {
                docId = DocumentsContract.getDocumentId(uri)
            } else {
                try {
                    docId = DocumentsContract.getTreeDocumentId(uri)
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}

        if (docId == null) {
            val decodedUri = Uri.decode(uriString)
            if (decodedUri.contains("primary:")) {
                docId = "primary:" + decodedUri.substringAfter("primary:")
            } else if (decodedUri.contains("raw:")) {
                docId = "raw:" + decodedUri.substringAfter("raw:")
            }
        }

        if (docId != null) {
            if (docId.startsWith("primary:")) {
                val subPath = docId.substringAfter("primary:").trim('/')
                return if (subPath.isEmpty()) internalStorageLabel else "$internalStorageLabel/$subPath"
            } else if (docId.startsWith("raw:")) {
                return formatStoragePath(context, docId.substringAfter("raw:"))
            } else if (docId.contains(":")) {
                val volume = docId.substringBefore(":")
                val subPath = docId.substringAfter(":").trim('/')
                if (volume.equals("primary", ignoreCase = true)) {
                    return if (subPath.isEmpty()) internalStorageLabel else "$internalStorageLabel/$subPath"
                } else if (!isProviderCategoryOrNumeric(volume, subPath)) {
                    return if (subPath.isEmpty()) volume else "$volume/$subPath"
                }
            }
        }

        if (!displayName.isNullOrEmpty() && !isRandomIdString(displayName)) {
            return displayName
        }

        val decoded = Uri.decode(uriString)
        if (decoded.contains("primary:")) {
            val sub = decoded.substringAfter("primary:").substringBefore("?").substringBefore("#").trim('/')
            return if (sub.isEmpty()) internalStorageLabel else "$internalStorageLabel/$sub"
        }

        val segments = decoded.split("/").filter { it.isNotEmpty() }
        val lastSegment = segments.lastOrNull()
        if (lastSegment != null && !isRandomIdString(lastSegment)) {
            return lastSegment
        }

        if (!displayName.isNullOrEmpty()) {
            return displayName
        }

        return decoded
    } catch (_: Exception) {}

    return Uri.decode(uriString)
}

private fun copyToClipboard(
    clipboard: androidx.compose.ui.platform.Clipboard,
    scope: kotlinx.coroutines.CoroutineScope,
    context: Context,
    text: String,
    label: String = "Selfie"
) {
    scope.launch {
        val clip = ClipData.newPlainText(label, text)
        clipboard.setClipEntry(androidx.compose.ui.platform.ClipEntry(clip))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(context, "Copiado al portapapeles", Toast.LENGTH_SHORT).show()
        }
    }
}

private fun getImageDimensions(
    context: Context,pathOrUri: String?): Pair<Int, Int>? {
    if (pathOrUri.isNullOrBlank()) return null
    return try {
        val uri = pathOrUri.toUri()
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        var decoded = false
        if (uri.scheme == "content" || uri.scheme == "file") {
            try {
                context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    BitmapFactory.decodeStream(inputStream, null, options)
                    decoded = options.outWidth > 0 && options.outHeight > 0
                }
            } catch (_: Exception) {}
        }
        if (!decoded) {
            val filePath = if (uri.scheme == "file") uri.path else pathOrUri
            if (!filePath.isNullOrBlank()) {
                BitmapFactory.decodeFile(filePath, options)
            }
        }
        if (options.outWidth > 0 && options.outHeight > 0) {
            Pair(options.outWidth, options.outHeight)
        } else null
    } catch (e: Exception) {
        null
    }
}

private fun openFolder(
    context: Context,path: String?) {
    if (path.isNullOrEmpty()) {
        showErrorToast(context, context.getString(R.string.config_err_no_folder_selected), isLongDuration = false)
        return
    }

    UserActionTracker.trackAction("Abrir carpeta de destino")

    val intentsToTry = mutableListOf<Intent>()

    if (path.startsWith("content://")) {
        val uri = path.toUri()
        val isTree = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            DocumentsContract.isTreeUri(uri)
        } else {
            uri.path?.contains("/tree/") == true
        }
        if (isTree) {
            try {
                val docId = DocumentsContract.getTreeDocumentId(uri)
                val docUri = DocumentsContract.buildDocumentUriUsingTree(uri, docId)
                intentsToTry.add(Intent("android.provider.action.BROWSE").apply {
                    setData(docUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                intentsToTry.add(Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                intentsToTry.add(Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(docUri, "resource/folder")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                intentsToTry.add(Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(docUri, "*/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            } catch (e: Exception) {
                ErrorLogger.log("Error al construir URI de árbol: ${e.message}")
            }
        }
        intentsToTry.add(Intent("android.provider.action.BROWSE").apply {
            setData(uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        intentsToTry.add(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, DocumentsContract.Document.MIME_TYPE_DIR)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        intentsToTry.add(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "resource/folder")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        intentsToTry.add(Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    } else {
        val file = File(path)
        if (!file.exists()) {
            try {
                file.mkdirs()
            } catch (e: Exception) {
                ErrorLogger.log("Error al crear carpeta antes de abrir: ${e.message}")
            }
        }

        val externalStoragePath = Environment.getExternalStorageDirectory().path
        val externalStorageAbsPath = Environment.getExternalStorageDirectory().absolutePath

        if (path.startsWith(externalStoragePath) || path.startsWith(externalStorageAbsPath)) {
            val relativePath = path
                .removePrefix(externalStoragePath)
                .removePrefix(externalStorageAbsPath)
                .removePrefix("/")
            val docId = if (relativePath.isEmpty()) "primary:" else "primary:$relativePath"
            val docUri = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", docId)
            val treeUri = DocumentsContract.buildTreeDocumentUri("com.android.externalstorage.documents", docId)

            intentsToTry.add(Intent("android.provider.action.BROWSE").apply {
                setData(docUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            intentsToTry.add(Intent("android.provider.action.BROWSE").apply {
                setData(treeUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            intentsToTry.add(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(docUri, DocumentsContract.Document.MIME_TYPE_DIR)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            intentsToTry.add(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(treeUri, DocumentsContract.Document.MIME_TYPE_DIR)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            intentsToTry.add(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(docUri, "resource/folder")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            intentsToTry.add(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(docUri, "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            })
        }
    }

    val knownFileManagerPackages = listOf(
        "com.sec.android.app.myfiles",
        "com.google.android.apps.nfiles",
        "com.google.android.documentsui",
        "com.android.documentsui",
        "com.mi.android.globalFileexplorer",
        "com.coloros.filemanager",
        "com.motorola.filemanager"
    )

    for (pkg in knownFileManagerPackages) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            intentsToTry.add(launchIntent)
        }
    }

    var success = false
    for (intent in intentsToTry) {
        try {
            context.startActivity(intent)
            success = true
            break
        } catch (e: Exception) {
            // Try next intent
        }
    }

    if (!success) {
        ErrorLogger.log("No se pudo abrir la carpeta $path")
        showErrorToast(context, "No se encontró una app para abrir la carpeta", isLongDuration = false)
    }
}

/**
 * Paths that must never lose their persisted URI grant: the ones currently
 * saved, the ones being edited in the configuration session, and the newly
 * selected [newUri].
 */
private fun referencedConfigPaths(
    initialConfig: AppConfig,
    session: ConfigSessionState,
    newUri: Uri
): List<String> = listOfNotNull(
    initialConfig.frontPath,
    initialConfig.captureBoxPath,
    initialConfig.destinationPath,
    session.frontPath,
    session.captureBoxPath,
    session.destinationPath,
    newUri.toString()
)

/**
 * Takes persisted access to [newUri] and removes persisted grants that are no
 * longer referenced by any configuration path.
 *
 * Grants for previously saved paths are deliberately kept: the user may still
 * discard the configuration screen, in which case those paths remain active.
 * They are cleaned up on a later selection, once they are truly unused.
 *
 * Returns true when the new path can be used (its grant was taken, or no grant
 * is required). Returning false means the caller must keep the previous path:
 * otherwise the new selection would become unreadable after a restart.
 */
private fun updatePersistableUriPermission(
    context: Context,
    newUri: Uri,
    modeFlags: Int,
    label: String,
    pathsToKeep: Collection<String?>
): Boolean {
    val keep = pathsToKeep
        .filterNotNull()
        .filter { it.isNotEmpty() }
        .toSet()

    // Persisted grants belong to URIs, not to configuration fields. Only the
    // URIs still referenced by the (saved or in-progress) configuration must be
    // kept; everything else is a leftover from a previous selection. Clearing
    // those leftovers keeps the finite platform quota of persisted grants from
    // filling up, which would make future grants fail silently.
    pruneStalePersistedPermissions(context, keep, label)

    if (newUri.scheme != "content") {
        return true
    }

    if (!takePersistableUriPermission(context, newUri, modeFlags, label)) {
        ErrorLogger.log("No se pudo conservar el permiso de $label; se mantiene la selección anterior")
        return false
    }
    return true
}

private fun pruneStalePersistedPermissions(
    context: Context,
    pathsToKeep: Set<String>,
    label: String
) {
    context.contentResolver.persistedUriPermissions.toList().forEach { permission ->
        if (permission.uri.toString() in pathsToKeep) return@forEach
        val flags = (if (permission.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or
                (if (permission.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
        if (flags == 0) return@forEach
        try {
            context.contentResolver.releasePersistableUriPermission(permission.uri, flags)
        } catch (e: Exception) {
            ErrorLogger.log("Error al liberar permisos antiguos de $label: ${e.message}")
            e.printStackTrace()
        }
    }
}

private fun takePersistableUriPermission(
    context: Context,
    uri: Uri,
    modeFlags: Int,
    label: String
): Boolean {
    return try {
        context.contentResolver.takePersistableUriPermission(uri, modeFlags)
        true
    } catch (e: Exception) {
        ErrorLogger.log("Error al tomar permisos de $label: ${e.message}")
        e.printStackTrace()
        false
    }
}
