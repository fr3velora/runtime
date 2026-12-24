package id.fr3velora

import android.content.Context
import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.view.Surface
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

enum class BgType(val key: String) {
    GRID("grid"), IMAGE("image"), VIDEO("video");

    companion object {
        fun fromKey(k: String?) = entries.firstOrNull { it.key == k } ?: GRID
    }
}

internal val LocalBgActive = compositionLocalOf { false }

internal fun importBackground(ctx: Context, uri: Uri, video: Boolean): String? {
    val out = File(ctx.filesDir, "bg_${System.currentTimeMillis()}.${if (video) "vid" else "img"}")
    return try {
        val input = ctx.contentResolver.openInputStream(uri) ?: return null
        input.use { i -> out.outputStream().use { i.copyTo(it) } }
        val ok = if (video) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(out.path)
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) != null
            } finally {
                r.release()
            }
        } else {
            val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(out.path, o)
            o.outWidth > 0
        }
        if (ok) out.name else { out.delete(); null }
    } catch (_: Exception) {
        out.delete()
        null
    }
}

internal fun deleteBackground(ctx: Context, name: String) {
    if (name.isNotBlank()) File(ctx.filesDir, name).delete()
}

private fun decodeImage(f: File, maxEdge: Int): Bitmap? {
    if (Build.VERSION.SDK_INT >= 28) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { dec, info, _ ->
            val m = max(info.size.width, info.size.height)
            if (m > maxEdge) {
                val r = maxEdge.toFloat() / m
                dec.setTargetSize(
                    (info.size.width * r).toInt().coerceAtLeast(1),
                    (info.size.height * r).toInt().coerceAtLeast(1),
                )
            }
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(f.path, bounds)
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdge) sample *= 2
    val bmp = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null

    val deg = when (ExifInterface(f.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    return if (deg == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
}

private fun videoPoster(f: File, maxEdge: Int): Bitmap? {
    val r = MediaMetadataRetriever()
    return try {
        r.setDataSource(f.path)
        val b = r.getFrameAtTime(0) ?: return null
        val m = max(b.width, b.height)
        if (m <= maxEdge) b else Bitmap.createScaledBitmap(b, b.width * maxEdge / m, b.height * maxEdge / m, true)
    } finally {
        r.release()
    }
}

@Composable
@SuppressLint("ProduceStateDoesNotAssignValue")
internal fun rememberBgBitmap(type: BgType, file: File?, maxEdge: Int): State<ImageBitmap?> =
    produceState<ImageBitmap?>(null, type, file?.path, maxEdge) {
        value = null
        if (file != null && type != BgType.GRID) {
            val bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    (if (type == BgType.VIDEO) videoPoster(file, maxEdge) else decodeImage(file, maxEdge))?.asImageBitmap()
                }.getOrNull()
            }
            value = bitmap
        }
    }

private class LoopingVideoView(ctx: Context) : TextureView(ctx), TextureView.SurfaceTextureListener {
    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var path: String? = null
    private var vw = 0
    private var vh = 0
    private var wantPlay = true

    init {
        surfaceTextureListener = this
    }

    fun setSource(p: String) {
        if (p == path) return
        path = p
        vw = 0; vh = 0
        if (isAvailable) start()
    }

    fun setPlaying(on: Boolean) {
        wantPlay = on
        player?.let { runCatching { if (on) it.start() else it.pause() } }
    }

    private fun start() {
        release()
        val p = path ?: return
        val st = surfaceTexture ?: return
        val s = Surface(st)
        surface = s
        val mp = MediaPlayer()
        try {
            mp.setDataSource(p)
            mp.setSurface(s)
            mp.isLooping = true
            mp.setVolume(0f, 0f)
            mp.setOnVideoSizeChangedListener { _, w, h -> vw = w; vh = h; applyCrop() }
            mp.setOnPreparedListener { if (wantPlay) it.start() }
            mp.setOnErrorListener { _, _, _ -> true }
            mp.prepareAsync()
            player = mp
        } catch (_: Exception) {
            runCatching { mp.release() }
            release()
        }
    }

    fun release() {
        player?.let { runCatching { it.release() } }
        player = null
        surface?.release()
        surface = null
    }

    private fun applyCrop() {
        if (vw == 0 || vh == 0 || width == 0 || height == 0) return
        val s = max(width.toFloat() / vw, height.toFloat() / vh)

        setTransform(Matrix().apply { setScale(vw * s / width, vh * s / height, width / 2f, height / 2f) })
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyCrop()
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) = start()
    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = Unit
    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { release(); return true }
    override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
}

@Composable
private fun VideoBackground(file: File) {
    val view = remember { mutableStateOf<LoopingVideoView?>(null) }
    AndroidView(
        factory = { LoopingVideoView(it).also { v -> view.value = v } },
        update = { it.setSource(file.path) },
        onRelease = { it.release() },
        modifier = Modifier.fillMaxSize(),
    )

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { view.value?.setPlaying(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { view.value?.setPlaying(true) }
}

internal fun DrawScope.drawDefaultBackdrop(step: Float) {
    drawRect(
        Brush.radialGradient(
            listOf(Accent.copy(alpha = 0.11f), Color.Transparent),
            center = Offset(size.width * 0.9f, 0f),
            radius = size.width * 1.05f,
        ),
    )
    drawRect(
        Brush.radialGradient(
            listOf(Accent.copy(alpha = 0.06f), Color.Transparent),
            center = Offset(0f, 0f),
            radius = size.width * 0.8f,
        ),
    )
    val grid = Color.White.copy(alpha = 0.03f)
    var x = 0f
    while (x < size.width) {
        drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1f)
        x += step
    }
    var y = 0f
    while (y < size.height) {
        drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f)
        y += step
    }
}

@Composable
internal fun BackgroundLayer(type: BgType, file: File, dim: Float) {
    val ctx = LocalContext.current
    val maxEdge = remember {
        ctx.resources.displayMetrics.let { max(it.widthPixels, it.heightPixels) }.coerceIn(720, 2400)
    }
    val bmp by rememberBgBitmap(type, file, maxEdge)
    val fade by animateFloatAsState(if (bmp != null) 1f else 0f, tween(600), label = "bgFade")
    Box(Modifier.fillMaxSize()) {
        bmp?.let {
            Image(
                it, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = fade },
            )
        }
        if (type == BgType.VIDEO) VideoBackground(file)
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Bg0.copy(alpha = 0.55f),
                    0.22f to Color.Transparent,
                    0.7f to Color.Transparent,
                    1f to Bg0.copy(alpha = 0.7f),
                ),
            ),
        )
    }
}

