package com.asxar.brawlstars

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.content.Context
import android.content.pm.ActivityInfo
import android.provider.Settings
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

private val Bg = Color(0xFF090A12)
private val Panel = Color(0xFF151725)
private val Panel2 = Color(0xFF202338)
private val Accent = Color(0xFFFF416C)
private val Purple = Color(0xFF9667FF)
private val Cyan = Color(0xFF4EDDE2)
private val Muted = Color(0xFF9BA0B5)

private data class Brawler(
    val id: Int, val name: String, val rarity: String,
    val rarityColor: String, val image: String, val description: String = ""
)
private data class SkinEntry(
    val id: Int, val name: String, val character: String,
    val image: String, val rarity: String = "Skin"
)

private val fallbackBrawlers = listOf(
    Brawler(16000000, "Shelly", "Common", "#B9EAFF", "https://cdn.brawlify.com/brawlers/borderless/16000000.png"),
    Brawler(16000001, "Colt", "Rare", "#75D56B", "https://cdn.brawlify.com/brawlers/borderless/16000001.png"),
    Brawler(16000002, "Bull", "Rare", "#75D56B", "https://cdn.brawlify.com/brawlers/borderless/16000002.png"),
    Brawler(16000003, "Brock", "Rare", "#75D56B", "https://cdn.brawlify.com/brawlers/borderless/16000003.png"),
    Brawler(16000004, "Rico", "Super Rare", "#4F9BFF", "https://cdn.brawlify.com/brawlers/borderless/16000004.png"),
    Brawler(16000005, "Spike", "Legendary", "#F6C64B", "https://cdn.brawlify.com/brawlers/borderless/16000005.png")
)

class MainActivity : ComponentActivity() {
    private var waitingForOverlayPermission = false
    private var sessionStarted = false
    private val openLibraryOnly by lazy { intent.getBooleanExtra("OPEN_LIBRARY", false) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Accent, secondary = Purple, background = Bg, surface = Panel)) {
                Surface(Modifier.fillMaxSize(), color = Bg) {
                    AsxarApp(::launchOriginalGame, ::openPlayStore, autoStart = !openLibraryOnly)
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (waitingForOverlayPermission && Settings.canDrawOverlays(this)) {
            waitingForOverlayPermission = false
            startGameSession()
        }
    }

    private fun launchOriginalGame() {
        if (sessionStarted) return
        if (!Settings.canDrawOverlays(this)) {
            waitingForOverlayPermission = true
            val permissionIntent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(permissionIntent)
            return
        }
        startGameSession()
    }

    private fun startGameSession() {
        if (sessionStarted) return
        sessionStarted = true
        startService(Intent(this, OverlayService::class.java))
        val gameIntent = packageManager.getLaunchIntentForPackage("com.supercell.brawlstars")
        if (gameIntent != null) {
            gameIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(gameIntent)
        } else {
            sessionStarted = false
            openPlayStore()
        }
    }

    private fun openPlayStore() {
        try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.supercell.brawlstars"))) }
        catch (_: ActivityNotFoundException) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=com.supercell.brawlstars")))
        }
    }
}

private suspend fun fetchJson(path: String): JSONObject = withContext(Dispatchers.IO) {
    val connection = URL("https://api.brawlapi.com$path").openConnection() as HttpURLConnection
    connection.connectTimeout = 10000
    connection.readTimeout = 15000
    connection.setRequestProperty("User-Agent", "ASXAR-BrawlStars/1.0")
    try { JSONObject(connection.inputStream.bufferedReader().use { it.readText() }) }
    finally { connection.disconnect() }
}

private suspend fun loadBrawlers(): List<Brawler> = runCatching {
    val list = fetchJson("/v1/brawlers").getJSONArray("list")
    buildList {
        for (i in 0 until list.length()) {
            val o = list.getJSONObject(i)
            val rarity = o.optJSONObject("rarity")
            add(Brawler(o.optInt("id"), o.optString("name"), rarity?.optString("name") ?: "Brawler",
                rarity?.optString("color") ?: "#8E75FF",
                o.optString("imageUrl2", o.optString("imageUrl")), o.optString("description")))
        }
    }.filter { it.image.isNotBlank() }.sortedBy { it.name }
}.getOrElse { fallbackBrawlers }

