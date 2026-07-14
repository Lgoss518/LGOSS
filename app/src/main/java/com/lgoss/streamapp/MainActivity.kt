@file:OptIn(androidx.media3.common.util.UnstableApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.lgoss.streamapp

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import coil.compose.AsyncImage
import com.google.gson.Gson
import com.lgoss.streamapp.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import okhttp3.Cache
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

// Premium UI Styles 2026
val PoppinsFont = FontFamily(Font(R.font.amiri_font, FontWeight.Normal))
val CustomArabicFont = PoppinsFont // For backward compatibility during migration
val PremiumRed = Color(0xFFE50914)
val NetflixRed = PremiumRed
val NetflixBlack = Color(0xFF000000)
val Anthracite = Color(0xFF121212)
val NetflixDarkGray = Anthracite
val GoldAccent = Color(0xFFD4AF37)
val NetflixLightGray = Color(0xFFB3B3B3)

@Immutable
data class SeriesItem(val num: Int, val name: String, val series_id: Int, val category_id: String?, val cover: String?, val plot: String?, val genre: String?)
@Immutable
data class CategoryItem(val category_id: String, val category_name: String)
@Immutable
data class SeriesInfoResponse(val episodes: Map<String, List<EpisodeItem>>?)
@Immutable
data class EpisodeItem(val id: String, val title: String, val container_extension: String?, val screenshot: String?, val duration: String?, val season: Int?, val episode_num: Int?)
@Immutable
data class LiveCategory(val category_id: String, val category_name: String)
@Immutable
data class LiveChannel(val num: Int, val name: String, val stream_id: Int, val stream_icon: String?, val category_id: String?)

object RetrofitInstance {
    private const val BASE_URL = "http://tv.business-cdn-8k.com/"
    private val client by lazy {
        val cache = Cache(File(AppContext.instance.cacheDir, "http_cache"), 50 * 1024 * 1024L)
        OkHttpClient.Builder().cache(cache).connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    }
    val api: XtreamApiService by lazy {
        Retrofit.Builder().baseUrl(BASE_URL).client(client).addConverterFactory(GsonConverterFactory.create()).build().create(XtreamApiService::class.java)
    }
}

class AppContext : android.app.Application() {
    companion object { lateinit var instance: AppContext }
    override fun onCreate() { super.onCreate(); instance = this }
}

class MainViewModel : ViewModel() {
    var allSeries by mutableStateOf<List<SeriesItem>>(emptyList())
    var categories by mutableStateOf<List<CategoryItem>>(emptyList())
    var liveCategories by mutableStateOf<List<LiveCategory>>(emptyList())
    var allLiveChannels by mutableStateOf<List<LiveChannel>>(emptyList())
    var recommendedSeries by mutableStateOf<List<SeriesItem>>(emptyList())
    var homePreviewData by mutableStateOf<Map<String, List<SeriesItem>>>(emptyMap())
    var isDataLoaded by mutableStateOf(false)
    var isLoading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)

    fun loadInitialData(u: String, p: String) {
        if (isDataLoaded) return
        viewModelScope.launch {
            isLoading = true
            error = null
            try {
                coroutineScope {
                    val seriesDeferred = async { RetrofitInstance.api.getSeries(u, p) }
                    val catsDeferred = async { RetrofitInstance.api.getSeriesCategories(u, p) }
                    val liveCatsDeferred = async { RetrofitInstance.api.getLiveCategories(u, p) }
                    val liveChannelsDeferred = async { RetrofitInstance.api.getLiveChannels(u, p) }

                    allSeries = seriesDeferred.await().filter { !it.cover.isNullOrEmpty() }
                    val fullCats = catsDeferred.await()
                    categories = fullCats.filter { cat -> allSeries.any { it.category_id == cat.category_id } }
                    computeHomePreviews()
                    if (allSeries.isNotEmpty()) recommendedSeries = allSeries.shuffled().take(8)
                    liveCategories = liveCatsDeferred.await()
                    allLiveChannels = liveChannelsDeferred.await()
                    isDataLoaded = true
                }
            } catch (e: Exception) { error = "Erreur de connexion. Veuillez réessayer." } finally { isLoading = false }
        }
    }

    private fun computeHomePreviews() {
        val previewMap = mutableMapOf<String, List<SeriesItem>>()
        categories.take(20).forEach { cat -> previewMap[cat.category_id] = allSeries.filter { it.category_id == cat.category_id }.take(10) }
        homePreviewData = previewMap
    }
}

@Composable
fun ShimmerBrush(): Brush {
    val shimmerColors = listOf(Color.DarkGray.copy(0.6f), Color.Gray.copy(0.2f), Color.DarkGray.copy(0.6f))
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim = transition.animateFloat(initialValue = 0f, targetValue = 1000f, animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart), label = "shimmer")
    return Brush.linearGradient(colors = shimmerColors, start = Offset.Zero, end = Offset(translateAnim.value, translateAnim.value))
}

fun launchExternalPlayer(context: Context, streamId: String, title: String, extension: String, isLive: Boolean, poster: String? = null) {
    CoroutineScope(Dispatchers.Main).launch {
        val (u, p) = PrefManager.getCredentials(context)
        if (u == null || p == null) return@launch
        val download = withContext(Dispatchers.IO) { LGOSSDatabase.get(context).dao().getDownloadById(streamId) }
        val isDownloaded = download?.status == "COMPLETED" && download.filePath != null && File(download.filePath).exists()
        val url = if (isDownloaded) Uri.fromFile(File(download!!.filePath!!)).toString() else { if (isLive) "http://tv.business-cdn-8k.com/live/$u/$p/$streamId.ts" else "http://tv.business-cdn-8k.com/series/$u/$p/$streamId.$extension" }
        val uri = Uri.parse(url)
        val vlcPackage = "org.videolan.vlc"
        val intent = Intent(Intent.ACTION_VIEW).apply { setPackage(vlcPackage); setDataAndType(uri, "video/*"); putExtra("title", title); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); if (isDownloaded) addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        try { context.packageManager.getPackageInfo(vlcPackage, 0); context.startActivity(intent) } catch (e: Exception) {
            android.app.AlertDialog.Builder(context).setTitle("VLC Player Required").setMessage("VLC Player is required to watch videos.").setPositiveButton("Install VLC") { _, _ -> try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$vlcPackage"))) } catch (e2: Exception) { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$vlcPackage"))) } }.setNegativeButton("Cancel", null).show()
        }
        if (!isLive) { val profId = GlobalData.activeProfile?.id ?: 0; withContext(Dispatchers.IO) { LGOSSDatabase.get(context).dao().insertContinueWatching(ContinueWatching(profId, streamId, title, poster, 0L, 0L)) } }
    }
}

