package com.coursehub.hriddhi.lms.feature.documents

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import kotlin.math.roundToInt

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
            val s = session.value
            val res = documentRepository.refreshDocuments(
                userId = s?.userId,
                isAdminOverride = s?.isAdmin
            )
            _isRefreshing.value = false
            if (showToast) {
                res.onSuccess { authRepository.emitToast("Document vault refreshed ✓") }
                    .onFailure { authRepository.emitToast("Refresh failed: ${it.message}", isError = true) }
            }
        }
    }

    fun openDocument(docId: String) {
        viewModelScope.launch {
            _isLoadingDoc.value = true
            _statusMessage.value = null
            _docxParagraphs.value = emptyList()
            documentRepository.fetchDocumentForViewing(docId)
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

    fun clearOpenedFile() {
        _openedFile.value = null
        _docxParagraphs.value = emptyList()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentsVaultScreen(
    onOpenViewer: (String) -> Unit,
    viewModel: DocumentsViewModel = hiltViewModel()
) {
    val docs by viewModel.documents.collectAsState()
    val status by viewModel.statusMessage.collectAsState()
    val refreshing by viewModel.isRefreshing.collectAsState()
    val glass = LocalGlassColors.current
    var searchQuery by remember { mutableStateOf("") }

    val filteredDocs = remember(docs, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) docs
        else docs.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.category.contains(q, ignoreCase = true) ||
                it.fileType.contains(q, ignoreCase = true)
        }
    }

    PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { viewModel.refresh(showToast = true) },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 116.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = "Document Vault",
                        style = MaterialTheme.typography.headlineLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = glass.textPrimary
                    )
                    Text(
                        text = "View-only watermarked PDF & DOCX reader.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                }
            }

            if (docs.isNotEmpty()) {
                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search notes, slides, or chapters...", color = glass.textSecondary) },
                        leadingIcon = {
                            Icon(LucideIcons.Search, contentDescription = null, tint = glass.textSecondary, modifier = Modifier.size(19.dp))
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(999.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = glass.textPrimary,
                            unfocusedTextColor = glass.textPrimary,
                            cursorColor = glass.accentPrimary,
                            focusedContainerColor = if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface,
                            unfocusedContainerColor = if (glass.isDark) CourseHubPalette.SageCardFill else glass.elevatedSurface,
                            focusedBorderColor = CourseHubPalette.SageSoft.copy(alpha = 0.65f),
                            unfocusedBorderColor = glass.glassBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            status?.let { msg -> item { GlassBadge(msg, CourseHubPalette.SageSoft) } }

            if (filteredDocs.isEmpty()) {
                item {
                    SageGroupedCard {
                        Text(
                            text = if (docs.isEmpty()) {
                                "No documents available yet. Study materials unlock automatically when granted or when you are enrolled in a course."
                            } else {
                                "No documents match \"$searchQuery\"."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(filteredDocs, key = { it.id }) { doc ->
                    SageGroupedCard(cornerRadius = 22.dp) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenViewer(doc.id) }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(if (glass.isDark) Color(0x1FEEF5F0) else glass.glassBorder.copy(alpha = 0.35f))
                            ) {
                                Icon(
                                    imageVector = LucideIcons.FileText,
                                    contentDescription = null,
                                    tint = glass.textPrimary,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = doc.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = glass.textPrimary
                                )
                                Text(
                                    text = "${doc.fileType.uppercase()} · ${doc.category}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontSize = 12.5.sp,
                                    color = glass.textSecondary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (glass.isDark) Color(0x24B7CEC2) else glass.glassBorder.copy(alpha = 0.35f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "View Only",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (glass.isDark) CourseHubPalette.SageSoft else glass.textPrimary
                                    )
                                }
                                if (doc.isHidden) {
                                    Text("Hidden", fontSize = 10.5.sp, color = CourseHubPalette.SageDangerSoft, fontWeight = FontWeight.SemiBold)
                                } else if (doc.accessMode.equals("selected_students", ignoreCase = true)) {
                                    Text("Personal", fontSize = 10.5.sp, color = glass.textSecondary, fontWeight = FontWeight.Medium)
                                }
                            }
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

    val glass = LocalGlassColors.current
    var pages by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var totalPdfPages by remember { mutableIntStateOf(0) }
    var zoomScale by remember(docId) { mutableFloatStateOf(1f) }
    var panOffset by remember(docId) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val pdfListState = rememberLazyListState()

    fun clampOffset(offset: Offset, scale: Float): Offset {
        if (scale <= 1.01f || viewportSize.width <= 0 || viewportSize.height <= 0) return Offset.Zero
        val maxX = (viewportSize.width * (scale - 1f)) / 2f
        val maxY = (viewportSize.height * (scale - 1f)) / 2f
        return Offset(
            x = offset.x.coerceIn(-maxX, maxX),
            y = offset.y.coerceIn(-maxY, maxY)
        )
    }

    fun applyZoom(nextScale: Float) {
        val clamped = nextScale.coerceIn(1f, 3.5f)
        zoomScale = clamped
        panOffset = clampOffset(panOffset, clamped)
    }

    LaunchedEffect(docId) {
        viewModel.openDocument(docId)
    }

    LaunchedEffect(file) {
        val current = file ?: return@LaunchedEffect
        if (current.extension.equals("pdf", ignoreCase = true)) {
            val (rendered, count) = withContext(Dispatchers.IO) {
                renderPdfPages(current, maxPages = 80)
            }
            pages = rendered
            totalPdfPages = count
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.clearOpenedFile()
        }
    }

    val currentVisiblePage by remember {
        derivedStateOf { (pdfListState.firstVisibleItemIndex + 1).coerceAtLeast(1) }
    }
    val hasReadableContent = pages.isNotEmpty() || docxParagraphs.isNotEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    SageRoundIconButton(
                        icon = LucideIcons.ChevronLeft,
                        contentDescription = "Back",
                        onClick = onBack,
                        size = 44.dp,
                        iconSize = 20.dp
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text("Protected Reader", style = MaterialTheme.typography.titleMedium, color = glass.textPrimary)
                        Text(
                            text = if (pages.isNotEmpty()) {
                                "Page $currentVisiblePage of ${totalPdfPages.coerceAtLeast(pages.size)} • View Only"
                            } else {
                                "Strict View-Only Mode"
                            },
                            fontSize = 11.sp,
                            color = glass.textSecondary
                        )
                    }
                }
                if (hasReadableContent) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(glass.elevatedSurface.copy(alpha = 0.85f))
                            .border(1.dp, glass.glassBorder, RoundedCornerShape(999.dp))
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        IconButton(
                            onClick = { applyZoom(zoomScale - 0.25f) },
                            enabled = zoomScale > 1.01f,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                LucideIcons.ZoomOut,
                                contentDescription = "Zoom out",
                                tint = if (zoomScale > 1.01f) glass.textPrimary else glass.textSecondary.copy(alpha = 0.4f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "${(zoomScale * 100f).roundToInt()}%",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = glass.accentPrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    zoomScale = 1f
                                    panOffset = Offset.Zero
                                }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                        IconButton(
                            onClick = { applyZoom(zoomScale + 0.25f) },
                            enabled = zoomScale < 3.49f,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                LucideIcons.ZoomIn,
                                contentDescription = "Zoom in",
                                tint = if (zoomScale < 3.49f) glass.textPrimary else glass.textSecondary.copy(alpha = 0.4f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            when {
                loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(color = CourseHubPalette.AuroraAqua)
                            Text("Opening protected document...", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                        }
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
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { viewportSize = it }
                            .pointerInput(docId) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (zoomScale > 1.15f) {
                                            zoomScale = 1f
                                            panOffset = Offset.Zero
                                        } else {
                                            applyZoom(2f)
                                        }
                                    }
                                )
                            }
                            .pointerInput(docId) {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    do {
                                        val event = awaitPointerEvent()
                                        val pointerCount = event.changes.count { it.pressed }
                                        if (pointerCount >= 2) {
                                            val zoomChange = event.calculateZoom()
                                            val panChange = event.calculatePan()
                                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                                val nextScale = (zoomScale * zoomChange).coerceIn(1f, 3.5f)
                                                zoomScale = nextScale
                                                panOffset = clampOffset(panOffset + panChange, nextScale)
                                                event.changes.forEach { it.consume() }
                                            }
                                        } else if (zoomScale > 1.02f) {
                                            val panChange = event.calculatePan()
                                            if (panChange != Offset.Zero) {
                                                panOffset = clampOffset(panOffset + panChange, zoomScale)
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    } while (event.changes.any { it.pressed })
                                }
                            }
                    ) {
                        LazyColumn(
                            state = pdfListState,
                            userScrollEnabled = zoomScale <= 1.02f,
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 72.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoomScale
                                    scaleY = zoomScale
                                    translationX = panOffset.x
                                    translationY = panOffset.y
                                }
                        ) {
                            items(pages.size) { index ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Image(
                                        bitmap = pages[index].asImageBitmap(),
                                        contentDescription = "Page ${index + 1}",
                                        contentScale = ContentScale.FillWidth,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White)
                                    )
                                    Text(
                                        text = "Page ${index + 1} / ${pages.size}",
                                        fontSize = 10.sp,
                                        color = glass.textSecondary,
                                        modifier = Modifier.align(Alignment.End)
                                    )
                                }
                            }
                        }

                        if (zoomScale > 1.02f) {
                            GlassBadge(
                                text = "Pinch or drag to pan • Double-tap to reset",
                                color = glass.accentPrimary,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(bottom = 14.dp)
                                    .clickable {
                                        zoomScale = 1f
                                        panOffset = Offset.Zero
                                    }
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
                            GlassBadge("Protected Native DOCX Reader • View Only", CourseHubPalette.AuroraAqua)
                        }
                        items(docxParagraphs) { para ->
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                                Text(
                                    text = para,
                                    fontSize = (15f * zoomScale.coerceIn(1f, 2.2f)).sp,
                                    lineHeight = (22f * zoomScale.coerceIn(1f, 2.2f)).sp,
                                    color = glass.textPrimary
                                )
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

private fun renderPdfPages(file: File, maxPages: Int): Pair<List<Bitmap>, Int> = runCatching {
    val result = mutableListOf<Bitmap>()
    var totalCount = 0
    ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
        PdfRenderer(fd).use { renderer ->
            totalCount = renderer.pageCount
            val count = minOf(totalCount, maxPages)
            val maxWidth = when {
                count <= 25 -> 1440
                count <= 55 -> 1120
                else -> 900
            }
            for (i in 0 until count) {
                renderer.openPage(i).use { page ->
                    val width = (page.width * 2).coerceIn(720, maxWidth)
                    val height = (page.height * (width.toFloat() / page.width.coerceAtLeast(1))).toInt().coerceAtLeast(1)
                    // Android PdfRenderer requires ARGB_8888 format
                    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    result.add(bmp)
                }
            }
        }
    }
    result to totalCount
}.getOrDefault(emptyList<Bitmap>() to 0)
