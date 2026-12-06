package com.phantomshield.app.ui

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.phantomshield.app.R
import com.phantomshield.app.monitor.TouchMonitor
import com.phantomshield.app.service.TouchMonitorService
import com.phantomshield.app.ui.compose.AreaManagerScreen
import com.phantomshield.app.ui.compose.DetectionScreen
import com.phantomshield.app.ui.compose.LogViewerScreen
import com.phantomshield.app.ui.compose.MainScreen
import com.phantomshield.app.ui.compose.SettingsScreen
import com.phantomshield.app.ui.theme.PhantomShieldTheme

class MainActivityCompose : ComponentActivity() {

    companion object {
        const val EXTRA_START_DETECTION = "start_detection"
        private const val REQUEST_NOTIFICATIONS = 31
    }

    private var sessionResult by mutableStateOf<SessionResult?>(null)
    private var pendingDetection = false

    private val overlayPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (Settings.canDrawOverlays(this)) {
            launchSession()
        } else {
            Toast.makeText(
                this,
                getString(R.string.monitor_need_overlay),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != TouchMonitorService.ACTION_SESSION_FINISHED) return
            sessionResult = SessionResult(
                touches = intent.getIntExtra(TouchMonitorService.EXTRA_TOUCHES, 0),
                ghosts = intent.getIntExtra(TouchMonitorService.EXTRA_GHOSTS, 0),
                zones = intent.getIntExtra(TouchMonitorService.EXTRA_ZONES, 0),
                blocked = intent.getBooleanExtra(TouchMonitorService.EXTRA_BLOCKED, false)
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)

        pendingDetection = intent?.getBooleanExtra(EXTRA_START_DETECTION, false) == true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQUEST_NOTIFICATIONS)
        }

        setContent {
            PhantomShieldTheme {
                val running by TouchMonitor.state.collectAsState()
                ImmersiveWhileRunning(running.running)

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation(onStartDetection = { requestDetection() })
                }

                sessionResult?.let { result ->
                    SessionResultDialog(result) { sessionResult = null }
                }
            }
        }

        if (pendingDetection) {
            pendingDetection = false
            requestDetection()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_START_DETECTION, false)) {
            requestDetection()
        }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            sessionReceiver,
            IntentFilter(TouchMonitorService.ACTION_SESSION_FINISHED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStop() {
        super.onStop()
        try {
            unregisterReceiver(sessionReceiver)
        } catch (e: Exception) {
            // already unregistered
        }
    }

    /** Starts a session, or stops the one that is already running. */
    fun requestDetection() {
        if (TouchMonitor.isRunning) {
            TouchMonitorService.stop(this)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            overlayPermissionLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }
        launchSession()
    }

    private fun launchSession() {
        TouchMonitorService.start(this)
        Toast.makeText(this, getString(R.string.session_started), Toast.LENGTH_SHORT).show()
    }

    @Composable
    private fun ImmersiveWhileRunning(running: Boolean) {
        DisposableEffect(running) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (running) {
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
            onDispose { }
        }
    }
}

data class SessionResult(
    val touches: Int,
    val ghosts: Int,
    val zones: Int,
    val blocked: Boolean
)

@Composable
private fun SessionResultDialog(result: SessionResult, onDismiss: () -> Unit) {
    val message = when {
        result.touches == 0 ->
            "No touch was recorded. Grant 'Display over other apps' and keep the session running " +
                "while the phone sits idle."
        result.zones == 0 ->
            "${result.touches} touches recorded, ${result.ghosts} looked like ghosts, but no " +
                "stable area was found. Run a longer session."
        result.blocked ->
            "${result.ghosts} ghost touches out of ${result.touches}. " +
                "${result.zones} dead zone(s) created and blocking is active."
        else ->
            "${result.ghosts} ghost touches out of ${result.touches}. " +
                "${result.zones} dead zone(s) saved - enable blocking from the home screen."
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painterResource(if (result.zones > 0) R.drawable.ic_check_circle else R.drawable.ic_info),
                contentDescription = null,
                tint = if (result.zones > 0) MaterialTheme.colorScheme.tertiary
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        title = { Text(if (result.zones > 0) "Session analysed" else "Nothing to block yet") },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("OK") }
        }
    )
}

@Composable
private fun DockItem(destination: Destination, selected: Boolean, onClick: () -> Unit) {
    val background by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        tween(220),
        label = "dockBackground"
    )
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .clickable { onClick() }
            .background(background)
            .padding(horizontal = if (selected) 14.dp else 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painterResource(destination.icon),
            contentDescription = destination.label,
            modifier = Modifier.size(20.dp),
            tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        AnimatedVisibility(visible = selected, enter = fadeIn(tween(160)) + expandHorizontally(), exit = fadeOut(tween(120))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(7.dp))
                Text(
                    destination.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

private data class Destination(
    val route: String,
    val label: String,
    val icon: Int
)

private val destinations = listOf(
    Destination("home", "Home", R.drawable.ic_home),
    Destination("detection", "Detect", R.drawable.ic_ghost),
    Destination("zones", "Zones", R.drawable.ic_grid),
    Destination("settings", "Settings", R.drawable.ic_settings)
)

@Composable
fun AppNavigation(onStartDetection: () -> Unit) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            // The dock floats, centred, and gets out of the way on the detection page so the map
            // owns the whole screen.
            if (currentRoute != "detection") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(30.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        ),
                        shadowElevation = 18.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            destinations.forEach { destination ->
                                DockItem(
                                    destination = destination,
                                    selected = currentRoute == destination.route,
                                    onClick = {
                                        navController.navigate(destination.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    ) { inner ->
        NavHost(
            navController = navController,
            startDestination = "home",
            modifier = Modifier.padding(bottom = inner.calculateBottomPadding()),
            enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 14 } },
            exitTransition = { fadeOut(tween(160)) },
            popEnterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(260)) { -it / 14 } },
            popExitTransition = { fadeOut(tween(160)) }
        ) {
            composable("home") {
                MainScreen(
                    onNavigateToDetection = {
                        navController.navigate("detection")
                        onStartDetection()
                    },
                    onNavigateToAreaManager = { navController.navigate("zones") },
                    onNavigateToSettings = { navController.navigate("settings") },
                    onNavigateToLogs = { navController.navigate("logs") }
                )
            }
            composable("detection") {
                DetectionScreen(onStartDetection = onStartDetection)
            }
            composable("zones") { AreaManagerScreen() }
            composable("settings") { SettingsScreen() }
            composable("logs") {
                LogViewerScreen(onNavigateBack = { navController.popBackStack() })
            }
        }
    }
}
