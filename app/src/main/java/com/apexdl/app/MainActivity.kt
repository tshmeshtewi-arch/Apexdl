package com.apexdl.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.apexdl.app.data.Downloads
import com.apexdl.app.ui.BrowserScreen
import com.apexdl.app.ui.DownloadSheet
import com.apexdl.app.ui.DownloadsScreen
import com.apexdl.app.ui.HomeScreen
import com.apexdl.app.ui.MainViewModel
import com.apexdl.app.ui.SettingsScreen
import com.apexdl.app.ui.VaultScreen
import com.apexdl.app.ui.theme.ApexColors
import com.apexdl.app.ui.theme.ApexTheme
import com.apexdl.app.util.LocaleHelper

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShare(intent)
        setContent {
            ApexTheme {
                MainContent(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShare(intent)
    }

    /** A link shared from another app ("Share" → ApexDL) is analysed right away. */
    private fun handleShare(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT)
            if (!text.isNullOrBlank()) vm.onShared(text)
        }
    }
}

@Composable
private fun MainContent(vm: MainViewModel) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showVault by rememberSaveable { mutableStateOf(false) }
    var browserUrl by rememberSaveable { mutableStateOf<String?>(null) }
    val homeState by vm.state.collectAsStateWithLifecycle()
    val items by Downloads.items.collectAsStateWithLifecycle()
    val activeCount = items.count { it.isActive }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        vm.added.collect { count ->
            Toast.makeText(context, context.getString(R.string.added_toast, count), Toast.LENGTH_SHORT).show()
        }
    }

    BackHandler(enabled = showVault) { showVault = false }

    Scaffold(
        containerColor = ApexColors.Bg,
        bottomBar = {
            if (!showVault && browserUrl == null) NavigationBar(containerColor = ApexColors.Card) {
                val colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = ApexColors.Sky,
                    indicatorColor = ApexColors.Blue,
                    unselectedIconColor = ApexColors.TextLo,
                    unselectedTextColor = ApexColors.TextLo
                )
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Rounded.Home, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_home)) },
                    colors = colors
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = {
                        BadgedBox(badge = {
                            if (activeCount > 0) {
                                Badge(containerColor = ApexColors.Cyan) { Text(activeCount.toString()) }
                            }
                        }) {
                            Icon(Icons.Rounded.Download, contentDescription = null)
                        }
                    },
                    label = { Text(stringResource(R.string.nav_downloads)) },
                    colors = colors
                )
                NavigationBarItem(
                    selected = tab == 2,
                    onClick = { tab = 2 },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                    label = { Text(stringResource(R.string.nav_settings)) },
                    colors = colors
                )
            }
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .background(ApexColors.Bg)
                .padding(padding)
        ) {
            Column(Modifier.fillMaxSize()) {
                when {
                    showVault -> VaultScreen(onClose = { showVault = false })
                    browserUrl != null -> BrowserScreen(
                        startUrl = browserUrl.orEmpty(),
                        vm = vm,
                        onClose = { browserUrl = null }
                    )
                    tab == 0 -> HomeScreen(vm, onBrowse = { url ->
                        vm.clearUrl()
                        browserUrl = url
                    })
                    tab == 1 -> DownloadsScreen()
                    else -> SettingsScreen(onOpenVault = { showVault = true })
                }
            }
        }
    }

    if (homeState.showSheet) DownloadSheet(vm, homeState)
}