object GlobalData { var activeProfile: Profile? = null; var currentUsername: String = "" }

object PrefManager {
    private const val PREFS_NAME = "LGOSSPrefs"
    fun saveCredentials(context: Context, user: String, pass: String) { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putString("username", user).putString("password", pass).apply(); GlobalData.currentUsername = user }
    fun getCredentials(context: Context): Pair<String?, String?> { val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE); return Pair(prefs.getString("username", null), prefs.getString("password", null)) }
    fun clearCredentials(context: Context) { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply(); GlobalData.activeProfile = null }
    fun toggleMyList(context: Context, id: Int) { val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE); val list = getMyList(context).toMutableSet(); if (list.contains(id)) list.remove(id) else list.add(id); prefs.edit().putStringSet("my_list", list.map { it.toString() }.toSet()).apply() }
    fun getMyList(context: Context): Set<Int> = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getStringSet("my_list", emptySet())?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        setContent {
            val customTheme = Typography(
                bodyLarge = TextStyle(fontFamily = PoppinsFont, fontSize = 16.sp, color = Color.White),
                bodyMedium = TextStyle(fontFamily = PoppinsFont, fontSize = 14.sp, color = NetflixLightGray),
                titleLarge = TextStyle(fontFamily = PoppinsFont, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color.White),
                labelLarge = TextStyle(fontFamily = PoppinsFont, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color.White),
                headlineMedium = TextStyle(fontFamily = PoppinsFont, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            )
            MaterialTheme(typography = customTheme, colorScheme = darkColorScheme(primary = PremiumRed, background = NetflixBlack, surface = Anthracite, onSurface = Color.White)) {
                Surface(color = NetflixBlack, modifier = Modifier.fillMaxSize()) {
                    val mainViewModel: MainViewModel = viewModel()
                    val navController = rememberNavController()
                    val context = LocalContext.current
                    val creds = remember { PrefManager.getCredentials(context) }
                    val startDest = if (creds.first != null && creds.second != null) (if (GlobalData.activeProfile == null) "profile_selection" else "main") else "login"
                    NavHost(navController = navController, startDestination = startDest) {
                        composable("login") { LoginScreen(navController) }
                        composable("profile_selection") { ProfileSelectionScreen(navController) }
                        composable("main") { MainScreen(navController, mainViewModel) }
                        composable("details?seriesJson={seriesJson}", arguments = listOf(navArgument("seriesJson") { type = NavType.StringType })) { entry -> val decoded = URLDecoder.decode(entry.arguments?.getString("seriesJson") ?: "", "UTF-8"); NetflixDetailsScreen(navController, Gson().fromJson(decoded, SeriesItem::class.java)) }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileSelectionScreen(navController: NavController) {
    val context = LocalContext.current; val profiles = remember { mutableStateListOf<Profile>() }; val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { LGOSSDatabase.get(context).dao().getAllProfiles().collectLatest { if (it.isEmpty()) scope.launch { LGOSSDatabase.get(context).dao().insertProfile(Profile(name = "LGOSS Admin")) } else { profiles.clear(); profiles.addAll(it) } } }
    Column(Modifier.fillMaxSize().background(NetflixBlack).statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(60.dp)); Text("Qui regarde ?", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium); Spacer(Modifier.height(40.dp))
        LazyVerticalGrid(columns = GridCells.Fixed(2), contentPadding = PaddingValues(32.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalArrangement = Arrangement.spacedBy(24.dp), modifier = Modifier.weight(1f)) {
            items(profiles) { profile -> ProfileCard(profile) { GlobalData.activeProfile = profile; navController.navigate("main") { popUpTo("profile_selection") { inclusive = true } } } }
            if (profiles.size < 5) item { AddProfileCard { scope.launch { LGOSSDatabase.get(context).dao().insertProfile(Profile(name = "Profil ${profiles.size + 1}")) } } }
        }
        TextButton(onClick = { }, Modifier.padding(bottom = 40.dp)) { Text("MODIFIER", color = Color.Gray, letterSpacing = 2.sp) }
    }
}

@Composable
fun ProfileCard(profile: Profile, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }) {
        Box(Modifier.size(110.dp).clip(RoundedCornerShape(4.dp)).background(Color.DarkGray)) { Icon(Icons.Default.Person, null, Modifier.fillMaxSize().padding(20.dp), tint = Color.LightGray) }
        Spacer(Modifier.height(12.dp)); Text(profile.name, color = Color.White, fontSize = 15.sp)
    }
}

@Composable
fun AddProfileCard(onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }) {
        Box(Modifier.size(110.dp).clip(RoundedCornerShape(4.dp)).background(Color.Transparent).border(1.dp, Color.DarkGray, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, null, Modifier.size(48.dp), tint = Color.Gray) }
        Spacer(Modifier.height(12.dp)); Text("Ajouter", color = Color.Gray, fontSize = 15.sp)
    }
}

@Composable
fun MainScreen(rootNavController: NavController, viewModel: MainViewModel) {
    val nestedNavController = rememberNavController(); val navBackStackEntry by nestedNavController.currentBackStackEntryAsState(); val currentRoute = navBackStackEntry?.destination?.route
    Scaffold(bottomBar = { NetflixBottomNavigation(nestedNavController, currentRoute) }, containerColor = NetflixBlack, contentWindowInsets = WindowInsets.safeDrawing) { innerPadding ->
        Box(Modifier.padding(innerPadding)) {
            NavHost(nestedNavController, startDestination = "home") {
                composable("home") { NetflixHomeScreen(rootNavController, nestedNavController, viewModel) }
                composable("movies") { VODScreen("Films", rootNavController, nestedNavController, viewModel) }
                composable("series") { VODScreen("Séries", rootNavController, nestedNavController, viewModel) }
                composable("live") { LiveTvHome(rootNavController, nestedNavController, viewModel) }
                composable("live_channels/{catId}/{catName}", arguments = listOf(navArgument("catId") { type = NavType.StringType }, navArgument("catName") { type = NavType.StringType })) { entry -> LiveChannelsScreen(nestedNavController, entry.arguments?.getString("catId") ?: "", URLDecoder.decode(entry.arguments?.getString("catName") ?: "", "UTF-8"), rootNavController, viewModel) }
                composable("search") { SearchScreen(rootNavController, nestedNavController, viewModel) }
                composable("downloads") { DownloadsScreen(rootNavController) }
                composable("mylist") { MyListScreen(rootNavController, viewModel) }
                composable("profile") { ProfileScreen(nestedNavController, rootNavController) }
                composable("settings") { SettingsScreen(nestedNavController) }
                composable("see_all/{catId}/{catName}", arguments = listOf(navArgument("catId") { type = NavType.StringType }, navArgument("catName") { type = NavType.StringType })) { entry -> SeeAllScreen(nestedNavController, entry.arguments?.getString("catId") ?: "", entry.arguments?.getString("catName") ?: "", rootNavController, viewModel) }
            }
        }
    }
}

@Composable
fun NetflixBottomNavigation(navController: NavController, currentRoute: String?) {
    NavigationBar(containerColor = NetflixBlack.copy(alpha = 0.98f), modifier = Modifier.height(72.dp)) {
        val items = listOf(
            Triple("home", "Accueil", Icons.Default.Home),
            Triple("search", "Recherche", Icons.Default.Search),
            Triple("downloads", "Downloads", Icons.Default.FileDownload),
            Triple("profile", "Profil", Icons.Default.Person)
        )
        items.forEach { (route, label, icon) ->
            val selected = currentRoute?.startsWith(route) == true
            NavigationBarItem(
                selected = selected, 
                onClick = { 
                    if (!selected) {
                        navController.navigate(route) { 
                            popUpTo(navController.graph.startDestinationId) { saveState = true }
                            launchSingleTop = true
                            restoreState = true 
                        } 
                    }
                }, 
                icon = { Icon(icon, label, tint = if (selected) PremiumRed else NetflixLightGray, modifier = Modifier.size(24.dp)) }, 
                label = { Text(label, fontSize = 9.sp, color = if (selected) PremiumRed else NetflixLightGray, fontFamily = PoppinsFont, maxLines = 1) }, 
                colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent)
            )
        }
    }
}

