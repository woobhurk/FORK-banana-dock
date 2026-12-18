package com.car.dockbar.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.MainThread
import androidx.core.content.ContextCompat
import com.car.dockbar.media.CabinVolume.Channel
import com.car.dockbar.media.CabinVolume.Level
import com.car.dockbar.util.Logx

/** Dock 和状态栏共享一次音量监听和后台轮询；广播只触发回读，不携带可信状态。 */
@MainThread
internal object VolumeEvents {
    private const val ACTION = "android.media.VOLUME_CHANGED_ACTION"
    private const val STREAM = "android.media.EXTRA_VOLUME_STREAM_TYPE"
    private const val NO_EXTRA = Int.MIN_VALUE
    private const val POLL_INTERVAL_MS = 2500L

    private val main = Handler(Looper.getMainLooper())
    private val listeners = mutableSetOf<(Channel, Level, Long) -> Unit>()
    private val consumers = mutableSetOf<Any>()
    @Volatile private var active: Session? = null

    fun addListener(listener: (Channel, Level, Long) -> Unit) { listeners += listener }
    fun removeListener(listener: (Channel, Level, Long) -> Unit) { listeners -= listener }

    fun start(ctx: Context, consumer: Any) {
        consumers.add(consumer)
        if (active != null) return
        val session = Session(ctx.applicationContext)
        active = session
        session.start()
    }

    fun stop(consumer: Any) {
        if (!consumers.remove(consumer) || consumers.isNotEmpty()) return
        val session = active ?: return
        active = null
        session.stop()
    }

    private class StreamRead(val channel: Channel) {
        var queued = false
        var pending = false
    }

    private class Session(private val ctx: Context) {
        private val thread = HandlerThread("dock-volume").apply { start() }
        private val worker = Handler(thread.looper)
        private var registered = false
        private val poll = object : Runnable {
            override fun run() {
                if (active !== this@Session) return
                runCatching { CabinVolume.read(ctx, CabinVolume.MEDIA) }
                    .onFailure { Logx.e("音量刷新异常", it) }
                if (active === this@Session) worker.postDelayed(this, POLL_INTERVAL_MS)
            }
        }
        private val reads = CabinVolume.channels.associate { it.stream to StreamRead(it) }
        private val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != ACTION || isInitialStickyBroadcast || active !== this@Session) return
                val stream = runCatching { intent.getIntExtra(STREAM, NO_EXTRA) }.getOrNull() ?: return
                val read = reads[stream] ?: return
                if (!hasConsumer(read.channel)) return
                if (read.queued) read.pending = true else queue(read)
            }
        }

        fun start() {
            // 系统或厂商进程可能在本进程外发送；忽略广播携带的音量值。
            registered = runCatching {
                ContextCompat.registerReceiver(ctx, receiver, IntentFilter(ACTION), ContextCompat.RECEIVER_EXPORTED)
            }.onFailure {
                Logx.w("音量事件注册失败，继续使用轮询：${it.javaClass.simpleName}")
            }.isSuccess
            worker.post(poll)
        }

        fun stop() {
            worker.removeCallbacksAndMessages(null)
            thread.quitSafely()
            if (registered) {
                runCatching { ctx.unregisterReceiver(receiver) }.onFailure {
                    Logx.w("音量事件撤销失败，已忽略旧回调：${it.javaClass.simpleName}")
                }
            }
        }

        private fun hasConsumer(channel: Channel): Boolean = channel == CabinVolume.MEDIA || listeners.isNotEmpty()

        private fun queue(read: StreamRead) {
            // 每路最多一个在途回读，期间的新通知合并为一次后续回读。
            read.pending = false
            read.queued = worker.post {
                if (active !== this) return@post
                val sampledAt = SystemClock.elapsedRealtimeNanos()
                val level = CabinVolume.readEventLevel(ctx, read.channel)
                main.post applySample@{
                    if (active !== this) return@applySample
                    if (level != null) {
                        if (read.channel == CabinVolume.MEDIA) CabinVolume.publishMediaEvent(level, sampledAt)
                        listeners.forEach { it(read.channel, level, sampledAt) }
                    }
                    read.queued = false
                    if (read.pending && hasConsumer(read.channel)) queue(read)
                }
            }
        }
    }
}
