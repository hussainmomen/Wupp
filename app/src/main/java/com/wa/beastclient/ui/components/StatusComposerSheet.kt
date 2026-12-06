package com.wa.beastclient.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import com.wa.beastclient.ui.icons.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.wa.beastclient.R
import androidx.compose.ui.graphics.toArgb
import com.wa.beastclient.data.db.WaUiDatabase
import com.wa.bridge.whatsbridge.Whatsbridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import com.wa.beastclient.ui.theme.WuppTextSize
import com.wa.beastclient.ui.theme.WuppRadius

enum class StatusComposerMode {
    TEXT,
    MEDIA
}

private val STATUS_BG_PALETTE = listOf(
    Color(0xFF1F384A),
    Color(0xFF1B5E20),
    Color(0xFF4A2545),
    Color(0xFF6B3A26),
    Color(0xFF283593),
    Color(0xFF263238)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusComposerSheet(
    initialMode: StatusComposerMode,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var mode by remember(initialMode) { mutableStateOf(initialMode) }
    var textBody by remember { mutableStateOf("") }
    var selectedPaletteIndex by remember { mutableIntStateOf(0) }
    var pickedMediaUri by remember { mutableStateOf<Uri?>(null) }
    var pickedMimeType by remember { mutableStateOf<String?>(null) }
    var mediaCaption by remember { mutableStateOf("") }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isVideoSelected by remember { mutableStateOf(false) }
    var isSharing by remember { mutableStateOf(false) }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedMediaUri = uri
            pickedMimeType = context.contentResolver.getType(uri)
        }
    }

    // Shoot the status with the camera instead of picking it from the gallery.
    val statusCamera = com.wa.beastclient.ui.camera.rememberWuppCameraLauncher(maxPickItems = 1) { media ->
        media.firstOrNull()?.let {
            pickedMediaUri = it.uri
            pickedMimeType = it.mimeType
        }
    }
    com.wa.beastclient.ui.camera.WuppCameraHost(statusCamera)

    LaunchedEffect(pickedMediaUri, pickedMimeType) {
        val uri = pickedMediaUri
        if (uri == null) {
            previewBitmap = null
            isVideoSelected = false
            return@LaunchedEffect
        }
        val mime = pickedMimeType.orEmpty()
        isVideoSelected = mime.startsWith("video/", ignoreCase = true)
        previewBitmap = withContext(Dispatchers.IO) {
            loadStatusMediaPreviewBitmap(context, uri, isVideoSelected)
        }
    }

    val postedText = stringResource(R.string.status_composer_posted)
    val postFailedText = stringResource(R.string.status_composer_post_failed)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF141D22),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = stringResource(R.string.status_composer_title),
                    fontSize = WuppTextSize.TitleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilterChip(
                        selected = mode == StatusComposerMode.TEXT,
                        onClick = { mode = StatusComposerMode.TEXT },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.status_composer_text_tab)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF0E5A4A),
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color(0xFF2BC46D),
                            containerColor = Color(0xFF212A30),
                            labelColor = Color(0xFFD0D6DA),
                            iconColor = Color(0xFF8A979F)
                        )
                    )
                    FilterChip(
                        selected = mode == StatusComposerMode.MEDIA,
                        onClick = { mode = StatusComposerMode.MEDIA },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(stringResource(R.string.status_composer_media_tab)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF0E5A4A),
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color(0xFF2BC46D),
                            containerColor = Color(0xFF212A30),
                            labelColor = Color(0xFFD0D6DA),
                            iconColor = Color(0xFF8A979F)
                        )
                    )
                }

                if (mode == StatusComposerMode.TEXT) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(172.dp)
                            .clip(RoundedCornerShape(WuppRadius.Large))
                            .background(STATUS_BG_PALETTE[selectedPaletteIndex])
                            .padding(18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = textBody.ifBlank { stringResource(R.string.status_composer_placeholder) },
                            color = if (textBody.isBlank()) Color.White.copy(alpha = 0.55f) else Color.White,
                            fontSize = WuppTextSize.Headline,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 5,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        STATUS_BG_PALETTE.forEachIndexed { idx, color ->
                            val selected = idx == selectedPaletteIndex
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .then(
                                        if (selected) {
                                            Modifier.border(2.dp, Color(0xFF2BC46D), CircleShape)
                                        } else {
                                            Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                        }
                                    )
                                    .clickable { selectedPaletteIndex = idx }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = textBody,
                        onValueChange = { if (it.length <= 700) textBody = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.status_composer_placeholder),
                                color = Color(0xFF8A979F)
                            )
                        },
                        minLines = 2,
                        maxLines = 4,
                        shape = RoundedCornerShape(WuppRadius.Large),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF2BC46D),
                            unfocusedBorderColor = Color(0xFF2B3840),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color(0xFF212A30),
                            unfocusedContainerColor = Color(0xFF212A30)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(WuppRadius.Large))
                            .background(Color(0xFF0C1317))
                            .border(1.dp, Color(0xFF2B3840), RoundedCornerShape(WuppRadius.Large))
                            .clickable {
                                mediaPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val bmp = previewBitmap
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (isVideoSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.65f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    tint = Color(0xFF2BC46D),
                                    modifier = Modifier.size(34.dp)
                                )
                                Text(
                                    text = stringResource(R.string.status_composer_pick_media),
                                    color = Color(0xFFD0D6DA),
                                    fontSize = WuppTextSize.Body,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    androidx.compose.material3.OutlinedButton(
                        onClick = { statusCamera.open() },
                        enabled = !isSharing,
                        shape = RoundedCornerShape(WuppRadius.Large),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2B3840)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoCamera,
                            contentDescription = null,
                            tint = Color(0xFF2BC46D),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.chat_camera),
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (pickedMediaUri != null) {
                        OutlinedTextField(
                            value = mediaCaption,
                            onValueChange = { if (it.length <= 500) mediaCaption = it },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.chat_media_add_caption),
                                    color = Color(0xFF8A979F)
                                )
                            },
                            maxLines = 3,
                            shape = RoundedCornerShape(WuppRadius.Large),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF2BC46D),
                                unfocusedBorderColor = Color(0xFF2B3840),
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedContainerColor = Color(0xFF212A30),
                                unfocusedContainerColor = Color(0xFF212A30)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(WuppRadius.Medium))
                        .background(Color(0xFF1E2A30))
                        .padding(horizontal = 12.dp, vertical = 9.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = Color(0xFF2BC46D),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.status_composer_zero_risk_note),
                        color = Color(0xFFAEB8BF),
                        fontSize = WuppTextSize.Label,
                        lineHeight = 16.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val canShare = !isSharing && if (mode == StatusComposerMode.TEXT) {
                textBody.trim().isNotEmpty()
            } else {
                pickedMediaUri != null
            }

            Button(
                onClick = {
                    if (!canShare) return@Button
                    isSharing = true
                    scope.launch {
                        val error = postStatusFromWupp(
                            context = context,
                            isText = mode == StatusComposerMode.TEXT,
                            text = textBody.trim(),
                            backgroundArgb = STATUS_BG_PALETTE[selectedPaletteIndex.coerceIn(0, STATUS_BG_PALETTE.lastIndex)].toArgb(),
                            mediaUri = pickedMediaUri,
                            mimeType = pickedMimeType,
                            isVideo = isVideoSelected,
                            caption = mediaCaption.trim()
                        )
                        if (error == null) {
                            Toast.makeText(context, postedText, Toast.LENGTH_SHORT).show()
                            isSharing = false
                            onDismiss()
                        } else {
                            Toast.makeText(context, postFailedText + ": " + error, Toast.LENGTH_LONG).show()
                            isSharing = false
                        }
                    }
                },
                enabled = canShare,
                shape = RoundedCornerShape(WuppRadius.XXLarge),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF2BC46D),
                    contentColor = Color(0xFF072B17),
                    disabledContainerColor = Color(0xFF20382D),
                    disabledContentColor = Color(0xFF6B8576)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.status_composer_share_wa),
                    fontSize = WuppTextSize.BodyLarge,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/** Posts the status from inside Wupp through the Rust engine. Returns null on success, else a short error. */
