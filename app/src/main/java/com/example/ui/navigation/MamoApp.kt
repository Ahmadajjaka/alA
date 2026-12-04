package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.storage.VaultStorageManager
import com.example.ui.components.VaultLockOverlay
import com.example.ui.screens.AboutMamoScreen
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AiDocumentAssistantScreen
import com.example.ui.screens.AiModelManagerScreen
import com.example.ui.screens.AppearanceSettingsScreen
import com.example.ui.screens.DocumentViewerScreen
import com.example.ui.screens.DocumentsArchiveScreen
import com.example.ui.screens.DownloadManagerScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.FolderDetailsScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.LanguageSettingsScreen
import com.example.ui.screens.ModelDetailsScreen
import com.example.ui.screens.OcrResultsScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PaperPrintStudioScreen
import com.example.ui.screens.PdfStudioScreen
import com.example.ui.screens.PdfToolsScreen
import com.example.ui.screens.ScannerCameraScreen
import com.example.ui.screens.ScannerEditorScreen
import com.example.ui.screens.SecuritySettingsScreen
import com.example.ui.screens.SettingsHubScreen
import com.example.ui.screens.SmartSearchScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.StorageManagerScreen
import com.example.ui.screens.TrashScreen
import com.example.ui.theme.MamoTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.viewmodel.AiViewModel
import com.example.ui.viewmodel.DocumentViewModel
import com.example.ui.viewmodel.MainViewModel
import com.example.ui.viewmodel.PdfStudioViewModel
import com.example.ui.viewmodel.ScannerViewModel
import com.example.utils.AppLanguage
import com.example.utils.LocaleHelper

private data class BottomTabItem(
    val labelRes: Int,
    val icon: ImageVector,
    val route: Any,
    val testTag: String
)

