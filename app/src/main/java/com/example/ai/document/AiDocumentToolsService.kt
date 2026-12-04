package com.example.ai.document

import com.example.ai.engine.LocalAiEngineManager
import com.example.data.local.database.entities.AiModelEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

enum class DocumentAssistantTool {
    SUMMARIZE,
    EXPLAIN,
    EXTRACT_DATA,
    EXTRACT_NAMES_DATES,
    COMPARE_DOCUMENTS,
    TRANSLATE_AR_EN,
    REWRITE_TEXT,
    CORRECT_GRAMMAR,
    CREATE_OFFICIAL_LETTER,
    GENERATE_REPORT
}

object ContextChunker {
    /**
     * Splits long document text into overlapping chunks sized safely inside the model's context budget.
     * Never silently drops trailing pages or claims a full read when truncated.
     */
    fun chunkText(text: String, modelContextTokens: Int): List<String> {
        val clean = text.trim()
        if (clean.isEmpty()) return emptyList()
        // Reserve ~40% of context for system prompt & model reply; ~2.5 chars/token conservative for Arabic+English
        val maxChars = ((modelContextTokens * 0.55f) * 2.4f).toInt().coerceIn(1800, 12000)
        if (clean.length <= maxChars) return listOf(clean)

        val chunks = mutableListOf<String>()
        var start = 0
        val overlap = 180
        while (start < clean.length) {
            var end = minOf(start + maxChars, clean.length)
            if (end < clean.length) {
                val lastBreak = clean.lastIndexOf('\n', end)
                if (lastBreak > start + maxChars / 2) {
                    end = lastBreak
                }
            }
            chunks.add(clean.substring(start, end).trim())
            if (end >= clean.length) break
            start = (end - overlap).coerceAtLeast(start + 1)
        }
        return chunks
    }
}

sealed interface AssistantProgress {
    data class ChunkStatus(val currentChunk: Int, val totalChunks: Int) : AssistantProgress
    data class Token(val text: String) : AssistantProgress
}

class AiDocumentToolsService(
    private val engineManager: LocalAiEngineManager
) {
    fun runTool(
        model: AiModelEntity,
        tool: DocumentAssistantTool,
        primaryText: String,
        secondaryText: String = "",
        outputArabic: Boolean = true
    ): Flow<AssistantProgress> = flow {
        val langDirective = if (outputArabic) {
            "Respond in clear, professional Arabic (matching any Arabic document terminology accurately)."
        } else {
            "Respond in clear, professional English."
        }
        val systemPrompt = "You are MAMO Documents offline assistant. Base answers strictly on the supplied document text. Never fabricate facts. $langDirective"

        if (tool == DocumentAssistantTool.COMPARE_DOCUMENTS) {
            val chunksA = ContextChunker.chunkText(primaryText, model.contextLength / 2)
            val chunksB = ContextChunker.chunkText(secondaryText, model.contextLength / 2)
            val snippetA = chunksA.firstOrNull().orEmpty()
            val snippetB = chunksB.firstOrNull().orEmpty()
            emit(AssistantProgress.ChunkStatus(1, 1))
            val prompt = buildToolPrompt(tool, snippetA, snippetB)
            engineManager.streamPrompt(model, systemPrompt, prompt).collect { tok ->
                emit(AssistantProgress.Token(tok))
            }
            return@flow
        }

        val chunks = ContextChunker.chunkText(primaryText, model.contextLength)
        if (chunks.isEmpty()) {
            emit(AssistantProgress.Token("No text content provided."))
            return@flow
        }

        if (chunks.size == 1) {
            emit(AssistantProgress.ChunkStatus(1, 1))
            val prompt = buildToolPrompt(tool, chunks.first(), secondaryText)
            engineManager.streamPrompt(model, systemPrompt, prompt).collect { tok ->
                emit(AssistantProgress.Token(tok))
            }
        } else {
            // Sequential map-reduce across all chunks so no content is silently skipped
            val partialNotes = mutableListOf<String>()
            for ((index, chunk) in chunks.withIndex()) {
                emit(AssistantProgress.ChunkStatus(index + 1, chunks.size))
                val chunkPrompt = "Part ${index + 1} of ${chunks.size} of the document:\n\"\"\"\n$chunk\n\"\"\"\nTask: ${taskInstruction(tool)}. Extract all relevant details from this part concisely."
                val partResult = engineManager.runSingleShot(model, systemPrompt, chunkPrompt).getOrThrow()
                partialNotes.add("[Part ${index + 1}/${chunks.size}]\n$partResult")
            }
            emit(AssistantProgress.ChunkStatus(chunks.size, chunks.size))
            val combinePrompt = "Synthesize the following analyses from all ${chunks.size} parts into one cohesive final output for: ${taskInstruction(tool)}.\n\n${partialNotes.joinToString("\n\n")}"
            engineManager.streamPrompt(model, systemPrompt, combinePrompt).collect { tok ->
                emit(AssistantProgress.Token(tok))
            }
        }
    }

    private fun taskInstruction(tool: DocumentAssistantTool): String = when (tool) {
        DocumentAssistantTool.SUMMARIZE -> "Provide a structured executive summary with key bullet points"
        DocumentAssistantTool.EXPLAIN -> "Explain the document in plain language and clarify key legal/technical terms (informational only, not formal legal advice)"
        DocumentAssistantTool.EXTRACT_DATA -> "Extract all important figures, clauses, reference IDs, amounts, and obligations as a structured list"
        DocumentAssistantTool.EXTRACT_NAMES_DATES -> "Extract every person/organization name, date, and deadline mentioned"
        DocumentAssistantTool.COMPARE_DOCUMENTS -> "Compare Document A and Document B: similarities, differences, changed obligations, and potential conflicts"
        DocumentAssistantTool.TRANSLATE_AR_EN -> "Translate accurately between Arabic and English while preserving formatting and meaning"
        DocumentAssistantTool.REWRITE_TEXT -> "Rewrite the text cleanly with improved clarity, tone, and structure"
        DocumentAssistantTool.CORRECT_GRAMMAR -> "Correct spelling, grammar, and punctuation errors and list key corrections"
        DocumentAssistantTool.CREATE_OFFICIAL_LETTER -> "Draft a formal official letter based on these details with subject, salutation, body, and closing"
        DocumentAssistantTool.GENERATE_REPORT -> "Generate a comprehensive structured document analysis report with Overview, Findings, Entities, and Recommendations"
    }

    private fun buildToolPrompt(
        tool: DocumentAssistantTool,
        textA: String,
        textB: String
    ): String {
        return if (tool == DocumentAssistantTool.COMPARE_DOCUMENTS) {
            "${taskInstruction(tool)}\n\n=== Document A ===\n$textA\n\n=== Document B ===\n$textB"
        } else {
            "${taskInstruction(tool)}\n\n=== Document Content ===\n$textA"
        }
    }
}
