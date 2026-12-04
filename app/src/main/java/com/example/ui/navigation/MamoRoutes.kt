package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable data object SplashRoute
@Serializable data object OnboardingRoute
@Serializable data object DashboardRoute
@Serializable data object ScannerCameraRoute
@Serializable data object ScannerEditorRoute
@Serializable data class OcrResultsRoute(val docId: String)
@Serializable data class DocumentsArchiveRoute(val categoryId: String? = null)
@Serializable data class FolderDetailsRoute(val folderId: String)
@Serializable data class DocumentViewerRoute(val docId: String)
@Serializable data class PdfStudioRoute(val docId: String? = null)
@Serializable data class PdfToolsRoute(val docId: String? = null)
@Serializable data class PaperPrintDesignerRoute(val docId: String? = null, val fromScannerSession: Boolean = false)
@Serializable data class AiChatRoute(val docId: String? = null)
@Serializable data class AiDocumentAssistantRoute(val docId: String? = null)
@Serializable data object AiModelManagerRoute
@Serializable data class ModelDetailsRoute(val modelId: String)
@Serializable data object DownloadManagerRoute
@Serializable data object SmartSearchRoute
@Serializable data object FavoritesRoute
@Serializable data object TrashRoute
@Serializable data object SettingsHubRoute
@Serializable data object StorageManagerRoute
@Serializable data object SecuritySettingsRoute
@Serializable data object LanguageSettingsRoute
@Serializable data object AppearanceSettingsRoute
@Serializable data object AboutMamoRoute
