package screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import services.DesktopTrackingManager
import services.TrackingAuthMode
import services.TrackingService
import java.awt.Desktop
import java.io.File
import java.net.URI

private val TrackRed = Color(0xFFE50914)
private val TrackPink = Color(0xFFFF2D7A)
private val TrackSurface = Color(0xFF101010)
private val TrackTextMuted = Color(0xFFB8AAB0)

class TrackingScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val accounts by DesktopTrackingManager.accounts.collectAsState()
        var selectedService by remember { mutableStateOf<TrackingService?>(null) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .padding(start = 22.dp, top = 26.dp, end = 24.dp, bottom = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().height(46.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = { navigator.pop() },
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, null, tint = Color.White, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    "Seguimiento",
                    color = Color.White,
                    fontSize = 25.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(20.dp))

            Text(
                "Conecta servicios externos para guardar cuentas y preparar sincronización por obra.",
                color = TrackTextMuted,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(18.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(DesktopTrackingManager.services, key = { it.id }) { service ->
                    val account = accounts.firstOrNull { it.serviceId == service.id }
                    TrackingServiceRow(
                        service = service,
                        connectedUsername = account?.username,
                        onConnect = { selectedService = service },
                        onDisconnect = { DesktopTrackingManager.disconnect(service.id) },
                    )
                }
            }
        }

        selectedService?.let { service ->
            ConnectTrackingDialog(
                service = service,
                onDismiss = { selectedService = null },
            )
        }
    }
}

@Composable
private fun TrackingServiceRow(
    service: TrackingService,
    connectedUsername: String?,
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(86.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(TrackSurface)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(21.dp)).background(Color(0xFF231117)),
            contentAlignment = Alignment.Center,
        ) {
            TrackerLogo(service.id, service.name)
            if (connectedUsername != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(17.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(TrackSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        null,
                        tint = TrackPink,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                service.name,
                color = Color.White,
                fontSize = 17.sp,
                lineHeight = 19.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                connectedUsername?.let { "Conectado como $it" } ?: "${service.media} · ${authLabel(service.authMode)}",
                color = TrackTextMuted,
                fontSize = 12.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(14.dp))
        TrackButton(
            text = if (connectedUsername == null) "Conectar" else "Salir",
            selected = connectedUsername == null,
            onClick = if (connectedUsername == null) onConnect else onDisconnect,
        )
    }
}

@Composable
private fun TrackerLogo(serviceId: Long, serviceName: String) {
    val logoFile = remember(serviceId) { trackerLogoFile(serviceId) }
    if (logoFile != null) {
        AsyncImage(
            model = logoFile,
            contentScale = ContentScale.Fit,
            contentDescription = serviceName,
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
    } else {
        Text(
            serviceName.take(1),
            color = Color.White,
            fontSize = 15.sp,
            lineHeight = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ConnectTrackingDialog(
    service: TrackingService,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var username by remember(service.id) { mutableStateOf("") }
    var password by remember(service.id) { mutableStateOf("") }
    var token by remember(service.id) { mutableStateOf("") }
    var busy by remember(service.id) { mutableStateOf(false) }
    var error by remember(service.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Color(0xFF111111),
        title = {
            Text(
                "Conectar ${service.name}",
                color = Color.White,
                fontSize = 18.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (service.authMode == TrackingAuthMode.UsernamePassword) {
                        "Se validará la cuenta contra el servicio y se guardará la sesión localmente."
                    } else {
                        "Pega un access token válido. La app lo validará con el perfil del servicio antes de guardarlo."
                    },
                    color = TrackTextMuted,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )

                if (service.authMode == TrackingAuthMode.UsernamePassword) {
                    TrackingField("Usuario", username, onValueChange = { username = it })
                    TrackingField("Contraseña", password, password = true, onValueChange = { password = it })
                } else {
                    TrackingField("Access token", token, password = true, onValueChange = { token = it })
                    Row(
                        modifier = Modifier
                            .height(34.dp)
                            .widthIn(min = 126.dp, max = 190.dp)
                            .clip(RoundedCornerShape(17.dp))
                            .background(Color(0xFF202020))
                            .clickable { openUrl(service.authUrl) }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = TrackPink, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(7.dp))
                        Text(
                            "Abrir autorización",
                            color = Color.White,
                            fontSize = 12.sp,
                            lineHeight = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                error?.let {
                    Text(
                        it,
                        color = Color(0xFFFF6B6B),
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        },
        confirmButton = {
            TrackDialogButton(
                text = if (busy) "Validando" else "Conectar",
                enabled = !busy,
                selected = true,
                onClick = {
                    busy = true
                    error = null
                    scope.launch {
                        val result = if (service.authMode == TrackingAuthMode.UsernamePassword) {
                            DesktopTrackingManager.connectWithCredentials(service.id, username, password)
                        } else {
                            DesktopTrackingManager.connectWithToken(service.id, token)
                        }
                        busy = false
                        result.onSuccess { onDismiss() }
                            .onFailure { error = it.message ?: "No se pudo conectar" }
                    }
                },
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !busy,
                modifier = Modifier.height(38.dp).widthIn(min = 88.dp),
                contentPadding = PaddingValues(horizontal = 14.dp),
            ) {
                Text(
                    "Cancelar",
                    color = TrackTextMuted,
                    fontSize = 13.sp,
                    lineHeight = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}

@Composable
private fun TrackingField(
    label: String,
    value: String,
    password: Boolean = false,
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = {
            Text(
                label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = TrackPink,
            unfocusedBorderColor = Color(0xFF363036),
            focusedLabelColor = TrackPink,
            unfocusedLabelColor = TrackTextMuted,
            cursorColor = TrackPink,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun TrackButton(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .widthIn(min = 94.dp, max = 112.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(if (selected) TrackRed else Color(0xFF262026))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = Color.White,
            fontSize = 12.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TrackDialogButton(
    text: String,
    enabled: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.buttonColors(containerColor = if (selected) TrackRed else Color(0xFF262026)),
        shape = RoundedCornerShape(19.dp),
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.height(38.dp).widthIn(min = 104.dp, max = 132.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Default.Sync, null, tint = Color.White, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(7.dp))
            Text(
                text,
                color = Color.White,
                fontSize = 13.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private fun authLabel(mode: TrackingAuthMode): String {
    return if (mode == TrackingAuthMode.UsernamePassword) "Usuario y contraseña" else "Access token"
}

private fun trackerLogoFile(serviceId: Long): File? {
    val fileName = when (serviceId) {
        1L -> "ic_tracker_mal.webp"
        2L -> "ic_tracker_anilist.webp"
        3L -> "ic_tracker_kitsu.webp"
        4L -> "ic_tracker_shikimori.webp"
        5L -> "ic_tracker_bangumi.webp"
        7L -> "ic_manga_updates.webp"
        101L -> "ic_tracker_simkl.webp"
        else -> return null
    }
    val userDir = File(System.getProperty("user.dir"))
    val candidates = sequenceOf(
        File(userDir, "app/src/main/res/drawable-nodpi/$fileName"),
        File(userDir.parentFile ?: userDir, "app/src/main/res/drawable-nodpi/$fileName"),
        File("app/src/main/res/drawable-nodpi/$fileName"),
    )
    return candidates.firstOrNull { it.exists() }?.absoluteFile
}

private fun openUrl(url: String) {
    runCatching {
        if (Desktop.isDesktopSupported()) {
            Desktop.getDesktop().browse(URI(url))
        }
    }
}
