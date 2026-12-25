package com.calc3d.app

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.outlined.ViewInAr
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import com.calc3d.app.ui.components.AlertDialog
import com.calc3d.app.ui.components.clearFocusOnTapOutside
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import com.calc3d.app.data.Filament
import com.calc3d.app.data.Quote
import com.calc3d.app.ui.MainViewModel
import com.calc3d.app.ui.calc.AddToQuoteDialog
import com.calc3d.app.ui.calc.CalcScreen
import com.calc3d.app.ui.calc.PlatePickerDialog
import com.calc3d.app.ui.calc.SaveProjectDialog
import com.calc3d.app.ui.filaments.FilamentsScreen
import com.calc3d.app.ui.filaments.ColorDetailScreen
import com.calc3d.app.ui.filaments.RollDialog
import com.calc3d.app.ui.filaments.RollEdit
import com.calc3d.app.ui.portfolio.PortfolioScreen
import com.calc3d.app.ui.portfolio.ProjectDetailScreen
import com.calc3d.app.ui.portfolio.SharedLinkDialog
import com.calc3d.app.ui.quotes.QuoteDetailScreen
import com.calc3d.app.ui.quotes.QuotesScreen
import com.calc3d.app.ui.settings.SettingsScreen
import com.calc3d.app.ui.theme.Calc3DTheme
import com.calc3d.app.util.extractUrl

class App : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("img")).maxSizeBytes(200L * 1024 * 1024).build() }
        .crossfade(true)
        .respectCacheHeaders(false) // mantém as imagens do MakerWorld para uso offline
        .build()
}

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        preferHighRefreshRate()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            val s by vm.settings.collectAsState()
            Calc3DTheme(s.themeMode, s.dynamicColor) { AppRoot(vm) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** S25 Ultra: pede a maior taxa de atualização (120 Hz) disponível. */
    private fun preferHighRefreshRate() {
        @Suppress("DEPRECATION")
        val d = if (Build.VERSION.SDK_INT >= 30) display else windowManager.defaultDisplay
        val best = d?.supportedModes?.filter { m -> m.physicalWidth == d.mode.physicalWidth && m.physicalHeight == d.mode.physicalHeight }
            ?.maxByOrNull { it.refreshRate } ?: return
        window.attributes = window.attributes.apply { preferredDisplayModeId = best.modeId }
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val stream: Uri? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
                if (stream != null) vm.open3mf(stream)
                else extractUrl(intent.getStringExtra(Intent.EXTRA_TEXT))?.let { vm.onSharedUrl(it) }
            }
            Intent.ACTION_VIEW -> intent.data?.let { vm.open3mf(it) }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)
private val Tabs = listOf(
    Tab("calc", "Calculadora", Icons.Outlined.Calculate),
    Tab("portfolio", "Portfólio", Icons.Outlined.PhotoLibrary),
    Tab("quotes", "Orçamentos", Icons.AutoMirrored.Outlined.ReceiptLong),
    Tab("filaments", "Filamentos", Icons.Outlined.Palette),
)