@Composable
private fun BackgroundPreview(type: BgType, bmp: ImageBitmap?, dim: Float, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Box(modifier.clip(shape).background(Bg0).border(1.dp, LineStrong, shape)) {
        if (type == BgType.GRID) {
            Box(Modifier.fillMaxSize().drawBehind { drawDefaultBackdrop(12.dp.toPx()) })
        } else if (bmp != null) {
            Image(bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Bg0.copy(alpha = 0.5f), 0.3f to Color.Transparent, 1f to Bg0.copy(alpha = 0.6f)),
                ),
            )
        }

        val card = RoundedCornerShape(10.dp)
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
                .fillMaxWidth()
                .height(40.dp)
                .clip(card)
                .background(Bg1.copy(alpha = if (type == BgType.GRID) 1f else 0.78f))
                .border(1.dp, Line, card)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(Success))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.width(86.dp).height(6.dp).clip(CircleShape).background(Text2.copy(alpha = 0.6f)))
                Box(Modifier.width(52.dp).height(5.dp).clip(CircleShape).background(Text3.copy(alpha = 0.7f)))
            }
        }
        Box(Modifier.align(Alignment.TopStart).padding(10.dp)) {
            when (type) {
                BgType.GRID -> Pill("GRID BAWAAN", Text2, icon = Ic.Grid)
                BgType.IMAGE -> Pill("FOTO", Accent, icon = Ic.Image)
                BgType.VIDEO -> Pill("VIDEO", Accent, icon = Ic.Play)
            }
        }
    }
}

@Composable
private fun ModeTile(icon: ImageVector, label: String, hint: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .clip(shape)
            .background(if (selected) Accent.copy(alpha = 0.12f) else Bg2)
            .border(1.dp, if (selected) Accent.copy(alpha = 0.6f) else Line, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(icon, contentDescription = null, tint = if (selected) Accent else Text2, modifier = Modifier.size(18.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) Accent else Text1)
            Text(hint, fontSize = 9.sp, color = Text3)
        }
        if (selected) AppIcon(Ic.Check, contentDescription = "Dipilih", tint = Accent, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun BuiltInWallpaperTile(
    resourceId: Int,
    title: String,
    category: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .height(88.dp)
            .clip(shape)
            .background(Bg2)
            .border(1.dp, if (selected) Accent else LineStrong, shape)
            .clickable(role = Role.RadioButton, onClick = onClick),
    ) {
        Image(
            painter = painterResource(resourceId),
            contentDescription = "$title wallpaper",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f))),
            ),
        )
        Column(
            Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(title, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(category, color = Color.White.copy(alpha = 0.72f), fontSize = 8.sp, maxLines = 1)
        }
        if (selected) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp).clip(CircleShape).background(Accent),
                contentAlignment = Alignment.Center,
            ) { AppIcon(Ic.Check, contentDescription = null, tint = Ink, modifier = Modifier.size(11.dp)) }
        }
    }
}