private suspend fun postStatusFromWupp(
    context: Context,
    isText: Boolean,
    text: String,
    backgroundArgb: Int,
    mediaUri: Uri?,
    mimeType: String?,
    isVideo: Boolean,
    caption: String
): String? = withContext(Dispatchers.IO) {
    try {
        val app = context.applicationContext
        val recipients = run {
            val all = WaUiDatabase.getInstance(app).waDao().getAllContactsOnce()
                .filter { it.jid.endsWith("@s.whatsapp.net") || it.jid.endsWith("@lid") }
            val saved = all.filter { it.isSaved }
            (if (saved.isNotEmpty()) saved else all).joinToString(",") { it.jid }
        }
        if (recipients.isBlank()) return@withContext "no contacts yet"
        if (isText) {
            Whatsbridge.sendStatusPost("text", text, backgroundArgb, "", "", 0, "", recipients)
        } else {
            val uri = mediaUri ?: return@withContext "no media"
            val video = isVideo || (mimeType?.startsWith("video/", ignoreCase = true) == true)
            val dir = File(app.cacheDir, "status_post").apply { mkdirs() }
            val out = File(dir, "status_${System.currentTimeMillis()}." + if (video) "mp4" else "jpg")
            if (video) {
                app.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(out).use { o -> input.copyTo(o) }
                } ?: return@withContext "cannot read the file"
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                app.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
                val bmp = app.contentResolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
                } ?: return@withContext "cannot read the photo"
                val rotation = runCatching {
                    app.contentResolver.openInputStream(uri)?.use { ins ->
                        when (android.media.ExifInterface(ins).getAttributeInt(
                            android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                            6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f
                        }
                    } ?: 0f
                }.getOrDefault(0f)
                val upright = if (rotation != 0f) {
                    Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height,
                        android.graphics.Matrix().apply { postRotate(rotation) }, true)
                } else bmp
                FileOutputStream(out).use { upright.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            }
            val meta = com.wa.beastclient.data.media.OutboundMediaMeta.build(out, video, app.cacheDir)
            var durationSec = 0
            if (video) {
                durationSec = runCatching {
                    val r = android.media.MediaMetadataRetriever()
                    try {
                        r.setDataSource(out.absolutePath)
                        ((r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000L).toInt()
                    } finally { runCatching { r.release() } }
                }.getOrDefault(0)
            }
            Whatsbridge.sendStatusPost(
                if (video) "video" else "image", "", 0,
                out.absolutePath, caption, durationSec,
                meta?.thumbnail?.absolutePath ?: "", recipients
            )
            out.delete()
        }
        null
    } catch (t: Throwable) {
        (t.message ?: t.javaClass.simpleName).take(120)
    }
}

private fun loadStatusMediaPreviewBitmap(context: Context, uri: Uri, isVideo: Boolean): Bitmap? {
    return runCatching {
        if (isVideo) {
            val tmp = File(context.cacheDir, "status_thumb_probe.mp4")
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output) }
            }
            val thumb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ThumbnailUtils.createVideoThumbnail(tmp, Size(480, 480), null)
            } else {
                @Suppress("DEPRECATION")
                ThumbnailUtils.createVideoThumbnail(tmp.absolutePath, 1)
            }
            tmp.delete()
            thumb
        } else {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            context.contentResolver.openInputStream(uri)?.use { input ->
                BitmapFactory.decodeStream(input, null, opts)
            }
        }
    }.getOrNull()
}
