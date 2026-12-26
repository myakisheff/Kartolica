package com.kartolika.app.ui.screens.about

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.outlined.Copyright
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kartolika.app.BuildConfig
import com.kartolika.app.R
import com.kartolika.app.ui.theme.LocalKartolikaColors

/**
 * Экран «О приложении» в стиле редизайна: описание по макету 10,
 * блоки «Контакты» и «Правовая информация» в карточках, как на настройках.
 */
@Composable
fun AboutScreen() {
    val colors = LocalKartolikaColors.current
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Логотип и название — без изменений
        Image(
            painterResource(id = R.drawable.app_logo),
            contentDescription = "App logo",
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(80.dp),
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Картолика",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = colors.inkDark,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Версия ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inkGray,
        )
        Spacer(modifier = Modifier.height(24.dp))

        // Описание по макету
        Text(
            text = "Собирайте любимые места на своих картах, добавляйте фото и заметки. " +
                "Карты доступны без сети, а изменения синхронизируются, когда появляется подключение.",
            color = colors.inkGray,
            fontSize = 15.sp,
            lineHeight = 22.sp,
            textAlign = TextAlign.Center,
        )

        Spacer(modifier = Modifier.height(28.dp))
        SectionLabel("КОНТАКТЫ")
        Spacer(modifier = Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(colors.card)
                .clickable {
                    uriHandler.openUri("mailto:support@kartolika.app?subject=Картолика: обращение")
                }
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Outlined.MailOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    "support@kartolika.app",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                "Пишите, если нашли ошибку или хотите что-то предложить.",
                color = colors.inkGray,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 34.dp),
            )
        }

        Spacer(modifier = Modifier.height(28.dp))
        SectionLabel("ПРАВОВАЯ ИНФОРМАЦИЯ")
        Spacer(modifier = Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(colors.card),
        ) {
            LegalRow(
                icon = { Icon(Icons.Outlined.Copyright, contentDescription = null, tint = colors.accentTeal, modifier = Modifier.size(20.dp)) },
                text = "© 2026 Картолика. Все права защищены.",
                color = colors.inkDark,
                fontSize = 14.sp,
            )
            HorizontalDivider(
                color = colors.divider,
                thickness = 1.dp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            LegalRow(
                icon = { Icon(Icons.Outlined.Map, contentDescription = null, tint = colors.accentTeal, modifier = Modifier.size(20.dp)) },
                text = "Карты предоставлены сервисом «Яндекс Карты» (Yandex MapKit SDK).",
                color = colors.inkGray,
                fontSize = 13.sp,
            )
            HorizontalDivider(
                color = colors.divider,
                thickness = 1.dp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            LegalRow(
                icon = { Icon(Icons.Outlined.Link, contentDescription = null, tint = colors.accentTeal, modifier = Modifier.size(20.dp)) },
                text = "Условия использования Яндекс Карт",
                color = colors.accentTeal,
                fontSize = 13.sp,
                onClick = { uriHandler.openUri("https://yandex.ru/legal/maps_api/") },
            )
            HorizontalDivider(
                color = colors.divider,
                thickness = 1.dp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            LegalRow(
                icon = { Icon(Icons.Outlined.Link, contentDescription = null, tint = colors.accentTeal, modifier = Modifier.size(20.dp)) },
                text = "Информация о правообладателях картографических данных: https://yandex.ru/legal/right_holders",
                color = colors.inkGray,
                fontSize = 13.sp,
                onClick = { uriHandler.openUri("https://yandex.ru/legal/right_holders") },
            )
        }
    }
}

/** Строка правовой информации с иконкой и необязательным переходом по ссылке. */
@Composable
private fun LegalRow(
    icon: @Composable () -> Unit,
    text: String,
    color: androidx.compose.ui.graphics.Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(modifier = Modifier.width(12.dp))
        Text(text, color = color, fontSize = fontSize, lineHeight = (fontSize.value * 1.45f).sp)
    }
}

/** Заголовок раздела: капс, чирок, с разрядкой — как на настройках. */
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