@Composable
fun LoginScreen(navController: NavController) {
    var u by remember { mutableStateOf("") }; var p by remember { mutableStateOf("") }; val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(NetflixBlack)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.85f)))))
        Column(Modifier.fillMaxSize().padding(32.dp).statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Image(painter = painterResource(id = R.drawable.lgoss_logo), contentDescription = "LGOSS", modifier = Modifier.size(180.dp).padding(bottom = 20.dp))
            OutlinedTextField(value = u, onValueChange = { u = it }, label = { Text("Username") }, modifier = Modifier.fillMaxWidth().height(64.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFD4AF37), unfocusedBorderColor = Color.DarkGray, focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedContainerColor = Color(0xFF262626), unfocusedContainerColor = Color(0xFF262626)), shape = RoundedCornerShape(8.dp))
            Spacer(Modifier.height(16.dp)); OutlinedTextField(value = p, onValueChange = { p = it }, label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth().height(64.dp), colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color(0xFFD4AF37), unfocusedBorderColor = Color.DarkGray, focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedContainerColor = Color(0xFF262626), unfocusedContainerColor = Color(0xFF262626)), shape = RoundedCornerShape(8.dp))
            Spacer(Modifier.height(40.dp)); Button(onClick = { if (u.isNotEmpty() && p.isNotEmpty()) { PrefManager.saveCredentials(context, u, p); navController.navigate("profile_selection") { popUpTo("login") { inclusive = true } } } }, modifier = Modifier.fillMaxWidth().height(55.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD4AF37)), shape = RoundedCornerShape(4.dp)) { Text("LOG IN", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.Black) }
        }
    }
}

