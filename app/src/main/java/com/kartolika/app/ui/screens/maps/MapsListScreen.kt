package com.kartolika.app.ui.screens.maps

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.kartolika.app.data.local.MapThumbnailStorage
import com.kartolika.app.ui.theme.LocalKartolikaColors
import com.kartolika.app.domain.model.MapModel
import com.kartolika.app.util.StartupTimer
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max


// Адаптивная сетка: минимум 2 колонки, ячейка не шире MAX_CELL —
// на планшетах карточки не раздуваются, на узких экранах всегда 2 в ряд
private const val GRID_MIN_COLUMNS = 2
private val GRID_MAX_CELL = 200.dp
private val GRID_SPACING = 12.dp

private val dateFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").withZone(ZoneId.systemDefault())

// Короткая дата для карточек: «24 дек», «5 ноя»
private val shortDate: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM", Locale("ru")).withZone(ZoneId.systemDefault())


private val coverColors = listOf(
    Color(0xFF2E7D6B), // чирок
    Color(0xFF1F5C4E), // тёмный чирок
    Color(0xFFF2794B), // коралл
    Color(0xFF5D6D7E), // серо-графит
)
private val coverLetterColor = Color(0xFFF2EFE9)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapsListScreen(
    onMapClick: (String) -> Unit,
    onMenuClick: () -> Unit,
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

    val context = LocalContext.current

    // Первый запуск: пробуем подтянуть данные с Supabase.
    LaunchedEffect(Unit) {
        StartupTimer.mark("список карт выведен на экран (reportFullyDrawn)")
        (context as? Activity)?.reportFullyDrawn()
        viewModel.refresh()
    }

    LaunchedEffect(error) {
        error?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = LocalKartolikaColors.current.screenBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Шапка: меню, название, индикатор синхронизации, переключатель режима
                MapsListHeader(
                    isGridView = isGridView,
                    isSyncing = isSyncing,
                    onMenuClick = onMenuClick,
                    onListMode = { isGridView = false },
                    onGridMode = { isGridView = true },
                )
                Spacer(modifier = Modifier.height(20.dp))

                when {
                    isSyncing && maps.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    maps.isEmpty() -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                "Карт пока нет",
                                style = MaterialTheme.typography.titleMedium,
                                color = LocalKartolikaColors.current.inkDark,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Нажми «+», чтобы создать первую",
                                style = MaterialTheme.typography.bodyMedium,
                                color = LocalKartolikaColors.current.inkGray,
                            )
                        }
                    }

                    else -> Column(modifier = Modifier.fillMaxSize()) {
                        // Заголовок раздела: КОЛЛЕКЦИЯ / Мои карты / счётчик карт
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "КОЛЛЕКЦИЯ",
                                    color = LocalKartolikaColors.current.accentDark,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 2.sp,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "Мои карты",
                                    color = LocalKartolikaColors.current.inkDark,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            CountChip(count = maps.size)
                        }
                        Spacer(modifier = Modifier.height(12.dp))

                        if (isGridView) {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val available = maxWidth - 40.dp // горизонтальные паддинги сетки
                                // Число колонок: делим ширину на максимальную ячейку с учётом
                                // отступов, округляем вверх — ячейки всегда заполняют строку
                                // целиком, но не превышают лимит; минимум 2 колонки
                                val rawColumns = ceil((available + GRID_SPACING) / (GRID_MAX_CELL + GRID_SPACING))
                                val columns = max(GRID_MIN_COLUMNS, rawColumns.toInt())
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(columns),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 20.dp,
                                    end = 20.dp,
                                    bottom = 110.dp,
                                ),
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
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = 20.dp,
                                    end = 20.dp,
                                    bottom = 110.dp,
                                ),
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
            }

            // Нижний блок: квадратный FAB справа (и на пустом экране тоже),
            // слева от него — плашка офлайна, если карты есть
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (maps.isNotEmpty()) {
                    OfflineBanner(count = maps.size, modifier = Modifier.weight(1f))
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                CreateFab(onClick = { showCreateDialog = true })
            }
        }
    }

    if (showCreateDialog) {
        // Шит создания карты — в едином стиле с шитом метки
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = {
                newTitle = ""
                showCreateDialog = false
            },
            sheetState = sheetState,
            containerColor = LocalKartolikaColors.current.sheetSurface,
            contentColor = LocalKartolikaColors.current.inkDark,
        ) {
            Column(
                modifier = Modifier
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
            ) {
                // Заголовок и «Отмена»
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Новая карта",
                        color = LocalKartolikaColors.current.inkDark,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        newTitle = ""
                        showCreateDialog = false
                    }) {
                        Text(
                            "Отмена",
                            color = LocalKartolikaColors.current.accentTeal,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = newTitle,
                    onValueChange = { newTitle = it },
                    placeholder = { Text("Название", color = LocalKartolikaColors.current.inkGray) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LocalKartolikaColors.current.accentTeal,
                        unfocusedBorderColor = LocalKartolikaColors.current.fieldBorder,
                        focusedContainerColor = LocalKartolikaColors.current.sheetSurface,
                        unfocusedContainerColor = LocalKartolikaColors.current.sheetSurface,
                        focusedTextColor = LocalKartolikaColors.current.inkDark,
                        unfocusedTextColor = LocalKartolikaColors.current.inkDark,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        viewModel.createMap(newTitle.ifBlank { "Без названия" })
                        newTitle = ""
                        showCreateDialog = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text("Создать", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** Шапка экрана списка: меню, название, spinner синхронизации и переключатель режима. */
@Composable
private fun MapsListHeader(
    isGridView: Boolean,
    isSyncing: Boolean,
    onMenuClick: () -> Unit,
    onListMode: () -> Unit,
    onGridMode: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onMenuClick) {
            Icon(
                Icons.Outlined.Menu,
                contentDescription = "Открыть меню",
                tint = LocalKartolikaColors.current.inkDark,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            "Картолика",
            color = LocalKartolikaColors.current.inkDark,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.weight(1f))
        if (isSyncing) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = LocalKartolikaColors.current.accentDark,
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        ViewModeToggle(
            isGridView = isGridView,
            onListMode = onListMode,
            onGridMode = onGridMode,
        )
    }
}

/**
 * Переключатель списка/сетки: капсула с двумя сегментами,
 * активный сегмент подсвечен мятой.
 */
@Composable
private fun ViewModeToggle(
    isGridView: Boolean,
    onListMode: () -> Unit,
    onGridMode: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .background(LocalKartolikaColors.current.card)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToggleSegment(active = !isGridView, onClick = onListMode) {
            Icon(
                Icons.AutoMirrored.Outlined.List,
                contentDescription = "Показать списком",
                tint = if (!isGridView) LocalKartolikaColors.current.accentDark else LocalKartolikaColors.current.inkGray,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        ToggleSegment(active = isGridView, onClick = onGridMode) {
            GridIcon(tint = if (isGridView) LocalKartolikaColors.current.accentDark else LocalKartolikaColors.current.inkGray)
        }
    }
}

@Composable
private fun ToggleSegment(
    active: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (active) LocalKartolikaColors.current.mintActive else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        content()
    }
}

/** Иконка «сетка» — четыре квадратика (без расширенного набора иконок). */
@Composable
private fun GridIcon(tint: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(2) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(tint),
                    )
                }
            }
        }
    }
}

