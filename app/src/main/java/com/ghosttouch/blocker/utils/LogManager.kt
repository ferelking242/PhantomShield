package com.ghosttouch.blocker.utils

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Centralized logging manager that captures all app logs
 * and makes them available for in-app viewing
 */
object LogManager {
    
    enum class LogLevel {
        DEBUG, INFO, WARN, ERROR
    }
    
    data class LogEntry(
        val timestamp: Long,
        val level: LogLevel,
        val tag: String,
        val message: String
    ) {
        fun format(): String {
            val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date(timestamp))
            val levelStr = level.name.first()
            return "$time $levelStr/$tag: $message"
        }
    }
    
    private const val MAX_LOG_ENTRIES = 1000
    private val logQueue = ConcurrentLinkedQueue<LogEntry>()
    
    private val _logsFlow = MutableStateFlow<List<LogEntry>>(emptyList())
    val logsFlow: StateFlow<List<LogEntry>> = _logsFlow.asStateFlow()
    
    private fun addLog(level: LogLevel, tag: String, message: String) {
        val entry = LogEntry(
            timestamp = System.currentTimeMillis(),
            level = level,
            tag = tag,
            message = message
        )
        
        logQueue.offer(entry)
        
        // Remove oldest entries if we exceed max size
        while (logQueue.size > MAX_LOG_ENTRIES) {
            logQueue.poll()
        }
        
        // Update flow
        _logsFlow.value = logQueue.toList()
    }
    
    fun d(tag: String, message: String) {
        Log.d(tag, message)
        addLog(LogLevel.DEBUG, tag, message)
    }
    
    fun i(tag: String, message: String) {
        Log.i(tag, message)
        addLog(LogLevel.INFO, tag, message)
    }
    
    fun w(tag: String, message: String) {
        Log.w(tag, message)
        addLog(LogLevel.WARN, tag, message)
    }
    
    fun e(tag: String, message: String, throwable: Throwable? = null) {
        Log.e(tag, message, throwable)
        val fullMessage = if (throwable != null) {
            "$message\n${throwable.stackTraceToString()}"
        } else {
            message
        }
        addLog(LogLevel.ERROR, tag, fullMessage)
    }
    
    fun clear() {
        logQueue.clear()
        _logsFlow.value = emptyList()
    }
    
    fun getAllLogs(): List<LogEntry> = logQueue.toList()
    
    fun getFilteredLogs(
        minLevel: LogLevel = LogLevel.DEBUG,
        tag: String? = null
    ): List<LogEntry> {
        val levelPriority = mapOf(
            LogLevel.DEBUG to 0,
            LogLevel.INFO to 1,
            LogLevel.WARN to 2,
            LogLevel.ERROR to 3
        )
        
        val minPriority = levelPriority[minLevel] ?: 0
        
        return logQueue.filter { entry ->
            val levelMatches = (levelPriority[entry.level] ?: 0) >= minPriority
            val tagMatches = tag == null || entry.tag.contains(tag, ignoreCase = true)
            levelMatches && tagMatches
        }
    }
    
    fun exportLogsAsString(): String {
        return buildString {
            appendLine("Ghost Touch Blocker - Logs Export")
            appendLine("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())}")
            appendLine("=" * 80)
            appendLine()
            
            getAllLogs().forEach { entry ->
                appendLine(entry.format())
            }
        }
    }
    
    private operator fun String.times(count: Int): String = this.repeat(count)
}