@Composable
fun NetflixHomeScreen(rootNavController: NavController, nestedNavController: NavController, viewModel: MainViewModel) {
    val context = LocalContext.current; val (u, p) = remember { PrefManager.getCredentials(context) }; val scrollState = rememberLazyListState(); val continueWatching by LGOSSDatabase.get(context).dao().getContinueWatching(GlobalData.activeProfile?.id ?: 0).collectAsState(initial = emptyList())
    LaunchedEffect(Unit) { if (u != null && p != null) viewModel.loadInitialData(u, p) }
    
    val selectedFilter = remember { mutableStateOf("Accueil") }
    val filters = listOf("Accueil", "Films", "Séries")

    Box(Modifier.fillMaxSize()) {
        val topBarAlpha by remember { derivedStateOf { if (scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 100) 0.95f else 0f } }
        
        Scaffold(
            topBar = { 
                Column(modifier = Modifier.background(NetflixBlack.copy(alpha = topBarAlpha)).statusBarsPadding()) {
                    Row(modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) { 
                        Image(painter = painterResource(id = R.drawable.lgoss_logo), contentDescription = "LGOSS", modifier = Modifier.height(32.dp))
                        Spacer(Modifier.weight(1f))
                        IconButton(onClick = { nestedNavController.navigate("search") }) { Icon(Icons.Default.Search, "Search", tint = Color.White, modifier = Modifier.size(24.dp)) }
                        IconButton(onClick = { }) { Icon(Icons.Default.NotificationsNone, "Notifications", tint = Color.White, modifier = Modifier.size(24.dp)) }
                        IconButton(onClick = { nestedNavController.navigate("profile") }) { 
                            Box(Modifier.size(32.dp).clip(CircleShape).background(Color.DarkGray)) {
                                Icon(Icons.Default.Person, null, tint = Color.White, modifier = Modifier.padding(4.dp))
                            }
                        }
                    }
                    LazyRow(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filters) { filter ->
                            FilterChip(
                                selected = selectedFilter.value == filter,
                                onClick = { 
                                    selectedFilter.value = filter
                                    when(filter) {
                                        "Films" -> nestedNavController.navigate("movies")
                                        "Séries" -> nestedNavController.navigate("series")
                                    }
                                },
                                label = { Text(filter, color = Color.White) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = PremiumRed,
                                    containerColor = Color.White.copy(0.1f)
                                ),
                                border = null,
                                shape = RoundedCornerShape(20.dp)
                            )
                        }
                    }
                }
            }, 
            containerColor = NetflixBlack
        ) { innerPadding ->
            Box(Modifier.fillMaxSize()) {
                if (viewModel.isLoading) CircularProgressIndicator(color = PremiumRed, modifier = Modifier.align(Alignment.Center))
                else if (viewModel.error != null) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) { Text(viewModel.error!!, color = Color.White); Spacer(Modifier.height(16.dp)); Button(onClick = { if (u != null && p != null) viewModel.loadInitialData(u, p) }, colors = ButtonDefaults.buttonColors(containerColor = PremiumRed)) { Text("RÉESSAYER") } }
                else LazyColumn(state = scrollState, modifier = Modifier.fillMaxSize()) {
                    item { NetflixHeroBanner(viewModel.recommendedSeries, rootNavController) }
                    
                    if (continueWatching.isNotEmpty()) { 
                        item { 
                            Column(Modifier.padding(vertical = 16.dp)) { 
                                Text("Reprendre la lecture", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { 
                                    items(continueWatching, key = { it.mediaId }) { item -> 
                                        Card(
                                            modifier = Modifier.width(180.dp).aspectRatio(1.77f).clickable { launchExternalPlayer(context, item.mediaId, item.title, "mp4", false, item.poster) }, 
                                            shape = RoundedCornerShape(8.dp),
                                            colors = CardDefaults.cardColors(containerColor = Anthracite)
                                        ) { 
                                            Box(Modifier.fillMaxSize()) { 
                                                AsyncImage(model = item.poster, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                                Box(Modifier.fillMaxWidth().height(4.dp).background(Color.White.copy(0.3f)).align(Alignment.BottomCenter)) { 
                                                    val progress = if (item.duration > 0) item.position.toFloat() / item.duration else 0f
                                                    Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(PremiumRed)) 
                                                }
                                                Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.align(Alignment.Center).size(32.dp).background(Color.Black.copy(0.4f), CircleShape).padding(4.dp))
                                            } 
                                        } 
                                    } 
                                } 
                            } 
                        } 
                    }
                    
                    item { Text("Tendances", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) }
                    items(viewModel.categories.take(15), key = { it.category_id }) { cat -> 
                        val catSeries = viewModel.homePreviewData[cat.category_id] ?: emptyList()
                        if (catSeries.isNotEmpty()) NetflixHorizontalRow(cat.category_name, catSeries, cat.category_id, rootNavController, nestedNavController) 
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }
}

@Composable
fun VODScreen(title: String, rootNavController: NavController, nestedNavController: NavController, viewModel: MainViewModel) {
    val items = remember(title) { 
        if (title == "Films") viewModel.allSeries.shuffled() // Placeholder for actual movies
        else viewModel.allSeries 
    }
    val filters = listOf("Populaire", "Nouveautés", "Recommandés")
    val selectedFilter = remember { mutableStateOf("Populaire") }

    Column(Modifier.fillMaxSize().background(NetflixBlack).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nestedNavController.popBackStack() }) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
            Text(title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { nestedNavController.navigate("search") }) { Icon(Icons.Default.Search, null, tint = Color.White) }
            IconButton(onClick = { }) { 
                Box(Modifier.size(32.dp).clip(CircleShape).background(Color.DarkGray)) {
                    Icon(Icons.Default.Person, null, tint = Color.White, modifier = Modifier.padding(4.dp))
                }
            }
        }
        
        LazyRow(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filters) { filter ->
                FilterChip(
                    selected = selectedFilter.value == filter,
                    onClick = { selectedFilter.value = filter },
                    label = { Text(filter, color = Color.White) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PremiumRed, containerColor = Color.White.copy(0.1f)),
                    border = null,
                    shape = RoundedCornerShape(20.dp)
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(items, key = { it.series_id }) { item ->
                NetflixMediaCard(item) { navigateToDetails(rootNavController, item) }
            }
        }
    }
}

@Composable
fun LiveTvHome(rootNavController: NavController, nestedNavController: NavController, viewModel: MainViewModel) {
    val selectedCategory = remember { mutableStateOf("Tout") }
    val categories = listOf("Tout", "Sport", "Actualités", "Divertissement", "Enfants")

    Column(Modifier.fillMaxSize().background(NetflixBlack).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Live TV", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { nestedNavController.navigate("search") }) { Icon(Icons.Default.Search, null, tint = Color.White) }
        }
        
        LazyRow(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(categories) { cat ->
                FilterChip(
                    selected = selectedCategory.value == cat,
                    onClick = { selectedCategory.value = cat },
                    label = { Text(cat, color = Color.White) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PremiumRed, containerColor = Color.White.copy(0.1f)),
                    border = null,
                    shape = RoundedCornerShape(20.dp)
                )
            }
        }

        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Text("En direct maintenant", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3), 
                    modifier = Modifier.heightIn(max = 800.dp).padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(viewModel.allLiveChannels.take(12), key = { it.stream_id }) { channel ->
                        LiveTvChannelCard(channel) { 
                            launchExternalPlayer(AppContext.instance, channel.stream_id.toString(), channel.name, "ts", true, channel.stream_icon)
                        }
                    }
                }
            }
            
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Sport", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Voir tout", color = PremiumRed, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(viewModel.allLiveChannels.filter { it.category_id == "Sport" }.take(6)) { channel ->
                        LiveTvChannelCard(channel, modifier = Modifier.width(110.dp)) {
                            launchExternalPlayer(AppContext.instance, channel.stream_id.toString(), channel.name, "ts", true, channel.stream_icon)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(100.dp)) }
        }
    }
}