private suspend fun loadSkins(): List<SkinEntry> = runCatching {
    // Current game CSV mirror: each row is an actual skin entry from the current game-data snapshot.
    val skinRows = fetchJson("/game/csv_logic/skins")
    val characterRows = runCatching { fetchJson("/game/csv_logic/characters") }.getOrNull()
    val textRows = runCatching { fetchJson("/game/localization/texts") }.getOrNull()

    fun localized(tid: String?): String? {
        if (tid.isNullOrBlank()) return null
        val row = textRows?.optJSONObject(tid) ?: return null
        return sequenceOf("EN", "EN_US", "RU").mapNotNull { lang ->
            row.optString(lang).takeIf { it.isNotBlank() && it != "null" }
        }.firstOrNull()
    }

    val characterNames = mutableMapOf<String, String>()
    if (characterRows != null) {
        val chars = characterRows.keys()
        while (chars.hasNext()) {
            val key = chars.next()
            val row = characterRows.optJSONObject(key) ?: continue
            val tid = row.optString("TID").takeIf { it.isNotBlank() }
            characterNames[key] = localized(tid) ?: row.optString("Name", key).ifBlank { key }
        }
    }

    buildList {
        val keys = skinRows.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val row = skinRows.optJSONObject(key) ?: continue
            val id = row.optInt("id", 0)
            if (id <= 0) continue

            val internalName = row.optString("Name", key).ifBlank { key }
            val tid = sequenceOf("TID", "NameTID", "SkinNameTID", "DisplayNameTID")
                .map { row.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" }
            val displayName = localized(tid) ?: internalName
                .replace('_', ' ').replace('-', ' ')

            val characterKey = sequenceOf("Character", "Brawler", "Hero", "CharacterName", "Owner")
                .map { row.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" }
                ?: "Unknown Brawler"
            val character = characterNames[characterKey] ?: characterKey
                .replace('_', ' ').replace('-', ' ')

            val rarity = sequenceOf("Rarity", "SkinRarity", "RarityName")
                .map { row.optString(it) }.firstOrNull { it.isNotBlank() && it != "null" } ?: "Skin"
            // BSInfo CDN documents the /brawlers/skins/{id}.png and .webp asset pattern.
            val image = "https://cdn.bsinfox.com/brawlers/skins/$id.png"
            add(SkinEntry(id, displayName, character, image, rarity))
        }
    }.distinctBy { it.id }.sortedWith(compareBy<SkinEntry> { it.character }.thenBy { it.name })
}.getOrDefault(emptyList())

@Composable
private fun AsxarApp(onLaunchGame: () -> Unit, onOpenStore: () -> Unit, autoStart: Boolean) {
    val context = LocalContext.current
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableFloatStateOf(0f) }
    var page by remember { mutableStateOf("Home") }
    var search by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(fallbackBrawlers.first()) }
    var selectedSkin by remember { mutableStateOf<SkinEntry?>(null) }
    var favorites by remember { mutableStateOf(setOf<Int>()) }
    var rarity by remember { mutableStateOf("All") }
    var brawlers by remember { mutableStateOf(fallbackBrawlers) }
    var skins by remember { mutableStateOf(emptyList<SkinEntry>()) }
    var dataLoading by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        for (i in 1..100) { progress = i / 100f; delay(13) }
        loading = false
        if (autoStart) onLaunchGame()
        dataLoading = true
        brawlers = loadBrawlers()
        skins = loadSkins()
        val savedSkinId = context.getSharedPreferences("asxar_skin_prefs", android.content.Context.MODE_PRIVATE).getInt("selected_skin_id", -1)
        selectedSkin = skins.firstOrNull { it.id == savedSkinId }
        selectedSkin?.let { skin -> brawlers.firstOrNull { it.name.equals(skin.character, true) }?.let { selected = it } }
        dataLoading = false
    }
    if (loading) { LoadingScreen(progress); return }

    Column(Modifier.fillMaxSize().background(Bg)) {
        Header(onMenu = { menuExpanded = !menuExpanded })
        AnimatedVisibility(menuExpanded) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Home", "Brawlers", "All Skins", "Favorites").forEach { label ->
                    NavigationPill(label, page == label) { page = label; menuExpanded = false }
                }
            }
        }
        when (page) {
            "Home" -> HomePage(brawlers.size, skins.size, onLaunchGame, onOpenStore,
                { page = "Brawlers" }, { page = "All Skins" })
            "Skin Preview" -> PreviewPage(selected, selectedSkin, selected.id in favorites,
                { favorites = if (selected.id in favorites) favorites - selected.id else favorites + selected.id })
            "All Skins" -> CatalogPage("ALL SKINS", skins.map { "${it.name} — ${it.character}" to it.image }, search,
                { search = it }, dataLoading, onPick = { entry ->
                    selectedSkin = skins.firstOrNull { "${it.name} — ${it.character}" == entry.first && it.image == entry.second }
                    selectedSkin?.let { skin ->
                        context.getSharedPreferences("asxar_skin_prefs", android.content.Context.MODE_PRIVATE)
                            .edit().putInt("selected_skin_id", skin.id).putString("selected_skin_name", skin.name).apply()
                        brawlers.firstOrNull { it.name.equals(skin.character, true) }?.let { selected = it }
                    }
                    page = "Skin Preview"
                })
            "Favorites" -> BrawlerGridPage(brawlers.filter { it.id in favorites }, search, { search = it },
                rarity, { rarity = it }, dataLoading) { selected = it; selectedSkin = null; page = "Skin Preview" }
            else -> BrawlerGridPage(brawlers, search, { search = it }, rarity, { rarity = it }, dataLoading) {
                selected = it; selectedSkin = null; page = "Skin Preview"
            }
        }
        Footer()
    }
}

