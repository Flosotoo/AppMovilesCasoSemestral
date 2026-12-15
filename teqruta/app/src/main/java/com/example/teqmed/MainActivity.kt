package com.example.teqmed

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material3.CircularProgressIndicator
import androidx.activity.compose.BackHandler
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.example.teqmed.data.local.DatosIniciales
import com.example.teqmed.data.local.DestinoEntity
import com.example.teqmed.data.local.SessionManager
import com.example.teqmed.data.local.TeqRutaDatabase
import com.example.teqmed.data.local.TrasladoEntity
import com.example.teqmed.data.local.UsuarioSesion
import com.example.teqmed.data.remote.ClienteTarifaServidor
import com.example.teqmed.data.remote.RetrofitClient
import com.example.teqmed.data.repository.MaestroRepository
import com.example.teqmed.data.repository.TarifaCombustibleRepository
import com.example.teqmed.data.repository.TrasladoRepository
import com.example.teqmed.data.repository.UsuarioRepository
import com.example.teqmed.domain.model.CodigoRol
import com.example.teqmed.domain.model.PropiedadVehiculo
import com.example.teqmed.domain.model.SentidoTraslado
import com.example.teqmed.ui.admin.AdminHomeScreen
import com.example.teqmed.ui.admin.DestinosAdminViewModel
import com.example.teqmed.ui.admin.UsuariosAdminViewModel
import com.example.teqmed.ui.admin.VehiculosAdminViewModel
import com.example.teqmed.ui.auth.AuthViewModel
import com.example.teqmed.ui.auth.ConsentimientoGpsDialog
import com.example.teqmed.ui.auth.LoginScreen
import com.example.teqmed.ui.gerencia.GerenciaHomeScreen
import com.example.teqmed.ui.supervisor.JefeHomeScreen
import com.example.teqmed.ui.supervisor.JefeHomeViewModel
import com.example.teqmed.ui.theme.TEQMEDTheme
import com.example.teqmed.ui.trip.CierreTrasladoScreen
import com.example.teqmed.ui.trip.CierreTrasladoViewModel
import com.example.teqmed.ui.trip.InicioTrasladoScreen
import com.example.teqmed.ui.trip.InicioTrasladoViewModel
import com.example.teqmed.ui.trip.TecnicoHomeScreen

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val db = TeqRutaDatabase.getDatabase(applicationContext)
        val sessionManager = SessionManager(applicationContext)
        val tarifaRepo = TarifaCombustibleRepository(ClienteTarifaServidor(RetrofitClient.maestrosApi), db.parametroSistemaDao())
        val usuarioRepo = UsuarioRepository(db.usuarioDao(), RetrofitClient.usuariosApi)
        val maestroRepo = MaestroRepository(db.destinoDao(), db.vehiculoDao(), db.parametroSistemaDao(), RetrofitClient.maestrosApi)
        val trasladoRepo = TrasladoRepository(db.trasladoDao(), db.peajeDao(), RetrofitClient.trasladosApi)
        val networkMonitor = com.example.teqmed.util.LiveNetworkMonitor(applicationContext)

        setContent {
            TEQMEDTheme {
                var appInicializada by remember { mutableStateOf(false) }

                LaunchedEffect(Unit) {
                    DatosIniciales.sembrar(db)
                    appInicializada = true
                    // Sincronizacion remota inicial ordenada (no compite con DatosIniciales.sembrar ni
                    // entre subidas y bajadas): primero se suben cambios pendientes, luego se descarga
                    // el estado remoto y finalmente queda activo el SincronizadorTraslados.
                    launch(Dispatchers.IO) {
                        runCatching { usuarioRepo.enviarPendientes() }
                        runCatching { maestroRepo.enviarPendientes() }
                        runCatching { usuarioRepo.sincronizarDesdeRemoto() }
                        // La sesion guardada no vuelve a pasar por el login: si el administrador
                        // desactivo la cuenta (dato recien bajado del servidor), se cierra aqui.
                        sessionManager.sesionActiva.value?.let { sesion ->
                            val cuenta = runCatching { db.usuarioDao().obtenerPorId(sesion.id) }.getOrNull()
                            if (cuenta != null && !cuenta.activo) sessionManager.cerrarSesion()
                        }
                        runCatching { maestroRepo.sincronizarDesdeRemoto() }
                        // Despues de usuarios y maestros, porque los traslados dependen de ellos (FK)
                        runCatching { trasladoRepo.sincronizarDesdeRemoto() }
                        // Ya sembrada y sincronizada la BD local, el sincronizador observa la red
                        com.example.teqmed.data.sync.SincronizadorTraslados(
                            trasladoDao = db.trasladoDao(),
                            networkMonitor = networkMonitor,
                            coroutineScope = lifecycleScope,
                            peajeDao = db.peajeDao(),
                            trasladosApi = RetrofitClient.trasladosApi,
                            // Cambios del administrador hechos sin conexion: se envian con la hora en que se guardaron
                            enviarMaestrosPendientes = {
                                usuarioRepo.enviarPendientes()
                                maestroRepo.enviarPendientes()
                            },
                            // Luego baja lo nuevo, por ejemplo la resolucion del jefe en el telefono del tecnico
                            descargarCambios = { trasladoRepo.sincronizarDesdeRemoto() }
                        )
                    }
                }

                if (!appInicializada) {
                    SplashInicialScreen()
                } else {
                    TeqRutaApp(
                        db = db,
                        sessionManager = sessionManager,
                        tarifaRepo = tarifaRepo,
                        usuarioRepo = usuarioRepo,
                        maestroRepo = maestroRepo,
                        trasladoRepo = trasladoRepo
                    )
                }
            }
        }
    }
}

