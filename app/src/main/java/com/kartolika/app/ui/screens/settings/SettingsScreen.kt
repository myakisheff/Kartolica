package com.kartolika.app.ui.screens.settings

import com.kartolika.app.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.kartolika.app.data.local.PerfSettings
import com.kartolika.app.di.ServiceLocator
import com.kartolika.app.ui.theme.ThemeMode
import com.kartolika.app.ui.theme.ThemeSettings
import kotlinx.coroutines.launch

/**
 * Экран настроек: смена темы (как в системе / светлая / тёмная)
 * и ручная синхронизация с Supabase.
 */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val themeMode by ThemeSettings.mode.collectAsState()

    var isSyncing by remember { mutableStateOf(false) }
    var syncMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Тема", style = MaterialTheme.typography.titleMedium)

        // Переключатель в стиле segmented control: Система / Светлая / Тёмная
        ThemeSegmented(selected = themeMode)

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        Text("Данные", style = MaterialTheme.typography.titleMedium)
        Text(
            "Синхронизация отправляет локальные изменения (карты, метки) в Supabase " +
                    "и подтягивает обновления с сервера.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Button(
            onClick = {
                isSyncing = true
                syncMessage = null
                scope.launch {
                    val ok = runCatching { ServiceLocator.syncRepository.syncNow() }
                        .getOrDefault(false)
                    isSyncing = false
                    syncMessage = if (ok) {
                        "Синхронизация завершена"
                    } else {
                        "Не удалось синхронизировать. Проверь интернет и настройки Supabase."
                    }
                }
            },
            enabled = !isSyncing,
        ) {
            if (isSyncing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text(if (isSyncing) "Синхронизация…" else "Синхронизировать")
        }

        syncMessage?.let { message ->
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

        Text("Производительность", style = MaterialTheme.typography.titleMedium)
        Text(
            "Кластеризация схлопывает близкие метки в одну с числом. ",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        val clusteringEnabled by PerfSettings.clusteringEnabled.collectAsState()
        val perfPanelEnabled by PerfSettings.perfPanelEnabled.collectAsState()

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Кластеризация меток",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Switch(
                checked = clusteringEnabled,
                onCheckedChange = { PerfSettings.setClusteringEnabled(it) },
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Панель производительности на карте",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
            )
            Switch(
                checked = perfPanelEnabled,
                onCheckedChange = { PerfSettings.setPerfPanelEnabled(it) },
            )
        }
    }
}

@Composable
private fun ThemeSegmented(selected: ThemeMode) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        themeOptions.forEach { option ->
            val isSelected = option.mode == selected
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (isSelected) {
                            MaterialTheme.colorScheme.surface
                        } else {
                            Color.Transparent
                        },
                    )
                    .clickable { ThemeSettings.set(option.mode) }
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painter = painterResource(option.iconRes),
                    contentDescription = null,
                    tint = if (isSelected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    option.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }
    }
}

private data class ThemeOption(
    val mode: ThemeMode,
    val label: String,
    val iconRes: Int,
)

private val themeOptions = listOf(
    ThemeOption(ThemeMode.SYSTEM, "Система", R.drawable.ic_theme_system),
    ThemeOption(ThemeMode.LIGHT, "Светлая", R.drawable.ic_theme_light),
    ThemeOption(ThemeMode.DARK, "Тёмная", R.drawable.ic_theme_dark),
)
