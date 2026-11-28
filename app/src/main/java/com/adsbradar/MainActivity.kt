package com.adsbradar

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val viewModel: RadarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Keep the display on while the app is in front, as it is used in the cockpit.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                var granted by remember { mutableStateOf(hasLocationPermission()) }
                val launcher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestMultiplePermissions()
                ) { result -> granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true }

                LaunchedEffect(granted) {
                    if (granted) viewModel.start()
                    else launcher.launch(
                        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                    )
                }

                Box(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
                    if (granted) {
                        val state by viewModel.state.collectAsStateWithLifecycle()
                        var showList by remember { mutableStateOf(false) }
                        if (showList) {
                            TrafficListScreen(state, viewModel::zoomIn, viewModel::zoomOut) { showList = false }
                        } else {
                            RadarScreen(state, viewModel::zoomIn, viewModel::zoomOut, { showList = true }, viewModel::toggleDemo)
                        }
                    } else {
                        Text(
                            "This app needs precise location to show traffic around you.",
                            color = Color.White,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        )
                    }
                }
            }
        }
    }

    private fun hasLocationPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
}

private val Red = Color(0xFFFF3B30)
private val Yellow = Color(0xFFFFCC00)
private val Green = Color(0xFF34C759)
private val Grey = Color(0xFF8E8E93)
private val Cyan = Color(0xFF00E5FF)

fun AltitudeBand.color(): Color = when (this) {
    AltitudeBand.RED -> Red
    AltitudeBand.YELLOW -> Yellow
    AltitudeBand.GREEN -> Green
    AltitudeBand.UNKNOWN -> Grey
}

@Composable
fun TrafficListScreen(state: RadarState, onZoomIn: () -> Unit, onZoomOut: () -> Unit, onShowRadar: () -> Unit) {
    val mono = FontFamily.Monospace
    Column(Modifier.fillMaxSize().padding(12.dp)) {
        // Own position and data status.
        val own = state.ownship
        Text(
            if (own == null) "Waiting for GPS..."
            else String.format(
                Locale.US, "OWN  %s ft   TRK %s   GS %s kt   ±%s m",
                own.altFt?.toString() ?: "---",
                own.trackDeg?.let { "%03.0f°".format(Locale.US, it) } ?: "---",
                own.speedKt?.let { "%.0f".format(Locale.US, it) } ?: "--",
                own.accuracyM?.let { "%.0f".format(Locale.US, it) } ?: "--",
            ),
            color = Cyan, fontFamily = mono, fontSize = 14.sp,
        )
        val age = state.dataAgeSec
        val stale = age == null || age > 10
        Text(
            when {
                state.error != null && stale -> "NO TRAFFIC DATA: ${state.error}"
                age == null -> "Waiting for traffic data..."
                else -> "Traffic data ${age}s old   ${state.targets.size} aircraft"
            },
            color = if (stale) Red else Grey, fontFamily = mono, fontSize = 13.sp,
            fontWeight = if (stale) FontWeight.Bold else FontWeight.Normal,
        )

        // Range buttons, the app's only setting.
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            RangeButton("−", onZoomIn)
            Text(
                "${state.rangeNm} NM", color = Color.White, fontFamily = mono, fontSize = 22.sp,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            RangeButton("+", onZoomOut)
            Spacer(Modifier.width(16.dp))
            androidx.compose.material3.TextButton(onClick = onShowRadar) {
                Text("RADAR", color = Grey, fontFamily = mono)
            }
        }

        LazyColumn(Modifier.fillMaxSize()) {
            items(state.targets, key = { it.aircraft.hex }) { t -> TargetRow(t) }
        }
    }
}

@Composable
internal fun RangeButton(label: String, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1C1C1E), contentColor = Color.White),
        modifier = Modifier.size(56.dp),
    ) { Text(label, fontSize = 24.sp) }
}

@Composable
private fun TargetRow(t: Target) {
    val c = t.band.color()
    val ac = t.aircraft
    val alt = when {
        ac.onGround -> "GND"
        ac.altBaroFt != null -> "${ac.altBaroFt} ft"
        ac.altGeomFt != null -> "${ac.altGeomFt} ft"
        else -> "--- ft"
    }
    val rel = t.relativeAltFt?.let { if (it >= 0) "+$it" else "$it" } ?: ""
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).background(c, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(
            String.format(
                Locale.US, "%-8s %-7s %8s %6s  %4.1fNM %03.0f°  hdg %s",
                ac.label.take(8), (ac.registration ?: "").take(7), alt, rel,
                t.distanceNm, t.bearingDeg,
                ac.trackDeg?.let { "%03.0f°".format(Locale.US, it) } ?: "---",
            ),
            color = c, fontFamily = FontFamily.Monospace, fontSize = 13.sp,
        )
    }
}