/** Счётчик карт в шапке раздела: «4 карты». */
@Composable
private fun CountChip(count: Int) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(LocalKartolikaColors.current.mintBanner)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = mapCountText(count),
            color = LocalKartolikaColors.current.accentDark,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** Плашка внизу: «4 карты доступны офлайн». */
@Composable
private fun OfflineBanner(count: Int, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(LocalKartolikaColors.current.mintBanner)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Check,
            contentDescription = null,
            tint = LocalKartolikaColors.current.accentDark,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = offlineBannerText(count),
            color = LocalKartolikaColors.current.accentDark,
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Квадратный FAB в стиле макета: мятный, скругление 28, тёмный «+». */
@Composable
private fun CreateFab(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = LocalKartolikaColors.current.mintFab,
        shadowElevation = 6.dp,
        modifier = Modifier.size(76.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Outlined.Add,
                contentDescription = "Создать карту",
                tint = LocalKartolikaColors.current.onMint,
                modifier = Modifier.size(30.dp),
            )
        }
    }
}

/** Русские формы слова «карта»: 1 карта, 2 карты, 5 карт. */
private fun mapNoun(count: Int): String {
    val n = count % 100
    val last = n % 10
    return when {
        n in 11..14 -> "карт"
        last == 1 -> "карта"
        last in 2..4 -> "карты"
        else -> "карт"
    }
}

private fun mapCountText(count: Int): String = "$count ${mapNoun(count)}"

private fun offlineBannerText(count: Int): String {
    val n = count % 100
    val last = n % 10
    val verb = if (n in 11..14 || last != 1) "доступны" else "доступна"
    return "$count ${mapNoun(count)} $verb офлайн"
}

/** «Обновлено 24 дек» или «Создано 5 ноя» — по сравнению времён создания и правки. */
private fun relativeDateText(map: MapModel): String {
    val label = if (map.updatedAt - map.createdAt > 60_000) "Обновлено" else "Создано"
    val date = shortDate.format(Instant.ofEpochMilli(map.updatedAt)).trimEnd('.')
    return "$label $date"
}

@Composable
private fun MapCard(
    map: MapModel,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(LocalKartolikaColors.current.card)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Цветовой маркер по полю color (если задан), иначе — точка цвета темы
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(LocalKartolikaColors.current.dotTeal),
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = map.title,
                color = LocalKartolikaColors.current.inkDark,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = relativeDateText(map),
                color = LocalKartolikaColors.current.inkGray,
                fontSize = 13.sp,
            )
        }

        IconButton(onClick = onDelete) {
            Icon(
                Icons.Outlined.Delete,
                contentDescription = "Удалить карту",
                tint = LocalKartolikaColors.current.iconGray,
            )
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
