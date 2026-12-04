package com.example.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.example.core.i18n.AppStrings
import com.example.core.i18n.LocalAppStrings
import com.example.domain.model.ScanCategory

fun ScanCategory.icon(): ImageVector = when (this) {
    ScanCategory.URL -> Icons.Rounded.Link
    ScanCategory.WIFI -> Icons.Rounded.Wifi
    ScanCategory.CONTACT -> Icons.Rounded.Person
    ScanCategory.PHONE -> Icons.Rounded.Phone
    ScanCategory.SMS -> Icons.Rounded.Sms
    ScanCategory.EMAIL -> Icons.Rounded.AlternateEmail
    ScanCategory.GEO -> Icons.Rounded.LocationOn
    ScanCategory.CALENDAR -> Icons.Rounded.Event
    ScanCategory.WHATSAPP -> Icons.AutoMirrored.Rounded.Chat
    ScanCategory.TELEGRAM -> Icons.AutoMirrored.Rounded.Send
    ScanCategory.TOTP -> Icons.Rounded.Key
    ScanCategory.PRODUCT -> Icons.Rounded.Sell
    ScanCategory.TEXT -> Icons.Rounded.TextFields
}

fun ScanCategory.localizedLabel(strings: AppStrings): String = when (this) {
    ScanCategory.URL -> strings.catUrl
    ScanCategory.WIFI -> strings.catWifi
    ScanCategory.CONTACT -> strings.catContact
    ScanCategory.PHONE -> strings.catPhone
    ScanCategory.SMS -> strings.catSms
    ScanCategory.EMAIL -> strings.catEmail
    ScanCategory.GEO -> strings.catGeo
    ScanCategory.CALENDAR -> strings.catCalendar
    ScanCategory.WHATSAPP -> strings.catWhatsapp
    ScanCategory.TELEGRAM -> strings.catTelegram
    ScanCategory.TOTP -> strings.catTotp
    ScanCategory.PRODUCT -> strings.catProduct
    ScanCategory.TEXT -> strings.catText
}

@Composable
fun CategoryBadge(
    category: ScanCategory,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = containerColor,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = category.icon(),
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = category.localizedLabel(strings),
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1
            )
        }
    }
}
