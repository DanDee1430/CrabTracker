package com.dwyer.crabpottracker

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.google.android.gms.location.*
import java.util.Locale
import kotlin.math.roundToInt

// Theme Colors matching screenshots
private val Cream = Color(0xFFF8F1E7)
private val Olive = Color(0xFF70520D)

class MainActivity : ComponentActivity() {
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        setContent {
            MaterialTheme {
                CrabTrackerApp(fusedLocationClient)
            }
        }
    }
}

@Composable
fun CrabTrackerApp(fusedLocationClient: FusedLocationProviderClient) {
    val context = LocalContext.current
    var currentLocation by remember { mutableStateOf<Location?>(null) }
    var anchorLocation by remember { mutableStateOf<Location?>(null) }
    var totalDistanceMeters by remember { mutableStateOf(0f) }
    var targetDistanceInput by remember { mutableStateOf(100) } // Default 100 feet
    var precisionFilterInput by remember { mutableStateOf(15) } // Default 15 feet
    var isTracking by remember { mutableStateOf(false) }
    var isMetric by remember { mutableStateOf(false) }
    var speedUnit by remember { mutableStateOf("mph") }
    var showSettings by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true
        if (!granted) {
            Toast.makeText(context, "Location permission required", Toast.LENGTH_LONG).show()
        }
    }

    val locationRequest = remember {
        LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000)
            .setMinUpdateIntervalMillis(500)
            .build()
    }

    val locationCallback = remember {
        object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                val location = locationResult.lastLocation ?: return
                
                // Sensitivity Adjustment: Filter out pings with accuracy > precisionFilter
                val filterMeters = if (isMetric) precisionFilterInput.toFloat() else precisionFilterInput / 3.28084f
                if (location.hasAccuracy() && location.accuracy > filterMeters) return

                val prev = currentLocation
                currentLocation = location
                
                if (isTracking) {
                    if (prev != null) {
                        totalDistanceMeters += prev.distanceTo(location)
                    }
                    val anchor = anchorLocation
                    if (anchor != null) {
                        val results = FloatArray(1)
                        Location.distanceBetween(
                            anchor.latitude, anchor.longitude,
                            location.latitude, location.longitude,
                            results
                        )
                        val dist = results[0]

                        val targetMeters = if (isMetric) targetDistanceInput.toFloat() else targetDistanceInput / 3.28084f
                        if (dist >= targetMeters) {
                            triggerAlert(context)
                            anchorLocation = location // Reset anchor immediately to measure next interval
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ))
        } else {
            fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback, Looper.getMainLooper())
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Cream) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            val unitLabel = if (isMetric) "meters" else "feet"
            
            // Accuracy Display at the top
            val currentAccDisplay = currentLocation?.let { 
                if (isMetric) it.accuracy else it.accuracy * 3.28084f
            } ?: 0f
            Text(
                text = "Current Accuracy: ${currentAccDisplay.roundToInt()} $unitLabel",
                color = Color.Black,
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                modifier = Modifier.padding(top = 32.dp)
            )

            Spacer(modifier = Modifier.height(32.dp))

            val distSinceAlert = anchorLocation?.let { 
                val results = FloatArray(1)
                Location.distanceBetween(
                    it.latitude, it.longitude,
                    currentLocation?.latitude ?: it.latitude, currentLocation?.longitude ?: it.longitude,
                    results
                )
                val d = results[0]
                if (isMetric) d else d * 3.28084f
            } ?: 0f
            
            val totalDistDisplay = if (isMetric) totalDistanceMeters else totalDistanceMeters * 3.28084f

            Text("Distance Since Last Alert: ${distSinceAlert.roundToInt()} $unitLabel", color = Color.Black)
            Text("Total Distance Travelled: ${totalDistDisplay.roundToInt()} $unitLabel", color = Color.Black)

            Spacer(modifier = Modifier.height(48.dp))

            // Target Distance adjustment
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { if (targetDistanceInput >= 10) targetDistanceInput -= 10 },
                    colors = ButtonDefaults.buttonColors(containerColor = Olive),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.size(width = 64.dp, height = 48.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("-", color = Color.White, fontSize = 24.sp)
                }
                
                Text(
                    text = "Target Distance: $targetDistanceInput $unitLabel",
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = Color.Black,
                    fontSize = 18.sp
                )

                Button(
                    onClick = { targetDistanceInput += 10 },
                    colors = ButtonDefaults.buttonColors(containerColor = Olive),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.size(width = 64.dp, height = 48.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("+", color = Color.White, fontSize = 24.sp)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Precision Filter adjustment
            Row(verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { if (precisionFilterInput >= 1) precisionFilterInput -= 1 },
                    colors = ButtonDefaults.buttonColors(containerColor = Olive),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.size(width = 64.dp, height = 48.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("-", color = Color.White, fontSize = 24.sp)
                }
                
                Text(
                    text = "Precision Filter: $precisionFilterInput $unitLabel",
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = Color.Black,
                    fontSize = 18.sp
                )

                Button(
                    onClick = { precisionFilterInput += 1 },
                    colors = ButtonDefaults.buttonColors(containerColor = Olive),
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.size(width = 64.dp, height = 48.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text("+", color = Color.White, fontSize = 24.sp)
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                        isTracking = true
                        anchorLocation = currentLocation
                        totalDistanceMeters = 0f
                        Toast.makeText(context, "Tracking Reset", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Permissions not granted", Toast.LENGTH_SHORT).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Olive),
                modifier = Modifier.width(100.dp),
                shape = RoundedCornerShape(50)
            ) {
                Text("Start", color = Color.White)
            }

            Spacer(modifier = Modifier.height(32.dp))

            LocationDetails(currentLocation, isMetric, speedUnit)

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = { showSettings = true },
                colors = ButtonDefaults.buttonColors(containerColor = Olive),
                modifier = Modifier.width(140.dp),
                shape = RoundedCornerShape(50)
            ) {
                Text("Settings", color = Color.White)
            }
        }
    }

    if (showSettings) {
        SettingsDialog(
            isMetric = isMetric,
            speedUnit = speedUnit,
            onDismiss = { showSettings = false },
            onSave = { metric, speed ->
                if (isMetric != metric) {
                    targetDistanceInput = if (metric) (targetDistanceInput / 3.28084f).roundToInt() 
                                         else (targetDistanceInput * 3.28084f).roundToInt()
                    precisionFilterInput = if (metric) (precisionFilterInput / 3.28084f).roundToInt()
                                          else (precisionFilterInput * 3.28084f).roundToInt()
                }
                isMetric = metric
                speedUnit = speed
                showSettings = false
            }
        )
    }
}

@Composable
fun LocationDetails(loc: Location?, isMetric: Boolean, speedUnit: String) {
    val unitLabel = if (isMetric) "meters" else "feet"
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Latitude: ${loc?.latitude ?: "..."}", color = Color.Black)
        Text("Longitude: ${loc?.longitude ?: "..."}", color = Color.Black)
        Text("Bearing: ${loc?.bearing ?: 0.0}", color = Color.Black)
        val acc = if (loc == null) 0f else if (isMetric) loc.accuracy else loc.accuracy * 3.28084f
        Text("Accuracy: ${acc.roundToInt()} $unitLabel", color = Color.Black)
        val speedVal = if (loc == null) 0f else if (isMetric) loc.speed else if (speedUnit == "mph") loc.speed * 2.23694f else loc.speed * 1.94384f
        val speedLabel = if (isMetric) "m/s" else speedUnit
        Text("Speed: ${String.format(Locale.US, "%.2f", speedVal)} $speedLabel", color = Color.Black)
    }
}