private fun NavHostController.goTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(vm: MainViewModel) {
    val nav = rememberNavController()
    val backDispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: "calc"
    val snackbar = remember { SnackbarHostState() }
    val toast by vm.toast.collectAsState()
    val shared by vm.sharedUrl.collectAsState()
    val pending3mf by vm.pending3mf.collectAsState()
    val calc by vm.calc.collectAsState()
    val quotes by vm.quotes.collectAsState()

    var saveDialog by remember { mutableStateOf(false) }
    var swapDialog by remember { mutableStateOf(false) }
    var quoteDialog by remember { mutableStateOf(false) }
    var newQuoteDialog by remember { mutableStateOf(false) }
    var rollEdit by remember { mutableStateOf<RollEdit?>(null) }
    var importLink by remember { mutableStateOf(false) }
    var newMenu by remember { mutableStateOf(false) }
    var rollMenu by remember { mutableStateOf(false) }
    var newProjectIn by remember { mutableStateOf<Long?>(null) }   // coleção do novo projeto (0 = nenhuma)
    var newCollection by remember { mutableStateOf(false) }
    var importCollection by remember { mutableStateOf<String?>(null) }
    var syncAll by remember { mutableStateOf(false) }   // link inicial (vazio = colar)

    val open3mf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::open3mf) }

    val openDanfe = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::readDanfe) }

    LaunchedEffect(toast) { toast?.let { snackbar.showSnackbar(it); vm.toastShown() } }
    LaunchedEffect(pending3mf) { if (pending3mf != null && route != "calc") nav.goTab("calc") }

    val isTab = Tabs.any { it.route == route }
    val title = when {
        route == "calc" -> "Calculadora 3D"
        route == "settings" -> "Configurações"
        route == "printers" -> "Impressoras"
        route.startsWith("project") -> "Projeto"
        route.startsWith("quote/") -> "Orçamento"
        route.startsWith("color/") -> "Cor"
        route.startsWith("collection/") -> "Coleção"
        else -> Tabs.firstOrNull { it.route == route }?.label ?: ""
    }

    Scaffold(
        modifier = Modifier.clearFocusOnTapOutside(),
        topBar = {
            TopAppBar(
                title = { Text(title) },
                // passa pelo "voltar" do sistema, para telas com alterações não salvas poderem perguntar
                navigationIcon = { if (!isTab) IconButton(onClick = { backDispatcher?.onBackPressed() }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Voltar") } },
                actions = {
                    if (route == "calc") IconButton(onClick = { importLink = true }) { Icon(Icons.Outlined.Link, "Importar link do MakerWorld") }
                    if (route == "calc") IconButton(onClick = { open3mf.launch(arrayOf("*/*")) }) { Icon(Icons.Outlined.FileOpen, "Importar 3MF") }
                    if (isTab) IconButton(onClick = { nav.navigate("settings") }) { Icon(Icons.Outlined.Settings, "Configurações") }
                },
                colors = TopAppBarDefaults.topAppBarColors(),
            )
        },
        bottomBar = {
            if (isTab) NavigationBar {
                Tabs.forEach { t ->
                    NavigationBarItem(selected = route == t.route, onClick = { nav.goTab(t.route) },
                        icon = { Icon(t.icon, null) }, label = { Text(t.label) })
                }
            }
        },
        floatingActionButton = {
            when (route) {
                "filaments" -> Box {
                    ExtendedFloatingActionButton(onClick = { rollMenu = true },
                        icon = { Icon(Icons.Outlined.Add, null) }, text = { Text("Rolo") })
                    DropdownMenu(rollMenu, { rollMenu = false }) {
                        DropdownMenuItem(text = { Text("Adicionar manualmente") }, leadingIcon = { Icon(Icons.Outlined.Edit, null) },
                            onClick = { rollMenu = false; rollEdit = RollEdit() })
                        // qualquer tipo: alguns celulares não reconhecem o .xml e o deixariam cinza na lista
                        DropdownMenuItem(text = { Text("Importar DANFE") }, leadingIcon = { Icon(Icons.AutoMirrored.Outlined.ReceiptLong, null) },
                            onClick = { rollMenu = false; openDanfe.launch(arrayOf("*/*")) })
                    }
                }
                "quotes" -> ExtendedFloatingActionButton(onClick = { newQuoteDialog = true },
                    icon = { Icon(Icons.Outlined.Add, null) }, text = { Text("Orçamento") })
                "portfolio", "collection/{id}" -> Box {
                    ExtendedFloatingActionButton(onClick = { newMenu = true },
                        icon = { Icon(Icons.Outlined.Add, null) }, text = { Text("Novo") })
                    DropdownMenu(newMenu, { newMenu = false }) {
                        DropdownMenuItem(text = { Text("Novo projeto") }, leadingIcon = { Icon(Icons.Outlined.ViewInAr, null) }, onClick = {
                            newMenu = false
                            newProjectIn = if (route == "portfolio") 0L else entry?.arguments?.getLong("id") ?: 0L
                        })
                        if (route == "portfolio") DropdownMenuItem(text = { Text("Nova coleção") },
                            leadingIcon = { Icon(Icons.Outlined.Folder, null) }, onClick = { newMenu = false; newCollection = true })
                        if (route == "portfolio") DropdownMenuItem(text = { Text("Importar coleção do MakerWorld") },
                            leadingIcon = { Icon(Icons.Outlined.Link, null) }, onClick = { newMenu = false; importCollection = "" })
                        if (route == "portfolio") DropdownMenuItem(text = { Text("Sincronizar com MakerWorld") },
                            leadingIcon = { Icon(Icons.Outlined.Sync, null) }, onClick = { newMenu = false; syncAll = true })
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        NavHost(nav, startDestination = "calc", modifier = Modifier.fillMaxSize()) {
            composable("calc") {
                CalcScreen(vm, padding, onSaveRequest = { if (calc.hasUnsavedSwaps) swapDialog = true else saveDialog = true }, onQuoteRequest = { quoteDialog = true })
            }
            composable("portfolio") {
                PortfolioScreen(vm, padding, onOpenProject = { id -> nav.navigate("project/$id") },
                    onOpenCollection = { id -> nav.navigate("collection/$id") })
            }
            composable("collection/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                PortfolioScreen(vm, padding, onOpenProject = { id -> nav.navigate("project/$id") },
                    collectionId = e.arguments!!.getLong("id"), onCollectionDeleted = { nav.popBackStack() })
            }
            composable("project/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                ProjectDetailScreen(vm, e.arguments!!.getLong("id"), padding,
                    onEditInCalc = { nav.goTab("calc") }, onDeleted = { nav.popBackStack() },
                    onOpenQuote = { qid -> nav.navigate("quote/$qid") })
            }
            composable("quotes") { QuotesScreen(vm, padding, onOpen = { nav.navigate("quote/$it") }, onNew = { newQuoteDialog = true }) }
            composable("quote/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                QuoteDetailScreen(vm, e.arguments!!.getLong("id"), padding, onDeleted = { nav.popBackStack() })
            }
            composable("filaments") {
                FilamentsScreen(vm, padding, onOpenColor = { nav.navigate("color/$it") }, onAddRoll = { rollEdit = it })
            }
            composable("color/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) { e ->
                ColorDetailScreen(vm, e.arguments!!.getLong("id"), padding, onAddRoll = { rollEdit = it }, onDeleted = { nav.popBackStack() })
            }
            composable("settings") { SettingsScreen(vm, padding, onOpenPrinters = { nav.navigate("printers") }) }
            composable("printers") { com.calc3d.app.ui.settings.PrintersScreen(vm, padding) }
        }
    }

    if (swapDialog) com.calc3d.app.ui.calc.ColorSwapSaveDialog(
        changes = vm.calcColorChanges(),
        versionTitle = calc.versions.firstOrNull { it.id == calc.selectedVersion }?.title ?: calc.name,
        suggestedTitle = remember { vm.suggestedVersionTitle() },
        onUpdate = { swapDialog = false; vm.saveProject() },
        onCreate = { swapDialog = false; vm.saveAsCustomVersion(it) },
        onDismiss = { swapDialog = false },
    )
    if (saveDialog) SaveProjectDialog(
        calc.name, calc.description, calc.url, calc.imageUrl, isUpdate = calc.projectId != null,
        onSave = { n, d, u, i ->
            vm.edit { it.copy(name = n, description = d, url = u, imageUrl = i) }
            vm.saveProject(); saveDialog = false
        },
        onSaveAsNew = if (calc.projectId != null) ({
            vm.edit { it.copy(projectId = null) }; vm.saveProject(); saveDialog = false
        }) else null,
        onDismiss = { saveDialog = false },
        onVersions = { chosen, linked -> vm.attachVersions(chosen, linked) },
    )
    if (quoteDialog) AddToQuoteDialog(quotes, onPick = { qid, client ->
        quoteDialog = false
        vm.currentAsQuoteItem()?.let { item -> vm.addItemToQuote(qid, client, item) { id -> nav.navigate("quote/$id") } }
    }, onDismiss = { quoteDialog = false })
    if (newQuoteDialog) {
        var client by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newQuoteDialog = false },
            title = { Text("Novo orçamento") },
            text = { Column { OutlinedTextField(client, { client = it }, label = { Text("Nome do cliente") }, singleLine = true) } },
            confirmButton = { TextButton(enabled = client.isNotBlank(), onClick = {
                newQuoteDialog = false
                vm.saveQuote(Quote(clientName = client.trim())) { id -> nav.navigate("quote/$id") }
            }) { Text("Criar") } },
            dismissButton = { TextButton(onClick = { newQuoteDialog = false }) { Text("Cancelar") } },
        )
    }
    // link de coleção compartilhado -> importar coleção; link de modelo -> novo projeto
    LaunchedEffect(shared) {
        shared?.takeIf { com.calc3d.app.util.isMakerWorldCollection(it) || com.calc3d.app.util.isMakerWorldProfileCollections(it) }
            ?.let { importCollection = it; vm.onSharedUrl(null) }
    }
    if (syncAll) com.calc3d.app.ui.portfolio.SyncCollectionsDialog(vm, only = null, onDismiss = { syncAll = false })
    importCollection?.let { u ->
        com.calc3d.app.ui.portfolio.ImportCollectionDialog(vm, u, onDismiss = { importCollection = null },
            onImported = { id -> nav.navigate("collection/$id") })
    }
    shared?.takeIf { !com.calc3d.app.util.isMakerWorldCollection(it) && !com.calc3d.app.util.isMakerWorldProfileCollections(it) }?.let { url ->
        SharedLinkDialog(vm, url, onCalculate = { nav.goTab("calc") }, onSaved = { id -> nav.navigate("project/$id") })
    }
    rollEdit?.let { e -> RollDialog(vm, e, onDismiss = { rollEdit = null }) }
    com.calc3d.app.ui.filaments.ImportDanfeDialog(vm)
    if (importLink) com.calc3d.app.ui.calc.ImportLinkDialog(vm, onDismiss = { importLink = false })
    newProjectIn?.let { col ->
        com.calc3d.app.ui.portfolio.NewProjectDialog(vm, "", col, onDismiss = { newProjectIn = null },
            onCalculate = { nav.goTab("calc") }, onSaved = { id -> nav.navigate("project/$id") })
    }
    if (newCollection) com.calc3d.app.ui.portfolio.CollectionNameDialog("", "Nova coleção",
        onSave = { d -> newCollection = false; vm.createCollection(d) { id -> nav.navigate("collection/$id") } },
        onDismiss = { newCollection = false })
    pending3mf?.let { info ->
        PlatePickerDialog(info, onPick = { i, tray -> vm.apply3mf(info, i, tray) }, onDismiss = vm::dismiss3mf)
    }
}
