package com.allaltv.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

private val Bg = Color(0xFF08090D)
private val Panel = Color(0xFF111319)
private val Panel2 = Color(0xFF191C24)
private val Red = Color(0xFFE50925)
private val White = Color(0xFFF5F5F7)
private val Grey = Color(0xFF92949D)
private val Line = Color(0xFF292C35)

private const val SPORTS_URL =
    "https://iptv-org.github.io/iptv/categories/sports.m3u"

private const val WORLD_URL =
    "https://iptv-org.github.io/iptv/index.m3u"

data class TVChannel(
    val name: String,
    val category: String,
    val url: String,
    val logo: String? = null,
    val country: String = ""
)

private fun parseChannels(
    content: String,
    sportsOnly: Boolean = false
): List<TVChannel> {
    val result = mutableListOf<TVChannel>()

    var name = ""
    var logo: String? = null
    var group = ""
    var country = ""

    val nameRegex = Regex("""tvg-name="([^"]*)"""")
    val logoRegex = Regex("""tvg-logo="([^"]*)"""")
    val groupRegex = Regex("""group-title="([^"]*)"""")

    content.lineSequence().forEach { raw ->
        val line = raw.trim()

        if (line.startsWith("#EXTINF", true)) {
            name = nameRegex.find(line)?.groupValues?.get(1)
                ?: line.substringAfterLast(",").trim()

            logo = logoRegex.find(line)?.groupValues?.get(1)
            group = groupRegex.find(line)?.groupValues?.get(1) ?: ""

            country = Regex("""tvg-country="([^"]*)"""")
                .find(line)?.groupValues?.get(1) ?: ""

        } else if (
            line.isNotBlank() &&
            !line.startsWith("#") &&
            name.isNotBlank()
        ) {
            val text = "$name $group".lowercase()

            val category = when {
                sportsOnly -> "رياضة"

                listOf(
                    "sport", "football", "soccer",
                    "bein", "dazn", "espn"
                ).any { text.contains(it) } -> "رياضة"

                listOf(
                    "news", "cnn", "bbc", "news"
                ).any { text.contains(it) } -> "أخبار"

                listOf(
                    "movie", "film", "cinema",
                    "music", "kids", "series",
                    "entertainment"
                ).any { text.contains(it) } -> "ترفيه"

                else -> "عالمية"
            }

            result.add(
                TVChannel(
                    name = name,
                    category = category,
                    url = line,
                    logo = logo,
                    country = country
                )
            )

            name = ""
            logo = null
            group = ""
            country = ""
        }
    }

    return result
}

private fun loadPlaylist(
    address: String,
    sports: Boolean = false
): List<TVChannel> {
    val connection =
        URL(address).openConnection() as HttpURLConnection

    connection.connectTimeout = 20000
    connection.readTimeout = 40000
    connection.setRequestProperty("User-Agent", "ALLAL-TV")

    return try {
        connection.inputStream.bufferedReader().use {
            parseChannels(it.readText(), sports)
        }
    } finally {
        connection.disconnect()
    }
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK

        setContent {
            MaterialTheme {
                ALLALTVApp()
            }
        }
    }
}

@Composable
fun ALLALTVApp() {
    val context = LocalContext.current

    var channels by remember {
        mutableStateOf<List<TVChannel>>(emptyList())
    }

    var loading by remember {
        mutableStateOf(true)
    }

    var selected by remember {
        mutableStateOf<TVChannel?>(null)
    }

    var category by rememberSaveable {
        mutableStateOf("الكل")
    }

    var tab by rememberSaveable {
        mutableStateOf("الرئيسية")
    }

    var search by rememberSaveable {
        mutableStateOf("")
    }

    var favorites by rememberSaveable {
        mutableStateOf("")
    }

    var fullScreen by rememberSaveable {
        mutableStateOf(false)
    }

    val favoriteSet = favorites
        .split("\n")
        .filter { it.isNotBlank() }
        .toSet()

    val player = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(player) {
        onDispose {
            player.release()
        }
    }

    LaunchedEffect(selected?.url) {
        val channel = selected

        if (channel != null) {
            player.setMediaItem(MediaItem.fromUri(channel.url))
            player.prepare()
            player.playWhenReady = true
        } else {
            player.stop()
        }
    }

    LaunchedEffect(Unit) {
        channels = withContext(Dispatchers.IO) {
            val sports = runCatching {
                loadPlaylist(SPORTS_URL, true)
            }.getOrDefault(emptyList())

            val world = runCatching {
                loadPlaylist(WORLD_URL)
            }.getOrDefault(emptyList())

            (sports + world)
                .distinctBy { it.url }
                .sortedBy {
                    if (it.category == "رياضة") 0 else 1
                }
        }

        loading = false
    }

    BackHandler(
        enabled = fullScreen || selected != null || tab != "الرئيسية"
    ) {
        when {
            fullScreen -> fullScreen = false
            selected != null -> selected = null
            else -> tab = "الرئيسية"
        }
    }

    val filtered = channels.filter {
        (category == "الكل" || it.category == category) &&
            (it.name.contains(search, true) ||
                it.category.contains(search, true))
    }

    val visibleChannels = when (tab) {
        "المفضلة" -> filtered.filter {
            favoriteSet.contains(it.url)
        }
        else -> filtered
    }

    CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides
            androidx.compose.ui.unit.LayoutDirection.Rtl
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Bg
        ) {
            if (fullScreen && selected != null) {
                Box(Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = {
                            PlayerView(it).apply {
                                player = player
                                useController = true
                                resizeMode =
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT
                                keepScreenOn = true
                            }
                        },
                        update = { it.player = player }
                    )

                    IconButton(
                        onClick = { fullScreen = false },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(15.dp)
                            .background(
                                Color.Black.copy(alpha = 0.65f),
                                CircleShape
                            )
                    ) {
                        Icon(
                            Icons.Default.Close,
                            null,
                            tint = White
                        )
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(Bg)
                ) {
                    Header(
                        onNotifications = {
                            tab = "الإعدادات"
                        },
                        onLanguage = {
                            tab = "الإعدادات"
                        }
                    )

                    // مشغل الفيديو العلوي
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .background(Color.Black)
                    ) {
                        if (selected != null) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = {
                                    PlayerView(it).apply {
                                        player = player
                                        useController = true
                                        controllerAutoShow = true
                                        controllerShowTimeoutMs = 3000
                                        resizeMode =
                                            AspectRatioFrameLayout.RESIZE_MODE_FIT
                                        keepScreenOn = true
                                    }
                                },
                                update = {
                                    it.player = player
                                }
                            )
                        } else {
                            Box(
                                Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment =
                                        Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        Icons.Default.LiveTv,
                                        null,
                                        tint = Red,
                                        modifier = Modifier.size(42.dp)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Text(
                                        "ALLAL TV",
                                        color = White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                    Text(
                                        "اختر قناة لبدء المشاهدة",
                                        color = Grey,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }

                        if (selected != null) {
                            Row(
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    "● LIVE",
                                    color = White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Red)
                                        .padding(
                                            horizontal = 9.dp,
                                            vertical = 5.dp
                                        )
                                )
                            }

                            IconButton(
                                onClick = { fullScreen = true },
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(5.dp)
                            ) {
                                Icon(
                                    Icons.Default.Fullscreen,
                                    null,
                                    tint = White
                                )
                            }
                        }
                    }

                    // معلومات القناة الحالية
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .background(Panel)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selected?.logo != null) {
                            AsyncImage(
                                model = selected?.logo,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Icon(
                                Icons.Default.Tv,
                                null,
                                tint = Red,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Spacer(Modifier.width(9.dp))

                        Column(Modifier.weight(1f)) {
                            Text(
                                selected?.name ?: "ALLAL TV",
                                color = White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                if (selected != null) "قناة مباشرة"
                                else "اختر قناة من القائمة",
                                color = Grey,
                                fontSize = 10.sp
                            )
                        }

                        SmallAction(Icons.Default.Search) {
                            tab = "البحث"
                        }
                        SmallAction(Icons.Default.FavoriteBorder) {
                            tab = "المفضلة"
                        }
                        SmallAction(Icons.Default.Refresh) {
                            selected?.let {
                                player.seekTo(0)
                                player.prepare()
                                player.play()
                            }
                        }
                    }

                    // البحث
                    if (tab == "البحث" || tab == "الرئيسية") {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 7.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(Panel2)
                                .padding(11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Search,
                                null,
                                tint = Grey
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.weight(1f)) {
                                if (search.isEmpty()) {
                                    Text(
                                        "ابحث عن قناة...",
                                        color = Grey,
                                        fontSize = 12.sp
                                    )
                                }
                                BasicTextField(
                                    value = search,
                                    onValueChange = { search = it },
                                    singleLine = true,
                                    textStyle = androidx.compose.ui.text.TextStyle(
                                        color = White,
                                        fontSize = 13.sp
                                    )
                                )
                            }
                            if (search.isNotEmpty()) {
                                Icon(
                                    Icons.Default.Close,
                                    null,
                                    tint = Grey,
                                    modifier = Modifier.clickable {
                                        search = ""
                                    }
                                )
                            }
                        }
                    }

                    // التصنيفات الأفقية
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        contentPadding = PaddingValues(horizontal = 9.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        items(
                            listOf("الكل", "رياضة", "أخبار", "ترفيه", "عالمية")
                        ) { item ->
                            CategoryChip(
                                title = item,
                                active = category == item
                            ) {
                                category = item
                                tab = "الرئيسية"
                            }
                        }
                    }

                    // قائمة القنوات
                    when (tab) {
                        "الإعدادات" -> SettingsContent()
                        "المباريات" -> MatchesContent()
                        else -> {
                            if (loading) {
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        color = Red
                                    )
                                }
                            } else {
                                Row(
                                    Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .padding(horizontal = 7.dp)
                                ) {
                                    // القائمة الرئيسية للقنوات
                                    LazyColumn(
                                        modifier = Modifier.weight(2.1f),
                                        contentPadding =
                                            PaddingValues(bottom = 10.dp),
                                        verticalArrangement =
                                            Arrangement.spacedBy(5.dp)
                                    ) {
                                        items(
                                            visibleChannels,
                                            key = { it.url }
                                        ) { channel ->
                                            ChannelRow(
                                                channel = channel,
                                                selected =
                                                    selected?.url == channel.url,
                                                favorite =
                                                    favoriteSet.contains(channel.url),
                                                onClick = {
                                                    selected = channel
                                                    tab = "الرئيسية"
                                                },
                                                onFavorite = {
                                                    favorites =
                                                        if (favoriteSet.contains(
                                                            channel.url
                                                        )) {
                                                            (favoriteSet -
                                                                channel.url)
                                                                .joinToString("\n")
                                                        } else {
                                                            (favoriteSet +
                                                                channel.url)
                                                                .joinToString("\n")
                                                        }
                                                }
                                            )
                                        }

                                        if (visibleChannels.isEmpty()) {
                                            item {
                                                Text(
                                                    "لا توجد قنوات في هذا القسم",
                                                    color = Grey,
                                                    modifier = Modifier.padding(20.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(Modifier.width(6.dp))

                                    // قائمة التصنيفات الجانبية
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Panel)
                                            .padding(5.dp)
                                    ) {
                                        Text(
                                            "التصنيفات",
                                            color = White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(7.dp)
                                        )

                                        listOf(
                                            "الكل",
                                            "رياضة",
                                            "أخبار",
                                            "ترفيه",
                                            "عالمية"
                                        ).forEach { item ->
                                            SideCategory(
                                                title = item,
                                                active = category == item
                                            ) {
                                                category = item
                                                tab = "الرئيسية"
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    BottomNavigationBar(tab) {
                        tab = it
                        if (it == "البحث") search = ""
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(
    onNotifications: () -> Unit,
    onLanguage: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Bg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onLanguage) {
            Icon(
                Icons.Default.Language,
                null,
                tint = White,
                modifier = Modifier.size(20.dp)
            )
        }

        IconButton(onClick = onNotifications) {
            Icon(
                Icons.Default.Notifications,
                null,
                tint = White,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(Modifier.weight(1f))

        Text(
            "ALLAL",
            color = White,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black
        )
        Text(
            " TV",
            color = Red,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black
        )
    }
}

@Composable
private fun SmallAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    action: () -> Unit
) {
    IconButton(
        onClick = action,
        modifier = Modifier.size(34.dp)
    ) {
        Icon(
            icon,
            null,
            tint = Grey,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun CategoryChip(
    title: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Text(
        title,
        color = if (active) White else Grey,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (active) Red else Panel2)
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp)
    )
}

@Composable
private fun SideCategory(
    title: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) Red.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(if (active) Red else Grey)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            title,
            color = if (active) White else Grey,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun ChannelRow(
    channel: TVChannel,
    selected: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onFavorite: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(61.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) Color(0xFF35131C) else Panel)
            .border(
                width = if (selected) 1.dp else 0.dp,
                color = if (selected) Red else Color.Transparent,
                shape = RoundedCornerShape(7.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onFavorite,
            modifier = Modifier.size(27.dp)
        ) {
            Icon(
                if (favorite) Icons.Default.Favorite
                else Icons.Default.FavoriteBorder,
                null,
                tint = if (favorite) Red else Grey,
                modifier = Modifier.size(15.dp)
            )
        }

        Spacer(Modifier.width(4.dp))

        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF252832)),
            contentAlignment = Alignment.Center
        ) {
            if (!channel.logo.isNullOrBlank()) {
                AsyncImage(
                    model = channel.logo,
                    contentDescription = channel.name,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(3.dp),
                    contentScale = ContentScale.Fit
                )
            } else {
                Icon(
                    Icons.Default.LiveTv,
                    null,
                    tint = White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(Modifier.width(7.dp))

        Column(Modifier.weight(1f)) {
            Text(
                channel.name,
                color = White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                channel.category,
                color = Grey,
                fontSize = 9.sp
            )
        }

        if (selected) {
            Text(
                "LIVE",
                color = White,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .background(Red)
                    .padding(horizontal = 5.dp, vertical = 3.dp)
            )
        } else {
            Icon(
                Icons.Default.PlayArrow,
                null,
                tint = Grey,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}

@Composable
private fun BottomNavigationBar(
    selected: String,
    onSelect: (String) -> Unit
) {
    val items = listOf(
        Triple("الرئيسية", Icons.Default.Home, "الرئيسية"),
        Triple("القنوات", Icons.Default.LiveTv, "القنوات"),
        Triple("البحث", Icons.Default.Search, "البحث"),
        Triple("المفضلة", Icons.Default.FavoriteBorder, "المفضلة"),
        Triple("الإعدادات", Icons.Default.Settings, "الإعدادات")
    )

    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF0D0F14))
            .padding(top = 7.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround
    ) {
        items.forEach { item ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        onSelect(item.third)
                    }
            ) {
                Icon(
                    item.second,
                    contentDescription = item.first,
                    tint = if (selected == item.third) Red else Grey,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    item.first,
                    color = if (selected == item.third) Red else Grey,
                    fontSize = 9.sp
                )
            }
        }
    }
}

@Composable
private fun SettingsContent() {
    Column(
        Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Default.Settings,
            null,
            tint = Red,
            modifier = Modifier.size(38.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "إعدادات ALLAL TV",
            color = White,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "إصدار التطبيق 1.0",
            color = Grey,
            fontSize = 12.sp
        )
        Spacer(Modifier.height(20.dp))
        Text(
            "التحديثات متاحة من نظام التحديث الحالي للتطبيق.",
            color = Grey,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun MatchesContent() {
    Column(
        Modifier
            .fillMaxSize()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Default.SportsSoccer,
            null,
            tint = Red,
            modifier = Modifier.size(42.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "المباريات",
            color = White,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "سيتم ربط مواعيد المباريات والنتائج بمصدر بيانات رياضي.",
            color = Grey,
            fontSize = 12.sp
        )
    }
}
