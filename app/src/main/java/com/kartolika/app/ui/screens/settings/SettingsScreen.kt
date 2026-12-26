package com.kartolika.app.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kartolika.app.ui.theme.LocalKartolikaColors
import com.kartolika.app.data.local.PerfSettings
import com.kartolika.app.data.remote.SupabaseClientProvider
import com.kartolika.app.di.ServiceLocator
import io.github.jan.supabase.auth.auth
import com.kartolika.app.ui.theme.ThemeMode
import com.kartolika.app.ui.theme.ThemeSettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Экран настроек по макету 09: переключатель темы, карточка синхронизации
 * с временем последней синхронизации и переключатели производительности.
 * Палитра фиксированная светлая (не зависит от темы) — как на экране списка.
 */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val themeMode by ThemeSettings.mode.collectAsState()
    val clusteringEnabled by PerfSettings.clusteringEnabled.collectAsState()
    val perfPanelEnabled by PerfSettings.perfPanelEnabled.collectAsState()
    val lastSyncAt by PerfSettings.lastSyncAt.collectAsState()

    var isSyncing by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    var syncOk by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    // Раз в 30 секунд обновляем подпись «N мин назад»
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            tick++
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 24.dp),
    ) {
        SectionLabel("ТЕМА")
        Spacer(modifier = Modifier.height(10.dp))
        ThemeSegmented(selected = themeMode)

        Spacer(modifier = Modifier.height(28.dp))
        SectionLabel("СИНХРОНИЗАЦИЯ")
        Spacer(modifier = Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(LocalKartolikaColors.current.card)
                .padding(20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.Refresh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = remember(tick, lastSyncAt) { lastSyncLabel(lastSyncAt) },
                    color = LocalKartolikaColors.current.inkDark,
                    fontSize = 14.sp,
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            OutlinedButton(
                onClick = {
                    isSyncing = true
                    syncMessage = null
                    scope.launch {
                        // У гостя синхронизация не выполняется: RLS требует сессию.
                        val authed = runCatching {
                            SupabaseClientProvider.client.auth.currentSessionOrNull()
                        }.getOrNull() != null
                        val ok = authed && runCatching { ServiceLocator.syncRepository.syncNow() }
                            .getOrDefault(false)
                        isSyncing = false
                        if (ok) {
                            PerfSettings.setLastSyncAt(System.currentTimeMillis())
                            syncOk = true
                            syncMessage = "Синхронизация завершена"
                        } else if (!authed) {
                            syncOk = false
                            syncMessage = "Войдите в аккаунт (Профиль), чтобы синхронизировать."
                        } else {
                            syncOk = false
                            syncMessage = "Не удалось синхронизировать. Проверь интернет и настройки Supabase."
                        }
                    }
                },
                enabled = !isSyncing,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.5.dp, LocalKartolikaColors.current.accentTeal),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = LocalKartolikaColors.current.accentTeal,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = LocalKartolikaColors.current.accentTeal,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    if (isSyncing) "Синхронизация…" else "Синхронизировать",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            syncMessage?.let { message ->
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    message,
                    color = if (syncOk) LocalKartolikaColors.current.inkGray else LocalKartolikaColors.current.deleteRed,
                    fontSize = 12.sp,
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))
        SectionLabel("ПРОИЗВОДИТЕЛЬНОСТЬ")
        Spacer(modifier = Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(LocalKartolikaColors.current.card),
        ) {
            SettingSwitchRow(
                label = "Кластеризация меток",
                checked = clusteringEnabled,
                onCheckedChange = { PerfSettings.setClusteringEnabled(it) },
            )
            HorizontalDivider(
                color = LocalKartolikaColors.current.divider,
                thickness = 1.dp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            SettingSwitchRow(
                label = "Панель производительности на карте",
                checked = perfPanelEnabled,
                onCheckedChange = { PerfSettings.setPerfPanelEnabled(it) },
            )
        }
    }
}

/** Строка настроек с переключателем. */
@Composable
private fun SettingSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            color = LocalKartolikaColors.current.inkDark,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                uncheckedTrackColor = LocalKartolikaColors.current.offTrack,
                uncheckedThumbColor = LocalKartolikaColors.current.offThumb,
                uncheckedBorderColor = LocalKartolikaColors.current.offBorder,
            ),
        )
    }
}

/** Заголовок раздела: капс, тёмно-зелёный, с разрядкой. */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        color = LocalKartolikaColors.current.accentDark,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 2.sp,
    )
}

/** Переключатель темы: капсула с мятной подсветкой активного сегмента. */
@Composable
private fun ThemeSegmented(selected: ThemeMode) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(LocalKartolikaColors.current.card)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        themeOptions.forEach { option ->
            val isSelected = option.mode == selected
            Text(
                option.label,
                color = if (isSelected) LocalKartolikaColors.current.inkDark else LocalKartolikaColors.current.inkGray,
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (isSelected) LocalKartolikaColors.current.mintActive else Color.Transparent)
                    .clickable { ThemeSettings.set(option.mode) }
                    .padding(vertical = 12.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Подпись времени последней синхронизации. */
private fun lastSyncLabel(lastSyncMillis: Long): String {
    if (lastSyncMillis == 0L) return "Последняя синхронизация: ещё не было"
    val elapsedMinutes = (System.currentTimeMillis() - lastSyncMillis).coerceAtLeast(0) / 60_000
    return when {
        elapsedMinutes < 1 -> "Последняя синхронизация: только что"
        elapsedMinutes < 60 -> "Последняя синхронизация: $elapsedMinutes мин назад"
        elapsedMinutes < 24 * 60 -> "Последняя синхронизация: ${elapsedMinutes / 60} ч назад"
        else -> {
            val time = Instant.ofEpochMilli(lastSyncMillis)
                .atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
            "Последняя синхронизация: $time"
        }
    }
}

private data class ThemeOption(
    val mode: ThemeMode,
    val label: String,
)

private val themeOptions = listOf(
    ThemeOption(ThemeMode.SYSTEM, "Системная"),
    ThemeOption(ThemeMode.LIGHT, "Светлая"),
    ThemeOption(ThemeMode.DARK, "Тёмная"),
)

