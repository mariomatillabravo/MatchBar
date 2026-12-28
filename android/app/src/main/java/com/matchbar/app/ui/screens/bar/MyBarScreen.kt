package com.matchbar.app.ui.screens.bar

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.matchbar.app.data.api.MatchBarApi
import com.matchbar.app.data.model.Bar
import com.matchbar.app.data.model.BarUpsertRequest
import com.matchbar.app.ui.common.Appear
import com.matchbar.app.ui.common.GradientButton
import com.matchbar.app.util.absoluteUrl
import com.matchbar.app.util.userMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

data class MyBarUiState(
    val bar: Bar? = null,
    val loading: Boolean = false,
    val saving: Boolean = false,
    val uploadingLicense: Boolean = false,
    val uploadingPhoto: Boolean = false,
    val uploadingMenu: Boolean = false,
    val licenseFilename: String? = null,
    val error: String? = null,
    val info: String? = null
)

/** Cada cuánto se pregunta si la dirección ya está en el mapa, y cuántas veces antes de dejarlo. */
private const val LOCATION_CHECK_MS = 3_000L
private const val LOCATION_CHECKS = 10

class MyBarViewModel(private val api: MatchBarApi) : ViewModel() {
    private val _state = MutableStateFlow(MyBarUiState())
    val state: StateFlow<MyBarUiState> = _state.asStateFlow()
    private var locationWatch: Job? = null

    init {
        load()
    }

    fun load() = viewModelScope.launch {
        _state.update { it.copy(loading = true, error = null) }
        runCatching { api.myBar() }
            .onSuccess { bar ->
                _state.update { it.copy(loading = false, bar = bar, licenseFilename = bar.licenseDocFilename) }
                watchLocation()
            }
            .onFailure { e ->
                if (e is retrofit2.HttpException && e.code() == 404) {
                    _state.update { it.copy(loading = false, bar = null) }
                } else {
                    _state.update { it.copy(loading = false, error = e.userMessage()) }
                }
            }
    }

    fun save(req: BarUpsertRequest) = viewModelScope.launch {
        _state.update { it.copy(saving = true, error = null, info = null) }
        runCatching { api.upsertMyBar(req) }
            .onSuccess {
                _state.update { st ->
                    st.copy(
                        saving = false,
                        bar = it,
                        info = "Cambios guardados. Estado: ${it.status}"
                    )
                }
                watchLocation()
            }
            .onFailure { e -> _state.update { it.copy(saving = false, error = e.userMessage()) } }
    }

    /**
     * El servidor busca la dirección después de guardar: durante medio minuto se le
     * pregunta por el resultado, para que el dueño vea enseguida si debe corregirla.
     */
    private fun watchLocation() {
        locationWatch?.cancel()
        locationWatch = viewModelScope.launch {
            repeat(LOCATION_CHECKS) {
                if (_state.value.bar?.locationStatus != "PENDING") return@launch
                delay(LOCATION_CHECK_MS)
                runCatching { api.myBar() }.onSuccess { fresh ->
                    // Solo la ubicación: el resto ha podido cambiar en la app mientras tanto.
                    _state.update {
                        it.copy(
                            bar = it.bar?.copy(
                                latitude = fresh.latitude,
                                longitude = fresh.longitude,
                                locationStatus = fresh.locationStatus
                            )
                        )
                    }
                }
            }
        }
    }

    fun uploadLicense(context: Context, uri: Uri) = viewModelScope.launch {
        _state.update { it.copy(uploadingLicense = true, error = null, info = null) }
        runCatching {
            api.uploadLicense(partFromUri(context, uri, fallbackName = "licencia.pdf"))
        }.onSuccess { res ->
            _state.update {
                it.copy(
                    uploadingLicense = false,
                    licenseFilename = res.filename,
                    info = "Licencia subida correctamente"
                )
            }
        }.onFailure { e ->
            _state.update { it.copy(uploadingLicense = false, error = e.userMessage()) }
        }
    }

