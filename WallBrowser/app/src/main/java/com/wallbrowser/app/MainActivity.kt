package com.wallbrowser.app

import android.app.WallpaperManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import java.util.Locale

val Accent = Color(0xFF7BD389)
val Bg = Color(0xFF0F1115)
val CardBg = Color(0xFF1B1E24)

class MainActivity : ComponentActivity() {
    private val vm: WallVM by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Accent,
                    onPrimary = Color.Black,
                    background = Bg,
                    surface = CardBg,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = Bg) { Root(vm) }
            }
        }
    }
}

@Composable
fun Root(vm: WallVM) {
    val s by vm.ui.collectAsStateWithLifecycle()
    BackHandler(enabled = s.screen != Screen.BROWSE) { vm.back() }
    when (s.screen) {
        Screen.BROWSE -> BrowseScreen(s, vm)
        Screen.FILTERS -> FiltersScreen(s, vm)
        Screen.DETAIL -> DetailScreen(s, vm)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) Accent else CardBg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text,
            fontSize = 14.sp,
            color = if (selected) Color.Black else if (enabled) Color.White else Color.Gray
        )
    }
}

@Composable
fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
fun SectionTitle(t: String) {
    Text(t, fontWeight = FontWeight.Bold, color = Accent, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
}

@Composable
fun BrowseScreen(s: UiState, vm: WallVM) {
    var text by remember(s.filters.q) { mutableStateOf(s.filters.q) }
    val gridState = rememberLazyGridState()

    LaunchedEffect(s.searchId) { gridState.scrollToItem(0) }
    LaunchedEffect(gridState, s.items.size) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last ->
                if (s.items.isNotEmpty() && last >= s.items.size - 8) vm.loadMore()
            }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = { Text("Search wallpapers") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.submitQuery(text) }),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { vm.openFilters() }) { Text("Filters") }
        }
        Box(Modifier.padding(horizontal = 8.dp)) {
            ChipRow {
                listOf(
                    "date_added" to "Latest",
                    "toplist" to "Toplist",
                    "random" to "Random",
                    "views" to "Views",
                    "favorites" to "Favorites",
                    "relevance" to "Relevance"
                ).forEach { (k, label) ->
                    Chip(label, s.filters.sorting == k) { vm.quickSort(k) }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(150.dp),
                state = gridState,
                contentPadding = PaddingValues(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(s.items, key = { _, w -> w.id }) { i, w ->
                    AsyncImage(
                        model = w.thumb,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 10f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(CardBg)
                            .clickable { vm.open(i) }
                    )
                }
            }
            if (s.loading && s.items.isEmpty()) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = Accent)
            }
            if (!s.loading && s.items.isEmpty() && s.error == null) {
                Text("No wallpapers found", Modifier.align(Alignment.Center), color = Color.Gray)
            }
            if (s.error != null) {
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(s.error, color = Color(0xFFFF6B6B))
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = { vm.retry() }) { Text("Retry") }
                }
            }
            if (s.loading && s.items.isNotEmpty()) {
                CircularProgressIndicator(
                    Modifier.align(Alignment.BottomCenter).padding(12.dp).size(28.dp),
                    color = Accent
                )
            }
        }
    }
}

