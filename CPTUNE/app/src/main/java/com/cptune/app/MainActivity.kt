package com.cptune.app

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*

private val Orange = Color(0xFFF57C00)

class MainActivity : ComponentActivity() {
    private val vm: PlayerViewModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val colors = if (isSystemInDarkTheme())
                darkColorScheme(primary = Orange, background = Color(0xFF181818), surface = Color(0xFF181818))
            else lightColorScheme(primary = Orange, background = Color(0xFFFAF7F2), surface = Color(0xFFFAF7F2))
            MaterialTheme(colors) { Surface(Modifier.fillMaxSize()) { App(vm) } }
        }
    }
}

@Composable
fun App(vm: PlayerViewModel) {
    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    var allowed by remember { mutableStateOf(context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            allowed = context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
            while (true) { vm.refresh(); delay(500) }
        }
    }
    LaunchedEffect(allowed) { if (allowed) vm.scan() }
    var expanded by remember { mutableStateOf(false) }
    val song = vm.current
    Box(Modifier.safeDrawingPadding()) {
        if (!allowed) Column(Modifier.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
            Text("CPTUNE needs access to your audio files to show your music.")
            Button({ ask.launch(permission) }) { Text("Allow access") }
            Text("If nothing happens, allow it in Android’s app settings.", style = MaterialTheme.typography.bodySmall)
        } else if (expanded && song != null) {
            BackHandler { expanded = false }
            NowPlaying(vm, song) { expanded = false }
        } else Library(vm) { expanded = true }
    }
}

@Composable
fun Library(vm: PlayerViewModel, expand: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var group by remember { mutableStateOf<String?>(null) }
    val tabs = listOf("Songs", "Albums", "Artists", "New", "Favourites")
    val key: (Song) -> String = { if (tab == 1) it.album else it.artist }
    val list = when {
        tab == 3 -> vm.songs.sortedByDescending { it.added }
        tab == 4 -> vm.songs.filter { "${it.id}" in vm.favourites }
        group != null -> vm.songs.filter { key(it) == group }
        else -> vm.songs
    }
    BackHandler(group != null) { group = null }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("CPTUNE", Modifier.weight(1f), color = Orange, style = MaterialTheme.typography.headlineMedium)
            Control(Icons.Default.Refresh, "Rescan music") { vm.scan() }
        }
        ScrollableTabRow(tab, edgePadding = 0.dp) {
            tabs.forEachIndexed { i, name -> Tab(tab == i, { tab = i; group = null }, text = { Text(name) }) }
        }
        vm.message?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
        if (vm.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        group?.let { TextButton({ group = null }) { Text("Back from $it") } }
        LazyColumn(Modifier.weight(1f)) {
            if (list.isEmpty() && !vm.loading) item { Text(if (tab == 4) "Tap the heart on a playing song to keep it here." else "No music found. Add files to this phone, then rescan.", Modifier.padding(24.dp)) }
            if ((tab == 1 || tab == 2) && group == null) {
                items(list.map(key).distinct().sorted()) { name ->
                    ListItem({ Text(name) }, Modifier.clickable { group = name })
                }
            } else itemsIndexed(list) { i, s -> SongRow(s) { vm.play(list, i) } }
        }
        vm.current?.let { s ->
            HorizontalDivider()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { SongRow(s, expand) }
                Control(if (vm.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause") { vm.toggle() }
                Control(Icons.Default.ExpandLess, "Open player", expand)
            }
        }
    }
}

@Composable
fun SongRow(s: Song, click: () -> Unit) = ListItem(
    headlineContent = { Text(s.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    supportingContent = { Text(s.artist, maxLines = 1) },
    leadingContent = { Art(s, Modifier.size(52.dp)) },
    modifier = Modifier.clickable(onClick = click)
)

@Composable
fun Art(s: Song, modifier: Modifier) {
    val resolver = LocalContext.current.contentResolver
    val image by produceState<ImageBitmap?>(null, s.id) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= 29) resolver.loadThumbnail(s.uri, android.util.Size(600, 600), null).asImageBitmap()
                else resolver.openInputStream(s.art)?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
            }.getOrNull()
        }
    }
    image?.let { Image(it, null, modifier, contentScale = ContentScale.Crop) }
        ?: Box(modifier.background(Orange), Alignment.Center) { Icon(Icons.Default.MusicNote, null, Modifier.fillMaxSize(0.5f), Color.White) }
}

@Composable
fun Control(icon: ImageVector, label: String, click: () -> Unit) =
    IconButton(click, Modifier.size(56.dp)) { Icon(icon, label) }

@Composable
fun NowPlaying(vm: PlayerViewModel, s: Song, close: () -> Unit) {
    var drag by remember(s.id) { mutableStateOf<Float?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.align(Alignment.Start)) { Control(Icons.Default.ExpandMore, "Close player", close) }
        Art(s, Modifier.fillMaxWidth().widthIn(max = 420.dp).aspectRatio(1f))
        Text(s.title, Modifier.padding(top = 20.dp), style = MaterialTheme.typography.headlineSmall)
        Text(s.artist)
        Text(s.album, style = MaterialTheme.typography.bodySmall)
        vm.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Slider(drag ?: vm.position.toFloat(), { drag = it },
            valueRange = 0f..vm.duration.coerceAtLeast(1).toFloat(),
            onValueChangeFinished = { drag?.let { vm.seek(it.toLong()) }; drag = null })
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            Text(DateUtils.formatElapsedTime(vm.position / 1000))
            Text("-" + DateUtils.formatElapsedTime((vm.duration - vm.position).coerceAtLeast(0) / 1000))
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
            Control(Icons.Default.SkipPrevious, "Previous") { vm.previous() }
            FilledIconButton({ vm.toggle() }, Modifier.size(72.dp)) { Icon(if (vm.playing) Icons.Default.Pause else Icons.Default.PlayArrow, "Play or pause") }
            Control(Icons.Default.SkipNext, "Next") { vm.next() }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
            IconToggleButton(vm.shuffle, { vm.toggleShuffle() }) { Icon(Icons.Default.Shuffle, "Shuffle") }
            Control(if ("${s.id}" in vm.favourites) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Favourite") { vm.favourite(s) }
            IconToggleButton(vm.repeat != 0, { vm.cycleRepeat() }) { Icon(if (vm.repeat == 1) Icons.Default.RepeatOne else Icons.Default.Repeat, "Repeat") }
        }
    }
}
