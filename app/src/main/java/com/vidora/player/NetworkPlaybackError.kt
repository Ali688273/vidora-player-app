package com.vidora.player

import android.content.Context
import androidx.media3.common.PlaybackException

object NetworkPlaybackError {

    fun message(
        context: Context,
        error: PlaybackException
    ): String {
        val persian = VidoraLanguageManager.isPersian(context)
        return message(error, persian)
    }

    fun message(
        error: PlaybackException
    ): String {
        return message(error, persian = true)
    }

    private fun message(
        error: PlaybackException,
        persian: Boolean
    ): String {

        fun text(fa: String, en: String) = if (persian) fa else en

        return when (
            error.errorCode
        ) {

            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
                text(
                    "اتصال اینترنت برقرار نیست.",
                    "No internet connection."
                )

            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
                text(
                    "سرور ویدیو پاسخ مناسبی نداد.",
                    "The video server did not respond properly."
                )

            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                text(
                    "ویدیو پیدا نشد.",
                    "Video not found."
                )

            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED ->
                text(
                    "این لینک امن نیست و قابل پخش نیست.",
                    "This link is not secure and cannot be played."
                )

            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED ->
                text(
                    "فرمت ویدیو قابل پخش نیست.",
                    "This video format cannot be played."
                )

            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ->
                text(
                    "این دستگاه توان پخش این ویدیو را ندارد.",
                    "This device cannot play this video."
                )

            PlaybackException.ERROR_CODE_DRM_SCHEME_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DRM_PROVISIONING_FAILED,
            PlaybackException.ERROR_CODE_DRM_CONTENT_ERROR,
            PlaybackException.ERROR_CODE_DRM_LICENSE_ACQUISITION_FAILED,
            PlaybackException.ERROR_CODE_DRM_DISALLOWED_OPERATION,
            PlaybackException.ERROR_CODE_DRM_SYSTEM_ERROR,
            PlaybackException.ERROR_CODE_DRM_DEVICE_REVOKED,
            PlaybackException.ERROR_CODE_DRM_LICENSE_EXPIRED ->
                text(
                    "این ویدیو محافظت‌شده است و قابل پخش نیست.",
                    "This video is protected and cannot be played."
                )

            // Never show ExoPlayer's raw English/technical message to the user.
            else ->
                text(
                    "خطا در پخش ویدیو.",
                    "Video playback error."
                )
        }
    }
}
