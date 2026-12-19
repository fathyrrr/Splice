package com.splice.app.ui.navigation

import android.net.Uri

object SpliceRoutes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val SHARE_CAPTURE = "share_capture?url={url}"
    const val SLICER = "slicer?sourceUri={sourceUri}&title={title}&durationMs={durationMs}&format={format}"
    const val PLAYER = "player?uri={uri}&title={title}&subtitle={subtitle}&path={path}&isVideo={isVideo}"

    fun shareCapture(rawUrl: String): String =
        "share_capture?url=${Uri.encode(rawUrl)}"

    fun slicer(
        sourceUri: String,
        title: String,
        durationMs: Long = 0L,
        format: String = "MP3"
    ): String = "slicer?sourceUri=${Uri.encode(sourceUri)}&title=${Uri.encode(title)}&durationMs=$durationMs&format=$format"

    fun player(
        uri: String,
        title: String,
        subtitle: String,
        path: String,
        isVideo: Boolean
    ): String = "player?uri=${Uri.encode(uri)}&title=${Uri.encode(title)}&subtitle=${Uri.encode(subtitle)}&path=${Uri.encode(path)}&isVideo=$isVideo"
}
