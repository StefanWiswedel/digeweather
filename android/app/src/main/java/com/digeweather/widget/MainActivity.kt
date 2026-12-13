package com.digeweather.widget

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.digeweather.widget.ui.CarScreen
import com.digeweather.widget.ui.DigeTheme
import com.digeweather.widget.ui.Pal
import com.digeweather.widget.ui.WeatherScreen
import com.digeweather.widget.ui.body
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Pal.bgBase.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Pal.bgSurface.toArgb()),
        )
        super.onCreate(savedInstanceState)
        RefreshWorker.schedule(this)
        // Needed on Android 13+ for the low-battery and pre-heat notifications.
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        setContent { DigeTheme { App() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun App(vm: AppViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    // Refresh when opened (also from a widget tap) and every minute while on screen,
    // like the web dashboard.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                vm.refresh()
                delay(60_000)
            }
        }
    }

    Scaffold(
        containerColor = Pal.bgBase,
        bottomBar = {
            NavigationBar(containerColor = Pal.bgSurface, tonalElevation = 0.dp) {
                val colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Pal.accent, selectedTextColor = Pal.accent,
                    unselectedIconColor = Pal.textTertiary, unselectedTextColor = Pal.textTertiary,
                    indicatorColor = Pal.bgOverlay,
                )
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 }, colors = colors,
                    icon = { Icon(painterResource(R.drawable.ic_tab_weather), contentDescription = null) },
                    label = { Text("Weather", style = body(12.sp)) },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 }, colors = colors,
                    icon = { Icon(painterResource(R.drawable.ic_tab_car), contentDescription = null) },
                    label = { Text("Car", style = body(12.sp)) },
                )
            }
        },
    ) { inner ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = { vm.refresh(forceForecast = true) },
            modifier = Modifier.fillMaxSize().background(Pal.bgBase).padding(top = inner.calculateTopPadding()),
        ) {
            val pad = PaddingValues(bottom = inner.calculateBottomPadding() + 16.dp)
            Box(Modifier.fillMaxSize()) {
                when (tab) {
                    0 -> WeatherScreen(state, pad)
                    else -> CarScreen(state, vm, pad)
                }
            }
        }
    }
}
