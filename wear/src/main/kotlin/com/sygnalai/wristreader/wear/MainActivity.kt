package com.sygnalai.wristreader.wear

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.sygnalai.wristreader.shared.geometry.DeviceMetrics
import com.sygnalai.wristreader.shared.model.WristDoc
import com.sygnalai.wristreader.wear.ui.DeleteConfirmScreen
import com.sygnalai.wristreader.wear.ui.LibraryScreen
import com.sygnalai.wristreader.wear.ui.LibraryViewModel
import com.sygnalai.wristreader.wear.ui.ReaderScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val viewModel: LibraryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WearApp
        lifecycleScope.launch {
            val bounds = windowManager.currentWindowMetrics.bounds
            val metrics = DeviceMetrics.forScreen(
                widthPx = bounds.width(),
                heightPx = bounds.height(),
                density = resources.displayMetrics.density,
                isRound = resources.configuration.isScreenRound,
            )
            runCatching { app.dataLayer.publishDeviceMetrics(metrics) }
                .onFailure { Log.w(TAG, "Cannot publish device metrics", it) }
            withContext(Dispatchers.IO) {
                runCatching { app.dataLayer.reconcile(app.receiver) }
                    .onFailure { Log.w(TAG, "Reconciliation failed", it) }
            }
            app.notifyLibraryChanged()
        }

        setContent {
            MaterialTheme {
                AppScaffold {
                    val nav = rememberSwipeDismissableNavController()
                    SwipeDismissableNavHost(navController = nav, startDestination = "library") {
                        composable("library") {
                            val entries by viewModel.entries.collectAsStateWithLifecycle()
                            LibraryScreen(
                                entries,
                                onOpen = { id -> nav.navigate("reader/$id") },
                                onLongPress = { id -> nav.navigate("delete/$id") },
                            )
                        }
                        composable("delete/{id}") { backStack ->
                            val id = backStack.arguments?.getString("id").orEmpty()
                            val entries by viewModel.entries.collectAsStateWithLifecycle()
                            val scope = rememberCoroutineScope()
                            DeleteConfirmScreen(
                                title = entries.firstOrNull { it.id == id }?.title.orEmpty(),
                                onDelete = {
                                    scope.launch {
                                        runCatching { viewModel.delete(id) }
                                            .onFailure { Log.w(TAG, "Delete failed", it) }
                                        nav.popBackStack()
                                    }
                                },
                                onCancel = { nav.popBackStack() },
                            )
                        }
                        composable("reader/{id}") { backStack ->
                            val id = backStack.arguments?.getString("id").orEmpty()
                            var doc by remember { mutableStateOf<WristDoc?>(null) }
                            var failed by remember { mutableStateOf(false) }
                            LaunchedEffect(id) {
                                doc = viewModel.open(id)
                                failed = doc == null
                            }
                            when {
                                doc != null -> ReaderScreen(doc!!)
                                failed -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(stringResource(R.string.document_unreadable))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refresh()
    }

    private companion object {
        const val TAG = "WristReader"
    }
}