    fun uploadPhoto(context: Context, uri: Uri) = viewModelScope.launch {
        _state.update { it.copy(uploadingPhoto = true, error = null, info = null) }
        runCatching { api.uploadBarPhoto(partFromUri(context, uri, fallbackName = "foto.jpg")) }
            .onSuccess { bar ->
                _state.update {
                    it.copy(
                        uploadingPhoto = false,
                        bar = bar,
                        info = "Foto añadida"
                    )
                }
            }
            .onFailure { e -> _state.update { it.copy(uploadingPhoto = false, error = e.userMessage()) } }
    }

    fun removePhoto(fileId: String) = viewModelScope.launch {
        runCatching { api.deleteBarPhoto(fileId) }
            .onSuccess { bar -> _state.update { it.copy(bar = bar) } }
            .onFailure { e -> _state.update { it.copy(error = e.userMessage()) } }
    }

    fun uploadMenu(context: Context, uri: Uri) = viewModelScope.launch {
        _state.update { it.copy(uploadingMenu = true, error = null, info = null) }
        runCatching { api.uploadBarMenu(partFromUri(context, uri, fallbackName = "carta.jpg")) }
            .onSuccess { bar ->
                _state.update {
                    it.copy(
                        uploadingMenu = false,
                        bar = bar,
                        info = "Foto añadida a la carta"
                    )
                }
            }
            .onFailure { e -> _state.update { it.copy(uploadingMenu = false, error = e.userMessage()) } }
    }

    fun removeMenu(fileId: String) = viewModelScope.launch {
        runCatching { api.deleteBarMenu(fileId) }
            .onSuccess { bar -> _state.update { it.copy(bar = bar) } }
            .onFailure { e -> _state.update { it.copy(error = e.userMessage()) } }
    }

    private fun partFromUri(context: Context, uri: Uri, fallbackName: String): MultipartBody.Part {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        val filename = queryDisplayName(context, uri) ?: fallbackName
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("No se pudo leer el fichero")
        val body = bytes.toRequestBody(mime.toMediaTypeOrNull())
        return MultipartBody.Part.createFormData("file", filename, body)
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? =
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
        }