@Composable
fun LiveTvChannelCard(channel: LiveChannel, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(
        modifier = modifier.aspectRatio(1f).clickable { onClick() }, 
        shape = RoundedCornerShape(8.dp), 
        colors = CardDefaults.cardColors(containerColor = Anthracite)
    ) {
        Box(Modifier.fillMaxSize()) {
            AsyncImage(
                model = channel.stream_icon, 
                contentDescription = null, 
                modifier = Modifier.fillMaxSize().padding(12.dp),
                contentScale = ContentScale.Fit
            )
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(0.6f)).padding(vertical = 4.dp)) {
                Text(channel.name, color = Color.White, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), maxLines = 1)
            }
            Box(Modifier.align(Alignment.TopStart).padding(4.dp).background(PremiumRed, RoundedCornerShape(2.dp)).padding(horizontal = 4.dp, vertical = 1.dp)) {
                Text("LIVE", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
fun LiveChannelsScreen(navController: NavController, catId: String, catName: String, rootNavController: NavController, viewModel: MainViewModel) {
    val context = LocalContext.current; val channels = remember(catId) { viewModel.allLiveChannels.filter { it.category_id == catId } }
    Column(Modifier.fillMaxSize().background(NetflixBlack).statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }; Text(catName, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        LazyVerticalGrid(columns = GridCells.Adaptive(110.dp), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { items(channels, key = { it.stream_id }) { channel -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { launchExternalPlayer(context, channel.stream_id.toString(), channel.name, "ts", true, channel.stream_icon) }) { Card(modifier = Modifier.size(100.dp), shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = Color(0xFF222222))) { AsyncImage(model = channel.stream_icon, contentDescription = null, modifier = Modifier.fillMaxSize().padding(8.dp), contentScale = ContentScale.Fit) }; Spacer(Modifier.height(6.dp)); Text(channel.name, color = Color.White, fontSize = 12.sp, maxLines = 1, textAlign = TextAlign.Center) } } }
    }
}

@Composable
fun ProfileScreen(navController: NavController, rootNavController: NavController) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(NetflixBlack).statusBarsPadding().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Mon Profil", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = { }) { Icon(Icons.Default.NotificationsNone, null, tint = Color.White) }
        }
        
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(100.dp).clip(CircleShape).background(PremiumRed), contentAlignment = Alignment.Center) { 
            Icon(Icons.Default.Person, null, modifier = Modifier.size(60.dp), tint = Color.White) 
        }
        Spacer(Modifier.height(16.dp))
        Text(GlobalData.activeProfile?.name ?: "Lucas", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Surface(color = GoldAccent.copy(0.1f), shape = RoundedCornerShape(4.dp), border = BorderStroke(1.dp, GoldAccent.copy(0.3f))) {
            Text("PREMIUM", color = GoldAccent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text("Abonnement actif jusqu'au 15/12/2026", color = Color.Gray, fontSize = 12.sp)
        
        Spacer(Modifier.height(32.dp))
        
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ProfileMenuCard("Mes téléchargements", "54 vidéos", Icons.Default.FileDownload) { navController.navigate("downloads") }
            ProfileMenuCard("Reprendre la lecture", "3 vidéos", Icons.Default.PlayArrow) { navController.navigate("home") }
            ProfileMenuCard("Ma liste", "12 vidéos", Icons.Default.Check) { navController.navigate("mylist") }
            ProfileMenuCard("Historique", "47 vidéos", Icons.Default.History) { }
            ProfileMenuCard("Paramètres", null, Icons.Default.Settings) { navController.navigate("settings") }
            ProfileMenuCard("Se déconnecter", null, Icons.Default.Logout, isDestructive = true) {
                PrefManager.clearCredentials(context)
                rootNavController.navigate("login") { popUpTo(0) }
            }
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
fun ProfileMenuCard(title: String, subtitle: String?, icon: ImageVector, isDestructive: Boolean = false, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Anthracite)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (isDestructive) PremiumRed else Color.White, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = if (isDestructive) PremiumRed else Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                if (subtitle != null) Text(subtitle, color = Color.Gray, fontSize = 12.sp)
            }
            if (!isDestructive) Icon(Icons.Default.ChevronRight, null, tint = Color.Gray, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
fun SettingsScreen(navController: NavController) {
    val context = LocalContext.current; val prefs = remember { context.getSharedPreferences("LGOSS_Settings", Context.MODE_PRIVATE) }
    var hwDecoder by remember { mutableStateOf(prefs.getBoolean("hw_decoder", true)) }; var autoPlay by remember { mutableStateOf(prefs.getBoolean("auto_play", true)) }
    Column(Modifier.fillMaxSize().background(NetflixBlack).statusBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(16.dp)) { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }; Text("Settings", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold) }
        LazyColumn(Modifier.fillMaxSize()) {
            item { SettingHeader("Playback") }; item { SettingToggle("Hardware Decoder", hwDecoder) { hwDecoder = it; prefs.edit().putBoolean("hw_decoder", it).apply() } }; item { SettingToggle("Auto Play Next Episode", autoPlay) { autoPlay = it; prefs.edit().putBoolean("auto_play", it).apply() } }; item { SettingItem("Default Video Quality", "Best Available") {} }
            item { SettingHeader("App Experience") }; item { SettingItem("Theme", "Dark Mode") {} }; item { SettingItem("Language", "English") {} }
            item { SettingHeader("Cache") }; item { SettingItem("Clear Image Cache", "142 MB") { coil.Coil.imageLoader(context).memoryCache?.clear(); coil.Coil.imageLoader(context).diskCache?.clear() } }; item { SettingItem("Clear Video Cache", "0 B") {} }
        }
    }
}

@Composable
fun SettingHeader(title: String) { Text(title, color = NetflixRed, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(16.dp)) }
@Composable
fun SettingItem(title: String, subtitle: String, onClick: () -> Unit) { Row(Modifier.fillMaxWidth().clickable { onClick() }.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(title, color = Color.White, fontSize = 16.sp); Text(subtitle, color = Color.Gray, fontSize = 12.sp) }; Icon(Icons.Default.ChevronRight, null, tint = Color.Gray) } }
@Composable
fun SettingToggle(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) { Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) { Text(title, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f)); Switch(checked = checked, onCheckedChange = onCheckedChange, colors = SwitchDefaults.colors(checkedThumbColor = NetflixRed, checkedTrackColor = NetflixRed.copy(0.4f))) } }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun NetflixHeroBanner(seriesList: List<SeriesItem>, navController: NavController) {
    if (seriesList.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { seriesList.size })
    LaunchedEffect(Unit) { while (true) { delay(8000); pagerState.animateScrollToPage((pagerState.currentPage + 1) % seriesList.size, animationSpec = tween(1200)) } }
    Box(Modifier.fillMaxWidth().height(520.dp)) {
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            val series = seriesList[page]
            Box(Modifier.fillMaxSize()) {
                AsyncImage(model = series.cover, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                    listOf(Color.Transparent, Color.Black.copy(0.4f), NetflixBlack)
                )))
                Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(series.name, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(text = "2024 • Action • Aventure • 2h 45m", color = Color.White.copy(0.7f), fontSize = 14.sp)
                    Spacer(Modifier.height(24.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { 
                        Button(
                            onClick = { navigateToDetails(navController, series) }, 
                            colors = ButtonDefaults.buttonColors(containerColor = PremiumRed), 
                            shape = RoundedCornerShape(4.dp), 
                            modifier = Modifier.width(140.dp).height(48.dp)
                        ) { 
                            Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Lecture", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) 
                        }
                        Button(
                            onClick = {  }, 
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(0.2f)), 
                            shape = RoundedCornerShape(4.dp), 
                            modifier = Modifier.width(140.dp).height(48.dp)
                        ) { 
                            Icon(Icons.Default.Add, null, tint = Color.White, modifier = Modifier.size(24.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Ma liste", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp) 
                        } 
                    } 
                }
            }
        }
    }
}

