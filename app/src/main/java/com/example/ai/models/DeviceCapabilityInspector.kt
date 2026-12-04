package com.example.ai.models

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import com.example.data.local.database.entities.AiModelEntity
import com.example.storage.VaultStorageManager

enum class CompatibilityStatus {
    COMPATIBLE,
    LOW_RAM_WARNING,
    INCOMPATIBLE_RAM,
    INCOMPATIBLE_ABI,
    UNSUPPORTED_FORMAT
}

data class DeviceCapabilities(
    val totalRamMb: Long,
    val availRamMb: Long,
    val supportedAbis: List<String>,
    val freeStorageBytes: Long
)

data class ModelCompatibilityReport(
    val status: CompatibilityStatus,
    val deviceTotalRamMb: Long,
    val deviceAvailRamMb: Long,
    val reason: String
)

class DeviceCapabilityInspector(
    private val context: Context,
    private val storageManager: VaultStorageManager
) {
    fun getCapabilities(): DeviceCapabilities {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val info = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(info)
        val totalMb = info.totalMem / (1024L * 1024L)
        val availMb = info.availMem / (1024L * 1024L)
        return DeviceCapabilities(
            totalRamMb = totalMb,
            availRamMb = availMb,
            supportedAbis = Build.SUPPORTED_ABIS.toList(),
            freeStorageBytes = storageManager.getAvailableInternalBytes()
        )
    }

    fun evaluateModel(model: AiModelEntity): ModelCompatibilityReport {
        val caps = getCapabilities()

        if (!model.format.equals("LITERTLM", ignoreCase = true)) {
            return ModelCompatibilityReport(
                status = CompatibilityStatus.UNSUPPORTED_FORMAT,
                deviceTotalRamMb = caps.totalRamMb,
                deviceAvailRamMb = caps.availRamMb,
                reason = "Unsupported format ${model.format}; LiteRT-LM requires .litertlm bundles."
            )
        }

        val modelAbis = model.supportedAbis.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (modelAbis.isNotEmpty() && modelAbis.none { it in caps.supportedAbis }) {
            return ModelCompatibilityReport(
                status = CompatibilityStatus.INCOMPATIBLE_ABI,
                deviceTotalRamMb = caps.totalRamMb,
                deviceAvailRamMb = caps.availRamMb,
                reason = "CPU ABI mismatch (device: ${caps.supportedAbis.joinToString()})"
            )
        }

        // Strict check if total RAM is significantly below model minimum
        if (caps.totalRamMb > 0 && caps.totalRamMb < (model.minRamMb * 0.72).toLong()) {
            return ModelCompatibilityReport(
                status = CompatibilityStatus.INCOMPATIBLE_RAM,
                deviceTotalRamMb = caps.totalRamMb,
                deviceAvailRamMb = caps.availRamMb,
                reason = "Requires ~${model.minRamMb} MB RAM; device has ${caps.totalRamMb} MB total."
            )
        }

        // Runtime free RAM check
        val estimatedRuntimeNeedMb = (model.sizeBytes / (1024L * 1024L)) + 450L
        if (caps.availRamMb in 1 until estimatedRuntimeNeedMb) {
            return ModelCompatibilityReport(
                status = CompatibilityStatus.LOW_RAM_WARNING,
                deviceTotalRamMb = caps.totalRamMb,
                deviceAvailRamMb = caps.availRamMb,
                reason = "Only ${caps.availRamMb} MB RAM currently free; close background apps or use Lite tier."
            )
        }

        return ModelCompatibilityReport(
            status = CompatibilityStatus.COMPATIBLE,
            deviceTotalRamMb = caps.totalRamMb,
            deviceAvailRamMb = caps.availRamMb,
            reason = "Compatible (${caps.availRamMb} MB RAM free)"
        )
    }
}
