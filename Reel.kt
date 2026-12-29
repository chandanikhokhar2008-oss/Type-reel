package com.typereel

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.media.*
import android.net.Uri
import android.provider.MediaStore
import java.io.File
import kotlin.math.*

val ANIMS = listOf("Typewriter", "Kinetic Pop", "Bounce", "Glitch", "Fade Word", "Slide Up")
const val SECONDS = 5f

data class Reel(val text: String, val anim: String, val accent: Int, val speed: Float = 1.2f)

// Preview और export दोनों यही function इस्तेमाल करते हैं
fun drawReel(c: Canvas, w: Int, h: Int, r: Reel, time: Float) {
    c.drawColor(Color.rgb(12, 12, 20))
    val words = r.text.uppercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val line = min(w * 0.24f, h * 0.8f / words.size)
    var y = h / 2f - line * words.size / 2f + line * 0.8f
    var typed = (time * r.speed * 10).toInt()
    words.forEachIndexed { i, word ->
        p.textSize = line * 0.9f
        val tw = p.measureText(word)
        if (tw > w * 0.9f) p.textSize *= w * 0.9f / tw
        val color = if (i % 2 == 1) r.accent else Color.WHITE
        p.color = color
        p.setShadowLayer(w * 0.03f, 0f, 0f, r.accent)
        val t = ((time * r.speed - i * 0.4f) / 0.5f).coerceIn(0f, 1f)
        var x = w / 2f
        var dy = 0f
        var scale = 1f
        var shown = word
        when (r.anim) {
            "Typewriter" -> { shown = word.take(max(0, typed)); typed -= word.length }
            "Kinetic Pop" -> scale = if (t < 0.7f) t / 0.7f * 1.2f else 1.2f - (t - 0.7f) / 0.3f * 0.2f
            "Bounce" -> dy = -abs(cos(t * 3 * PI.toFloat() / 2)) * (1 - t) * line * 2
            "Fade Word" -> p.alpha = (t * 255).toInt()
            "Slide Up" -> { dy = (1 - t) * h * 0.6f }
            "Glitch" -> if ((time * 12).toInt() % 5 == 0) {
                p.color = Color.CYAN; c.drawText(word, x - w * 0.02f, y, p)
                p.color = Color.MAGENTA; c.drawText(word, x + w * 0.02f, y, p)
                p.color = color; x += w * 0.008f
            }
        }
        val visible = r.anim == "Typewriter" || r.anim == "Glitch" || t > 0f
        if (visible) {
            c.save()
            c.scale(scale, scale, x, y - line * 0.3f)
            c.drawText(shown, x, y + dy, p)
            c.restore()
        }
        y += line
    }
}

// MP4 बनाता है (बिना audio) और Movies/TypeReel में save करता है
fun exportReel(ctx: Context, reel: Reel, w: Int, h: Int): Uri {
    val fps = 30
    val file = File(ctx.cacheDir, "reel.mp4")
    val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, w, h).apply {
        setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
        setInteger(MediaFormat.KEY_BIT_RATE, w * h * 6)
        setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }
    val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    var muxer: MediaMuxer? = null
    try {
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val surface = codec.createInputSurface()
        codec.start()
        val mux = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        muxer = mux
        val info = MediaCodec.BufferInfo()
        var track = -1
        var written = 0L
        fun drain(end: Boolean) {
            while (true) {
                val id = codec.dequeueOutputBuffer(info, 10_000)
                if (id == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!end) return }
                else if (id == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = mux.addTrack(codec.outputFormat); mux.start()
                } else if (id >= 0) {
                    if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
                    if (info.size > 0) {
                        info.presentationTimeUs = written++ * 1_000_000L / fps
                        mux.writeSampleData(track, codec.getOutputBuffer(id)!!, info)
                    }
                    codec.releaseOutputBuffer(id, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                }
            }
        }
        for (f in 0 until (SECONDS * fps).toInt()) {
            val c = surface.lockHardwareCanvas()
            drawReel(c, w, h, reel, f / fps.toFloat())
            surface.unlockCanvasAndPost(c)
            drain(false)
            Thread.sleep(1000L / fps)
        }
        codec.signalEndOfInputStream()
        drain(true)
        mux.stop()
        surface.release()
    } finally {
        codec.release()
        muxer?.release()
    }
    val values = ContentValues().apply {
        put(MediaStore.Video.Media.DISPLAY_NAME, "TypeReel_${System.currentTimeMillis()}.mp4")
        put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/TypeReel")
    }
    val uri = ctx.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)!!
    ctx.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
    return uri
}
