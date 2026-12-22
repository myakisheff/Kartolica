package com.kartolika.app.ui.screens.maps

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.kartolika.app.data.local.MapThumbnailStorage
import com.kartolika.app.domain.model.MapModel
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

// Размер ячейки сетки (сторона квадратной обложки карты)
private val GRID_CELL_SIZE = 170.dp

private val dateFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").withZone(ZoneId.systemDefault())

private val coverColors = listOf(
    Color(0xFF2E7D6B), // чирок
    Color(0xFF1F5C4E), // тёмный чирок
    Color(0xFFF2794B), // коралл
    Color(0xFF5D6D7E), // серо-графит
)
private val coverLetterColor = Color(0xFFF2EFE9)

@Composable
fun MapsListScreen(
    onMapClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: MapListViewModel = viewModel(factory = MapListViewModel.factory())
    val maps by viewModel.maps.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newTitle by remember { mutableStateOf("") }

    // false — список, true — сетка
    var isGridView by rememberSaveable { mutableStateOf(false) }
    // Карта, для которой открыт диалог подтверждения удаления
    var mapToDelete by remember { mutableStateOf<MapModel?>(null) }

    // Первый запуск: пробуем подтянуть данные с Supabase.
    LaunchedEffect(Unit) { viewModel.refresh() }

    LaunchedEffect(error) {
        error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showCreateDialog = true }) {
                Icon(Icons.Outlined.Add, contentDescription = "Создать карту")
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                isSyncing && maps.isEmpty() -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }

                maps.isEmpty() -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Карт пока нет", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Нажми «+», чтобы создать первую",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                else -> Column(modifier = Modifier.fillMaxSize()) {
                    // Переключатель списка/сетки
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = { isGridView = false }) {
                            Icon(
                                Icons.AutoMirrored.Outlined.List,
                                contentDescription = "Показать списком",
                                tint = if (!isGridView) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        IconButton(onClick = { isGridView = true }) {
                            // Квадратики-иконка «сетка» (без расширенного набора иконок)
                            Column(
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                repeat(2) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        repeat(2) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(
                                                        if (isGridView) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                    ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    val context = LocalContext.current

                    if (isGridView) {
                        LazyVerticalGrid(
                            columns = GridCells.FixedSize(GRID_CELL_SIZE),
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(maps, key = { it.id }) { map ->
                                // Миниатюра появляется после первого открытия карты
                                val thumbnail = remember(map.id) {
                                    MapThumbnailStorage.fileFor(context, map.id)
                                        .takeIf { it.exists() }
                                }
                                MapGridCard(
                                    map = map,
                                    thumbnailFile = thumbnail,
                                    onClick = { onMapClick(map.id) },
                                    onLongClick = { mapToDelete = map },
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(maps, key = { it.id }) { map ->
                                MapCard(
                                    map = map,
                                    onClick = { onMapClick(map.id) },
                                    onDelete = { viewModel.deleteMap(map.id) },
                                )
                            }
                        }
                    }
                }
            }

            if (isSyncing && maps.isNotEmpty()) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(24.dp),
                    strokeWidth = 2.dp,
                )
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Новая карта") },
            text = {
                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.createMap(newTitle.ifBlank { "Без названия" })
                        newTitle = ""
                        showCreateDialog = false
                    }
                ) { Text("Создать") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Отмена") }
            },
        )
    }
}

@Composable
private fun MapCard(
    map: MapModel,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(onClick = onClick) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Цветовой маркер по полю color (если задан), иначе — точка цвета темы
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(map.title, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = dateFormat.format(Instant.ofEpochMilli(map.updatedAt)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Outlined.Delete,
                    contentDescription = "Удалить карту",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Карточка в сетке: квадратная обложка-заглушка (цвет из брендовой палитры +
 * первая буква названия), под ней — название и дата. Удаление — долгий тап.
 */
@Composable
private fun MapGridCard(
    map: MapModel,
    thumbnailFile: File?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val cover = coverColors[abs(map.title.hashCode()) % coverColors.size]

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        // Квадратная обложка: миниатюра реального снимка карты (после первого
        // открытия) или цветная заглушка с первой буквой названия
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(14.dp))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(14.dp),
                ),
        ) {
            if (thumbnailFile != null) {
                AsyncImage(
                    model = thumbnailFile,
                    contentDescription = "Миниатюра карты",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().background(cover),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = map.title.trim().take(1).uppercase().ifEmpty { "М" },
                        color = coverLetterColor,
                        style = MaterialTheme.typography.headlineLarge,
                    )
                }
            }
        }

        Text(
            text = map.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = dateFormat.format(Instant.ofEpochMilli(map.updatedAt)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}


// previous data

data class MapCardUi(
    val id: Long,
    val title: String,
    val thumbnailUrl: String? // null = нет фото, показываем заглушку
)

private val mockMaps = listOf(
    MapCardUi(1, "Поход в Карелию", null),
    MapCardUi(2, "Городские дворы", null),
    MapCardUi(3, "Грибные места", null),
)

@Composable
fun MapsListScreen() {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        items(mockMaps) { map ->
            MapTile(
                title = map.title,
                thumbnailUrl = map.thumbnailUrl,
                onClick = {},
            ) { /* переход на карту появится позже */ }
        }
        item {
            NewMapTile(onClick = { /* создание карты появится позже */ })
        }
    }
}

@Composable
private fun MapTile(
    title: String,
    thumbnailUrl: String?,
    onClick: () -> Unit,
    align: Modifier.Companion.(Alignment) -> Unit
) {
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        if (thumbnailUrl != null) {
            Image(
                // painter = painterResource(...), когда появятся локальные фото
                painter = androidx.compose.ui.res.painterResource(0),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Заглушка, пока нет реальных миниатюр
            Icon(
                imageVector = Icons.Filled.Map,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(48.dp)
            )
        }

        // Градиент снизу + название поверх миниатюры
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.15f),  // половина высоты — лёгкий намёк
                            Color.Black.copy(alpha = 0.55f)   // у края — рабочий контраст
                        ),
                        startY = 300f  // на квадратном тайле ~ плотности 2.6-3x: подбери визуально
                    )
                )
                .padding(4.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NewMapTile(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = "Создать карту",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(36.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Новая карта",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}