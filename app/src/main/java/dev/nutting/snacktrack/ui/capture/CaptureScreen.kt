package dev.nutting.snacktrack.ui.capture

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.nutting.snacktrack.data.local.entity.Meal
import dev.nutting.snacktrack.data.local.entity.ProductEntity
import dev.nutting.snacktrack.data.preferences.ProviderType
import kotlinx.coroutines.delay
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CaptureScreen(
    viewModel: CaptureViewModel,
    onNavigateBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val session = state.captureSession

    // Navigate back when ViewModel signals
    LaunchedEffect(Unit) {
        viewModel.navigateBack.collect {
            onNavigateBack()
        }
    }

    // Show capture count badge briefly after each capture
    var showBadge by remember { mutableStateOf(false) }
    LaunchedEffect(state.lastCaptureTimestamp) {
        if (state.lastCaptureTimestamp != null) {
            showBadge = true
            delay(1500)
            showBadge = false
        }
    }

    // Flash overlay on capture
    var showFlash by remember { mutableStateOf(false) }
    LaunchedEffect(state.lastCaptureTimestamp) {
        if (state.lastCaptureTimestamp != null) {
            showFlash = true
            delay(150)
            showFlash = false
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let { error ->
            snackbarHostState.showSnackbar(
                message = error,
                duration = SnackbarDuration.Short,
            )
            viewModel.dismissError()
        }
    }

    // Serving quantity prompt for matched known products
    state.matchedProduct?.let { product ->
        ServingPromptDialog(
            product = product,
            onConfirm = { servings -> viewModel.confirmMatchedProduct(servings) },
            onDismiss = { viewModel.dismissMatchedProduct() },
        )
    }

    val stepNumber = when (session.step) {
        CaptureStep.BARCODE_SCAN -> 1
        CaptureStep.PRODUCT_IMAGE -> 2
        CaptureStep.NUTRITION_IMAGE -> 3
    }

    val stepTitle = when (session.step) {
        CaptureStep.BARCODE_SCAN -> "Scan Barcode"
        CaptureStep.PRODUCT_IMAGE -> "Product Photo"
        CaptureStep.NUTRITION_IMAGE -> "Nutrition Label"
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stepTitle)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "$stepNumber/3",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.semantics {
                                contentDescription = "Step $stepNumber of 3"
                            },
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (session.step == CaptureStep.BARCODE_SCAN) {
                                onNavigateBack()
                            } else {
                                viewModel.onBackPressed()
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Go back")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (hasCameraPermission) {
                StepCameraView(
                    step = session.step,
                    onBarcodeDetected = { rawValue, format ->
                        viewModel.onBarcodeDetected(rawValue, format)
                    },
                    onImageCaptured = { uri ->
                        // Haptic feedback
                        try {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                val vibratorManager = context.getSystemService(VibratorManager::class.java)
                                vibratorManager?.defaultVibrator?.vibrate(
                                    VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE)
                                )
                            } else {
                                @Suppress("DEPRECATION")
                                val vibrator = context.getSystemService(Vibrator::class.java)
                                vibrator?.vibrate(
                                    VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE)
                                )
                            }
                        } catch (_: Exception) { }

                        when (session.step) {
                            CaptureStep.PRODUCT_IMAGE -> viewModel.onProductImageCaptured(uri, context)
                            CaptureStep.NUTRITION_IMAGE -> viewModel.onNutritionImageCaptured(uri, context)
                            else -> { }
                        }
                    },
                    onSkipBarcode = { viewModel.onSkipBarcode() },
                )

                // Shutter flash overlay
                AnimatedVisibility(
                    visible = showFlash,
                    enter = fadeIn(animationSpec = tween(50)),
                    exit = fadeOut(animationSpec = tween(150)),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.7f)),
                    )
                }

                // Day/Meal/Provider+Model selector overlay (only for image capture steps)
                if (session.step != CaptureStep.BARCODE_SCAN) {
                    CaptureOverlaySelector(
                        selectedDate = state.selectedDate,
                        selectedMeal = state.selectedMeal,
                        selectedModel = state.selectedModel,
                        selectedProvider = state.selectedProvider,
                        ocrEnabled = state.ocrEnabled,
                        gpuOffloadPercent = state.gpuOffloadPercent,
                        captureResolution = state.captureResolution,
                        providerModelOptions = state.providerModelOptions,
                        onDateSelected = { viewModel.setDate(it) },
                        onMealSelected = { viewModel.setMeal(it) },
                        onProviderModelSelected = { viewModel.setProviderModel(it) },
                        onOcrToggled = { viewModel.setOcrEnabled(it) },
                        onGpuOffloadSelected = { viewModel.setGpuOffloadPercent(it) },
                        onCaptureResolutionSelected = { viewModel.setCaptureResolution(it) },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp),
                    )
                }

                // Capture count badge
                AnimatedVisibility(
                    visible = showBadge && state.captureCount > 0,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 40.dp, end = 16.dp),
                ) {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Text(
                            "${state.captureCount}",
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            } else {
                Text(
                    "Camera permission is required to scan labels.",
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

@Composable
private fun StepCameraView(
    step: CaptureStep,
    onBarcodeDetected: (String, Int) -> Unit,
    onImageCaptured: (Uri) -> Unit,
    onSkipBarcode: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val imageCapture = remember { ImageCapture.Builder().build() }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }

    DisposableEffect(step) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        var cameraProvider: ProcessCameraProvider? = null

        cameraProviderFuture.addListener({
            cameraProvider = cameraProviderFuture.get()
            val preview = androidx.camera.core.Preview.Builder().build().also {
                previewView?.let { pv -> it.surfaceProvider = pv.surfaceProvider }
            }

            try {
                cameraProvider?.unbindAll()

                if (step == CaptureStep.BARCODE_SCAN) {
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                        .also { analysis ->
                            analysis.setAnalyzer(cameraExecutor, BarcodeAnalyzer(onBarcodeDetected))
                        }
                    cameraProvider?.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageAnalysis,
                    )
                } else {
                    cameraProvider?.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        imageCapture,
                    )
                }
            } catch (_: Exception) { }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            cameraProvider?.unbindAll()
        }
    }

    // Clean up executor when leaving composition
    DisposableEffect(Unit) {
        onDispose {
            cameraExecutor.shutdown()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                PreviewView(ctx).also { previewView = it }
            },
            modifier = Modifier.fillMaxSize(),
        )

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                (slideInHorizontally { it } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it } + fadeOut())
            },
            modifier = Modifier.fillMaxSize(),
            label = "StepTransition",
        ) { currentStep ->
            Box(modifier = Modifier.fillMaxSize()) {
                when (currentStep) {
                    CaptureStep.BARCODE_SCAN -> {
                        BarcodeViewfinderOverlay()

                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                "Point camera at barcode",
                                style = MaterialTheme.typography.bodyLarge,
                                color = Color.White,
                                modifier = Modifier
                                    .background(
                                        Color.Black.copy(alpha = 0.5f),
                                        RoundedCornerShape(8.dp),
                                    )
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .semantics { contentDescription = "Point camera at barcode" },
                            )

                            Spacer(Modifier.height(16.dp))

                            TextButton(
                                onClick = onSkipBarcode,
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = Color.White,
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .semantics { contentDescription = "Skip barcode scanning" },
                            ) {
                                Text("Skip", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }

                    CaptureStep.PRODUCT_IMAGE, CaptureStep.NUTRITION_IMAGE -> {
                        val instructionText = if (currentStep == CaptureStep.PRODUCT_IMAGE) {
                            "Take photo of product front"
                        } else {
                            "Take photo of nutrition facts"
                        }

                        Text(
                            instructionText,
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 100.dp)
                                .background(
                                    Color.Black.copy(alpha = 0.5f),
                                    RoundedCornerShape(8.dp),
                                )
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .semantics { contentDescription = instructionText },
                        )

                        FloatingActionButton(
                            onClick = {
                                val file = File(context.cacheDir, "capture_${System.currentTimeMillis()}.jpg")
                                val outputOptions = ImageCapture.OutputFileOptions.Builder(file).build()
                                imageCapture.takePicture(
                                    outputOptions,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                                            onImageCaptured(Uri.fromFile(file))
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            // Handled by ViewModel error state
                                        }
                                    },
                                )
                            },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 32.dp)
                                .semantics { contentDescription = "Capture photo" },
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = null,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BarcodeViewfinderOverlay() {
    val overlayColor = Color.Black.copy(alpha = 0.5f)
    val cornerColor = Color.White

    Canvas(modifier = Modifier.fillMaxSize()) {
        val viewfinderWidth = size.width * 0.75f
        val viewfinderHeight = viewfinderWidth * 0.5f
        val left = (size.width - viewfinderWidth) / 2
        val top = (size.height - viewfinderHeight) / 2

        // Draw semi-transparent overlay with clear window
        val path = Path().apply {
            addRect(Rect(0f, 0f, size.width, size.height))
            addRoundRect(
                RoundRect(
                    left = left,
                    top = top,
                    right = left + viewfinderWidth,
                    bottom = top + viewfinderHeight,
                    cornerRadius = CornerRadius(16f, 16f),
                )
            )
        }
        clipPath(path, ClipOp.Difference) {
            // This is intentionally empty — we clip out the viewfinder window
        }
        drawRect(overlayColor)

        // Draw corner markers
        val cornerLen = 30f
        val cornerStroke = 4f

        // Top-left
        drawLine(cornerColor, Offset(left, top + cornerLen), Offset(left, top), strokeWidth = cornerStroke)
        drawLine(cornerColor, Offset(left, top), Offset(left + cornerLen, top), strokeWidth = cornerStroke)
        // Top-right
        drawLine(cornerColor, Offset(left + viewfinderWidth - cornerLen, top), Offset(left + viewfinderWidth, top), strokeWidth = cornerStroke)
        drawLine(cornerColor, Offset(left + viewfinderWidth, top), Offset(left + viewfinderWidth, top + cornerLen), strokeWidth = cornerStroke)
        // Bottom-left
        drawLine(cornerColor, Offset(left, top + viewfinderHeight - cornerLen), Offset(left, top + viewfinderHeight), strokeWidth = cornerStroke)
        drawLine(cornerColor, Offset(left, top + viewfinderHeight), Offset(left + cornerLen, top + viewfinderHeight), strokeWidth = cornerStroke)
        // Bottom-right
        drawLine(cornerColor, Offset(left + viewfinderWidth - cornerLen, top + viewfinderHeight), Offset(left + viewfinderWidth, top + viewfinderHeight), strokeWidth = cornerStroke)
        drawLine(cornerColor, Offset(left + viewfinderWidth, top + viewfinderHeight - cornerLen), Offset(left + viewfinderWidth, top + viewfinderHeight), strokeWidth = cornerStroke)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CaptureOverlaySelector(
    selectedDate: LocalDate,
    selectedMeal: Meal,
    selectedModel: String,
    selectedProvider: ProviderType?,
    ocrEnabled: Boolean,
    gpuOffloadPercent: Int,
    captureResolution: Int,
    providerModelOptions: List<ProviderModelOption>,
    onDateSelected: (LocalDate) -> Unit,
    onMealSelected: (Meal) -> Unit,
    onProviderModelSelected: (ProviderModelOption) -> Unit,
    onOcrToggled: (Boolean) -> Unit,
    onGpuOffloadSelected: (Int) -> Unit,
    onCaptureResolutionSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showDateMenu by remember { mutableStateOf(false) }
    var showMealMenu by remember { mutableStateOf(false) }
    var showModelMenu by remember { mutableStateOf(false) }
    var showGpuMenu by remember { mutableStateOf(false) }
    var showResMenu by remember { mutableStateOf(false) }

    val today = LocalDate.now()
    val dateLabel = when (selectedDate) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> selectedDate.format(DateTimeFormatter.ofPattern("MMM d"))
    }

    val providerPrefix = when (selectedProvider) {
        ProviderType.REMOTE -> "Remote"
        ProviderType.LOCAL -> "Local"
        null -> ""
    }
    val modelChipLabel = if (selectedModel.isNotEmpty() && providerPrefix.isNotEmpty()) {
        "$providerPrefix: $selectedModel"
    } else {
        "Select model"
    }

    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box {
            AssistChip(
                onClick = { showDateMenu = true },
                label = { Text(dateLabel) },
                modifier = Modifier.semantics { contentDescription = "Select date: $dateLabel" },
            )
            DropdownMenu(
                expanded = showDateMenu,
                onDismissRequest = { showDateMenu = false },
            ) {
                DropdownMenuItem(
                    text = { Text("Today") },
                    onClick = { onDateSelected(today); showDateMenu = false },
                )
                DropdownMenuItem(
                    text = { Text("Yesterday") },
                    onClick = { onDateSelected(today.minusDays(1)); showDateMenu = false },
                )
                DropdownMenuItem(
                    text = { Text(today.minusDays(2).format(DateTimeFormatter.ofPattern("EEE, MMM d"))) },
                    onClick = { onDateSelected(today.minusDays(2)); showDateMenu = false },
                )
            }
        }

        Box {
            AssistChip(
                onClick = { showMealMenu = true },
                label = { Text(selectedMeal.displayName()) },
                modifier = Modifier.semantics { contentDescription = "Select meal: ${selectedMeal.displayName()}" },
            )
            DropdownMenu(
                expanded = showMealMenu,
                onDismissRequest = { showMealMenu = false },
            ) {
                Meal.entries.forEach { meal ->
                    DropdownMenuItem(
                        text = { Text(meal.displayName()) },
                        onClick = { onMealSelected(meal); showMealMenu = false },
                    )
                }
            }
        }

        Box {
            AssistChip(
                onClick = { showModelMenu = true },
                label = {
                    Text(
                        modelChipLabel,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                },
                modifier = Modifier.semantics { contentDescription = "Select model: $modelChipLabel" },
            )
            DropdownMenu(
                expanded = showModelMenu,
                onDismissRequest = { showModelMenu = false },
            ) {
                val remoteOptions = providerModelOptions.filter { it.provider == ProviderType.REMOTE }
                val localOptions = providerModelOptions.filter { it.provider == ProviderType.LOCAL }

                if (remoteOptions.isNotEmpty()) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Remote Server",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = {},
                        enabled = false,
                    )
                    remoteOptions.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    option.modelName,
                                    color = if (option.enabled) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            },
                            onClick = {
                                if (option.enabled) {
                                    onProviderModelSelected(option)
                                    showModelMenu = false
                                }
                            },
                            enabled = option.enabled,
                        )
                    }
                }

                if (remoteOptions.isNotEmpty() && localOptions.isNotEmpty()) {
                    HorizontalDivider()
                }

                if (localOptions.isNotEmpty()) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "On-Device Model",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = {},
                        enabled = false,
                    )
                    localOptions.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    option.modelName,
                                    color = if (option.enabled) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            },
                            onClick = {
                                if (option.enabled) {
                                    onProviderModelSelected(option)
                                    showModelMenu = false
                                }
                            },
                            enabled = option.enabled,
                        )
                    }
                }
            }
        }

        FilterChip(
            selected = ocrEnabled,
            onClick = { onOcrToggled(!ocrEnabled) },
            label = { Text("OCR") },
            modifier = Modifier.semantics { contentDescription = if (ocrEnabled) "OCR enabled" else "OCR disabled" },
        )

        if (selectedProvider == ProviderType.LOCAL) {
            Box {
                AssistChip(
                    onClick = { showGpuMenu = true },
                    label = { Text("GPU $gpuOffloadPercent%") },
                    modifier = Modifier.semantics { contentDescription = "GPU offload: $gpuOffloadPercent%" },
                )
                DropdownMenu(
                    expanded = showGpuMenu,
                    onDismissRequest = { showGpuMenu = false },
                ) {
                    listOf(50, 60, 70, 80, 90, 100).forEach { pct ->
                        DropdownMenuItem(
                            text = { Text("$pct%") },
                            onClick = { onGpuOffloadSelected(pct); showGpuMenu = false },
                        )
                    }
                }
            }
        }

        Box {
            AssistChip(
                onClick = { showResMenu = true },
                label = { Text("${captureResolution}px") },
                modifier = Modifier.semantics { contentDescription = "Capture resolution: ${captureResolution}px" },
            )
            DropdownMenu(
                expanded = showResMenu,
                onDismissRequest = { showResMenu = false },
            ) {
                listOf(512, 768, 1024).forEach { res ->
                    DropdownMenuItem(
                        text = { Text("${res}px") },
                        onClick = { onCaptureResolutionSelected(res); showResMenu = false },
                    )
                }
            }
        }
    }
}

@Composable
private fun ServingPromptDialog(
    product: ProductEntity,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    var servingsText by remember { mutableStateOf("1") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(product.productName.ifEmpty { "Unknown Product" }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Per serving: ${product.calories} cal · P %.1fg · C %.1fg · F %.1fg".format(
                        product.proteinGrams,
                        product.carbsGrams,
                        product.fatGrams,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (product.servingSize != null) {
                    Text(
                        text = "Serving size: ${product.servingSize}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = servingsText,
                    onValueChange = { servingsText = it },
                    label = { Text("Servings") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val servings = servingsText.toDoubleOrNull()
                    if (servings != null && servings > 0) {
                        onConfirm(servings)
                    }
                },
            ) {
                Text("Confirm")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

private fun Meal.displayName(): String = when (this) {
    Meal.BREAKFAST -> "Breakfast"
    Meal.LUNCH -> "Lunch"
    Meal.DINNER -> "Dinner"
    Meal.SNACK -> "Snack"
}