@Composable
fun MamoAppRoot(
    mainViewModel: MainViewModel,
    documentViewModel: DocumentViewModel,
    scannerViewModel: ScannerViewModel,
    pdfViewModel: PdfStudioViewModel,
    aiViewModel: AiViewModel,
    storageManager: VaultStorageManager,
    onRequestBiometricUnlock: () -> Unit
) {
    val baseContext = LocalContext.current
    val appSettings by mainViewModel.appSettings.collectAsStateWithLifecycle()
    val secSettings by mainViewModel.securitySettings.collectAsStateWithLifecycle()
    val isVaultLocked by mainViewModel.isVaultLocked.collectAsStateWithLifecycle()

    val selectedLanguage = remember(appSettings.languageCode) {
        when (appSettings.languageCode) {
            "ar" -> AppLanguage.ARABIC
            "en" -> AppLanguage.ENGLISH
            else -> AppLanguage.SYSTEM
        }
    }
    val resolvedLocale = remember(selectedLanguage) { LocaleHelper.resolveLocale(selectedLanguage) }
    val localizedContext = remember(baseContext, selectedLanguage) {
        LocaleHelper.wrapContext(baseContext, selectedLanguage)
    }
    val layoutDirection = remember(resolvedLocale) { LocaleHelper.layoutDirectionFor(resolvedLocale) }

    val themeMode = remember(appSettings.themeMode) {
        when (appSettings.themeMode) {
            "LIGHT" -> ThemeMode.LIGHT
            "SYSTEM" -> ThemeMode.SYSTEM
            else -> ThemeMode.DARK
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                baseContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val activityResultRegistryOwner = LocalActivityResultRegistryOwner.current
    val backDispatcherOwner = LocalOnBackPressedDispatcherOwner.current

    val providedLocals = buildList {
        add(LocalContext provides localizedContext)
        add(LocalConfiguration provides localizedContext.resources.configuration)
        add(LocalLayoutDirection provides layoutDirection)
        if (activityResultRegistryOwner != null) {
            add(LocalActivityResultRegistryOwner provides activityResultRegistryOwner)
        }
        if (backDispatcherOwner != null) {
            add(LocalOnBackPressedDispatcherOwner provides backDispatcherOwner)
        }
    }

    CompositionLocalProvider(*providedLocals.toTypedArray()) {
        MamoTheme(themeMode = themeMode) {
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry?.destination

            val importSafLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    mainViewModel.importSafDocument(uri) { newDocId ->
                        navController.navigate(DocumentViewerRoute(newDocId))
                    }
                }
            }

            val imageToScanLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.PickMultipleVisualMedia(maxItems = 25)
            ) { uris ->
                if (uris.isNotEmpty()) {
                    scannerViewModel.clearSession()
                    scannerViewModel.addGalleryUris(uris) {
                        navController.navigate(ScannerEditorRoute)
                    }
                }
            }

            val topTabs = listOf(
                BottomTabItem(R.string.nav_home, Icons.Default.Home, DashboardRoute, "nav_home"),
                BottomTabItem(R.string.nav_documents, Icons.Default.Folder, DocumentsArchiveRoute(null), "nav_docs"),
                BottomTabItem(R.string.nav_scan, Icons.Default.DocumentScanner, ScannerCameraRoute, "nav_scan"),
                BottomTabItem(R.string.nav_ai, Icons.Default.AutoAwesome, AiChatRoute(null), "nav_ai"),
                BottomTabItem(R.string.nav_settings, Icons.Default.Settings, SettingsHubRoute, "nav_settings")
            )

            val showMainChrome = currentDestination?.let { dest ->
                dest.hasRoute<DashboardRoute>() ||
                    dest.hasRoute<DocumentsArchiveRoute>() ||
                    dest.hasRoute<AiChatRoute>() ||
                    dest.hasRoute<SettingsHubRoute>()
            } == true

            val stats by mainViewModel.dashboardStats.collectAsStateWithLifecycle()
            val recentDocs by mainViewModel.recentDocuments.collectAsStateWithLifecycle()
            val categories by mainViewModel.categories.collectAsStateWithLifecycle()
            val favIds by documentViewModel.favoriteIds.collectAsStateWithLifecycle()

            Box(modifier = Modifier.fillMaxSize()) {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 600.dp

                    Scaffold(
                        contentWindowInsets = WindowInsets(0, 0, 0, 0),
                        bottomBar = {
                            if (showMainChrome && !useRail) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ) {
                                    topTabs.forEach { tab ->
                                        val selected = currentDestination?.hierarchy?.any {
                                            it.hasRoute(tab.route::class)
                                        } == true
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = {
                                                if (tab.route is ScannerCameraRoute) {
                                                    scannerViewModel.clearSession()
                                                    navController.navigate(ScannerCameraRoute)
                                                } else {
                                                    navController.navigate(tab.route) {
                                                        popUpTo(DashboardRoute) { saveState = true }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                }
                                            },
                                            icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                                            label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                            modifier = Modifier.testTag(tab.testTag)
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (showMainChrome && useRail) {
                                NavigationRail(
                                    containerColor = MaterialTheme.colorScheme.surface
                                ) {
                                    topTabs.forEach { tab ->
                                        val selected = currentDestination?.hierarchy?.any {
                                            it.hasRoute(tab.route::class)
                                        } == true
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = {
                                                if (tab.route is ScannerCameraRoute) {
                                                    scannerViewModel.clearSession()
                                                    navController.navigate(ScannerCameraRoute)
                                                } else {
                                                    navController.navigate(tab.route) {
                                                        popUpTo(DashboardRoute) { saveState = true }
                                                        launchSingleTop = true
                                                        restoreState = true
                                                    }
                                                }
                                            },
                                            icon = { Icon(tab.icon, contentDescription = stringResource(tab.labelRes)) },
                                            label = { Text(stringResource(tab.labelRes), maxLines = 1) },
                                            modifier = Modifier.testTag(tab.testTag)
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize(),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                NavHost(
                                    navController = navController,
                                    startDestination = SplashRoute,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .widthIn(max = 960.dp)
                                ) {
                                    composable<SplashRoute> {
                                        SplashScreen(
                                            onFinished = {
                                                val target: Any = if (appSettings.onboardingCompleted) {
                                                    DashboardRoute
                                                } else {
                                                    OnboardingRoute
                                                }
                                                navController.navigate(target) {
                                                    popUpTo(SplashRoute) { inclusive = true }
                                                }
                                            }
                                        )
                                    }

                                    composable<OnboardingRoute> {
                                        OnboardingScreen(
                                            onComplete = {
                                                mainViewModel.completeOnboarding()
                                                navController.navigate(DashboardRoute) {
                                                    popUpTo(OnboardingRoute) { inclusive = true }
                                                }
                                            }
                                        )
                                    }

                                    composable<DashboardRoute> {
                                        HomeDashboardScreen(
                                            stats = stats,
                                            recentDocs = recentDocs,
                                            categories = categories,
                                            favoriteIds = favIds,
                                            onOpenSearch = { navController.navigate(SmartSearchRoute) },
                                            onOpenScanner = {
                                                scannerViewModel.clearSession()
                                                navController.navigate(ScannerCameraRoute)
                                            },
                                            onImageToScan = {
                                                imageToScanLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            onImportFile = {
                                                importSafLauncher.launch(arrayOf("application/pdf", "image/*"))
                                            },
                                            onOpenAi = { navController.navigate(AiChatRoute(null)) },
                                            onOpenPdfStudio = { navController.navigate(PdfStudioRoute(null)) },
                                            onOpenFavorites = { navController.navigate(FavoritesRoute) },
                                            onOpenArchive = { catId ->
                                                navController.navigate(DocumentsArchiveRoute(catId))
                                            },
                                            onOpenDocument = { docId ->
                                                navController.navigate(DocumentViewerRoute(docId))
                                            },
                                            onToggleFavorite = { docId -> documentViewModel.toggleFavorite(docId) },
                                            onCreateCategory = { name -> mainViewModel.createCategory(name) },
                                            onCreateFolder = { name -> mainViewModel.createFolder(name, null) }
                                        )
                                    }

                                    composable<ScannerCameraRoute> {
                                        ScannerCameraScreen(
                                            scannerViewModel = scannerViewModel,
                                            tempCaptureDir = storageManager.tempDir,
                                            onBack = { navController.popBackStack() },
                                            onProceedToEditor = { navController.navigate(ScannerEditorRoute) }
                                        )
                                    }

                                    composable<ScannerEditorRoute> {
                                        ScannerEditorScreen(
                                            scannerViewModel = scannerViewModel,
                                            categories = categories,
                                            onBack = { navController.popBackStack() },
                                            onRetakeMore = { navController.popBackStack() },
                                            onOpenPaperDesignStudio = {
                                                navController.navigate(
                                                    PaperPrintDesignerRoute(docId = null, fromScannerSession = true)
                                                )
                                            },
                                            onSaved = { docId, hasOcr ->
                                                mainViewModel.refreshStorageStats()
                                                if (hasOcr) {
                                                    navController.navigate(OcrResultsRoute(docId)) {
                                                        popUpTo(DashboardRoute)
                                                    }
                                                } else {
                                                    navController.navigate(DocumentViewerRoute(docId)) {
                                                        popUpTo(DashboardRoute)
                                                    }
                                                }
                                            }
                                        )
                                    }

                                    composable<OcrResultsRoute> { backStack ->
                                        val route = backStack.toRoute<OcrResultsRoute>()
                                        OcrResultsScreen(
                                            docId = route.docId,
                                            documentViewModel = documentViewModel,
                                            onBack = { navController.popBackStack() },
                                            onSendToAi = { title, text ->
                                                aiViewModel.attachRawOcrText(title, text)
                                                navController.navigate(AiDocumentAssistantRoute(route.docId))
                                            }
                                        )
                                    }

                                    composable<DocumentsArchiveRoute> { backStack ->
                                        val route = backStack.toRoute<DocumentsArchiveRoute>()
                                        DocumentsArchiveScreen(
                                            initialCategoryId = route.categoryId,
                                            documentViewModel = documentViewModel,
                                            onOpenDocument = { docId ->
                                                navController.navigate(DocumentViewerRoute(docId))
                                            },
                                            onOpenFolder = { folderId ->
                                                navController.navigate(FolderDetailsRoute(folderId))
                                            },
                                            onOpenSearch = { navController.navigate(SmartSearchRoute) },
                                            onOpenScanner = {
                                                scannerViewModel.clearSession()
                                                navController.navigate(ScannerCameraRoute)
                                            },
                                            onImageToScan = {
                                                imageToScanLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            }
                                        )
                                    }

                                    composable<FolderDetailsRoute> { backStack ->
                                        val route = backStack.toRoute<FolderDetailsRoute>()
                                        FolderDetailsScreen(
                                            folderId = route.folderId,
                                            documentViewModel = documentViewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenDocument = { docId ->
                                                navController.navigate(DocumentViewerRoute(docId))
                                            }
                                        )
                                    }

                                    composable<DocumentViewerRoute> { backStack ->
                                        val route = backStack.toRoute<DocumentViewerRoute>()
                                        DocumentViewerScreen(
                                            docId = route.docId,
                                            documentViewModel = documentViewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenOcr = { id -> navController.navigate(OcrResultsRoute(id)) },
                                            onOpenPdfStudio = { id -> navController.navigate(PdfStudioRoute(id)) },
                                            onOpenPrintStudio = { id ->
                                                navController.navigate(PaperPrintDesignerRoute(docId = id, fromScannerSession = false))
                                            },
                                            onSendToAi = { id -> navController.navigate(AiChatRoute(id)) }
                                        )
                                    }

                                    composable<PdfStudioRoute> { backStack ->
                                        val route = backStack.toRoute<PdfStudioRoute>()
                                        PdfStudioScreen(
                                            initialDocId = route.docId,
                                            pdfViewModel = pdfViewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenTools = { id -> navController.navigate(PdfToolsRoute(id)) },
                                            onOpenPrintStudio = { id ->
                                                navController.navigate(PaperPrintDesignerRoute(docId = id, fromScannerSession = false))
                                            }
                                        )
                                    }

                                    composable<PdfToolsRoute> { backStack ->
                                        val route = backStack.toRoute<PdfToolsRoute>()
                                        PdfToolsScreen(
                                            initialDocId = route.docId,
                                            pdfViewModel = pdfViewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenPdfStudio = { id ->
                                                navController.navigate(PdfStudioRoute(id)) {
                                                    popUpTo<PdfStudioRoute> { inclusive = true }
                                                }
                                            }
                                        )
                                    }

                                    composable<PaperPrintDesignerRoute> { backStack ->
                                        val route = backStack.toRoute<PaperPrintDesignerRoute>()
                                        PaperPrintStudioScreen(
                                            initialDocId = route.docId,
                                            fromScannerSession = route.fromScannerSession,
                                            pdfViewModel = pdfViewModel,
                                            scannerViewModel = scannerViewModel,
                                            onBack = { navController.popBackStack() },
                                            onSavedPdf = { newDocId ->
                                                mainViewModel.refreshStorageStats()
                                                navController.navigate(DocumentViewerRoute(newDocId)) {
                                                    popUpTo(DashboardRoute)
                                                }
                                            }
                                        )
                                    }

                                    composable<AiChatRoute> { backStack ->
                                        val route = backStack.toRoute<AiChatRoute>()
                                        AiChatScreen(
                                            initialDocId = route.docId,
                                            aiViewModel = aiViewModel,
                                            onOpenModelManager = { navController.navigate(AiModelManagerRoute) },
                                            onOpenAssistant = { docId ->
                                                navController.navigate(AiDocumentAssistantRoute(docId))
                                            }
                                        )
                                    }

                                    composable<AiDocumentAssistantRoute> { backStack ->
                                        val route = backStack.toRoute<AiDocumentAssistantRoute>()
                                        AiDocumentAssistantScreen(
                                            initialDocId = route.docId,
                                            aiViewModel = aiViewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenModelManager = { navController.navigate(AiModelManagerRoute) }
                                        )
                                    }

                                    composable<AiModelManagerRoute> {
                                        AiModelManagerScreen(
                                            aiViewModel = aiViewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenModelDetails = { modelId ->
                                                navController.navigate(ModelDetailsRoute(modelId))
                                            },
                                            onOpenDownloads = { navController.navigate(DownloadManagerRoute) }
                                        )
                                    }

                                    composable<ModelDetailsRoute> { backStack ->
                                        val route = backStack.toRoute<ModelDetailsRoute>()
                                        ModelDetailsScreen(
                                            modelId = route.modelId,
                                            aiViewModel = aiViewModel,
                                            onBack = { navController.popBackStack() }
                                        )
                                    }

                                    composable<DownloadManagerRoute> {
                                        DownloadManagerScreen(
                                            aiViewModel = aiViewModel,
                                            onBack = { navController.popBackStack() }
                                        )
                                    }

                                    composable<SmartSearchRoute> {
                                        SmartSearchScreen(
                                            documentViewModel = documentViewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenDocument = { docId ->
                                                navController.navigate(DocumentViewerRoute(docId))
                                            }
                                        )
                                    }

                                    composable<FavoritesRoute> {
                                        FavoritesScreen(
                                            documentViewModel = documentViewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenDocument = { docId ->
                                                navController.navigate(DocumentViewerRoute(docId))
                                            }
                                        )
                                    }

                                    composable<TrashRoute> {
                                        TrashScreen(
                                            documentViewModel = documentViewModel,
                                            onBack = { navController.popBackStack() }
                                        )
                                    }

                                    composable<SettingsHubRoute> {
                                        SettingsHubScreen(
                                            onOpenStorage = { navController.navigate(StorageManagerRoute) },
                                            onOpenSecurity = { navController.navigate(SecuritySettingsRoute) },
                                            onOpenLanguage = { navController.navigate(LanguageSettingsRoute) },
                                            onOpenAppearance = { navController.navigate(AppearanceSettingsRoute) },
                                            onOpenModels = { navController.navigate(AiModelManagerRoute) },
                                            onOpenDownloads = { navController.navigate(DownloadManagerRoute) },
                                            onOpenTrash = { navController.navigate(TrashRoute) },
                                            onOpenAbout = { navController.navigate(AboutMamoRoute) }
                                        )
                                    }

                                    composable<StorageManagerRoute> {
                                        StorageManagerScreen(
                                            mainViewModel = mainViewModel,
                                            onBack = { navController.popBackStack() },
                                            onOpenModelManager = { navController.navigate(AiModelManagerRoute) }
                                        )
                                    }

                                    composable<SecuritySettingsRoute> {
                                        SecuritySettingsScreen(
                                            mainViewModel = mainViewModel,
                                            onBack = { navController.popBackStack() }
                                        )
                                    }

                                    composable<LanguageSettingsRoute> {
                                        LanguageSettingsScreen(
                                            mainViewModel = mainViewModel,
                                            onBack = { navController.popBackStack() }
                                        )
                                    }

                                    composable<AppearanceSettingsRoute> {
                                        AppearanceSettingsScreen(
                                            mainViewModel = mainViewModel,
                                            onBack = { navController.popBackStack() }
                                        )
                                    }

                                    composable<AboutMamoRoute> {
                                        AboutMamoScreen(onBack = { navController.popBackStack() })
                                    }
                                }
                            }
                        }
                    }
                }

                if (isVaultLocked && secSettings.pinEnabled) {
                    VaultLockOverlay(
                        biometricEnabled = secSettings.biometricEnabled,
                        onVerifyPin = { pin -> mainViewModel.verifyAndUnlockPin(pin) },
                        onTriggerBiometric = onRequestBiometricUnlock
                    )
                }
            }
        }
    }
}