@Composable
fun NetflixHorizontalRow(title: String, seriesItems: List<SeriesItem>, categoryId: String, rootNavController: NavController, nestedNavController: NavController) {
    Column(Modifier.padding(vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { 
            Text(title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = PoppinsFont)
            Text("Tout voir", color = PremiumRed, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { val enc = URLEncoder.encode(title, "UTF-8"); nestedNavController.navigate("see_all/$categoryId/$enc") }) 
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { 
            items(seriesItems, key = { it.series_id }) { item -> 
                NetflixMediaCard(item) { navigateToDetails(rootNavController, item) } 
            } 
        }
    }
}

@Composable
fun NetflixMediaCard(item: SeriesItem, onClick: () -> Unit) {
    var isPressed by remember { mutableStateOf(false) }; val scale by animateFloatAsState(if (isPressed) 0.95f else 1f, label = "card_scale")
    Card(
        modifier = Modifier.width(135.dp).height(200.dp).scale(scale).pointerInput(Unit) { detectTapGestures(onPress = { isPressed = true; tryAwaitRelease(); isPressed = false }, onTap = { onClick() }) }, 
        shape = RoundedCornerShape(8.dp), 
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
    ) { 
        Box(Modifier.fillMaxSize().background(ShimmerBrush())) { 
            AsyncImage(model = item.cover, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) 
        } 
    }
}

@Composable
fun NetflixDetailsScreen(navController: NavController, series: SeriesItem) {
    var episodesBySeason by remember { mutableStateOf<Map<String, List<EpisodeItem>>>(emptyMap()) }; var isLoading by remember { mutableStateOf(true) }; var selectedSeason by remember { mutableStateOf("") }; val context = LocalContext.current; val scope = rememberCoroutineScope(); val creds = PrefManager.getCredentials(context); var isInMyList by remember { mutableStateOf(PrefManager.getMyList(context).contains(series.series_id)) }; val downloads by LGOSSDatabase.get(context).dao().getAllDownloads().collectAsState(initial = emptyList())
    LaunchedEffect(series.series_id) { val (u, p) = creds; if (u == null || p == null) return@LaunchedEffect; try { val res = RetrofitInstance.api.getSeriesInfo(u, p, series.series_id); episodesBySeason = res.episodes ?: emptyMap(); selectedSeason = episodesBySeason.keys.firstOrNull() ?: "" } catch (e: Exception) {} finally { isLoading = false } }
    
    val selectedTab = remember { mutableStateOf("Épisodes") }
    val tabs = listOf("Saisons", "Épisodes", "Similaires")

    Box(Modifier.fillMaxSize().background(NetflixBlack).statusBarsPadding()) {
        LazyColumn(Modifier.fillMaxSize()) {
            item { 
                Box(Modifier.fillMaxWidth().height(480.dp)) { 
                    AsyncImage(model = series.cover, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(0.4f), NetflixBlack))))
                    IconButton(onClick = { navController.popBackStack() }, modifier = Modifier.padding(top = 16.dp, start = 16.dp).background(Color.Black.copy(0.5f), CircleShape)) { Icon(Icons.Default.ArrowBack, "Back", tint = Color.White) } 
                    
                    Column(Modifier.align(Alignment.BottomStart).padding(24.dp)) {
                        Text(series.name, color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { 
                            Text("2024", color = Color.Green, fontWeight = FontWeight.Bold)
                            Box(Modifier.border(1.dp, Color.Gray, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 2.dp)) { Text("18+", color = Color.White, fontSize = 12.sp) }
                            Text("${episodesBySeason.size} Saisons", color = Color.White.copy(0.8f)) 
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Star, null, tint = GoldAccent, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("9.2", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { 
                            Button(
                                onClick = { episodesBySeason[selectedSeason]?.firstOrNull()?.let { launchExternalPlayer(context, it.id, it.title, it.container_extension ?: "mp4", false, series.cover) } }, 
                                modifier = Modifier.weight(1f).height(48.dp), 
                                colors = ButtonDefaults.buttonColors(containerColor = PremiumRed), 
                                shape = RoundedCornerShape(6.dp)
                            ) { 
                                Icon(Icons.Default.PlayArrow, null, tint = Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text("Lecture", color = Color.White, fontWeight = FontWeight.Bold) 
                            }
                            Button(
                                onClick = {  }, 
                                modifier = Modifier.height(48.dp), 
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(0.15f)), 
                                shape = RoundedCornerShape(6.dp)
                            ) { 
                                Icon(Icons.Default.FileDownload, null, tint = Color.White)
                                Spacer(Modifier.width(8.dp))
                                Text("Télécharger", color = Color.White) 
                            }
                            IconButton(onClick = { PrefManager.toggleMyList(context, series.series_id); isInMyList = !isInMyList }, modifier = Modifier.size(48.dp).background(Color.White.copy(0.15f), RoundedCornerShape(6.dp))) {
                                Icon(if (isInMyList) Icons.Default.Check else Icons.Default.Add, null, tint = Color.White)
                            }
                        }
                    }
                } 
            }
            
            item {
                Text(series.plot ?: "Aucune description disponible.", color = Color.White.copy(0.8f), fontSize = 14.sp, lineHeight = 22.sp, modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
            }

            item { 
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    tabs.forEach { tab ->
                        val isSelected = selectedTab.value == tab
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { selectedTab.value = tab }) {
                            Text(tab, color = if (isSelected) PremiumRed else Color.Gray, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal, fontSize = 16.sp)
                            if (isSelected) {
                                Spacer(Modifier.height(4.dp))
                                Box(Modifier.width(20.dp).height(3.dp).background(PremiumRed, CircleShape))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            if (selectedTab.value == "Épisodes") {
                item {
                    LazyRow(Modifier.padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { 
                        items(episodesBySeason.keys.toList().sortedBy { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }) { s -> 
                            val sel = selectedSeason == s
                            Surface(
                                modifier = Modifier.clickable { selectedSeason = s }, 
                                color = if (sel) PremiumRed else Color.Transparent, 
                                border = if (sel) null else BorderStroke(1.dp, Color.Gray), 
                                shape = RoundedCornerShape(4.dp)
                            ) { 
                                Text("Saison $s", color = Color.White, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontWeight = FontWeight.Bold, fontSize = 13.sp) 
                            } 
                        } 
                    }
                    Spacer(Modifier.height(16.dp))
                }
                
                if (isLoading) item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = PremiumRed) } }
                else {
                    val episodes = episodesBySeason[selectedSeason] ?: emptyList()
                    items(episodes, key = { it.id }) { ep -> 
                        NetflixEpisodeItem(ep) { launchExternalPlayer(context, ep.id, ep.title, ep.container_extension ?: "mp4", false, ep.screenshot ?: series.cover) } 
                    }
                }
            }
            item { Spacer(Modifier.height(50.dp)) }
        }
    }
}

@Composable
fun NetflixEpisodeItem(ep: EpisodeItem, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp).clickable { onClick() }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(130.dp).aspectRatio(1.77f).clip(RoundedCornerShape(8.dp))) { 
            AsyncImage(model = ep.screenshot, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Color.Black.copy(0.2f)))
            Icon(Icons.Default.PlayCircleFilled, null, tint = Color.White.copy(0.8f), modifier = Modifier.align(Alignment.Center).size(32.dp)) 
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) { 
            Text("${ep.episode_num}. ${ep.title}", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp)
            Text(ep.duration ?: "55 min", color = Color.White.copy(0.6f), fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp)) 
        }
        IconButton(onClick = { }) {
            Icon(Icons.Default.FileDownload, null, tint = Color.White.copy(0.6f), modifier = Modifier.size(20.dp))
        }
    }
}