@Composable
internal fun BackgroundPanel(s: AppSettings, vm: MainViewModel) {
    val ctx = LocalContext.current
    val busy by vm.bgBusy.collectAsStateWithLifecycle()
    val file = remember(s.bgFile) { if (s.bgFile.isBlank()) null else File(ctx.filesDir, s.bgFile).takeIf { it.exists() } }
    val type = if (file == null) BgType.GRID else s.bgType
    val bmp by rememberBgBitmap(type, file, 900)
    var dim by remember(s.bgDim) { mutableFloatStateOf(s.bgDim) }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setBackground(uri, video = false)
    }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.setBackground(uri, video = true)
    }

    Panel(compact = true) {
        SectionHead(Ic.Image, "Latar Aplikasi", "Pilih wallpaper, foto, atau video", compact = true)

        BackgroundPreview(type, bmp, dim, Modifier.fillMaxWidth().height(132.dp))

        if (busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = Accent, trackColor = Bg3)
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ModeTile(Ic.Grid, "Grid", "Bawaan Fr3velora", type == BgType.GRID, Modifier.fillMaxWidth()) {
                if (type != BgType.GRID) vm.clearBackground()
            }
            ModeTile(Ic.Image, "Foto sendiri", if (type == BgType.IMAGE) "Pilih gambar lain dari galeri" else "Ambil gambar dari galeri", type == BgType.IMAGE, Modifier.fillMaxWidth()) {
                if (!busy) { AppLock.suspendOnce(); pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            }
            ModeTile(Ic.Film, "Video", if (type == BgType.VIDEO) "Pilih video lain dari galeri" else "Ambil video dari galeri", type == BgType.VIDEO, Modifier.fillMaxWidth()) {
                if (!busy) { AppLock.suspendOnce(); pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) }
            }
        }

        Text("Wallpaper bawaan", color = Text1, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BuiltInWallpaperTile(
                    R.drawable.bg_pixel_neon_city_thumb, "Neon City", "Pixel art",
                    selected = s.bgType == BgType.IMAGE && s.bgFile == "fr3velora_bg_pixel_city.img",
                    modifier = Modifier.weight(1f),
                ) { if (!busy) vm.setBundledBackground(R.drawable.bg_pixel_neon_city_thumb, "fr3velora_bg_pixel_city.img") }
                BuiltInWallpaperTile(
                    R.drawable.bg_pixel_lake_thumb, "Moon Lake", "Pixel art",
                    selected = s.bgType == BgType.IMAGE && s.bgFile == "fr3velora_bg_pixel_lake.img",
                    modifier = Modifier.weight(1f),
                ) { if (!busy) vm.setBundledBackground(R.drawable.bg_pixel_lake_thumb, "fr3velora_bg_pixel_lake.img") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BuiltInWallpaperTile(
                    R.drawable.bg_anime_rooftop_thumb, "Night Rooftop", "Anime",
                    selected = s.bgType == BgType.IMAGE && s.bgFile == "fr3velora_bg_anime_rooftop.img",
                    modifier = Modifier.weight(1f),
                ) { if (!busy) vm.setBundledBackground(R.drawable.bg_anime_rooftop_thumb, "fr3velora_bg_anime_rooftop.img") }
                BuiltInWallpaperTile(
                    R.drawable.bg_anime_sakura_thumb, "Sakura Night", "Anime",
                    selected = s.bgType == BgType.IMAGE && s.bgFile == "fr3velora_bg_anime_sakura.img",
                    modifier = Modifier.weight(1f),
                ) { if (!busy) vm.setBundledBackground(R.drawable.bg_anime_sakura_thumb, "fr3velora_bg_anime_sakura.img") }
            }
        }

        AnimatedVisibility(visible = type != BgType.GRID) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Kegelapan latar", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Text1, modifier = Modifier.weight(1f))
                    Text("${(dim / 0.85f * 100).toInt()}%", fontFamily = Mono, fontSize = 10.sp, color = Text2)
                }
                Slider(
                    value = dim,
                    onValueChange = { dim = it },
                    onValueChangeFinished = { vm.setBgDim(dim) },
                    valueRange = 0f..0.85f,
                    colors = SliderDefaults.colors(
                        thumbColor = Accent,
                        activeTrackColor = Accent,
                        inactiveTrackColor = Bg3,
                    ),
                )
                Text(
                    "Makin gelap, teks makin mudah dibaca di atas foto atau video yang terang.",
                    fontSize = 10.sp,
                    color = Text3,
                )
            }
        }
    }
}
