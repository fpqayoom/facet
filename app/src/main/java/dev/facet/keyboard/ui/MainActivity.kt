@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.facet.keyboard.ui

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.facet.keyboard.domain.LayoutRepository
import dev.facet.keyboard.domain.ThemeRepository
import org.koin.android.ext.android.get
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialExpressiveTheme(colorScheme = dynamicDarkOrDefault()) {
                var studio by rememberSaveable { mutableStateOf(false) }
                var editor by rememberSaveable { mutableStateOf(false) }
                var library by rememberSaveable { mutableStateOf(false) }
                Surface(Modifier.fillMaxSize()) {
                    if (library) {
                        BackHandler { library = false }
                        SnippetScreen(viewModel(factory = SnippetViewModel.factory(get(), get(), get(), get()))) { library = false }
                    } else
                    if (editor) {
                        BackHandler { editor = false }
                        LayoutStudio(viewModel(factory = LayoutStudioViewModel.factory(get()))) { editor = false }
                    } else
                    if (studio) {
                        BackHandler { studio = false }
                        ThemeStudio(viewModel(factory = ThemeStudioViewModel.factory(get()))) { studio = false }
                    } else
                    Column(Modifier.safeDrawingPadding().padding(24.dp), Arrangement.spacedBy(12.dp)) {
                        Text("Set up Facet", style = MaterialTheme.typography.headlineMedium)
                        Button({ startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) }) { Text("Enable keyboard") }
                        FilledTonalButton({ getSystemService(InputMethodManager::class.java).showInputMethodPicker() }) {
                            Text("Choose Facet")
                        }
                        OutlinedButton({ studio = true }) { Text("Theme Studio") }
                        OutlinedButton({ editor = true }) { Text("Layout Studio") }
                        OutlinedButton({ library = true }) { Text("Settings and privacy") }
                    }
                }
            }
        }
    }

    private fun dynamicDarkOrDefault() =
        if (android.os.Build.VERSION.SDK_INT >= 31) dynamicDarkColorScheme(this) else darkColorScheme()
}
