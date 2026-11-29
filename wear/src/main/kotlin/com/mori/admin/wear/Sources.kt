package com.mori.admin.wear

import android.content.Context

/** The data source of the tile and the complication: the real data whenever the build can reach it (as the app). */
object Sources {
    @Suppress("UNUSED_PARAMETER")
    fun usesFirebase(context: Context): Boolean = FirebaseSource.available

    /** A fresh summary from the source in use, kept for next time; throws when it cannot be read. */
    suspend fun fresh(context: Context, api: AdminApi): Summary =
        if (usesFirebase(context)) FirebaseSource(context).summary().also { api.remember(it) }
        else if (api.isConnected) api.summary()
        else throw AdminError.Session
}
