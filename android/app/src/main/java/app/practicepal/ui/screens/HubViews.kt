package app.practicepal.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.practicepal.R
import app.practicepal.content.Lang
import app.practicepal.hub.HotspotInfo
import app.practicepal.hub.NearbyStatus
import app.practicepal.hub.StudentLink
import app.practicepal.ui.Panel
import app.practicepal.ui.QrImage
import app.practicepal.ui.SecondaryButton
import app.practicepal.ui.SectionTitle
import app.practicepal.ui.n

private val Green = Color(0xFF2E7D4F)
private val Amber = Color(0xFFB26A00)

@Composable
private fun Dot(color: Color) = Box(Modifier.size(10.dp).background(color, CircleShape))

/** A student phone's link to the teacher, with the Wi-Fi fallback after 10 seconds of searching. */
@Composable
fun StudentHubStatus(link: StudentLink, teacher: String?, offerWifi: Boolean, onJoinWifi: () -> Unit) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val (color, text) = when (link) {
                StudentLink.NEARBY -> Green to stringResource(R.string.hub_connected_nearby, teacher ?: "")
                StudentLink.WIFI -> Green to stringResource(R.string.hub_connected_wifi, teacher ?: "")
                StudentLink.JOINING_WIFI -> Amber to stringResource(R.string.hub_joining_wifi)
                StudentLink.SEARCHING -> Amber to stringResource(R.string.hub_searching)
                StudentLink.OFF -> Color.Gray to stringResource(R.string.hub_off)
            }
            Dot(color)
            Text(text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        if (offerWifi && link == StudentLink.SEARCHING) {
            SecondaryButton(stringResource(R.string.hub_join_wifi), onJoinWifi)
        }
    }
}

/** The teacher's classroom hub: Nearby status, connected phones, and the hotspot QR fallback. */
@Composable
fun ClassroomSection(
    lang: Lang,
    nearby: NearbyStatus,
    phones: List<String>,
    hotspot: HotspotInfo?,
    hotspotStarting: Boolean,
    hotspotError: String?,
    locationOff: Boolean,
) {
    Panel {
        SectionTitle(stringResource(R.string.classroom))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Dot(
                when (nearby) {
                    NearbyStatus.ADVERTISING -> Green
                    NearbyStatus.FAILED -> MaterialTheme.colorScheme.error
                    else -> Amber
                },
            )
            Text(
                stringResource(
                    when (nearby) {
                        NearbyStatus.ADVERTISING -> R.string.nearby_on
                        NearbyStatus.FAILED -> R.string.nearby_failed
                        NearbyStatus.STARTING -> R.string.nearby_starting
                        NearbyStatus.OFF -> R.string.hub_off
                    },
                ),
            )
        }
        Text(
            stringResource(R.string.phones_connected, lang.n(phones.size)),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 8.dp),
        )
        phones.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
        if (locationOff) {
            Text(stringResource(R.string.location_off), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
        }
        when {
            hotspot != null -> Column(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.hotspot_scan), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                QrImage(hotspot.toQr(), 200.dp, stringResource(R.string.hotspot_scan))
                Text(stringResource(R.string.hotspot_name, hotspot.ssid), style = MaterialTheme.typography.bodySmall)
            }
            hotspotStarting -> Text(stringResource(R.string.hotspot_starting), modifier = Modifier.padding(top = 8.dp))
            hotspotError != null -> Text(
                stringResource(R.string.hotspot_failed, hotspotError),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}
