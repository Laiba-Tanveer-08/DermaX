package com.example.dermax.ai

import com.example.dermax.data.AppDatabase
import com.example.dermax.data.Db
import com.example.dermax.data.entity.ChatHistory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One question to the assistant, from start to finish:
 *  1. read the user's profile, scans, routine and products from the database
 *  2. build the prompt (PromptBuilder)
 *  3. ask the AI (LlmService)
 *  4. save the question and answer in ChatHistory
 */
class AssistantChat(
    private val db: AppDatabase,
    private val llm: LlmService
) {
    /** How many earlier question/answer pairs the AI may see. */
    private val memoryPairs = 5

    suspend fun ask(message: String): LlmService.Result {
        val prepared = withContext(Dispatchers.IO) { prepare() }
            ?: return LlmService.Result.Failure("Please finish your profile setup first.")

        val result = llm.reply(prepared.systemPrompt, prepared.history, message)

        if (result is LlmService.Result.Success) {
            withContext(Dispatchers.IO) {
                db.chatHistoryDao().insert(
                    ChatHistory(
                        userId = prepared.userId,
                        message = message,
                        response = result.text,
                        timestamp = System.currentTimeMillis()
                    )
                )
            }
        }
        return result
    }

    /** Earlier conversation, oldest first, to show when the screen opens. */
    suspend fun loadHistory(limit: Int = 20): List<ChatHistory> = withContext(Dispatchers.IO) {
        val user = db.userDao().getCurrent() ?: return@withContext emptyList()
        db.chatHistoryDao().getForUser(user.id).takeLast(limit)
    }

    private class Prepared(
        val userId: Long,
        val systemPrompt: String,
        val history: List<LlmService.Turn>
    )

    private suspend fun prepare(): Prepared? {
        val user = db.userDao().getCurrent() ?: return null
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        val system = PromptBuilder.systemPrompt(
            user = user,
            latestScan = db.skinScanDao().getLatestReal(user.id),
            previousScan = db.skinScanDao().getPreviousReal(user.id),
            morning = db.routineDao().getSteps(user.id, Db.MORNING),
            night = db.routineDao().getSteps(user.id, Db.NIGHT),
            products = db.productDao().getForRoutine(user.id),
            today = today
        )

        val turns = db.chatHistoryDao().getForUser(user.id)
            .takeLast(memoryPairs)
            .flatMap {
                listOf(
                    LlmService.Turn(fromUser = true, text = it.message),
                    LlmService.Turn(fromUser = false, text = it.response)
                )
            }
        return Prepared(user.id, system, turns)
    }
}