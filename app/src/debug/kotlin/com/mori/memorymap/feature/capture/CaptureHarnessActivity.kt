package com.mori.memorymap.feature.capture

import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mori.memorymap.designsystem.MoriFoundationTheme
import com.mori.memorymap.feature.memory.CaptureStore
import com.mori.memorymap.feature.memory.LocalMemoryRepository
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * The real camera screen over an empty memory store in the cache: no account, none of the owner's memories, and any
 * photo taken here is deleted at once. For frame timing of the viewfinder's motion only (nothing is recorded).
 */
class CaptureHarnessActivity : ComponentActivity() {
    private val work = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val root = File(cacheDir, "shared/capture-test").also { if (it.exists()) it.deleteRecursively(); it.mkdirs() }
        val captures = CaptureStore(File(root, "captures"))
        val repository = LocalMemoryRepository(File(root, "memories"), captures)
        work.launch { repository.load() }
        val viewModel = CaptureViewModel(repository, captures, work)
        // qaOpening: wait 1.5 s on a plain page, then open the camera with its opening (frame timing of the opening).
        val opening = intent.getBooleanExtra("qaOpening", false)
        // qaDelay without qaOpening: the same wait, then the camera without its opening (the baseline to compare).
        val waits = opening || intent.getBooleanExtra("qaDelay", false)
        setContent {
            MoriFoundationTheme {
                var shown by remember { mutableStateOf(!waits) }
                LaunchedEffect(Unit) {
                    if (!waits) return@LaunchedEffect
                    delay(1_500)
                    shown = true
                    // qaRepeat: close and open again in the same (warm) process, as the app does from the map.
                    if (intent.getBooleanExtra("qaRepeat", false)) {
                        delay(3_000)
                        shown = false
                        delay(1_500)
                        shown = true
                    }
                }
                if (shown) CompositionLocalProvider(LocalCameraOpening provides opening) {
                    CaptureScreen(viewModel, onClose = ::finish, onCaptured = { name -> File(root, "captures/$name").delete() },
                        onNavigate = {})
                }
            }
        }
    }

    override fun onDestroy() {
        work.cancel()
        File(cacheDir, "shared/capture-test").deleteRecursively()
        super.onDestroy()
    }
}