fun startDownload(context: Context, id: String, title: String, extension: String, type: String, poster: String?) {
    val (u, p) = PrefManager.getCredentials(context); if (u == null || p == null) return
    val url = if (type == "series") "http://tv.business-cdn-8k.com/series/$u/$p/$id.$extension" else "http://tv.business-cdn-8k.com/movie/$u/$p/$id.$extension"
    val dao = LGOSSDatabase.get(context).dao()
    CoroutineScope(Dispatchers.IO).launch { dao.insertDownload(DownloadItem(id, title, poster, extension, type, status = "DOWNLOADING")); val downloadRequest = OneTimeWorkRequestBuilder<DownloadWorker>().addTag(id).setInputData(workDataOf("id" to id, "url" to url, "title" to title, "extension" to extension, "type" to type)).build(); WorkManager.getInstance(context).enqueue(downloadRequest) }
}

@Composable
fun DownloadsScreen(rootNavController: NavController) {
    val context = LocalContext.current; val downloads by LGOSSDatabase.get(context).dao().getAllDownloads().collectAsState(initial = emptyList()); val scope = rememberCoroutineScope()
    val selectedTab = remember { mutableStateOf("Épisodes") }
    val tabs = listOf("Films", "Séries", "Épisodes")

    Column(Modifier.fillMaxSize().background(NetflixBlack).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Téléchargements", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.weight(1f))
            Icon(Icons.Default.Upload, null, tint = Color.White)
        }
        
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            tabs.forEach { tab ->
                val isSelected = selectedTab.value == tab
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { selectedTab.value = tab }) {
                    Text(tab, color = if (isSelected) PremiumRed else Color.Gray, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                    if (isSelected) {
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.width(16.dp).height(2.dp).background(PremiumRed, CircleShape))
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        if (downloads.isEmpty()) { 
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { 
                Column(horizontalAlignment = Alignment.CenterHorizontally) { 
                    Icon(Icons.Default.DownloadForOffline, null, modifier = Modifier.size(80.dp), tint = Color.DarkGray); 
                    Spacer(Modifier.height(16.dp)); 
                    Text("Aucun téléchargement", color = Color.Gray) 
                } 
            } 
        } else { 
            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) { 
                items(downloads, key = { it.id }) { item -> 
                    DownloadItemRow(item, onPlay = { launchExternalPlayer(context, item.id, item.title, item.extension, item.type == "live", item.poster) }, onDelete = { scope.launch(Dispatchers.IO) { WorkManager.getInstance(context).cancelAllWorkByTag(item.id); item.filePath?.let { path -> File(path).delete() }; LGOSSDatabase.get(context).dao().deleteDownload(item) } }, onPause = { scope.launch(Dispatchers.IO) { WorkManager.getInstance(context).cancelAllWorkByTag(item.id); LGOSSDatabase.get(context).dao().updateDownloadStatus(item.id, "PAUSED") } }, onResume = { startDownload(context, item.id, item.title, item.extension, item.type, item.poster) }) 
                } 
            } 
        }

        Surface(modifier = Modifier.fillMaxWidth(), color = Anthracite) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Storage, null, tint = Color.Gray, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Stockage utilisé : 45.3 Go / 128 Go", color = Color.Gray, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = 0.35f, modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape), color = GoldAccent, trackColor = Color.White.copy(0.1f))
            }
        }
    }
}

@Composable
fun DownloadItemRow(item: DownloadItem, onPlay: () -> Unit, onDelete: () -> Unit, onPause: () -> Unit, onResume: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Card(modifier = Modifier.width(110.dp).aspectRatio(1.77f), shape = RoundedCornerShape(8.dp)) { 
            Box { 
                AsyncImage(model = item.poster, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop) 
                if (item.status == "DOWNLOADING") { 
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(0.4f)), contentAlignment = Alignment.Center) { 
                        CircularProgressIndicator(progress = item.progress / 100f, color = GoldAccent, strokeWidth = 2.dp, modifier = Modifier.size(24.dp)) 
                    } 
                } 
            } 
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) { 
            Text(item.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
            Text(if (item.status == "COMPLETED") "Terminé • ${formatSize(item.totalSize)}" else "Téléchargement... • ${item.progress}%", color = Color.Gray, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            if (item.status == "DOWNLOADING") {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = item.progress / 100f, modifier = Modifier.fillMaxWidth().height(2.dp).clip(CircleShape), color = PremiumRed, trackColor = Color.White.copy(0.1f))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.status == "DOWNLOADING") {
                IconButton(onClick = onPause) { Icon(Icons.Default.Pause, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
            } else if (item.status == "PAUSED") {
                IconButton(onClick = onResume) { Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(20.dp)) }
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.DeleteOutline, null, tint = Color.Gray, modifier = Modifier.size(20.dp)) }
        }
    }
}

