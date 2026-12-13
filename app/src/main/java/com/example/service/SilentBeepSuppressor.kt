package com.example.service

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/**
 * Suppresses Android's SpeechRecognizer start/stop chime on system, notification,
 * and brief recognition-transition music streams while keeping TTS replies audible.
 */
class SilentBeepSuppressor(context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var suppressed = false
    private var prevSystemMuted = false
    private var prevNotificationMuted = false
    private var musicMutedTemporarily = false
    private var prevMusicMuted = false

    private val unmuteMusicRunnable = Runnable {
        restoreMusicStreamOnly()
    }

    fun enableSilentMicWindow(suppressTransitionMusicChime: Boolean = true) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (!suppressed) {
                    prevSystemMuted = audioManager.isStreamMute(AudioManager.STREAM_SYSTEM)
                    prevNotificationMuted = audioManager.isStreamMute(AudioManager.STREAM_NOTIFICATION)
                    if (!prevSystemMuted) {
                        audioManager.adjustStreamVolume(
                            AudioManager.STREAM_SYSTEM,
                            AudioManager.ADJUST_MUTE,
                            0
                        )
                    }
                    if (!prevNotificationMuted) {
                        audioManager.adjustStreamVolume(
                            AudioManager.STREAM_NOTIFICATION,
                            AudioManager.ADJUST_MUTE,
                            0
                        )
                    }
                    suppressed = true
                }

                if (suppressTransitionMusicChime && !musicMutedTemporarily) {
                    prevMusicMuted = audioManager.isStreamMute(AudioManager.STREAM_MUSIC)
                    if (!prevMusicMuted) {
                        audioManager.adjustStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            AudioManager.ADJUST_MUTE,
                            0
                        )
                        musicMutedTemporarily = true
                    }
                }
                handler.removeCallbacks(unmuteMusicRunnable)
                handler.postDelayed(unmuteMusicRunnable, 360L)
            }
        }
    }

    fun restoreMusicStreamOnly() {
        handler.removeCallbacks(unmuteMusicRunnable)
        if (!musicMutedTemporarily) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !prevMusicMuted) {
                audioManager.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.ADJUST_UNMUTE,
                    0
                )
            }
            musicMutedTemporarily = false
        }
    }

    fun restoreAudioStreams() {
        restoreMusicStreamOnly()
        if (!suppressed) return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (!prevSystemMuted) {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_SYSTEM,
                        AudioManager.ADJUST_UNMUTE,
                        0
                    )
                }
                if (!prevNotificationMuted) {
                    audioManager.adjustStreamVolume(
                        AudioManager.STREAM_NOTIFICATION,
                        AudioManager.ADJUST_UNMUTE,
                        0
                    )
                }
            }
            suppressed = false
        }
    }
}
