package com.example.swipeclean

import android.app.Activity
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize()) { SwipeCleanApp() }
            }
        }
    }
}

@Composable
fun SwipeCleanApp(vm: SwipeViewModel = viewModel()) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()

    var hasAccess by remember { mutableStateOf(hasMediaAccess(context)) }
    var showReview by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { hasAccess = hasMediaAccess(context) }

    // Moves everything in the "to delete" pile to the system trash (recoverable ~30 days).
    val trashLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            vm.onTrashed()
            showReview = false
        }
    }

    LaunchedEffect(hasAccess) { if (hasAccess) vm.load() }

    when {
        !hasAccess -> PermissionScreen(
            onGrant = { permissionLauncher.launch(requiredMediaPermissions()) },
            onOpenSettings = { openAppSettings(context) },
        )

        state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        showReview -> ReviewScreen(
            state = state,
            onBack = { showReview = false },
            onRestore = vm::restoreFromTrash,
            onConfirmDelete = {
                val pi = MediaStore.createTrashRequest(
                    context.contentResolver,
                    state.trash.map { it.uri },
                    true,
                )
                trashLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
            },
        )

        else -> SwipeScreen(
            state = state,
            onKeep = vm::keep,
            onDelete = vm::markDelete,
            onUndo = vm::undo,
            onReview = { showReview = true },
        )
    }
}
