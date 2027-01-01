package com.vidora.player

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import java.util.Locale
import android.widget.TextView
import androidx.activity.ComponentActivity
import java.io.File

class PrivateVaultActivity :
    ComponentActivity() {

    private lateinit var folder: File

    private var authenticated = false

    override fun attachBaseContext(
        newBase: android.content.Context
    ) {
        super.attachBaseContext(
            VidoraThemeManager.wrap(
                VidoraLocaleManager.apply(newBase)
            )
        )
    }

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {
        super.onCreate(
            savedInstanceState
        )

        folder =
            File(
                filesDir,
                "private_videos"
            )

        if (!folder.exists()) {
            folder.mkdirs()
        }

        showPassword()
    }

    private fun legacyPassword(): String? {
        return getSharedPreferences(
            "vidora_private",
            MODE_PRIVATE
        ).getString("password", null)
    }

    private fun clearLegacyPassword() {
        getSharedPreferences(
            "vidora_private",
            MODE_PRIVATE
        ).edit().remove("password").apply()
    }

    private fun showPassword() {

        // The password used to be stored in plain text. It now
        // goes through SecureStorage (AndroidKeyStore AES-GCM);
        // an existing plain-text password is migrated on the
        // first successful entry and then erased.
        val hasPassword =
            SecureStorage.hasPassword(this) ||
                !legacyPassword().isNullOrEmpty()

        fun passwordInput(hintText: String) =
            android.widget.EditText(this).apply {
                hint = hintText
                inputType =
                    android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            }

        val input = passwordInput(
            if (hasPassword) "رمز ورود" else "رمز جدید"
        )

        // Confirm field when creating: a typo here used to lock
        // the vault forever with an unknown password.
        val confirmInput =
            if (hasPassword) null
            else passwordInput("تکرار رمز جدید")

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (24 * resources.displayMetrics.density).toInt()
            setPadding(padding, 0, padding, 0)
            addView(input)
            confirmInput?.let { addView(it) }
        }

        AlertDialog.Builder(this)
            .setTitle(
                if (hasPassword) {
                    "پوشه خصوصی"
                } else {
                    "ساخت رمز پوشه خصوصی"
                }
            )
            .setMessage(
                if (hasPassword) {
                    "رمز را وارد کنید."
                } else {
                    "یک رمز برای پوشه خصوصی انتخاب کنید."
                }
            )
            .setView(container)
            // Cancelling used to dismiss the dialog and leave a
            // blank screen with no way forward.
            .setCancelable(false)
            .setNegativeButton("لغو") { _, _ -> finish() }
            .setPositiveButton("ورود", null)
            .create()
            .apply {
                setOnShowListener {
                    getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener {

                            val password =
                                input.text.toString()

                            if (password.length < 4) {
                                input.error =
                                    "رمز باید حداقل ۴ کاراکتر باشد."
                                return@setOnClickListener
                            }

                            if (!hasPassword) {

                                if (confirmInput != null &&
                                    confirmInput.text.toString() != password
                                ) {
                                    confirmInput.error =
                                        "تکرار رمز یکسان نیست."
                                    return@setOnClickListener
                                }

                                runCatching {
                                    SecureStorage.savePassword(
                                        this@PrivateVaultActivity,
                                        password
                                    )
                                }.onFailure {
                                    Toast.makeText(
                                        this@PrivateVaultActivity,
                                        "ساخت رمز انجام نشد.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    return@setOnClickListener
                                }

                                clearLegacyPassword()
                                authenticated = true
                                dismiss()
                                openVault()

                            } else {

                                val secureOk =
                                    SecureStorage.hasPassword(
                                        this@PrivateVaultActivity
                                    ) && SecureStorage.verifyPassword(
                                        this@PrivateVaultActivity,
                                        password
                                    )

                                val legacy = legacyPassword()
                                val legacyOk =
                                    !legacy.isNullOrEmpty() &&
                                        legacy == password

                                if (secureOk || legacyOk) {

                                    if (legacyOk && !secureOk) {
                                        // Migrate plain text to
                                        // encrypted storage.
                                        runCatching {
                                            SecureStorage.savePassword(
                                                this@PrivateVaultActivity,
                                                password
                                            )
                                        }
                                    }
                                    clearLegacyPassword()
                                    authenticated = true
                                    dismiss()
                                    openVault()

                                } else {
                                    // Keep the dialog open for
                                    // another try instead of
                                    // dropping to a blank screen.
                                    input.error = "رمز اشتباه است."
                                    input.text.clear()
                                }
                            }
                        }
                }
            }
            .show()
    }

    override fun onResume() {
        super.onResume()
        // Refresh after returning from the player / picker.
        if (authenticated) {
            openVault()
        }
    }

    private fun openVault() {

        val root =
            LinearLayout(this).apply {

                orientation =
                    LinearLayout.VERTICAL

                gravity =
                    Gravity.CENTER_HORIZONTAL

                setPadding(
                    24,
                    24,
                    24,
                    24
                )

                setBackgroundColor(
                    getColor(
                        R.color.vidora_background
                    )
                )
            }

        val title =
            TextView(this).apply {

                text =
                    "🔒 پوشه خصوصی Vidora"

                textSize =
                    23f

                setTextColor(
                    getColor(
                        R.color.vidora_text
                    )
                )

                setPadding(
                    0,
                    20,
                    0,
                    20
                )
            }

        root.addView(title)

        val add =
            Button(this).apply {

                text =
                    "➕ افزودن ویدئو"

                isAllCaps =
                    false

                setOnClickListener {

                    startActivityForResult(
                        Intent(
                            Intent.ACTION_OPEN_DOCUMENT
                        ).apply {

                            type =
                                "video/*"

                            addCategory(
                                Intent.CATEGORY_OPENABLE
                            )
                        },
                        REQUEST_PICK
                    )
                }
            }

        root.addView(add)

        val files =
            folder.listFiles()
                ?.filter { it.isFile }
                ?.sortedBy {
                    it.name.lowercase(Locale.ROOT)
                }
                .orEmpty()

        files.forEach { file ->

            val button =
                Button(this).apply {

                    text =
                        "▶ ${file.name}"

                    isAllCaps =
                        false

                    setOnClickListener {

                        val uri =
                            android.net.Uri
                                .fromFile(file)

                        startActivity(
                            Intent(
                                this@PrivateVaultActivity,
                                PlayerActivity::class.java
                            ).apply {

                                putExtra(
                                    PlayerActivity.EXTRA_VIDEO_URI,
                                    uri.toString()
                                )

                                putExtra(
                                    PlayerActivity.EXTRA_VIDEO_NAME,
                                    file.name
                                )
                            }
                        )
                    }

                    setOnLongClickListener {

                        AlertDialog.Builder(
                            this@PrivateVaultActivity
                        )
                            .setTitle(
                                file.name
                            )
                            .setItems(
                                arrayOf(
                                    "حذف"
                                )
                            ) { _, _ ->

                                if (!file.delete()) {
                                    Toast.makeText(
                                        this@PrivateVaultActivity,
                                        "حذف ویدئو انجام نشد.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }

                                openVault()
                            }
                            .show()

                        true
                    }
                }

            root.addView(button)
        }

        // Scrollable: with many videos the list used to run
        // off the bottom of the screen with no way to reach it.
        setContentView(
            ScrollView(this).apply {
                setBackgroundColor(
                    getColor(R.color.vidora_background)
                )
                addView(root)
            }
        )
    }

    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {

        super.onActivityResult(
            requestCode,
            resultCode,
            data
        )

        if (
            requestCode != REQUEST_PICK ||
            resultCode != RESULT_OK
        ) {
            return
        }

        val uri = data?.data ?: return

        Toast.makeText(
            this,
            "در حال انتقال ویدئو...",
            Toast.LENGTH_SHORT
        ).show()

        // Copying a large video on the main thread froze the UI
        // (ANR). Do it in the background and report the result.
        Thread {

            var destination: File? = null

            val success = try {

                val input = contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("no stream")

                input.use { stream ->

                    // Keep the original name/extension instead of
                    // renaming everything to video_<time>.mp4,
                    // which also mislabelled mkv/webm files.
                    val displayName = queryDisplayName(uri)
                    val safeName = sanitizeFileName(displayName)
                    destination = uniqueFile(safeName)

                    destination!!.outputStream().use { output ->
                        stream.copyTo(output, 1024 * 1024)
                    }
                }

                true

            } catch (_: Exception) {

                // Do not leave a half-copied file in the vault.
                destination?.delete()
                false
            }

            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (success) {
                    openVault()
                } else {
                    Toast.makeText(
                        this,
                        "انتقال ویدئو انجام نشد.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }.start()
    }

    private fun queryDisplayName(uri: android.net.Uri): String? {
        return try {
            contentResolver.query(
                uri,
                arrayOf(
                    android.provider.MediaStore.MediaColumns.DISPLAY_NAME
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun sanitizeFileName(name: String?): String {
        val cleaned = name
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.replace(Regex("[\\/:*?\"<>|]"), "_")
            ?.trim('.', ' ')
            .orEmpty()

        return cleaned.ifBlank {
            "video_${System.currentTimeMillis()}.mp4"
        }
    }

    private fun uniqueFile(name: String): File {
        var candidate = File(folder, name)
        if (!candidate.exists()) return candidate

        val base = name.substringBeforeLast('.', name)
        val extension = name.substringAfterLast('.', "")
        var counter = 1
        while (candidate.exists()) {
            val next = if (extension.isBlank()) {
                "${base}_$counter"
            } else {
                "${base}_$counter.$extension"
            }
            candidate = File(folder, next)
            counter++
        }
        return candidate
    }

    companion object {

        private const val REQUEST_PICK =
            9001
    }
}
