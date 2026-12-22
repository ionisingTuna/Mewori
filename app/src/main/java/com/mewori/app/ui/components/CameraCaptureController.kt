package com.mewori.app.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.mewori.app.R
import com.mewori.app.core.util.LocalPhotoStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class CameraCaptureMode {
    PHOTO,
    VIDEO,
}

data class CameraCaptureResult(
    val targetTag: String,
    val mode: CameraCaptureMode,
    val uri: Uri,
    val tempFilePath: String?,
    val epochDay: Long,
    val pageIndex: Int,
)

class CameraCaptureController internal constructor(
    private val onRequest: (targetTag: String, mode: CameraCaptureMode, epochDay: Long, pageIndex: Int) -> Unit,
) {
    fun launch(
        targetTag: String,
        mode: CameraCaptureMode,
        epochDay: Long,
        pageIndex: Int = 0,
    ) {
        onRequest(targetTag, mode, epochDay, pageIndex)
    }
}

private val cameraCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

@Composable
fun rememberCameraCaptureController(
    fallbackEpochDay: Long,
    onCaptureReady: (CameraCaptureResult) -> Unit,
): CameraCaptureController {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val currentFallbackEpochDay by rememberUpdatedState(fallbackEpochDay)
    val currentOnCaptureReady by rememberUpdatedState(onCaptureReady)
    val cameraDeniedMessage = stringResource(id = R.string.permission_camera_denied)

    var pendingUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var pendingPageIndex by rememberSaveable { mutableIntStateOf(0) }
    var pendingTargetTag by rememberSaveable { mutableStateOf("") }
    var pendingModeName by rememberSaveable { mutableStateOf(CameraCaptureMode.PHOTO.name) }

    fun deleteTempAsync(path: String?) {
        if (path.isNullOrBlank()) return
        cameraCleanupScope.launch {
            withContext(NonCancellable) {
                LocalPhotoStorage.deleteLocalImage(appContext, path)
            }
        }
    }

    fun handleCaptureFinished(mode: CameraCaptureMode, success: Boolean) {
        val uri = pendingUriString?.let { Uri.parse(it) }
        val tempFilePath = pendingFilePath
        val targetTag = pendingTargetTag
        val targetEpochDay = pendingEpochDay ?: currentFallbackEpochDay
        val targetPageIndex = pendingPageIndex
        pendingUriString = null
        pendingFilePath = null
        pendingEpochDay = null
        if (success && uri != null) {
            currentOnCaptureReady(
                CameraCaptureResult(
                    targetTag = targetTag,
                    mode = mode,
                    uri = uri,
                    tempFilePath = tempFilePath,
                    epochDay = targetEpochDay,
                    pageIndex = targetPageIndex,
                ),
            )
        } else {
            deleteTempAsync(tempFilePath)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        handleCaptureFinished(CameraCaptureMode.PHOTO, success)
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo(),
    ) { success ->
        handleCaptureFinished(CameraCaptureMode.VIDEO, success)
    }

    fun launchCameraNow(
        targetTag: String,
        mode: CameraCaptureMode,
        epochDay: Long,
        pageIndex: Int,
    ) {
        pendingTargetTag = targetTag
        pendingModeName = mode.name
        pendingEpochDay = epochDay
        pendingPageIndex = pageIndex
        deleteTempAsync(pendingFilePath)
        pendingUriString = null
        pendingFilePath = null
        val (uri, file) = if (mode == CameraCaptureMode.VIDEO) {
            LocalPhotoStorage.createCameraVideoUri(context)
        } else {
            LocalPhotoStorage.createCameraCaptureUri(context)
        }
        pendingUriString = uri.toString()
        pendingFilePath = file.absolutePath
        val launchResult = runCatching {
            if (mode == CameraCaptureMode.VIDEO) {
                captureVideoLauncher.launch(uri)
            } else {
                takePictureLauncher.launch(uri)
            }
        }
        if (launchResult.isFailure) {
            pendingUriString = null
            pendingFilePath = null
            pendingEpochDay = null
            deleteTempAsync(file.absolutePath)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val mode = runCatching { CameraCaptureMode.valueOf(pendingModeName) }
                .getOrDefault(CameraCaptureMode.PHOTO)
            launchCameraNow(
                targetTag = pendingTargetTag,
                mode = mode,
                epochDay = pendingEpochDay ?: currentFallbackEpochDay,
                pageIndex = pendingPageIndex,
            )
        } else {
            Toast.makeText(
                context,
                cameraDeniedMessage,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val requestHandler = rememberUpdatedState { targetTag: String, mode: CameraCaptureMode, epochDay: Long, pageIndex: Int ->
        pendingTargetTag = targetTag
        pendingModeName = mode.name
        pendingEpochDay = epochDay
        pendingPageIndex = pageIndex
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            launchCameraNow(targetTag, mode, epochDay, pageIndex)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    return remember {
        CameraCaptureController { targetTag, mode, epochDay, pageIndex ->
            requestHandler.value(targetTag, mode, epochDay, pageIndex)
        }
    }
}

internal suspend fun <T> runCameraImportWithCleanup(
    tempFilePath: String?,
    importMedia: suspend () -> Pair<T, List<String?>>?,
    persistMedia: suspend (T) -> Unit,
    deleteTempFile: suspend (String?) -> Unit,
    deleteOrphanFiles: suspend (List<String?>) -> Unit,
): Boolean {
    var persisted = false
    var importedPaths: List<String?> = emptyList()
    return try {
        val imported = importMedia() ?: return false
        importedPaths = imported.second
        persistMedia(imported.first)
        persisted = true
        true
    } finally {
        withContext(NonCancellable) {
            deleteTempFile(tempFilePath)
            if (!persisted && importedPaths.isNotEmpty()) {
                deleteOrphanFiles(importedPaths)
            }
        }
    }
}
