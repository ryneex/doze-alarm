package com.dozealarm.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/**
 * Pauses any currently playing video/audio (Melolo, YouTube, Reels, etc.)
 * by briefly requesting AUDIOFOCUS_GAIN and releasing it shortly after.
 */
object MediaPauser {

    fun pauseActiveMedia(context: Context) {
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
            .build()

        val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attrs)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { }
            .build()

        val result = audioManager.requestAudioFocus(focusRequest)
        if (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
            Handler(Looper.getMainLooper()).postDelayed({
                audioManager.abandonAudioFocusRequest(focusRequest)
            }, 800L)
        }
    }
}
