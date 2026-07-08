import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.BundledVideoEngine
import app.DesktopWindowController
import app.LocalDesktopWindowController
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.CurrentScreen
import cafe.adriel.voyager.navigator.Navigator
import extensions.JvmExtensionManager
import screens.BrowseScreen
import screens.HistoryScreen
import screens.HomeScreen
import screens.LibraryScreen
import screens.OnboardingScreen
import screens.SettingsScreen
import screens.UpdateStatusScreen
import services.DesktopLibraryUpdater
import java.awt.Taskbar
import javax.imageio.ImageIO

fun main() {
    BundledVideoEngine.configure()

    // Bootstrap DI and Database
    setupDesktopInjekt()
    DesktopLibraryUpdater.start()
    setDesktopAppIcon()

    application {
        val windowState = rememberWindowState(width = 1280.dp, height = 720.dp)
        var isWindowFullscreen by remember { mutableStateOf(false) }
        LaunchedEffect(isWindowFullscreen) {
            windowState.placement = if (isWindowFullscreen) WindowPlacement.Fullscreen else WindowPlacement.Floating
        }
        val desktopWindowController = remember {
            DesktopWindowController(
                isFullscreen = { isWindowFullscreen },
                setFullscreen = { value -> isWindowFullscreen = value },
            )
        }
        val appIcon = painterResource("kitsux-app-icon.png")
        Window(
            onCloseRequest = ::exitApplication,
            title = "Kitsu X Desktop",
            state = windowState,
            icon = appIcon,
        ) {
            CompositionLocalProvider(LocalDesktopWindowController provides desktopWindowController) {
                MaterialTheme(
                    colorScheme = darkColorScheme(
                        background = Color(0xFF000000),
                        surface = Color(0xFF111111),
                        primary = Color(0xFFE50914),
                        onPrimary = Color.White
                    )
                ) {
                    val initialScreen = remember {
                        val prefs = JvmExtensionManager.loadPrefs()
                        if (!prefs.onboardingComplete) {
                            OnboardingScreen(onComplete = {})
                        } else when (prefs.defaultStartScreen) {
                            "anime" -> LibraryScreen()
                            "explore" -> BrowseScreen()
                            else -> HomeScreen()
                        }
                    }
                    Navigator(initialScreen) { navigator ->
                        val currentScreen = navigator.lastItem
                        Row(modifier = Modifier.fillMaxSize()) {
                            if (!isWindowFullscreen && currentScreen !is OnboardingScreen) {
                                Sidebar(
                                    currentScreen = currentScreen,
                                    onNavigate = { screen ->
                                        navigator.replace(screen)
                                    }
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .weight(1f)
                                    .background(Color(0xFF000000))
                            ) {
                                if (currentScreen is OnboardingScreen) {
                                    OnboardingScreen(onComplete = { navigator.replace(HomeScreen()) }).Content()
                                } else {
                                    CurrentScreen()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun setDesktopAppIcon() {
    runCatching {
        if (!Taskbar.isTaskbarSupported()) return
        val taskbar = Taskbar.getTaskbar()
        if (!taskbar.isSupported(Taskbar.Feature.ICON_IMAGE)) return
        val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("kitsux-app-icon.png") ?: return
        stream.use {
            taskbar.iconImage = ImageIO.read(it)
        }
    }
}

@Composable
fun Sidebar(currentScreen: Screen, onNavigate: (Screen) -> Unit) {
    val items = listOf(
        SidebarItem("Home", Icons.Default.Home, HomeScreen()),
        SidebarItem("Biblioteca", Icons.Default.VideoLibrary, LibraryScreen()),
        SidebarItem("Actualiz.", Icons.Default.Refresh, UpdateStatusScreen()),
        SidebarItem("Explorar", Icons.Default.Explore, BrowseScreen()),
        SidebarItem("Más", Icons.Default.MoreHoriz, SettingsScreen())
    )

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(92.dp)
            .background(Color(0xFF17000B))
            .padding(horizontal = 8.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        items.forEachIndexed { index, item ->
            val isSelected = currentScreen::class == item.screen::class
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onNavigate(item.screen) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .width(56.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isSelected) Color(0xFFC2185B) else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = item.title,
                        tint = if (isSelected) Color(0xFFFF8AB7) else Color(0xFFE7D6DC),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = item.title,
                    color = if (isSelected) Color.White else Color(0xFFE7D6DC),
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (index < items.lastIndex) Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

data class SidebarItem(
    val title: String,
    val icon: ImageVector,
    val screen: Screen
)
