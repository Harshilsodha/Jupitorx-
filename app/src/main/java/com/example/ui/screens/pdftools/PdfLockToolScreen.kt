package com.example.ui.screens.pdftools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.DocumentEntity
import com.example.data.model.formatFileSize
import com.example.data.pdf.PdfInspectResult
import com.example.data.pdf.PdfThumbnailRenderer
import com.example.data.pdf.PdfToolException
import com.example.data.pdf.PdfToolOutput
import com.example.data.pdf.PdfToolsEngine
import com.example.ui.components.JupitorxPrimaryButton
import com.example.ui.theme.FilePdfColor
import com.example.ui.theme.JupitorxSpacing
import com.example.ui.theme.JupitorxTextStyles
import com.example.ui.theme.JupitorxTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Offline Lock PDF tool with AES-256 encryption powered by PdfBox-Android.
 */
@Composable
fun PdfLockToolScreen(
    libraryPdfs: List<DocumentEntity>,
    initialDocument: DocumentEntity?,
    onOpenOutput: (PdfToolOutput) -> Unit,
    onRegisterOutput: (PdfToolOutput) -> Unit,
    onShareOutput: (PdfToolOutput) -> Unit,
    onDone: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = JupitorxTheme.colors

    var sourceUri by remember { mutableStateOf(initialDocument?.let { Uri.parse(it.uriString) }) }
    var sourceName by remember { mutableStateOf(initialDocument?.displayName.orEmpty()) }
    var totalPages by remember { mutableIntStateOf(0) }
    var sourceSizeBytes by remember { mutableStateOf(initialDocument?.sizeBytes ?: 0L) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var outputName by remember { mutableStateOf("Jupitorx_Locked") }

    var step by remember { mutableStateOf(if (initialDocument != null) PdfToolStep.CONFIGURE else PdfToolStep.PICK) }
    var showLibraryPicker by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("Preparing PDF…") }
    var resultOutput by remember { mutableStateOf<PdfToolOutput?>(null) }
    var errorMessage by remember { mutableStateOf("") }
    var errorLocked by remember { mutableStateOf(false) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    val loadPdf: (Uri, String) -> Unit = { uri, name ->
        sourceUri = uri
        sourceName = name
        outputName = "${name.removeSuffix(".pdf").removeSuffix(".PDF")}_locked"
        totalPages = 0
        password = ""
        confirmPassword = ""
        step = PdfToolStep.CONFIGURE
        scope.launch {
            when (val info = PdfThumbnailRenderer.inspectPdf(context, uri)) {
                is PdfInspectResult.Ready -> {
                    totalPages = info.pageCount
                    if (info.sizeBytes > 0L) sourceSizeBytes = info.sizeBytes
                }
                PdfInspectResult.Locked -> {
                    errorMessage = "This PDF is already password-protected. Unlock it first before setting a new password."
                    errorLocked = true
                    step = PdfToolStep.ERROR
                }
                is PdfInspectResult.Damaged -> {
                    errorMessage = info.message
                    errorLocked = false
                    step = PdfToolStep.ERROR
                }
            }
        }
    }

    LaunchedEffect(initialDocument?.id) {
        initialDocument?.let { doc ->
            loadPdf(Uri.parse(doc.uriString), doc.displayName)
        }
    }

    val openPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            loadPdf(uri, resolvePickedFileName(context, uri))
        }
    }

    val saveCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val out = resultOutput ?: return@rememberLauncherForActivityResult
        if (destUri != null) {
            saveCopyWithFeedback(context, scope, out.file, destUri)
        }
    }

    val validationHint = when {
        password.isEmpty() -> null
        password.length < 4 -> "Use at least 4 characters"
        confirmPassword.isNotEmpty() && password != confirmPassword -> "Passwords do not match"
        else -> null
    }
    val canLock = sourceUri != null && password.length >= 4 && password == confirmPassword

    PdfToolScaffold(
        title = "Lock PDF",
        subtitle = "Protect with an AES-256 password offline",
        onBack = {
            if (step == PdfToolStep.PROCESSING) {
                activeJob?.cancel()
                step = PdfToolStep.CONFIGURE
            } else {
                onBack()
            }
        },
        bottomBar = if (step == PdfToolStep.CONFIGURE) {
            {
                JupitorxPrimaryButton(
                    text = "Lock PDF",
                    icon = Icons.Rounded.Lock,
                    enabled = canLock,
                    onClick = {
                        val uri = sourceUri ?: return@JupitorxPrimaryButton
                        val pw = password
                        step = PdfToolStep.PROCESSING
                        progress = 0.08f
                        statusText = "Encrypting PDF…"
                        activeJob = scope.launch {
                            val result = PdfToolsEngine.lockPdf(
                                context = context,
                                sourceUri = uri,
                                password = pw,
                                outputName = outputName.ifBlank { "Jupitorx_Locked" },
                                onProgress = { p, msg ->
                                    progress = p
                                    statusText = msg
                                }
                            )
                            password = ""
                            confirmPassword = ""
                            result.fold(
                                onSuccess = { output ->
                                    resultOutput = output
                                    onRegisterOutput(output)
                                    step = PdfToolStep.RESULT
                                },
                                onFailure = { err ->
                                    if (err is CancellationException) {
                                        step = PdfToolStep.CONFIGURE
                                    } else {
                                        val toolErr = err as? PdfToolException
                                        errorMessage = toolErr?.userMessage
                                            ?: err.message
                                            ?: "Could not lock this PDF."
                                        errorLocked = toolErr?.isLocked == true
                                        step = PdfToolStep.ERROR
                                    }
                                }
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lock_primary_button")
                )
            }
        } else null
    ) {
        when (step) {
            PdfToolStep.PICK -> {
                PdfSourcePickerView(
                    headline = "Choose a PDF to lock",
                    description = "Encrypt a copy with AES-256 so only people with the password can open it. Your original file stays unchanged.",
                    deviceButtonLabel = "Pick PDF from device",
                    libraryCount = libraryPdfs.size,
                    onPickFromDevice = { openPdfLauncher.launch(arrayOf("application/pdf")) },
                    onPickFromLibrary = { showLibraryPicker = true }
                )
            }

            PdfToolStep.CONFIGURE -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = JupitorxSpacing.ScreenMargin,
                        end = JupitorxSpacing.ScreenMargin,
                        top = 12.dp,
                        bottom = 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    item(key = "lock_source") {
                        PdfSelectedSourceCard(
                            fileName = sourceName,
                            metaText = buildString {
                                if (totalPages > 0) append("$totalPages page${if (totalPages == 1) "" else "s"}")
                                else append("Inspecting PDF…")
                                if (sourceSizeBytes > 0L) append(" • ${formatFileSize(sourceSizeBytes)}")
                            },
                            onChangeClick = { openPdfLauncher.launch(arrayOf("application/pdf")) }
                        )
                    }

                    item(key = "lock_password_fields") {
                        val fieldColors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = colors.accent,
                            unfocusedBorderColor = colors.cardBorder,
                            focusedContainerColor = colors.card,
                            unfocusedContainerColor = colors.card,
                            focusedTextColor = colors.textPrimary,
                            unfocusedTextColor = colors.textPrimary
                        )
                        val visTransform = if (showPassword) VisualTransformation.None else PasswordVisualTransformation()

                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                text = "Password",
                                style = JupitorxTextStyles.SubSectionTitle,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text("New password (min 4 characters)", style = JupitorxTextStyles.FileDetail) },
                                singleLine = true,
                                visualTransformation = visTransform,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = if (showPassword) "Hide password" else "Show password",
                                            tint = colors.textSecondary
                                        )
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lock_password_input")
                            )
                            OutlinedTextField(
                                value = confirmPassword,
                                onValueChange = { confirmPassword = it },
                                label = { Text("Confirm password", style = JupitorxTextStyles.FileDetail) },
                                singleLine = true,
                                visualTransformation = visTransform,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                isError = validationHint != null,
                                supportingText = validationHint?.let { msg ->
                                    { Text(msg, color = FilePdfColor, style = JupitorxTextStyles.ShortcutLabel) }
                                },
                                shape = RoundedCornerShape(16.dp),
                                colors = fieldColors,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("lock_confirm_input")
                            )
                        }
                    }

                    item(key = "lock_output_name") {
                        OutputFileNameField(
                            value = outputName,
                            onValueChange = { outputName = it },
                            label = "New locked file name"
                        )
                    }
                }
            }

            PdfToolStep.PROCESSING -> {
                PdfProcessingView(
                    title = "Locking PDF…",
                    statusText = statusText,
                    progress = progress,
                    onCancel = {
                        activeJob?.cancel()
                        step = PdfToolStep.CONFIGURE
                    }
                )
            }

            PdfToolStep.RESULT -> {
                val out = resultOutput
                if (out != null) {
                    PdfResultView(
                        headline = "PDF locked with AES-256",
                        output = out,
                        onOpen = { onOpenOutput(out) },
                        onShare = { onShareOutput(out) },
                        onSaveCopy = { saveCopyLauncher.launch(out.file.name) },
                        onDone = onDone
                    )
                }
            }

            PdfToolStep.ERROR -> {
                PdfErrorView(
                    message = errorMessage,
                    isLocked = errorLocked,
                    primaryActionLabel = "Choose another PDF",
                    onPrimaryAction = {
                        sourceUri = null
                        step = PdfToolStep.PICK
                    },
                    onDismiss = onBack
                )
            }
        }
    }

    if (showLibraryPicker) {
        PdfLibraryPickerSheet(
            title = "Choose a PDF to lock",
            documents = libraryPdfs,
            multiSelect = false,
            onConfirm = { chosen ->
                showLibraryPicker = false
                chosen.firstOrNull()?.let { doc ->
                    loadPdf(Uri.parse(doc.uriString), doc.displayName)
                }
            },
            onDismiss = { showLibraryPicker = false }
        )
    }
}
