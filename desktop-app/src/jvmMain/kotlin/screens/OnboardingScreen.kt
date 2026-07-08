package screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import extensions.ContentMode
import extensions.JvmExtensionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val OnboardingRed = Color(0xFFE50914)
private val OnboardingSurface = Color(0xFF111111)
private val OnboardingMuted = Color(0xFF9A9A9A)

class OnboardingScreen(
    private val onComplete: () -> Unit,
) : Screen {

    @Composable
    override fun Content() {
        val scope = rememberCoroutineScope()
        val savedPrefs = remember { JvmExtensionManager.loadPrefs() }
        var step by remember { mutableIntStateOf(0) }
        var contentMode by remember { mutableStateOf(savedPrefs.contentMode) }
        var showRecommendations by remember { mutableStateOf(savedPrefs.showRecommendations) }
        var showHeroBanner by remember { mutableStateOf(savedPrefs.showHeroBanner) }
        var repoUrl by remember { mutableStateOf("") }
        var repoMessage by remember { mutableStateOf<String?>(null) }
        var repoError by remember { mutableStateOf<String?>(null) }
        var repoAdded by remember { mutableStateOf(false) }
        var isAddingRepo by remember { mutableStateOf(false) }

        fun finish() {
            JvmExtensionManager.savePrefs(
                savedPrefs.copy(
                    onboardingComplete = true,
                    contentMode = contentMode,
                    showHeroBanner = showHeroBanner,
                    showRecommendations = showRecommendations,
                ),
            )
            onComplete()
        }

        fun addRepoThen(onDone: () -> Unit) {
            val cleanUrl = repoUrl.trim()
            if (cleanUrl.isBlank()) {
                onDone()
                return
            }
            if (!JvmExtensionManager.isValidRepoUrl(cleanUrl)) {
                repoError = "Ingresa una URL http(s) valida de repositorio."
                repoMessage = null
                return
            }
            isAddingRepo = true
            repoError = null
            repoMessage = null
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching { JvmExtensionManager.addRepo(cleanUrl) }
                }
                isAddingRepo = false
                result
                    .onSuccess {
                        repoAdded = true
                        repoMessage = "Repositorio agregado como ${it.type.name.lowercase().replaceFirstChar(Char::titlecase)}."
                        onDone()
                    }
                    .onFailure {
                        repoError = it.message ?: "No se pudo agregar el repositorio."
                    }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF160008), Color.Black, Color.Black),
                    ),
                ),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 56.dp, vertical = 34.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { if (step > 0) step-- },
                        enabled = step > 0,
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(Icons.Default.ArrowBack, null, tint = if (step > 0) Color.White else Color.Transparent)
                    }
                    Spacer(Modifier.weight(1f))
                    StepDots(step = step, count = 4)
                }

                Spacer(Modifier.height(28.dp))

                Column(
                    modifier = Modifier.widthIn(max = 760.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    Text(
                        text = when (step) {
                            0 -> "Bienvenido a Kitsu X"
                            1 -> "Elige que vas a ver"
                            2 -> "Ajusta tu Home"
                            else -> "Repositorios de extensiones"
                        },
                        color = Color.White,
                        fontSize = 32.sp,
                        lineHeight = 36.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = when (step) {
                            0 -> "Vamos a dejar la version de escritorio lista con las mismas preferencias base de Android."
                            1 -> "Esto controla que secciones y fuentes aparecen por defecto en Home, Biblioteca y Explorar."
                            2 -> "Puedes mostrar u ocultar el banner hero y las filas de recomendaciones desde el primer arranque."
                            else -> "Si ya tienes un repo, pegalo aqui. Tambien puedes saltarlo y agregarlo despues desde Explorar."
                        },
                        color = OnboardingMuted,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.widthIn(max = 620.dp),
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(310.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(OnboardingSurface)
                            .border(1.dp, Color(0xFF2A2A2A), RoundedCornerShape(8.dp))
                            .padding(22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        when (step) {
                            0 -> WelcomePreview()
                            1 -> ContentModeStep(
                                selected = contentMode,
                                onSelected = { contentMode = it },
                            )
                            2 -> HomeOptionsStep(
                                showHeroBanner = showHeroBanner,
                                showRecommendations = showRecommendations,
                                onHeroChange = { showHeroBanner = it },
                                onRecommendationsChange = { showRecommendations = it },
                            )
                            else -> RepoStep(
                                contentMode = contentMode,
                                repoUrl = repoUrl,
                                isAdding = isAddingRepo,
                                message = repoMessage,
                                error = repoError,
                                onUrlChange = {
                                    repoUrl = it
                                    repoAdded = false
                                    repoMessage = null
                                    repoError = null
                                },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (step == 3) {
                            TextButton(
                                onClick = { finish() },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text("Saltar", color = OnboardingMuted, maxLines = 1)
                            }
                            Spacer(Modifier.width(10.dp))
                        }
                        Button(
                            onClick = {
                                when {
                                    step < 3 -> step++
                                    repoUrl.isNotBlank() && !repoAdded -> addRepoThen { finish() }
                                    else -> finish()
                                }
                            },
                            enabled = !isAddingRepo,
                            colors = ButtonDefaults.buttonColors(containerColor = OnboardingRed),
                            shape = RoundedCornerShape(18.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier.height(38.dp).widthIn(min = 132.dp, max = 220.dp),
                        ) {
                            if (isAddingRepo) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                            } else {
                                Text(
                                    text = when {
                                        step < 3 -> "Siguiente"
                                        repoUrl.isNotBlank() && !repoAdded -> "Agregar y empezar"
                                        else -> "Comenzar"
                                    },
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomePreview() {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(36.dp))
                .background(OnboardingRed),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(42.dp))
        }
        Text("Anime, manga, extensiones y progreso en un solo escritorio.", color = Color.White, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ContentModeStep(selected: ContentMode, onSelected: (ContentMode) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        ModeCard("Anime y Manga", "Ver todo", selected == ContentMode.BOTH) { onSelected(ContentMode.BOTH) }
        ModeCard("Solo Anime", "Oculta manga", selected == ContentMode.ANIME) { onSelected(ContentMode.ANIME) }
        ModeCard("Solo Manga", "Oculta anime", selected == ContentMode.MANGA) { onSelected(ContentMode.MANGA) }
    }
}

@Composable
private fun ModeCard(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .width(170.dp)
            .height(126.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Color(0xFF2A0710) else Color(0xFF1A1A1A))
            .border(1.dp, if (selected) OnboardingRed else Color(0xFF303030), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (selected) Icon(Icons.Default.Check, null, tint = OnboardingRed, modifier = Modifier.size(22.dp))
        Text(title, color = Color.White, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = OnboardingMuted, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HomeOptionsStep(
    showHeroBanner: Boolean,
    showRecommendations: Boolean,
    onHeroChange: (Boolean) -> Unit,
    onRecommendationsChange: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.widthIn(max = 560.dp)) {
        ToggleRow("Banner hero", "Muestra una portada destacada en Home.", showHeroBanner, onHeroChange)
        ToggleRow("Recomendaciones", "Muestra filas sugeridas y novedades de tu biblioteca.", showRecommendations, onRecommendationsChange)
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(76.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1A1A1A))
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = OnboardingMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = OnboardingRed, checkedThumbColor = Color.White),
        )
    }
}

@Composable
private fun RepoStep(
    contentMode: ContentMode,
    repoUrl: String,
    isAdding: Boolean,
    message: String?,
    error: String?,
    onUrlChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.widthIn(max = 590.dp)) {
        Text(
            text = if (contentMode == ContentMode.BOTH) {
                "Kitsu X detectara automaticamente si el repo es de anime o manga."
            } else {
                "El repo se clasificara automaticamente; tu modo de contenido solo filtra lo que ves."
            },
            color = OnboardingMuted,
            fontSize = 12.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        OutlinedTextField(
            value = repoUrl,
            onValueChange = onUrlChange,
            enabled = !isAdding,
            singleLine = true,
            isError = error != null,
            label = { Text("URL del repo") },
            placeholder = { Text("https://.../index.min.json") },
            modifier = Modifier.fillMaxWidth(),
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        message?.let { Text(it, color = Color(0xFF77DD77), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable
private fun StepDots(step: Int, count: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(count) { index ->
            Box(
                modifier = Modifier
                    .width(if (index == step) 22.dp else 8.dp)
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (index == step) OnboardingRed else Color(0xFF3A3035)),
            )
        }
    }
}
