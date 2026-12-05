package com.ricky.kanbu.ui.player

import android.content.Context
import androidx.compose.runtime.mutableStateOf
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider

/** Chromecast setup: Google's Default Media Receiver, so no receiver app of our own is needed. */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions =
        CastOptions.Builder().setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID).build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}

/** Shared between the player screen and MainActivity for picture-in-picture. */
object PipState {
    /** A video is on screen and playing: pressing Home should shrink it into a PiP window. */
    @Volatile var canEnter: Boolean = false
    val inPip = mutableStateOf(false)
}
