package com.coursehub.hriddhi.lms.feature.documents

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coursehub.hriddhi.lms.core.database.CachedDocumentEntity
import com.coursehub.hriddhi.lms.core.designsystem.*
import com.coursehub.hriddhi.lms.core.security.DynamicWatermarkOverlay
import com.coursehub.hriddhi.lms.data.repository.AuthRepository
import com.coursehub.hriddhi.lms.data.repository.DocumentRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@HiltViewModel
class DocumentsViewModel @Inject constructor(
    private val documentRepository: DocumentRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    val session = authRepository.sessionState
    val documents: StateFlow<List<CachedDocumentEntity>> = documentRepository.observeAllDocuments()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _openedFile = MutableStateFlow<File?>(null)
    val openedFile: StateFlow<File?> = _openedFile.asStateFlow()

    private val _docxParagraphs = MutableStateFlow<List<String>>(emptyList())
    val docxParagraphs: StateFlow<List<String>> = _docxParagraphs.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _isLoadingDoc = MutableStateFlow(false)
    val isLoadingDoc: StateFlow<Boolean> = _isLoadingDoc.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    init {
        refresh(showToast = false)
    }

    fun refresh(showToast: Boolean = true) {
        viewModelScope.launch {
            _isRefreshing.value = true
            val res = documentRepository.refreshDocuments()
            _isRefreshing.value = false
            if (showToast) {
                res.onSuccess { authRepository.emitToast("Document vault refreshed ✓") }
                    .onFailure { authRepository.emitToast("Refresh failed: ${it.message}", isError = true) }
            }
        }
    }

    fun openDocument(docId: String, saveOffline: Boolean = false) {
        viewModelScope.launch {
            _isLoadingDoc.value = true
            _openedFile.value = null
            _statusMessage.value = null
            _docxParagraphs.value = emptyList()
            documentRepository.fetchDocumentForViewing(docId, saveOffline)
                .onSuccess { file ->
                    _openedFile.value = file
                    if (file.extension.equals("docx", ignoreCase = true)) {
                        _docxParagraphs.value = documentRepository.extractDocxParagraphs(file)
                    }
                }
                .onFailure { _statusMessage.value = it.message ?: "Unable to open document." }
            _isLoadingDoc.value = false
        }
    }

    fun downloadOffline(docId: String) {
        viewModelScope.launch {
            _statusMessage.value = "Caching for offline in-app reading..."
            documentRepository.fetchDocumentForViewing(docId, saveForOffline = true)
                .onSuccess { _statusMessage.value = "Saved securely inside app vault." }
                .onFailure { _statusMessage.value = it.message ?: "Download failed." }
        }
    }

    fun removeOffline(docId: String) {
        viewModelScope.launch {
            documentRepository.removeOfflineDownload(docId)
            _statusMessage.value = "Removed offline copy."
        }
    }

    fun clearOpenedFile() {
        _openedFile.value = null
        _docxParagraphs.value = emptyList()
    }
}