@Composable
fun SettingsDialog(isMetric: Boolean, speedUnit: String, onDismiss: () -> Unit, onSave: (Boolean, String) -> Unit) {
    var tempMetric by remember { mutableStateOf(isMetric) }
    var tempSpeed by remember { mutableStateOf(speedUnit) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Cream,
        shape = RoundedCornerShape(28.dp),
        title = { Text("Settings", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 24.sp) },
        text = {
            Column {
                Text("Select Units:", color = Color.Black)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = tempMetric, onClick = { tempMetric = true }, colors = RadioButtonDefaults.colors(selectedColor = Olive))
                    Text("Metric", color = Color.Black)
                    Spacer(modifier = Modifier.width(16.dp))
                    RadioButton(selected = !tempMetric, onClick = { tempMetric = false }, colors = RadioButtonDefaults.colors(selectedColor = Olive))
                    Text("Standard", color = Color.Black)
                }
                if (!tempMetric) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Speed Unit:", color = Color.Black)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = tempSpeed == "mph", onClick = { tempSpeed = "mph" }, colors = RadioButtonDefaults.colors(selectedColor = Olive))
                        Text("mph", color = Color.Black)
                        Spacer(modifier = Modifier.width(16.dp))
                        RadioButton(selected = tempSpeed == "knots", onClick = { tempSpeed = "knots" }, colors = RadioButtonDefaults.colors(selectedColor = Olive))
                        Text("knots", color = Color.Black)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(tempMetric, tempSpeed) },
                colors = ButtonDefaults.buttonColors(containerColor = Olive),
                shape = RoundedCornerShape(50)
            ) {
                Text("OK", color = Color.White)
            }
        }
    )
}

private fun triggerAlert(context: Context) {
    // Audio Alert
    try {
        val mediaPlayer = MediaPlayer.create(context, R.raw.short_beeps)
        mediaPlayer.setOnCompletionListener { it.release() }
        mediaPlayer.start()
    } catch (e: Exception) {
        e.printStackTrace()
    }

    // Vibration Alert (1500ms)
    val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        vibrator.vibrate(VibrationEffect.createOneShot(1500, VibrationEffect.DEFAULT_AMPLITUDE))
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(1500)
    }
    
    Toast.makeText(context, "Target Distance Reached!", Toast.LENGTH_SHORT).show()
}