@Composable
fun FiltersScreen(s: UiState, vm: WallVM) {
    val f = s.filters
    val hasKey = s.apiKey.isNotBlank()
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)
        ) {
            Text("Filters", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))

            SectionTitle("Categories")
            ChipRow {
                Chip("General", f.general) { vm.setFilters(f.copy(general = !f.general)) }
                Chip("Anime", f.anime) { vm.setFilters(f.copy(anime = !f.anime)) }
                Chip("People", f.people) { vm.setFilters(f.copy(people = !f.people)) }
            }

            SectionTitle("Purity")
            ChipRow {
                Chip("SFW", f.sfw) { vm.setFilters(f.copy(sfw = !f.sfw)) }
                Chip("Sketchy", f.sketchy) { vm.setFilters(f.copy(sketchy = !f.sketchy)) }
                Chip(
                    if (hasKey) "NSFW" else "NSFW (needs API key)",
                    f.nsfw && hasKey,
                    enabled = hasKey
                ) { vm.setFilters(f.copy(nsfw = !f.nsfw)) }
            }

            SectionTitle("Sort by")
            ChipRow {
                listOf(
                    "date_added" to "Latest", "relevance" to "Relevance", "random" to "Random",
                    "views" to "Views", "favorites" to "Favorites", "toplist" to "Toplist"
                ).forEach { (k, label) ->
                    Chip(label, f.sorting == k) { vm.setFilters(f.copy(sorting = k)) }
                }
            }

            if (f.sorting == "toplist") {
                SectionTitle("Toplist range")
                ChipRow {
                    listOf("1d", "3d", "1w", "1M", "3M", "6M", "1y").forEach { r ->
                        Chip(r, f.topRange == r) { vm.setFilters(f.copy(topRange = r)) }
                    }
                }
            }

            SectionTitle("Order")
            ChipRow {
                Chip("Descending", f.order == "desc") { vm.setFilters(f.copy(order = "desc")) }
                Chip("Ascending", f.order == "asc") { vm.setFilters(f.copy(order = "asc")) }
            }

            SectionTitle("Minimum resolution")
            ChipRow {
                listOf("" to "Any", "1920x1080" to "1080p", "2560x1440" to "1440p", "3840x2160" to "4K")
                    .forEach { (k, label) ->
                        Chip(label, f.atleast == k) { vm.setFilters(f.copy(atleast = k)) }
                    }
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = f.atleast,
                onValueChange = { vm.setFilters(f.copy(atleast = it.trim())) },
                singleLine = true,
                label = { Text("Custom, e.g. 2000x2000") },
                modifier = Modifier.fillMaxWidth()
            )

            SectionTitle("Aspect ratio")
            ChipRow {
                listOf(
                    "" to "Any", "landscape" to "Landscape", "portrait" to "Portrait",
                    "16x9" to "16x9", "16x10" to "16x10", "21x9" to "21x9",
                    "9x16" to "9x16", "1x1" to "1x1"
                ).forEach { (k, label) ->
                    Chip(label, f.ratios == k) { vm.setFilters(f.copy(ratios = k)) }
                }
            }

            SectionTitle("Color")
            ChipRow {
                Chip("Any", f.colors.isEmpty()) { vm.setFilters(f.copy(colors = "")) }
                listOf(
                    "660000", "990000", "cc0000", "cc3333", "ea4c88", "993399", "663399", "333399",
                    "0066cc", "0099cc", "66cccc", "77cc33", "669900", "336600", "666600", "999900",
                    "cccc33", "ffff00", "ffcc33", "ff9900", "ff6600", "cc6633", "996633", "663300",
                    "000000", "999999", "cccccc", "ffffff", "424153"
                ).forEach { hex ->
                    val sel = f.colors == hex
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color(android.graphics.Color.parseColor("#" + hex)))
                            .border(if (sel) 3.dp else 1.dp, if (sel) Color.White else Color.DarkGray, CircleShape)
                            .clickable { vm.setFilters(f.copy(colors = hex)) }
                    )
                }
            }

            SectionTitle("Other")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Hide AI-generated art", Modifier.weight(1f))
                Switch(checked = f.hideAi, onCheckedChange = { vm.setFilters(f.copy(hideAi = it)) })
            }

            SectionTitle("Wallhaven API key (optional)")
            OutlinedTextField(
                value = s.apiKey,
                onValueChange = { vm.setKey(it.trim()) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                label = { Text("API key") },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Only needed to unlock the NSFW option. Find it on the website under Settings, then Account.",
                fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(Modifier.height(24.dp))
        }
        Row(
            Modifier.fillMaxWidth().padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            TextButton(onClick = { vm.resetFilters() }) { Text("Reset") }
            Button(onClick = { vm.applyFilters() }, modifier = Modifier.weight(1f)) { Text("Apply") }
        }
    }
}

@Composable
fun DetailScreen(s: UiState, vm: WallVM) {
    val ctx = LocalContext.current
    if (s.items.isEmpty()) {
        LaunchedEffect(Unit) { vm.back() }
        return
    }
    val pager = rememberPagerState(initialPage = s.index.coerceIn(0, s.items.size - 1)) { s.items.size }
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.collect { vm.onPage(it) }
    }
    var showDialog by remember { mutableStateOf(false) }
    val w = s.items.getOrNull(pager.currentPage)

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { vm.back() }) { Text("Back") }
            Text(
                (pager.currentPage + 1).toString() + " / " + s.items.size,
                color = Color.Gray, modifier = Modifier.weight(1f)
            )
            if (s.busy != null) {
                Text(s.busy, color = Accent, fontSize = 13.sp)
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
            AsyncImage(
                model = s.items[page].path,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (w != null) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                val mb = w.fileSize / 1048576.0
                Text(
                    w.resolution + "  •  " + String.format(Locale.US, "%.1f MB", mb) + "  •  " +
                        w.views + " views  •  " + w.favorites + " favs",
                    fontSize = 13.sp
                )
                Text(w.category + " / " + w.purity, fontSize = 12.sp, color = Color.Gray)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(onClick = { showDialog = true }, enabled = s.busy == null) { Text("Set wallpaper") }
                    Button(enabled = s.busy == null, onClick = {
                        vm.save(w) { uri, mime ->
                            val i = Intent(Intent.ACTION_ATTACH_DATA)
                                .setDataAndType(uri, mime)
                                .putExtra("mimeType", mime)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            ctx.startActivity(Intent.createChooser(i, "Set wallpaper with"))
                        }
                    }) { Text("Adjust & set") }
                    Button(onClick = { vm.save(w, null) }, enabled = s.busy == null) { Text("Save") }
                    Button(onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(w.url)))
                    }) { Text("Website") }
                }
            }
        }
    }

    if (showDialog && w != null) {
        AlertDialog(
            onDismissRequest = { showDialog = false },
            title = { Text("Set wallpaper on") },
            text = {
                Column {
                    TextButton(onClick = {
                        showDialog = false
                        vm.setWallpaper(w, WallpaperManager.FLAG_SYSTEM)
                    }) { Text("Home screen") }
                    TextButton(onClick = {
                        showDialog = false
                        vm.setWallpaper(w, WallpaperManager.FLAG_LOCK)
                    }) { Text("Lock screen") }
                    TextButton(onClick = {
                        showDialog = false
                        vm.setWallpaper(w, WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
                    }) { Text("Home and lock screen") }
                }
            },
            confirmButton = { TextButton(onClick = { showDialog = false }) { Text("Cancel") } }
        )
    }
}
