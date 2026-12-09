package dev.scrcpydroid.core.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.scrcpydroid.core.scrcpy.ScrcpyClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import dev.scrcpydroid.core.scrcpy.ControlMessageWriter
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ClipboardSyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scrcpyClient: ScrcpyClient
) {
    companion object {
        private const val TAG = "ClipboardSyncManager"
    }

    private val clipboardManager: ClipboardManager? by lazy {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    }

    private data class PendingClip(val writer: ControlMessageWriter, val text: String)

    private var syncJob: Job? = null
    private var sendQueue: Channel<PendingClip>? = null
    @Volatile
    private var lastSyncedText: String? = null

    private val clipChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        syncCurrentLocalToRemote()
    }

    fun start(scope: CoroutineScope) {
        stop()

        val cm = clipboardManager ?: return
        try {
            cm.addPrimaryClipChangedListener(clipChangedListener)
        } catch (e: Exception) {
            Log.w(TAG, "Failed adding clip changed listener: ${e.message}")
        }

        lastSyncedText = null
        val queue = Channel<PendingClip>(Channel.CONFLATED)
        sendQueue = queue
        syncJob = scope.launch(Dispatchers.IO) {
            launch {
                for (clip in queue) {
                    if (scrcpyClient.getLastOptions()?.clipboardSync != true ||
                        clip.writer !== scrcpyClient.getControlWriter()
                    ) continue
                    try {
                        clip.writer.setClipboard(clip.text, paste = false)
                    } catch (error: java.io.IOException) {
                        Log.w(TAG, "Could not send clipboard to target", error)
                    }
                }
            }

            scrcpyClient.remoteClipboardFlow.collect { remoteText ->
                if (scrcpyClient.getLastOptions()?.clipboardSync != true) return@collect
                if (remoteText == lastSyncedText || remoteText.isBlank()) return@collect

                lastSyncedText = remoteText
                withContext(Dispatchers.Main) {
                    try {
                        val clip = ClipData.newPlainText("ScrcpyDroid", remoteText)
                        cm.setPrimaryClip(clip)
                    } catch (e: Exception) {
                        Log.w(TAG, "Failed setting local clip: ${e.message}")
                    }
                }
            }
        }
        syncCurrentLocalToRemote()
    }

    fun onResumeOrFocus() {
        syncCurrentLocalToRemote()
    }

    fun syncCurrentLocalToRemote() {
        if (scrcpyClient.getLastOptions()?.clipboardSync != true) return
        val writer = scrcpyClient.getControlWriter() ?: return
        val queue = sendQueue ?: return
        val cm = clipboardManager ?: return
        try {
            val clip = cm.primaryClip
            if (clip != null && clip.itemCount > 0) {
                val text = clip.getItemAt(0).coerceToText(context)?.toString() ?: ""
                if (text.isNotBlank() && text != lastSyncedText) {
                    if (queue.trySend(PendingClip(writer, text)).isSuccess) lastSyncedText = text
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed reading local clip: ${e.message}")
        }
    }

    fun stop() {
        try {
            clipboardManager?.removePrimaryClipChangedListener(clipChangedListener)
        } catch (_: Exception) {}
        sendQueue?.cancel()
        sendQueue = null
        syncJob?.cancel()
        syncJob = null
    }
}
