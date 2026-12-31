package com.example.ui.screens.pdftools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.data.local.DocumentEntity
import com.example.data.pdf.PdfInspectResult
import com.example.data.pdf.PdfSavedSignaturesStore
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolOutput
import com.example.data.pdf.PdfToolsEngine
import com.example.data.pdf.SignatureAsset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private enum class SignFlowStep {
    PICK,
    WORKSPACE,
    DRAW,
    GALLERY_CROP,
    PROCESSING,
    RESULT,
    ERROR
}

/**
 * Complete offline precision Sign PDF flow:
 * 1. Bottom sheet with "Draw signature" and "Upload from gallery" (zero-permission Photo Picker)
 * 2. Smooth anti-aliased Draw canvas or Gallery crop + white-background removal
 * 3. Precision placement workspace with arrow pad (1pt / 0.1pt fine mode), +/-5% size, rotate,
 *    snap guides, page picker ("Page X / Y"), Undo/Redo, Apply page/all
 * 4. Saves to a brand-new PDF via PdfBox-Android with exact CropBox/rotation mapping and
 *    verifies the output opens in Android's PdfRenderer afterward.
 */
@Composable
fun PdfSignToolScreen(
    libraryPdfs: List<DocumentEntity>,
    initialDocument: DocumentEntity?,
    initialPageIndex: Int = 0,
    onOpenOutput: (PdfToolOutput) -> Unit,
    onRegisterOutput: (PdfToolOutput) -> Unit,
    onShareOutput: (PdfToolOutput) -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceUri by remember { mutableStateOf(initialDocument?.let { Uri.parse(it.uriString) }) }
    var sourceName by remember { mutableStateOf(initialDocument?.displayName.orEmpty()) }
    var defaultOutputName by remember {
        mutableStateOf(
            initialDocument?.displayName?.removeSuffix(".pdf")?.removeSuffix(".PDF")
                ?.let { "${it}_signed" } ?: "Jupitorx_Signed"
        )
    }
    var totalPages by remember { mutableIntStateOf((initialDocument?.totalPages ?: 0).coerceAtLeast(0)) }

    var session by remember {
        mutableStateOf(
            PdfSignSessionState(
                totalPages = (initialDocument?.totalPages ?: 1).coerceAtLeast(1),
                initialPageIndex = initialPageIndex
            )
        )
    }

    var step by remember {
        mutableStateOf(if (initialDocument != null) SignFlowStep.WORKSPACE else SignFlowStep.PICK)
    }
    var showSignOptionSheet by remember { mutableStateOf(initialDocument != null) }
    var openedSheetFromEmpty by remember { mutableStateOf(initialDocument != null) }
    var pickedGalleryUri by remember { mutableStateOf<Uri?>(null) }

    var showLibraryPicker by remember { mutableStateOf(false) }
    var savedSignatures by remember { mutableStateOf<List<SignatureAsset>>(emptyList()) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Preparing PDF…") }
    var resultOutput by remember { mutableStateOf<PdfToolOutput?>(null) }
    var errorMessage by remember { mutableStateOf("") }
    var errorLocked by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    val loadPdf: (Uri, String, Int) -> Unit = { uri, name, targetPage ->
        sourceUri = uri
        sourceName = name
        defaultOutputName = "${name.removeSuffix(".pdf").removeSuffix(".PDF")}_signed"
        step = SignFlowStep.WORKSPACE
        openedSheetFromEmpty = true
        showSignOptionSheet = true
        scope.launch {
            when (val info = PdfThumbnailRenderer.inspectPdf(context, uri)) {
                is PdfInspectResult.Ready -> {
                    totalPages = info.pageCount
                    session = PdfSignSessionState(
                        totalPages = info.pageCount,
                        initialPageIndex = targetPage.coerceIn(0, (info.pageCount - 1).coerceAtLeast(0))
                    )
                    // Preload upright PDF-point page metrics for the opening page
                    PdfThumbnailRenderer.readPageVisualSizePt(context, uri, session.currentPageIndex)
                        ?.let { session.setPageSizePt(it) }
                }
                PdfInspectResult.Locked -> {
                    showSignOptionSheet = false
                    errorMessage = "This PDF is password-protected. Unlock it first before adding a signature."
                    errorLocked = true
                    step = SignFlowStep.ERROR
                }
                is PdfInspectResult.Damaged -> {
                    showSignOptionSheet = false
                    errorMessage = info.message
                    errorLocked = false
                    step = SignFlowStep.ERROR
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        savedSignatures = PdfSavedSignaturesStore.loadSavedSignatures(context)
    }

    LaunchedEffect(initialDocument?.id) {
        initialDocument?.let { doc ->
            loadPdf(Uri.parse(doc.uriString), doc.displayName, initialPageIndex)
        }
    }

    val useSavedSignature: (SignatureAsset) -> Unit = { asset ->
        openedSheetFromEmpty = false
        showSignOptionSheet = false
        session.loadNewSignatureAsset(asset)
        step = SignFlowStep.WORKSPACE
    }

    val deleteSavedSignature: (SignatureAsset) -> Unit = { asset ->
        scope.launch {
            PdfSavedSignaturesStore.deleteSignature(asset)
            savedSignatures = PdfSavedSignaturesStore.loadSavedSignatures(context)
        }
    }

    val persistAndUseSignature: (SignatureAsset, String) -> Unit = { asset, sourceTag ->
        openedSheetFromEmpty = false
        scope.launch {
            val durable = PdfSavedSignaturesStore.persistSignature(context, asset, sourceTag)
            savedSignatures = PdfSavedSignaturesStore.loadSavedSignatures(context)
            session.loadNewSignatureAsset(durable)
            pickedGalleryUri = null
            step = SignFlowStep.WORKSPACE
        }
    }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) loadPdf(uri, resolvePickedFileName(context, uri), 0)
    }

    val pickSignatureImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedGalleryUri = uri
            step = SignFlowStep.GALLERY_CROP
        } else if (openedSheetFromEmpty && !session.hasAnyPlacementToSave && initialDocument != null) {
            onBack()
        } else {
            step = SignFlowStep.WORKSPACE
        }
    }

    val saveCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val out = resultOutput ?: return@rememberLauncherForActivityResult
        if (destUri != null) saveCopyWithFeedback(context, scope, out.file, destUri)
    }

    when (step) {
        SignFlowStep.PICK -> {
            PdfToolScaffold(
                title = "Sign PDF",
                subtitle = "Draw or import a signature offline",
                onBack = onBack
            ) {
                PdfSourcePickerView(
                    headline = "Choose a PDF to sign",
                    description = "Draw or upload your signature, place it precisely with arrow controls, and save a brand-new copy.",
                    deviceButtonLabel = "Pick PDF from device",
                    libraryCount = libraryPdfs.size,
                    onPickFromDevice = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickFromLibrary = { showLibraryPicker = true }
                )
            }
        }

        SignFlowStep.DRAW -> {
            PdfSignatureDrawScreen(
                savedSignatures = savedSignatures,
                onSelectSavedSignature = useSavedSignature,
                onDeleteSavedSignature = deleteSavedSignature,
                onSignatureSaved = { asset ->
                    persistAndUseSignature(asset, "draw")
                },
                onCancel = {
                    step = SignFlowStep.WORKSPACE
                    if (openedSheetFromEmpty && !session.hasAnyPlacementToSave) {
                        showSignOptionSheet = true
                    }
                }
            )
        }

        SignFlowStep.GALLERY_CROP -> {
            val uri = pickedGalleryUri
            if (uri != null) {
                PdfSignatureGalleryCropScreen(
                    imageUri = uri,
                    onSignatureReady = { asset ->
                        persistAndUseSignature(asset, "gallery")
                    },
                    onPickAnotherImage = {
                        pickSignatureImageLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onCancel = {
                        pickedGalleryUri = null
                        step = SignFlowStep.WORKSPACE
                        if (openedSheetFromEmpty && !session.hasAnyPlacementToSave) {
                            showSignOptionSheet = true
                        }
                    }
                )
            } else {
                step = SignFlowStep.WORKSPACE
            }
        }

        SignFlowStep.WORKSPACE -> {
            val uri = sourceUri
            if (uri != null) {
                PdfSignWorkspaceScreen(
                    sourceUri = uri,
                    documentName = sourceName,
                    session = session,
                    defaultOutputName = defaultOutputName,
                    onAddOrChangeSignature = {
                        openedSheetFromEmpty = false
                        showSignOptionSheet = true
                    },
                    onConfirmSave = { outputName ->
                        val placements = session.buildPlacementsForSave()
                        if (placements.isEmpty()) return@PdfSignWorkspaceScreen
                        step = SignFlowStep.PROCESSING
                        progress = 0.05f
                        statusText = "Preparing signature…"
                        activeJob = scope.launch {
                            val result = PdfToolsEngine.saveSignedPdfExact(
                                context = context,
                                sourceUri = uri,
                                placements = placements,
                                outputName = outputName.ifBlank { defaultOutputName },
                                verifyWithRenderer = true,
                                onProgress = { p, msg ->
                                    progress = p
                                    statusText = msg
                                }
                            )
                            result.fold(
                                onSuccess = { output ->
                                    resultOutput = output
                                    onRegisterOutput(output)
                                    step = SignFlowStep.RESULT
                                },
                                onFailure = { err ->
                                    if (err is CancellationException) {
                                        step = SignFlowStep.WORKSPACE
                                    } else {
                                        val toolErr = err as? PdfToolException
                                        errorMessage = toolErr?.userMessage
                                            ?: err.message
                                            ?: "Could not save the signed PDF."
                                        errorLocked = toolErr?.isLocked == true
                                        step = SignFlowStep.ERROR
                                    }
                                }
                            )
                        }
                    },
                    onExit = onBack
                )
            }
        }

        SignFlowStep.PROCESSING -> {
            PdfToolScaffold(
                title = "Sign PDF",
                subtitle = sourceName,
                onBack = {
                    activeJob?.cancel()
                    step = SignFlowStep.WORKSPACE
                }
            ) {
                PdfProcessingView(
                    title = "Signing PDF…",
                    statusText = statusText,
                    progress = progress,
                    onCancel = {
                        activeJob?.cancel()
                        step = SignFlowStep.WORKSPACE
                    }
                )
            }
        }

        SignFlowStep.RESULT -> {
            val out = resultOutput
            PdfToolScaffold(
                title = "Sign PDF",
                subtitle = "Original file unchanged",
                onBack = onDone
            ) {
                if (out != null) {
                    PdfResultView(
                        headline = "Signed PDF is ready",
                        output = out,
                        onOpen = { onOpenOutput(out) },
                        onShare = { onShareOutput(out) },
                        onSaveCopy = { saveCopyLauncher.launch(out.file.name) },
                        onDone = onDone
                    )
                }
            }
        }

        SignFlowStep.ERROR -> {
            PdfToolScaffold(
                title = "Sign PDF",
                subtitle = "Could not complete signing",
                onBack = onBack
            ) {
                PdfErrorView(
                    message = errorMessage,
                    isLocked = errorLocked,
                    primaryActionLabel = if (errorLocked) "Choose another PDF" else "Back to editor",
                    onPrimaryAction = {
                        if (errorLocked || sourceUri == null) {
                            sourceUri = null
                            step = SignFlowStep.PICK
                        } else {
                            step = SignFlowStep.WORKSPACE
                        }
                    },
                    onDismiss = onBack
                )
            }
        }
    }

    if (showSignOptionSheet && step == SignFlowStep.WORKSPACE) {
        PdfSignOptionSheet(
            savedSignatures = savedSignatures,
            onSelectSavedSignature = useSavedSignature,
            onDeleteSavedSignature = deleteSavedSignature,
            onDrawSignature = {
                showSignOptionSheet = false
                step = SignFlowStep.DRAW
            },
            onUploadFromGallery = {
                showSignOptionSheet = false
                pickSignatureImageLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onDismiss = {
                showSignOptionSheet = false
                if (openedSheetFromEmpty && !session.hasAnyPlacementToSave && initialDocument != null) {
                    onBack()
                }
            }
        )
    }

    if (showLibraryPicker) {
        PdfLibraryPickerSheet(
            title = "Choose a PDF to sign",
            documents = libraryPdfs,
            multiSelect = false,
            onConfirm = { chosen ->
                showLibraryPicker = false
                chosen.firstOrNull()?.let { doc ->
                    loadPdf(Uri.parse(doc.uriString), doc.displayName, 0)
                }
            },
            onDismiss = { showLibraryPicker = false }
        )
    }
}
