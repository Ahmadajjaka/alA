package com.example.ai.router

import com.example.ai.models.CompatibilityStatus
import com.example.ai.models.DeviceCapabilityInspector
import com.example.data.local.database.entities.AiModelEntity
import com.example.data.repositories.AiRepository

enum class AiTaskComplexity(val requiredTier: String) {
    // Lite Tier
    CLASSIFY_DOCUMENT("LITE"),
    EXTRACT_ENTITIES("LITE"),
    SHORT_SUMMARY("LITE"),
    GRAMMAR_FIX("LITE"),
    REWRITE_SHORT("LITE"),
    SIMPLE_QA("LITE"),

    // Medium Tier
    LONG_SUMMARY("MEDIUM"),
    ANALYZE_DOCUMENT("MEDIUM"),
    EXPLAIN_DOCUMENT("MEDIUM"),
    COMPARE_DOCUMENTS("MEDIUM"),
    TRANSLATE_AR_EN("MEDIUM"),
    DRAFT_LETTER("MEDIUM"),

    // Strong Tier
    DEEP_CONTRACT_ANALYSIS("STRONG"),
    CONTRADICTION_DETECTION("STRONG"),
    MULTI_DOC_SYNTHESIS("STRONG"),
    DETAILED_REPORT("STRONG"),
    COMPLEX_QA("STRONG")
}

sealed interface RouterDecision {
    data class Selected(
        val model: AiModelEntity,
        val targetTier: String,
        val isFallback: Boolean,
        val memoryWarning: String? = null
    ) : RouterDecision

    data class NeedsDownload(
        val recommendedModel: AiModelEntity?,
        val targetTier: String,
        val reason: String
    ) : RouterDecision
}

class AiTaskRouter(
    private val aiRepository: AiRepository,
    private val capabilityInspector: DeviceCapabilityInspector
) {
    suspend fun routeTask(
        complexity: AiTaskComplexity,
        manualOverrideModelId: String? = null
    ): RouterDecision {
        val allModels = aiRepository.getAllModels()
        val installed = allModels.filter { it.isInstalled && !it.localPath.isNullOrBlank() }

        // Respect manual user override first
        if (manualOverrideModelId != null) {
            val chosen = installed.firstOrNull { it.id == manualOverrideModelId }
            if (chosen != null) {
                val report = capabilityInspector.evaluateModel(chosen)
                if (report.status == CompatibilityStatus.COMPATIBLE ||
                    report.status == CompatibilityStatus.LOW_RAM_WARNING
                ) {
                    return RouterDecision.Selected(
                        model = chosen,
                        targetTier = complexity.requiredTier,
                        isFallback = false,
                        memoryWarning = if (report.status == CompatibilityStatus.LOW_RAM_WARNING) report.reason else null
                    )
                }
            }
        }

        val targetTier = complexity.requiredTier
        val tierPreferenceOrder = when (targetTier) {
            "STRONG" -> listOf("STRONG", "MEDIUM", "LITE")
            "MEDIUM" -> listOf("MEDIUM", "LITE", "STRONG")
            else -> listOf("LITE", "MEDIUM", "STRONG")
        }

        for (tier in tierPreferenceOrder) {
            val candidates = installed.filter { it.tier == tier }
                .sortedByDescending { it.isDefault }
            for (candidate in candidates) {
                val report = capabilityInspector.evaluateModel(candidate)
                if (report.status == CompatibilityStatus.COMPATIBLE ||
                    report.status == CompatibilityStatus.LOW_RAM_WARNING
                ) {
                    return RouterDecision.Selected(
                        model = candidate,
                        targetTier = targetTier,
                        isFallback = tier != targetTier,
                        memoryWarning = if (report.status == CompatibilityStatus.LOW_RAM_WARNING) report.reason else null
                    )
                }
            }
        }

        // Suggest best compatible downloadable model for the device
        val recommended = allModels
            .filter { it.tier == targetTier || it.tier == "LITE" }
            .firstOrNull {
                val status = capabilityInspector.evaluateModel(it).status
                status == CompatibilityStatus.COMPATIBLE || status == CompatibilityStatus.LOW_RAM_WARNING
            } ?: allModels.firstOrNull()

        return RouterDecision.NeedsDownload(
            recommendedModel = recommended,
            targetTier = targetTier,
            reason = "No compatible installed model for $targetTier tier."
        )
    }
}