fun formatSize(size: Long): String { if (size <= 0) return "0 B"; val units = arrayOf("B", "KB", "MB", "GB", "TB"); val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt(); return String.format("%.1f %s", size / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups]) }
fun formatTime(ms: Long): String { val ts = ms / 1000; val h = ts / 3600; val m = (ts % 3600) / 60; val s = ts % 60; return if (h > 0) "%02d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s) }

@Composable
fun ActionItem(icon: ImageVector, label: String, onClick: () -> Unit = {}) { Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp).clickable { onClick() }) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(24.dp)); Spacer(Modifier.height(4.dp)); Text(label, color = NetflixLightGray, fontSize = 12.sp) } }

@Composable
fun SearchScreen(rootNavController: NavController, nestedNavController: NavController, viewModel: MainViewModel) {
    var q by remember { mutableStateOf("") }; var res by remember { mutableStateOf<List<SeriesItem>>(emptyList()) }
    val recentSearches = listOf("Dune", "The Last of Us", "Canal+", "Naruto")
    val filters = listOf("Films", "Séries", "Live TV")
    val languages = listOf("AR", "FR", "EN", "SUB")

    BackHandler { nestedNavController.popBackStack() }
    LaunchedEffect(q) { 
        if (q.length < 2) { res = emptyList(); return@LaunchedEffect }
        delay(500)
        res = viewModel.allSeries.filter { it.name.contains(q, true) } 
    }

    Column(Modifier.fillMaxSize().background(NetflixBlack).statusBarsPadding()) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { nestedNavController.popBackStack() }) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }
            Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(Anthracite)) {
                TextField(
                    value = q, 
                    onValueChange = { q = it }, 
                    placeholder = { Text("Rechercher un film, une série...", color = Color.Gray, fontSize = 14.sp) }, 
                    modifier = Modifier.fillMaxSize(),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent, 
                        unfocusedContainerColor = Color.Transparent, 
                        focusedIndicatorColor = Color.Transparent, 
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedTextColor = Color.White, 
                        unfocusedTextColor = Color.White
                    ),
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = Color.Gray) }
                )
            }
        }
        
        LazyColumn(Modifier.fillMaxSize()) {
            if (q.isEmpty()) {
                item {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Recherches récentes", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("Voir tout", color = PremiumRed, fontSize = 12.sp)
                    }
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(recentSearches) { search ->
                            Box(Modifier.background(Anthracite, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 8.dp)) {
                                Text(search, color = Color.White, fontSize = 13.sp)
                            }
                        }
                    }
                }
                
                item {
                    Text("Filtres", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
                    Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        filters.forEach { filter ->
                            FilterChip(selected = false, onClick = {}, label = { Text(filter) }, shape = RoundedCornerShape(4.dp), colors = FilterChipDefaults.filterChipColors(containerColor = Anthracite, labelColor = Color.White), border = null)
                        }
                    }
                    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        languages.forEach { lang ->
                            Box(Modifier.size(40.dp).background(Anthracite, RoundedCornerShape(4.dp)), contentAlignment = Alignment.Center) {
                                Text(lang, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            } else {
                item {
                    Text("Résultats", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp))
                }
                item {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3), 
                        contentPadding = PaddingValues(horizontal = 16.dp), 
                        horizontalArrangement = Arrangement.spacedBy(10.dp), 
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.heightIn(max = 2000.dp)
                    ) { 
                        items(res, key = { it.series_id }) { item -> 
                            NetflixMediaCard(item) { navigateToDetails(rootNavController, item) }
                        } 
                    }
                }
            }
            item { Spacer(Modifier.height(100.dp)) }
        }
    }
}

@Composable
fun MyListScreen(rootNavController: NavController, viewModel: MainViewModel) {
    val context = LocalContext.current; val savedIds = PrefManager.getMyList(context); val list = remember { viewModel.allSeries.filter { savedIds.contains(it.series_id) } }
    Column(Modifier.fillMaxSize().background(NetflixBlack).statusBarsPadding()) { Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) { IconButton(onClick = { rootNavController.popBackStack() }) { Icon(Icons.Default.ArrowBack, null, tint = Color.White) }; Text("Ma liste", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold) }; LazyVerticalGrid(columns = GridCells.Fixed(3), contentPadding = PaddingValues(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { items(list, key = { it.series_id }) { item -> NetflixMediaCard(item) { navigateToDetails(rootNavController, item) } } } }
}

@Composable
fun SeeAllScreen(navController: NavController, catId: String, catName: String, rootHostNavController: NavController, viewModel: MainViewModel) {
    val decoded = URLDecoder.decode(catName, "UTF-8"); val fullList = remember(catId) { viewModel.allSeries.filter { it.category_id == catId } }; var q by remember { mutableStateOf("") }; var sort by remember { mutableStateOf("A-Z") }; val list by remember { derivedStateOf { val l = if (q.isEmpty()) fullList else fullList.filter { it.name.contains(q, true) }; if (sort == "A-Z") l.sortedBy { it.name } else l.sortedByDescending { it.series_id } } }
    Scaffold(topBar = { Column(Modifier.background(NetflixBlack).statusBarsPadding()) { TopAppBar(title = { Text(decoded, fontWeight = FontWeight.Bold) }, navigationIcon = { IconButton(onClick = { navController.popBackStack() }) { Icon(Icons.Default.ArrowBack, null) } }, colors = TopAppBarDefaults.topAppBarColors(containerColor = NetflixBlack, titleContentColor = Color.White, navigationIconContentColor = Color.White)); TextField(value = q, onValueChange = { q = it }, placeholder = { Text("Rechercher dans $decoded...", color = Color.Gray) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), colors = TextFieldDefaults.colors(focusedContainerColor = Color(0xFF222222), unfocusedContainerColor = Color(0xFF222222), focusedTextColor = Color.White, unfocusedTextColor = Color.White), shape = RoundedCornerShape(8.dp), leadingIcon = { Icon(Icons.Default.Search, null, tint = Color.Gray) }); Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) { FilterChip(selected = sort == "A-Z", onClick = { sort = "A-Z" }, label = { Text("A-Z") }); FilterChip(selected = sort == "Nouveautés", onClick = { sort = "Nouveautés" }, label = { Text("Nouveautés") }) } } }, containerColor = NetflixBlack) { innerPadding -> LazyVerticalGrid(columns = GridCells.Fixed(3), contentPadding = PaddingValues(16.dp), modifier = Modifier.padding(innerPadding), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { items(list, key = { it.series_id }) { item -> NetflixMediaCard(item) { navigateToDetails(rootHostNavController, item) } } } }
}

fun navigateToDetails(navController: NavController, item: SeriesItem) { val encoded = URLEncoder.encode(Gson().toJson(item), "UTF-8"); navController.navigate("details?seriesJson=$encoded") }