    fun clearMessages() = _state.update { it.copy(info = null, error = null) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyBarScreen(vmFactory: androidx.lifecycle.ViewModelProvider.Factory, onOpenSettings: () -> Unit) {
    val vm: MyBarViewModel = viewModel(factory = vmFactory)
    val state by vm.state.collectAsState()
    val snackbarHost = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(state.info, state.error) {
        state.info?.let {
            snackbarHost.showSnackbar(it)
            vm.clearMessages()
        }
        state.error?.let {
            snackbarHost.showSnackbar(it)
            vm.clearMessages()
        }
    }

    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var ownerPhone by remember { mutableStateOf("") }

    // Solo cuando cambian los datos guardados: si no, al situarse el bar o al
    // subir una foto se perdería lo que el dueño esté escribiendo.
    LaunchedEffect(state.bar?.name, state.bar?.description, state.bar?.address, state.bar?.ownerPhone) {
        state.bar?.let {
            name = it.name
            description = it.description.orEmpty()
            address = it.address
            ownerPhone = it.ownerPhone.orEmpty()
        }
    }

    val pickPdf = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let { vm.uploadLicense(context, it) }
    }
    val pickPhoto = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { vm.uploadPhoto(context, it) } }
    val pickMenu = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> uri?.let { vm.uploadMenu(context, it) } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        topBar = {
            TopAppBar(
                title = { Text("Mi bar") },
                actions = {
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, "Ajustes")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(16.dp).fillMaxSize()
                .verticalScroll(rememberScrollState())
        ) {
            Appear {
                state.bar?.let { StatusPill(it.status) }
                    ?: Text(
                        "Aún no has creado tu ficha de bar. Rellena los datos para aparecer en el mapa.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
            }

            Spacer(Modifier.height(16.dp))

            Appear(indexForStagger = 1) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "DATOS DEL BAR",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            name,
                            { name = it },
                            label = { Text("Nombre del bar") },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            description,
                            { description = it },
                            label = { Text("Descripción") },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3,
                            maxLines = 6
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            address,
                            { address = it },
                            label = { Text("Dirección") },
                            placeholder = { Text("Ej: Calle Bravo Murillo 34, Madrid") },
                            supportingText = { Text(addressHint(state.bar, address)) },
                            isError = isAddressNotFound(state.bar, address),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            ownerPhone,
                            { ownerPhone = it },
                            label = { Text("Teléfono de contacto") },
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                keyboardType = KeyboardType.Phone
                            )
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ----- Fotos del establecimiento -----
            Appear(indexForStagger = 2) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "FOTOS DEL ESTABLECIMIENTO",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(10.dp))
                        val photos = state.bar?.photoUrls ?: emptyList()
                        if (photos.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(photos) { url ->
                                    Box {
                                        AsyncImage(
                                            model = absoluteUrl(url),
                                            contentDescription = "Foto del bar",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 120.dp, height = 90.dp)
                                                .clip(MaterialTheme.shapes.medium)
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.55f))
                                                .clickable {
                                                    vm.removePhoto(url.substringAfterLast('/'))
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Filled.Close,
                                                "Quitar foto",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        OutlinedButton(
                            onClick = { pickPhoto.launch("image/*") },
                            enabled = state.bar != null && !state.uploadingPhoto,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (state.uploadingPhoto) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.AddAPhoto, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Añadir foto")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ----- Carta / menú -----
            Appear(indexForStagger = 3) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "CARTA DEL BAR",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(10.dp))
                        val menus = state.bar?.menuUrls ?: emptyList()
                        if (menus.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(menus) { url ->
                                    Box {
                                        AsyncImage(
                                            model = absoluteUrl(url),
                                            contentDescription = "Foto de la carta",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 120.dp, height = 90.dp)
                                                .clip(MaterialTheme.shapes.medium)
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.55f))
                                                .clickable {
                                                    vm.removeMenu(url.substringAfterLast('/'))
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Filled.Close,
                                                "Quitar foto de la carta",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        OutlinedButton(
                            onClick = { pickMenu.launch("image/*") },
                            enabled = state.bar != null && !state.uploadingMenu,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (state.uploadingMenu) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.AutoMirrored.Filled.MenuBook, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Añadir foto a la carta")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // ----- Licencia -----
            Appear(indexForStagger = 4) {
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "LICENCIA DE ACTIVIDAD (PDF)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.height(8.dp))
                        state.licenseFilename?.let {
                            Text(
                                "Adjuntada: $it",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.height(8.dp))
                        }
                        OutlinedButton(
                            onClick = { pickPdf.launch("application/pdf") },
                            enabled = state.bar != null && !state.uploadingLicense,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (state.uploadingLicense) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text(if (state.licenseFilename != null) "Reemplazar PDF" else "Adjuntar PDF")
                            }
                        }
                        if (state.bar == null) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Guarda primero la ficha del bar para poder subir la licencia.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            GradientButton(
                text = if (state.bar == null) "Crear ficha" else "Guardar cambios",
                onClick = {
                    vm.save(
                        BarUpsertRequest(
                            name = name.trim(),
                            description = description.ifBlank { null },
                            address = address.trim(),
                            ownerPhone = ownerPhone.ifBlank { null }
                        )
                    )
                },
                enabled = !state.saving && name.isNotBlank() && address.isNotBlank(),
                loading = state.saving
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** True si la dirección escrita es la guardada y no se encuentra en el mapa. */
internal fun isAddressNotFound(bar: Bar?, typed: String): Boolean =
    bar?.locationStatus == "NOT_FOUND" && typed.trim() == bar.address

/** Qué pasa con la dirección guardada o, mientras se escribe otra, cómo escribirla. */
internal fun addressHint(bar: Bar?, typed: String): String = when {
    bar == null || typed.trim() != bar.address ->
        "Indica calle, número y ciudad. Ubicaremos tu bar automáticamente."

    bar.locationStatus == "PENDING" -> "Estamos buscando esta dirección en el mapa…"

    bar.locationStatus == "NOT_FOUND" ->
        "No encontramos esta dirección. Revisa la calle, el número y la ciudad."

    else -> "Tu bar está situado en el mapa."
}

@Composable
private fun StatusPill(status: String) {
    val (container, content, label) = when (status) {
        "APPROVED" -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            "Aprobado"
        )

        "REJECTED" -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            "Rechazado"
        )

        else -> Triple(
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
            "Pendiente de revisión"
        )
    }
    Box(
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .background(container)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            "Estado: $label",
            color = content,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
        )
    }
}