/**
 * Pantalla transitoria de carga y preparación de base de datos local.
 * Garantiza que la UI solo se monte cuando los catálogos y roles están disponibles.
 */
@Composable
private fun SplashInicialScreen() {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "TR",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "TeqRuta",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Iniciando sistema...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
        }
    }
}

@Composable
private fun CargandoDatos() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

/**
 * Orquestador principal de navegación e interfaces de usuario (HU01, HU02, HU03, HU04).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeqRutaApp(
    db: TeqRutaDatabase,
    sessionManager: SessionManager,
    tarifaRepo: TarifaCombustibleRepository,
    usuarioRepo: UsuarioRepository,
    maestroRepo: MaestroRepository,
    trasladoRepo: TrasladoRepository
) {
    val sesionActiva by sessionManager.sesionActiva.collectAsState()

    // Control de pantallas internas para el Técnico
    var pantallaTecnicoActual by remember { mutableStateOf<PantallaTecnico>(PantallaTecnico.HOME) }
    var trasladoSeleccionadoParaCierre by remember { mutableStateOf<TrasladoEntity?>(null) }
    var mostrarDialogoConsentimiento by remember { mutableStateOf(false) }

    if (sesionActiva == null) {
        val authViewModel = remember {
            AuthViewModel(
                usuarioDao = db.usuarioDao(),
                rolDao = db.rolDao(),
                rolPermisoDao = db.rolPermisoDao(),
                sessionManager = sessionManager,
                usuarioRepo = usuarioRepo
            )
        }
        LoginScreen(
            viewModel = authViewModel,
            onLoginExitoso = { sesion ->
                if (sesion.rol == CodigoRol.TECNICO && !sesion.consentimientoGps) {
                    mostrarDialogoConsentimiento = true
                }
            }
        )
    } else {
        val sesion = sesionActiva!!

        // Boton "Atras" del telefono: desde iniciar o cerrar traslado vuelve al panel del tecnico
        // en vez de cerrar la app (sin esto se perdia lo escrito en el formulario)
        BackHandler(enabled = sesion.rol == CodigoRol.TECNICO && pantallaTecnicoActual != PantallaTecnico.HOME) {
            pantallaTecnicoActual = PantallaTecnico.HOME
            trasladoSeleccionadoParaCierre = null
        }

        // Diálogo informativo de ubicación (HU08)
        if (mostrarDialogoConsentimiento && !sesion.consentimientoGps) {
            ConsentimientoGpsDialog(
                onAceptar = {
                    sessionManager.actualizarConsentimientoGps(true)
                    mostrarDialogoConsentimiento = false
                },
                onRechazar = {
                    mostrarDialogoConsentimiento = false
                }
            )
        }

        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = "TeqRuta",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${sesion.nombre} · ${sesion.rol.name}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        if (pantallaTecnicoActual != PantallaTecnico.HOME && sesion.rol == CodigoRol.TECNICO) {
                            IconButton(onClick = { pantallaTecnicoActual = PantallaTecnico.HOME }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            sessionManager.cerrarSesion()
                            pantallaTecnicoActual = PantallaTecnico.HOME
                        }) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Cerrar Sesión")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when (sesion.rol) {
                    CodigoRol.TECNICO -> {
                        // Al entrar baja sus traslados del servidor: asi ve las resoluciones del jefe
                        LaunchedEffect(sesion.id) {
                            runCatching { trasladoRepo.sincronizarDesdeRemoto() }
                        }
                        val destinosFlow = remember { db.destinoDao().obtenerTodos() }
                        val destinosList by destinosFlow.collectAsState(initial = emptyList())
                        val destinosMap = remember(destinosList) { destinosList.associateBy { it.id } }

                        when (pantallaTecnicoActual) {
                            PantallaTecnico.HOME -> {
                                TecnicoHomeScreen(
                                    tecnicoNombre = sesion.nombre,
                                    trasladosFlow = remember { db.trasladoDao().obtenerPorTecnico(sesion.id) },
                                    destinosMap = destinosMap,
                                    onIniciarNuevoTraslado = {
                                        pantallaTecnicoActual = PantallaTecnico.INICIO_TRASLADO
                                    },
                                    onFinalizarTraslado = { traslado ->
                                        trasladoSeleccionadoParaCierre = traslado
                                        pantallaTecnicoActual = PantallaTecnico.CIERRE_TRASLADO
                                    }
                                )
                            }
                            PantallaTecnico.INICIO_TRASLADO -> {
                                val inicioViewModel = remember {
                                    InicioTrasladoViewModel(
                                        destinoDao = db.destinoDao(),
                                        vehiculoDao = db.vehiculoDao(),
                                        trasladoDao = db.trasladoDao(),
                                        tecnicoId = sesion.id,
                                        trasladoRepo = trasladoRepo
                                    )
                                }
                                InicioTrasladoScreen(
                                    viewModel = inicioViewModel,
                                    onTrasladoIniciado = { _ ->
                                        pantallaTecnicoActual = PantallaTecnico.HOME
                                    }
                                )
                            }
                            PantallaTecnico.CIERRE_TRASLADO -> {
                                val traslado = trasladoSeleccionadoParaCierre
                                if (traslado != null) {
                                    // El vehiculo y el destino se leen de Room ANTES de crear el ViewModel.
                                    // Antes el ViewModel se creaba con el vehiculo aun en null y quedaba
                                    // calculando con 12 km/L y EMPRESA para todos los traslados.
                                    var vehiculoEntity by remember(traslado.id) { mutableStateOf<com.example.teqmed.data.local.VehiculoEntity?>(null) }
                                    var destino by remember(traslado.id) { mutableStateOf<DestinoEntity?>(null) }
                                    var datosCargados by remember(traslado.id) { mutableStateOf(false) }

                                    LaunchedEffect(traslado.id) {
                                        vehiculoEntity = db.vehiculoDao().obtenerPorPatente(traslado.vehiculoPatente)
                                        destino = db.destinoDao().obtenerPorId(traslado.destinoId)
                                        datosCargados = true
                                    }

                                    val vehiculo = vehiculoEntity
                                    val destinoCargado = destino
                                    when {
                                        !datosCargados -> CargandoDatos()
                                        vehiculo == null || destinoCargado == null -> {
                                            Text(
                                                text = "No se encontró el vehículo o el destino de este traslado en el teléfono. Sincroniza con conexión e inténtalo de nuevo.",
                                                modifier = Modifier.padding(24.dp)
                                            )
                                        }
                                        else -> {
                                            val propiedad = try {
                                                PropiedadVehiculo.valueOf(vehiculo.propiedad)
                                            } catch (_: Exception) {
                                                PropiedadVehiculo.EMPRESA
                                            }
                                            val sentido = try {
                                                SentidoTraslado.valueOf(traslado.sentido)
                                            } catch (_: Exception) {
                                                SentidoTraslado.IDA
                                            }

                                            val contextoApp = androidx.compose.ui.platform.LocalContext.current.applicationContext
                                            val cierreViewModel = remember(traslado.id) {
                                                CierreTrasladoViewModel(
                                                    trasladoId = traslado.id,
                                                    odometroInicial = traslado.odometroInicial,
                                                    distanciaOficialKm = destinoCargado.distanciaOficialKm,
                                                    propiedadVehiculo = propiedad,
                                                    rendimientoKmL = vehiculo.rendimientoKmL,
                                                    sentido = sentido,
                                                    tarifaRepo = tarifaRepo,
                                                    parametroDao = db.parametroSistemaDao(),
                                                    trasladoDao = db.trasladoDao(),
                                                    peajeDao = db.peajeDao(),
                                                    trasladoRepo = trasladoRepo,
                                                    tipoCombustible = vehiculo.tipoCombustible,
                                                    // La foto del peaje viaja comprimida para que el jefe la vea
                                                    comprimirFoto = { uri -> com.example.teqmed.util.CameraHelper.comprimirABase64(contextoApp, uri) }
                                                )
                                            }

                                            CierreTrasladoScreen(
                                                viewModel = cierreViewModel,
                                                onTrasladoFinalizado = {
                                                    pantallaTecnicoActual = PantallaTecnico.HOME
                                                    trasladoSeleccionadoParaCierre = null
                                                }
                                            )
                                        }
                                    }
                                } else {
                                    pantallaTecnicoActual = PantallaTecnico.HOME
                                }
                            }
                        }
                    }

                    CodigoRol.JEFE -> {
                        // Al entrar baja los traslados de todos los tecnicos desde ms-traslados
                        LaunchedEffect(sesion.id) {
                            runCatching { trasladoRepo.sincronizarDesdeRemoto() }
                        }
                        val jefeViewModel = remember {
                            JefeHomeViewModel(
                                trasladoDao = db.trasladoDao(),
                                destinoDao = db.destinoDao(),
                                usuarioDao = db.usuarioDao(),
                                jefeId = sesion.id,
                                trasladoRepo = trasladoRepo,
                                peajeDao = db.peajeDao()
                            )
                        }
                        JefeHomeScreen(
                            jefeNombre = sesion.nombre,
                            viewModel = jefeViewModel
                        )
                    }

                    CodigoRol.ADMIN -> {
                        val destinosViewModel = remember { DestinosAdminViewModel(db.destinoDao(), maestroRepo) }
                        val vehiculosViewModel = remember { VehiculosAdminViewModel(db.vehiculoDao(), maestroRepo) }
                        val usuariosViewModel = remember { UsuariosAdminViewModel(db.usuarioDao(), db.rolDao(), usuarioRepo) }
                        val parametrosViewModel = remember {
                            com.example.teqmed.ui.admin.ParametrosAdminViewModel(
                                parametroDao = db.parametroSistemaDao(),
                                tarifaRepo = tarifaRepo,
                                tipoCambioService = RetrofitClient.tipoCambioService,
                                maestroRepo = maestroRepo
                            )
                        }

                        AdminHomeScreen(
                            destinosViewModel = destinosViewModel,
                            vehiculosViewModel = vehiculosViewModel,
                            usuariosViewModel = usuariosViewModel,
                            parametrosViewModel = parametrosViewModel
                        )
                    }

                    CodigoRol.GERENCIA -> {
                        LaunchedEffect(sesion.id) {
                            runCatching { trasladoRepo.sincronizarDesdeRemoto() }
                        }
                        val reportesViewModel = remember {
                            com.example.teqmed.ui.gerencia.ReportesGerenciaViewModel(
                                trasladoDao = db.trasladoDao(),
                                destinoDao = db.destinoDao(),
                                usuarioDao = db.usuarioDao(),
                                vehiculoDao = db.vehiculoDao(),
                                // API externa: muestra el costo total tambien en dolares
                                tipoCambioService = RetrofitClient.tipoCambioService
                            )
                        }

                        GerenciaHomeScreen(
                            gerenteNombre = sesion.nombre,
                            viewModel = reportesViewModel,
                            onCerrarSesion = { sessionManager.cerrarSesion() }
                        )
                    }
                }
            }
        }
    }
}

enum class PantallaTecnico {
    HOME,
    INICIO_TRASLADO,
    CIERRE_TRASLADO
}
