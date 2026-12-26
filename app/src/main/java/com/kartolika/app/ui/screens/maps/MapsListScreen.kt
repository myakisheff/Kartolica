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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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

// ── Фиксированная светлая палитра экрана по макету (не зависит от темы) ──
private val ScreenCream = Color(0xFFF2EFE9)      // фон экрана
private val CardLavender = Color(0xFFE4E2EC)     // карточки карт и трек переключателя
private val MintFAB = Color(0xFFB8E0D2)          // FAB
private val MintToggle = Color(0xFFA9D8C5)       // активная половина переключателя
private val MintBanner = Color(0xFFE7F2EC)       // счётчик и плашка офлайна
private val AccentDark = Color(0xFF1F5C4E)       // тёмный чирок: акцентный текст
private val DotTeal = Color(0xFF1A7A5E)          // точка-маркер карточки
private val InkDark = Color(0xFF2A2F35)          // заголовки
private val InkGray = Color(0xFF6E7378)          // даты и подписи
private val IconGray = Color(0xFF3F4750)         // иконка корзины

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
        containerColor = ScreenCream,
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
                                color = InkDark,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                "Нажми «+», чтобы создать первую",
                                style = MaterialTheme.typography.bodyMedium,
                                color = InkGray,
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
                                    color = AccentDark,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 2.sp,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    "Мои карты",
                                    color = InkDark,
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
                tint = InkDark,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            "Картолика",
            color = InkDark,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.weight(1f))
        if (isSyncing) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = AccentDark,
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
            .background(CardLavender)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToggleSegment(active = !isGridView, onClick = onListMode) {
            Icon(
                Icons.AutoMirrored.Outlined.List,
                contentDescription = "Показать списком",
                tint = if (!isGridView) AccentDark else InkGray,
                modifier = Modifier.size(22.dp),
            )
        }
        Spacer(modifier = Modifier.width(4.dp))
        ToggleSegment(active = isGridView, onClick = onGridMode) {
            GridIcon(tint = if (isGridView) AccentDark else InkGray)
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
            .background(if (active) MintToggle else Color.Transparent)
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
            .background(MintBanner)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(
            text = mapCountText(count),
            color = AccentDark,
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
            .background(MintBanner)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.Check,
            contentDescription = null,
            tint = AccentDark,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = offlineBannerText(count),
            color = AccentDark,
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
        color = MintFAB,
        shadowElevation = 6.dp,
        modifier = Modifier.size(76.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                Icons.Outlined.Add,
                contentDescription = "Создать карту",
                tint = AccentDark,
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
            .background(CardLavender)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Цветовой маркер по полю color (если задан), иначе — точка цвета темы
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(DotTeal),
        )

        Spacer(modifier = Modifier.width(16.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = map.title,
                color = InkDark,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = relativeDateText(map),
                color = InkGray,
                fontSize = 13.sp,
            )
        }

        IconButton(onClick = onDelete) {
            Icon(
                Icons.Outlined.Delete,
                contentDescription = "Удалить карту",
                tint = IconGray,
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