@Composable
fun DocumentsVaultScreen(
    onOpenViewer: (String) -> Unit,
    viewModel: DocumentsViewModel = hiltViewModel()
) {
    val docs by viewModel.documents.collectAsState()
    val status by viewModel.statusMessage.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val glass = LocalGlassColors.current

    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Protected Document Vault", style = MaterialTheme.typography.headlineMedium, color = glass.textPrimary)
                    Text("In-app watermarked PDF & DOCX reader", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                }
                AnimatedRefreshButton(
                    isRefreshing = refreshing,
                    onClick = { viewModel.refresh(showToast = true) }
                )
            }
        }

        status?.let { msg -> item { GlassBadge(msg, CourseHubPalette.AuroraAqua) } }

        if (docs.isEmpty()) {
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No documents available yet. Study materials unlock automatically when you are enrolled in a course.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                }
            }
        } else {
            items(docs, key = { it.id }) { doc ->
                val isDownloaded = !doc.localFilePath.isNullOrBlank()
                LiquidGlassCard(onClick = { onOpenViewer(doc.id) }, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (doc.fileType.equals("pdf", ignoreCase = true)) Icons.Rounded.PictureAsPdf else Icons.Rounded.Description,
                                contentDescription = null,
                                tint = if (doc.fileType.equals("pdf", ignoreCase = true)) CourseHubPalette.AuroraCoral else CourseHubPalette.AuroraAqua,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.title, style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                                Text(
                                    "${doc.fileType.uppercase()} • ${doc.category}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                            }
                            if (doc.allowDownload) {
                                IconButton(
                                    onClick = {
                                        if (isDownloaded) viewModel.removeOffline(doc.id)
                                        else viewModel.downloadOffline(doc.id)
                                    }
                                ) {
                                    Icon(
                                        if (isDownloaded) Icons.Rounded.OfflinePin else Icons.Rounded.Download,
                                        contentDescription = "Offline cache",
                                        tint = if (isDownloaded) CourseHubPalette.AuroraLime else CourseHubPalette.AuroraAqua
                                    )
                                }
                            } else {
                                GlassBadge("View Only", CourseHubPalette.AuroraAmber)
                            }
                        }
                        if (doc.downloadProgress in 1..99) {
                            LinearProgressIndicator(
                                progress = { doc.downloadProgress / 100f },
                                color = CourseHubPalette.AuroraAqua,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProtectedDocumentViewerScreen(
    docId: String,
    onBack: () -> Unit,
    viewModel: DocumentsViewModel = hiltViewModel()
) {
    val file by viewModel.openedFile.collectAsState()
    val docxParagraphs by viewModel.docxParagraphs.collectAsState()
    val loading by viewModel.isLoadingDoc.collectAsState()
    val error by viewModel.statusMessage.collectAsState()
    val session by viewModel.session.collectAsState()

    // Admins can take screenshots; non-admin students have privacy protection enabled
    val glass = LocalGlassColors.current
    var pages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }

    LaunchedEffect(docId) {
        pages = emptyList()
        viewModel.openDocument(docId, saveOffline = false)
    }

    LaunchedEffect(file) {
        val current = file
        if (current == null) {
            pages = emptyList()
            return@LaunchedEffect
        }
        if (current.extension.equals("pdf", ignoreCase = true)) {
            pages = withContext(Dispatchers.IO) {
                renderPdfPages(current, maxPages = 40)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            pages = emptyList()
            viewModel.clearOpenedFile()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = glass.textPrimary)
                }
                Text("Protected Document Viewer", style = MaterialTheme.typography.titleLarge, color = glass.textPrimary)
            }

            when {
                loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = CourseHubPalette.AuroraAqua)
                    }
                }
                error != null -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        LiquidGlassCard {
                            Text(error.orEmpty(), color = CourseHubPalette.AuroraCoral)
                        }
                    }
                }
                pages.isNotEmpty() -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(pages.size) { index ->
                            Image(
                                bitmap = pages[index].asImageBitmap(),
                                contentDescription = "Page ${index + 1}",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White)
                            )
                        }
                    }
                }
                docxParagraphs.isNotEmpty() -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        item {
                            GlassBadge("Protected Native DOCX Reader", CourseHubPalette.AuroraAqua)
                        }
                        items(docxParagraphs) { para ->
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                                Text(para, style = MaterialTheme.typography.bodyLarge, color = glass.textPrimary)
                            }
                        }
                    }
                }
                file != null -> {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        LiquidGlassCard {
                            Text(
                                "Protected file loaded (${file?.name}). No readable text/pages found.",
                                color = glass.textPrimary
                            )
                        }
                    }
                }
            }
        }

        session?.let { s ->
            if (s.settings.featureToggles.dynamicWatermark) {
                DynamicWatermarkOverlay(
                    email = s.profile.email,
                    userId = s.userId,
                    fullName = s.profile.fullName
                )
            }
        }
    }
}

private fun renderPdfPages(file: File, maxPages: Int): List<Bitmap> = runCatching {
    val result = mutableListOf<Bitmap>()
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { renderer ->
            val count = minOf(renderer.pageCount, maxPages)
            for (i in 0 until count) {
                renderer.openPage(i).use { page ->
                    val width = (page.width * 2).coerceIn(1, 1440)
                    val height = (page.height * (width.toFloat() / page.width.coerceAtLeast(1))).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    result.add(bmp)
                }
            }
        }
    }
    result
}.getOrDefault(emptyList())