@Composable
private fun LoadingScreen(progress: Float) {
    val animated by animateFloatAsState(progress, label = "loading")
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF090A12), Color(0xFF261536), Color(0xFF101A32))))) {
        Column(Modifier.align(Alignment.Center).fillMaxWidth().padding(30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            BrandMark(104)
            Spacer(Modifier.height(22.dp))
            Text("ASXAR", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Black, letterSpacing = 4.sp)
            Text("BRAWL STARS COMPANION", color = Accent, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
            Spacer(Modifier.height(38.dp))
            LinearProgressIndicator(progress = { animated }, modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape), color = Accent, trackColor = Color.White.copy(.12f))
            Spacer(Modifier.height(12.dp))
            Text("${(animated * 100).toInt()}%  •  PREPARING YOUR COLLECTION", color = Muted, fontSize = 10.sp)
        }
        Text("ASXAR TEAM", Modifier.align(Alignment.BottomCenter).padding(26.dp), color = Muted, fontSize = 10.sp, letterSpacing = 2.sp)
    }
}

@Composable
private fun BrandMark(size: Int) {
    Box(Modifier.size(size.dp).clip(RoundedCornerShape((size / 3).dp)).background(Brush.linearGradient(listOf(Accent, Purple, Color(0xFF4435A5)))), contentAlignment = Alignment.Center) {
        Text("A", color = Color.White, fontSize = (size * .57).sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun Header(onMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth().background(Color(0xFF10121D)).padding(horizontal = 18.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        BrandMark(42)
        Spacer(Modifier.width(11.dp))
        Column(Modifier.weight(1f)) {
            Text("ASXAR", color = Color.White, fontWeight = FontWeight.Black, fontSize = 19.sp, letterSpacing = 2.sp)
            Text("BRAWL STARS", color = Accent, fontWeight = FontWeight.Bold, fontSize = 9.sp, letterSpacing = 1.8.sp)
        }
        IconButton(onClick = onMenu) { Icon(Icons.Default.Menu, null, tint = Color.White) }
    }
}

@Composable
private fun NavigationPill(label: String, active: Boolean, onClick: () -> Unit) {
    Text(label, Modifier.clip(RoundedCornerShape(50)).background(if (active) Accent else Panel).clickable(onClick = onClick).padding(horizontal = 13.dp, vertical = 9.dp),
        color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun HomePage(brawlerCount: Int, skinCount: Int, onLaunch: () -> Unit, onStore: () -> Unit, onBrawlers: () -> Unit, onSkins: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 17.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(3.dp))
        Box(Modifier.fillMaxWidth().height(205.dp).clip(RoundedCornerShape(25.dp)).background(Brush.linearGradient(listOf(Color(0xFF4A1D4C), Color(0xFF24234D), Color(0xFF172C46))))) {
            Box(Modifier.align(Alignment.TopEnd).size(190.dp).offset(x = 25.dp, y = (-28).dp).clip(CircleShape).background(Purple.copy(.18f)))
            Column(Modifier.align(Alignment.CenterStart).padding(21.dp)) {
                Text("YOUR COLLECTION. YOUR STYLE.", color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.2.sp)
                Spacer(Modifier.height(9.dp))
                Text("BRAWL\nIN STYLE", color = Color.White, fontSize = 32.sp, lineHeight = 31.sp, fontWeight = FontWeight.Black)
                Spacer(Modifier.height(8.dp))
                Text("Explore brawlers and discover looks", color = Color.White.copy(.75f), fontSize = 11.sp)
            }
            Box(Modifier.align(Alignment.BottomEnd).padding(18.dp)) { Text("ASXAR", color = Color.White.copy(.16f), fontSize = 25.sp, fontWeight = FontWeight.Black) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("BRAWLERS", brawlerCount.toString(), Icons.Default.Groups, Modifier.weight(1f))
            StatCard("SKIN DATA", if (skinCount > 0) skinCount.toString() else "—", Icons.Default.AutoAwesome, Modifier.weight(1f))
        }
        Text("QUICK ACCESS", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.5.sp)
        HomeAction("BRAWLER COLLECTION", "Explore portraits and rarity", Icons.Default.GridView, onBrawlers)
        HomeAction("ALL SKINS", "Browse available skin data", Icons.Default.Collections, onSkins)
        HomeAction("LAUNCH BRAWL STARS", "Open the original installed game", Icons.Default.SportsEsports, onLaunch)
        HomeAction("GET THE GAME", "Open the official Play Store page", Icons.Default.Shop, onStore)
        Text("Visual previews are local to ASXAR and do not change online matches.", color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun StatCard(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier) {
    Row(modifier.clip(RoundedCornerShape(17.dp)).background(Panel).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = Accent, modifier = Modifier.size(25.dp)); Spacer(Modifier.width(10.dp))
        Column { Text(value, color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp); Text(title, color = Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun HomeAction(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).clickable(onClick = onClick).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Accent.copy(.13f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Accent) }
        Spacer(Modifier.width(13.dp)); Column(Modifier.weight(1f)) { Text(title, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp); Text(subtitle, color = Muted, fontSize = 9.sp) }
        Icon(Icons.Default.ChevronRight, null, tint = Muted)
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Panel).padding(horizontal = 13.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Search, null, tint = Muted); Spacer(Modifier.width(9.dp))
        BasicTextField(value, onChange, modifier = Modifier.weight(1f), singleLine = true,
            textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 13.sp),
            decorationBox = { inner -> if (value.isEmpty()) Text("Search characters...", color = Muted, fontSize = 12.sp); inner() })
    }
}

@Composable
private fun BrawlerGridPage(items: List<Brawler>, search: String, onSearch: (String) -> Unit, rarity: String,
                            onRarity: (String) -> Unit, loading: Boolean, onPick: (Brawler) -> Unit) {
    val visible = items.filter { (rarity == "All" || it.rarity == rarity) && it.name.contains(search, true) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        PageHeading("BRAWLERS", "Meet the complete character roster")
        SearchField(search, onSearch); Spacer(Modifier.height(9.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("All", "Common", "Rare", "Super Rare", "Epic", "Mythic", "Legendary").forEach { value ->
                FilterChip(selected = rarity == value, onClick = { onRarity(value) }, label = { Text(value, fontSize = 9.sp) })
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Accent)
        LazyVerticalGrid(columns = GridCells.Fixed(2), contentPadding = PaddingValues(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(visible, key = { it.id }) { brawler -> BrawlerCard(brawler) { onPick(brawler) } }
        }
    }
}

@Composable
private fun BrawlerCard(brawler: Brawler, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Panel).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().height(145.dp).background(Brush.verticalGradient(listOf(Color(0xFF302342), Color(0xFF1A1C2D)))), contentAlignment = Alignment.Center) {
            Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(7.dp).clip(CircleShape).background(parseColor(brawler.rarityColor)))
            SubcomposeAsyncImage(model = ImageRequest.Builder(LocalContext.current).data(brawler.image).crossfade(true).build(), contentDescription = brawler.name,
                modifier = Modifier.fillMaxSize().padding(8.dp), loading = { ImagePlaceholder() }, error = { ImagePlaceholder() })
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(brawler.name, color = Color.White, fontWeight = FontWeight.Black, fontSize = 14.sp)
            Text(brawler.rarity.uppercase(), color = parseColor(brawler.rarityColor), fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
    }
}

@Composable
private fun CatalogPage(title: String, entries: List<Pair<String, String>>, search: String, onSearch: (String) -> Unit, loading: Boolean, onPick: (Pair<String, String>) -> Unit) {
    val filtered = entries.filter { it.first.contains(search, true) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        PageHeading(title, "Skin artwork and cosmetic collection")
        SearchField(search, onSearch); Spacer(Modifier.height(10.dp))
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Accent)
        if (entries.isEmpty() && !loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.CloudOff, null, tint = Muted, modifier = Modifier.size(38.dp))
                    Spacer(Modifier.height(10.dp)); Text("Skin feed unavailable", color = Color.White, fontWeight = FontWeight.Bold)
                    Text("Check your connection and reopen the catalog.", color = Muted, fontSize = 11.sp)
                }
            }
        } else LazyVerticalGrid(columns = GridCells.Fixed(2), contentPadding = PaddingValues(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(filtered) { entry ->
                Column(Modifier.clip(RoundedCornerShape(17.dp)).background(Panel).clickable { onPick(entry) }) {
                    Box(
                        Modifier.fillMaxWidth().height(145.dp).background(
                            Brush.verticalGradient(listOf(Color(0xFF322343), Color(0xFF191B2A)))
                        ),
                        contentAlignment = Alignment.Center
                    ) {
                        SubcomposeAsyncImage(
                            model = entry.second,
                            contentDescription = entry.first,
                            modifier = Modifier.fillMaxSize().padding(7.dp),
                            loading = { ImagePlaceholder() },
                            error = {
                                val skinId = entry.second.substringAfterLast('/').substringBefore('.')
                                SubcomposeAsyncImage(
                                    model = "https://cdn.brawlify.com/brawlers/skins/$skinId.png",
                                    contentDescription = entry.first,
                                    modifier = Modifier.fillMaxSize(),
                                    loading = { ImagePlaceholder() },
                                    error = { ImagePlaceholder() }
                                )
                            }
                        )
                    }
                    Text(entry.first, Modifier.padding(11.dp), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun PreviewPage(brawler: Brawler, skin: SkinEntry?, favorite: Boolean, onFavorite: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(17.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        PageHeading("SKIN PREVIEW", "Your selected look • local preview")
        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(25.dp)).background(Brush.linearGradient(listOf(Color(0xFF42214A), Color(0xFF242447), Color(0xFF172D40)))), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (skin == null) {
                    SubcomposeAsyncImage(model = brawler.image, contentDescription = brawler.name,
                        modifier = Modifier.fillMaxWidth().height(280.dp).padding(15.dp), loading = { ImagePlaceholder() }, error = { ImagePlaceholder() })
                } else {
                    SubcomposeAsyncImage(model = skin.image, contentDescription = skin.name,
                        modifier = Modifier.fillMaxWidth().height(280.dp).padding(15.dp), loading = { ImagePlaceholder() }, error = {
                            val skinId = skin.image.substringAfterLast('/').substringBefore('.')
                            SubcomposeAsyncImage(model = "https://cdn.brawlify.com/brawlers/skins/$skinId.png",
                                contentDescription = skin.name, modifier = Modifier.fillMaxSize(),
                                loading = { ImagePlaceholder() }, error = { ImagePlaceholder() })
                        })
                }
                Text(skin?.name ?: brawler.name, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Black)
                Text(if (skin == null) "DEFAULT CHARACTER ART" else "SKIN ART PREVIEW", color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            }
        }
        Spacer(Modifier.height(14.dp))
        Button(onClick = onFavorite, colors = ButtonDefaults.buttonColors(containerColor = Accent), modifier = Modifier.fillMaxWidth()) {
            Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null); Spacer(Modifier.width(8.dp)); Text(if (favorite) "REMOVE FAVORITE" else "ADD TO FAVORITES")
        }
        Text("ASXAR preview only. Your game account and online match are unchanged.", color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun PageHeading(title: String, subtitle: String) {
    Column(Modifier.padding(top = 13.dp, bottom = 12.dp)) {
        Text(title, color = Color.White, fontWeight = FontWeight.Black, fontSize = 20.sp, letterSpacing = 1.sp)
        Text(subtitle, color = Muted, fontSize = 10.sp)
    }
}

@Composable
private fun ImagePlaceholder() {
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF30243D), Color(0xFF20283D)))), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.ImageNotSupported, null, tint = Muted.copy(.7f), modifier = Modifier.size(30.dp))
    }
}

@Composable
private fun Footer() {
    Text("ASXAR TEAM  •  FAN COMPANION  •  PREVIEW ONLY", Modifier.fillMaxWidth().background(Color(0xFF10121D)).padding(10.dp), color = Muted, fontSize = 8.sp, letterSpacing = 1.sp)
}

private fun parseColor(hex: String): Color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Purple)
