package com.dannylombardo.gpstracker.ui

import android.content.ActivityNotFoundException
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dannylombardo.gpstracker.data.Receipts
import com.dannylombardo.gpstracker.ui.theme.apple
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A receipt picture once it's been read from disk; [image] is null when the file isn't on this phone. */
private class LoadedReceipt(val image: ImageBitmap?)

/**
 * A photo from the camera or the gallery, saved as a receipt (upright, shrunk, private) the
 * moment it arrives. [busy] is true while it's being saved and while [onSaved] runs, so a
 * caller can do more with it (read the pump display) under the same spinner.
 */
internal class PhotoSource(val takePhoto: () -> Unit, val choosePhoto: () -> Unit, val busy: Boolean)

@Composable
internal fun rememberPhotoSource(onSaved: suspend (String) -> Unit): PhotoSource {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val latestOnSaved by rememberUpdatedState(onSaved)
    var busy by remember { mutableStateOf(false) }
    // The camera writes here; kept so the result callback knows which file to read.
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    fun attach(source: Uri, fromCamera: Boolean) {
        scope.launch {
            busy = true
            try {
                val name = Receipts.save(context, source)
                if (fromCamera) withContext(Dispatchers.IO) { Receipts.clearCamera(context) }
                if (name != null) latestOnSaved(name) else Toast.makeText(context, "Couldn't read that photo", Toast.LENGTH_SHORT).show()
            } finally {
                busy = false
            }
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) attach(uri, fromCamera = false)
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val uri = cameraUri
        if (taken && uri != null) attach(uri, fromCamera = true)
    }
    return PhotoSource(
        takePhoto = {
            val target = Receipts.cameraTarget(context)
            cameraUri = target
            try {
                camera.launch(target)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, "No camera app found", Toast.LENGTH_SHORT).show()
            }
        },
        choosePhoto = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        busy = busy,
    )
}

/**
 * The fill-up form's Receipt group: a thumbnail that opens full screen and a Remove row
 * when there's a photo, otherwise Choose photo (the system photo picker, which needs no
 * permission) and Take photo (the phone's camera app, writing through our FileProvider).
 * New photos are shrunk and saved straight away; [onAdded] gets the new file's name.
 */
@Composable
internal fun ReceiptSection(receipt: String?, onAdded: (String) -> Unit, onRemove: () -> Unit) {
    var viewing by remember { mutableStateOf(false) }
    val photos = rememberPhotoSource(onSaved = { onAdded(it) })

    GroupedSection(
        header = "Receipt",
        footer = "Optional. Receipt photos stay on this phone; the backup file doesn't include them.",
    ) {
        when {
            photos.busy -> Row(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(16.dp))
                Text("Saving photo…", style = MaterialTheme.typography.bodyLarge)
            }
            receipt != null -> {
                ReceiptPreview(receipt, onOpen = { viewing = true })
                RowDivider(inset = 16.dp)
                GroupedRow("Remove receipt", titleColor = MaterialTheme.apple.red, onClick = onRemove)
            }
            else -> {
                GroupedRow(
                    "Choose photo",
                    icon = Icons.Rounded.PhotoLibrary,
                    iconColor = MaterialTheme.apple.blue,
                    onClick = photos.choosePhoto,
                )
                RowDivider()
                GroupedRow(
                    "Take photo",
                    icon = Icons.Rounded.PhotoCamera,
                    iconColor = MaterialTheme.apple.orange,
                    onClick = photos.takePhoto,
                )
            }
        }
    }

    if (viewing && receipt != null) ReceiptViewer(receipt, onClose = { viewing = false })
}

/** A small picture of the receipt beside a hint, the whole row opening it full screen. */
@Composable
private fun ReceiptPreview(name: String, onOpen: () -> Unit) {
    val context = LocalContext.current
    val loaded by produceState<LoadedReceipt?>(null, name) {
        value = LoadedReceipt(Receipts.load(context, name, maxEdge = 320)?.asImageBitmap())
    }
    val image = loaded?.image
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (image != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(width = 64.dp, height = 84.dp)
                .clip(MaterialTheme.shapes.small)
                .background(MaterialTheme.apple.fill),
            contentAlignment = Alignment.Center,
        ) {
            if (image != null) {
                Image(image, contentDescription = "Receipt photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(Icons.Rounded.Receipt, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("Receipt photo", style = MaterialTheme.typography.bodyLarge)
            Text(
                when {
                    loaded == null -> "Loading…"
                    image != null -> "Tap to view"
                    else -> "Not on this phone. Receipt photos aren't in backups."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The receipt full screen on black, pinch to zoom and drag to read the small print, double-tap to reset. */
@Composable
internal fun ReceiptViewer(name: String, onClose: () -> Unit) {
    val context = LocalContext.current
    val loaded by produceState<LoadedReceipt?>(null, name) {
        value = LoadedReceipt(Receipts.load(context, name, maxEdge = Receipts.MAX_EDGE * 2)?.asImageBitmap())
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            val image = loaded?.image
            when {
                loaded == null -> CircularProgressIndicator(color = Color.White)
                image == null -> Text("The photo couldn't be opened", color = Color.White)
                else -> Image(
                    image,
                    contentDescription = "Receipt photo",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                offset = if (scale == 1f) Offset.Zero else offset + pan
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(onDoubleTap = {
                                scale = 1f
                                offset = Offset.Zero
                            })
                        }
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                        },
                )
            }
            GlassIconButton(
                Icons.Rounded.Close,
                contentDescription = "Close receipt",
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopStart).padding(16.dp),
            )
        }
    }
}
