package com.vidora.player

import android.Manifest
import android.app.AlertDialog
import android.app.RecoverableSecurityException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

import androidx.activity.ComponentActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var videoContainer: LinearLayout
    private lateinit var countText: TextView
    private lateinit var searchInput: EditText
    private lateinit var sortButton: Button
    private lateinit var viewModeButton: Button
    private lateinit var backFolderButton: Button
    private lateinit var locationText: TextView
    private var homeTab = HomeTab.FOLDERS
    private enum class HomeTab { FOLDERS, ALL, FAVORITES, HISTORY }

    private val allVideos =
        mutableListOf<VideoItem>()

    // Folder identity is the MediaStore bucket id when available:
    // two different folders can share one display name (e.g.
    // internal "Camera" and SD-card "Camera") and used to merge.
    private var currentFolderKey: String? = null
    private var currentFolderName: String? = null

    private var suppressSearchCallback = false
    private var loadGeneration = 0
    private var isLoadingVideos = false
    private var skipNextResumeLoad = false
    private var pendingRenameUri: Uri? = null
    private var pendingRenameName: String? = null

    private var sortMode =
        SortMode.LAST_ACCESS

    private var gridMode =
        false

    private enum class SortMode {
        LAST_ACCESS,
        NAME,
        SIZE,
        FAVORITES
    }

    private val permissionRequestCode =
        7001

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

        setContentView(
            R.layout.activity_main
        )

        videoContainer =
            findViewById(
                R.id.videoContainer
            )

        countText =
            findViewById(
                R.id.countText
            )

        searchInput =
            findViewById(
                R.id.searchInput
            )

        sortButton =
            findViewById(
                R.id.sortButton
            )

        viewModeButton =
            findViewById(
                R.id.viewModeButton
            )

        backFolderButton =
            findViewById(
                R.id.backFolderButton
            )

        locationText =
            findViewById(
                R.id.locationText
            )

        VidoraLocaleManager.applyDirection(
            window.decorView,
            this
        )

        loadSavedDisplayMode()

        restoreScreenState(
            savedInstanceState
        )

        setupSearch()

        sortButton.setOnClickListener {
            showSortMenu()
        }

        viewModeButton.setOnClickListener {
            gridMode = !gridMode
            saveDisplayMode()
            updateViewModeButton()
            displayVideos()
        }

        backFolderButton.setOnClickListener {
            openRoot()
        }

        updateViewModeButton()
        updateSortButton()
        setupHomeTabs()
        AdsManager.initialize(this)
        AdsManager.loadBanner(this, findViewById(R.id.bannerContainer))
        findViewById<Button>(R.id.rewardButton).setOnClickListener {
            AdsManager.showRewarded(this) {
                findViewById<View>(R.id.bannerContainer).visibility = View.GONE
                Toast.makeText(this, t("بنر ۳۰ دقیقه حذف شد 🎁"), Toast.LENGTH_LONG).show()
            }
        }

        // onResume follows onCreate immediately and used to run
        // the whole MediaStore query + rebuild a second time.
        skipNextResumeLoad = true

        if (hasVideoPermission()) {
            loadVideos()
        } else {
            requestVideoPermission()
        }
    }

    private fun setupHomeTabs() {
        val tabs = listOf(
            R.id.tabFolders to HomeTab.FOLDERS,
            R.id.tabAll to HomeTab.ALL,
            R.id.tabFavorites to HomeTab.FAVORITES,
            R.id.tabHistory to HomeTab.HISTORY
        )
        fun paint() {
            tabs.forEach { (id, tab) ->
                val button = findViewById<Button>(id)
                button.setBackgroundResource(
                    if (tab == homeTab) R.drawable.bg_tab_selected else R.drawable.bg_tab_unselected
                )
                button.setTextColor(
                    if (tab == homeTab) android.graphics.Color.WHITE
                    else getColor(R.color.vidora_text)
                )
                button.elevation = if (tab == homeTab) dp(8).toFloat() else dp(2).toFloat()
            }
        }
        tabs.forEach { (id, tab) ->
            findViewById<Button>(id).setOnClickListener {
                homeTab = tab
                currentFolderKey = null
                currentFolderName = null
                paint()
                displayVideos()
            }
        }
        findViewById<Button>(R.id.tabOnline).setOnClickListener { openOnlinePlayer(it) }
        paint()
    }

    private fun displayVideoList(videos: List<VideoItem>, title: String, empty: String) {
        locationText.text = title
        backFolderButton.visibility = View.GONE
        countText.text = videoCountText(videos.size)
        if (videos.isEmpty()) { showEmptyMessage(empty); return }
        if (gridMode) displayGrid(videos) else videos.forEach { addVideoItem(it, false) }
    }

    override fun onBackPressed() {

        if (currentFolderName != null) {
            openRoot()
            return
        }

        super.onBackPressed()
    }

    private fun t(
        text: String
    ): String {

        return VidoraTextTranslator.translate(
            this,
            text
        )
    }

    fun openOnlinePlayer(
        view: View
    ) {

        startActivity(
            Intent(
                this,
                OnlineVideoActivity::class.java
            )
        )
    }

    fun openVidoraSettings(
        view: View
    ) {

        startActivity(
            Intent(
                this,
                SettingsActivity::class.java
            )
        )
    }

    fun openPrivateVault(
        view: View
    ) {

        startActivity(
            Intent(
                this,
                PrivateVaultActivity::class.java
            )
        )
    }

    private fun restoreScreenState(
        savedInstanceState: Bundle?
    ) {

        if (savedInstanceState == null) {
            return
        }

        currentFolderName =
            savedInstanceState.getString(
                KEY_CURRENT_FOLDER
            )

        currentFolderKey =
            savedInstanceState.getString(
                KEY_CURRENT_FOLDER_KEY
            )

        val savedTab =
            savedInstanceState.getInt(
                KEY_HOME_TAB,
                HomeTab.FOLDERS.ordinal
            )

        homeTab =
            HomeTab.entries.getOrElse(savedTab) {
                HomeTab.FOLDERS
            }

        val savedSort =
            savedInstanceState.getInt(
                KEY_SORT_MODE,
                SortMode.LAST_ACCESS.ordinal
            )

        sortMode =
            SortMode.entries.getOrElse(
                savedSort
            ) {
                SortMode.LAST_ACCESS
            }

        val savedSearch =
            savedInstanceState.getString(
                KEY_SEARCH_TEXT
            )

        if (!savedSearch.isNullOrEmpty()) {
            searchInput.setText(
                savedSearch
            )
        }
    }

    override fun onSaveInstanceState(
        outState: Bundle
    ) {

        outState.putString(
            KEY_CURRENT_FOLDER,
            currentFolderName
        )

        outState.putString(
            KEY_CURRENT_FOLDER_KEY,
            currentFolderKey
        )

        outState.putInt(
            KEY_HOME_TAB,
            homeTab.ordinal
        )

        outState.putInt(
            KEY_SORT_MODE,
            sortMode.ordinal
        )

        outState.putString(
            KEY_SEARCH_TEXT,
            searchInput.text.toString()
        )

        super.onSaveInstanceState(
            outState
        )
    }

    private fun loadSavedDisplayMode() {

        gridMode =
            getSharedPreferences(
                DISPLAY_PREFS,
                MODE_PRIVATE
            )
                .getBoolean(
                    KEY_GRID_MODE,
                    false
                )
    }

    private fun saveDisplayMode() {

        getSharedPreferences(
            DISPLAY_PREFS,
            MODE_PRIVATE
        )
            .edit()
            .putBoolean(
                KEY_GRID_MODE,
                gridMode
            )
            .apply()
    }

    private fun updateViewModeButton() {

        viewModeButton.text =
            if (gridMode) {
                "☰"
            } else {
                "▦"
            }

        viewModeButton.contentDescription =
            if (gridMode) {
                t("نمایش فهرستی")
            } else {
                t("نمایش شبکه‌ای")
            }
    }

    private fun updateSortButton() {

        sortButton.text =
            when (sortMode) {

                SortMode.LAST_ACCESS ->
                    t("جدیدترین")

                SortMode.NAME ->
                    t("نام")

                SortMode.SIZE ->
                    t("حجم")

                SortMode.FAVORITES ->
                    t("علاقه‌مندی‌ها")
            }
    }

    private fun clearSearchSilently() {
        // Clearing the text fired the watcher (full rebuild +
        // thumbnail reload) and then the caller rebuilt again.
        suppressSearchCallback = true
        searchInput.text.clear()
        suppressSearchCallback = false
    }

    private fun setupSearch() {

        searchInput.hint =
            if (
                VidoraLanguageManager.isPersian(
                    this
                )
            ) {
                "جستجوی ویدئو"
            } else {
                "Search videos"
            }

        searchInput.contentDescription =
            searchInput.hint

        searchInput.addTextChangedListener(
            object : TextWatcher {

                override fun beforeTextChanged(
                    s: CharSequence?,
                    start: Int,
                    count: Int,
                    after: Int
                ) {
                }

                override fun onTextChanged(
                    s: CharSequence?,
                    start: Int,
                    before: Int,
                    count: Int
                ) {
                    if (!suppressSearchCallback) {
                        displayVideos()
                    }
                }

                override fun afterTextChanged(
                    s: Editable?
                ) {
                }
            }
        )
    }

    private fun hasVideoPermission(): Boolean {

        return ContextCompat.checkSelfPermission(
            this,
            requiredVideoPermission()
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestVideoPermission() {

        ActivityCompat.requestPermissions(
            this,
            arrayOf(
                requiredVideoPermission()
            ),
            permissionRequestCode
        )
    }

    private fun requiredVideoPermission(): String {

        return if (
            Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.TIRAMISU
        ) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {

        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (
            requestCode ==
            permissionRequestCode
        ) {

            if (
                grantResults.isNotEmpty() &&
                grantResults[0] ==
                PackageManager.PERMISSION_GRANTED
            ) {

                loadVideos()

            } else {

                countText.text =
                    t(
                        "مجوز دسترسی به ویدئوها داده نشد."
                    )
            }
        }
    }

    private fun loadVideos() {

        if (!hasVideoPermission()) {
            return
        }

        // Query MediaStore off the main thread: with many videos
        // this froze the home screen on every resume. A generation
        // counter drops results from superseded loads.
        val generation = ++loadGeneration
        isLoadingVideos = true
        if (allVideos.isEmpty()) {
            displayVideos()
        }

        val showHidden = VidoraSettings.showHidden(this)
        val fallbackName = t("ویدئو")
        val fallbackFolder = t("سایر")
        val appContext = applicationContext

        Thread {

            val loaded = mutableListOf<VideoItem>()
            var failed = false

            try {

                val collection =
                    if (
                        Build.VERSION.SDK_INT >=
                        Build.VERSION_CODES.Q
                    ) {
                        MediaStore.Video.Media
                            .getContentUri(
                                MediaStore.VOLUME_EXTERNAL
                            )
                    } else {
                        MediaStore.Video.Media
                            .EXTERNAL_CONTENT_URI
                    }

                val projection = mutableListOf(
                    MediaStore.Video.Media._ID,
                    MediaStore.Video.Media.DISPLAY_NAME,
                    MediaStore.Video.Media.DURATION,
                    MediaStore.Video.Media.SIZE,
                    MediaStore.Video.Media.DATE_ADDED,
                    MediaStore.Video.Media.BUCKET_DISPLAY_NAME
                )

                // BUCKET_ID only exists as a column from API 29.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    projection.add(MediaStore.Video.Media.BUCKET_ID)
                }

                appContext.contentResolver.query(
                    collection,
                    projection.toTypedArray(),
                    null,
                    null,
                    "${MediaStore.Video.Media.DATE_ADDED} DESC"
                )?.use { cursor ->

                    val idColumn = cursor.getColumnIndexOrThrow(
                        MediaStore.Video.Media._ID
                    )
                    val nameColumn = cursor.getColumnIndexOrThrow(
                        MediaStore.Video.Media.DISPLAY_NAME
                    )
                    val durationColumn = cursor.getColumnIndexOrThrow(
                        MediaStore.Video.Media.DURATION
                    )
                    val sizeColumn = cursor.getColumnIndexOrThrow(
                        MediaStore.Video.Media.SIZE
                    )
                    val dateColumn = cursor.getColumnIndexOrThrow(
                        MediaStore.Video.Media.DATE_ADDED
                    )
                    val folderColumn = cursor.getColumnIndex(
                        MediaStore.Video.Media.BUCKET_DISPLAY_NAME
                    )
                    val bucketIdColumn = cursor.getColumnIndex(
                        MediaStore.Video.Media.BUCKET_ID
                    )

                    while (cursor.moveToNext()) {

                        val id = cursor.getLong(idColumn)

                        val uri = Uri.withAppendedPath(
                            collection,
                            id.toString()
                        )

                        if (
                            HiddenVideoManager.isHidden(
                                appContext,
                                uri
                            ) && !showHidden
                        ) {
                            continue
                        }

                        val folderName =
                            if (folderColumn >= 0) {
                                cursor.getString(folderColumn)
                                    ?: fallbackFolder
                            } else {
                                fallbackFolder
                            }.ifBlank { fallbackFolder }

                        val folderKey =
                            if (bucketIdColumn >= 0 &&
                                !cursor.isNull(bucketIdColumn)
                            ) {
                                "bucket:" +
                                    cursor.getLong(bucketIdColumn)
                            } else {
                                "name:$folderName"
                            }

                        loaded.add(
                            VideoItem(
                                uri = uri,
                                name = cursor.getString(nameColumn)
                                    ?: fallbackName,
                                duration = cursor
                                    .getLong(durationColumn)
                                    .coerceAtLeast(0L),
                                size = cursor
                                    .getLong(sizeColumn)
                                    .coerceAtLeast(0L),
                                dateAdded = cursor.getLong(dateColumn),
                                folderName = folderName,
                                folderKey = folderKey
                            )
                        )
                    }
                }

            } catch (_: Exception) {
                // Permission revoked between check and query, or a
                // provider error: show a message instead of crashing.
                failed = true
            }

            runOnUiThread {

                if (generation != loadGeneration ||
                    isFinishing || isDestroyed
                ) {
                    return@runOnUiThread
                }

                isLoadingVideos = false
                allVideos.clear()
                allVideos.addAll(loaded)

                if (failed) {
                    countText.text =
                        t("مجوز دسترسی به ویدئوها داده نشد.")
                }

                displayVideos()
            }
        }.start()
    }

    private fun displayVideos() {

        videoContainer.removeAllViews()

        if (isLoadingVideos && allVideos.isEmpty()) {
            countText.text = t("در حال بارگذاری ویدئوها...")
            showEmptyMessage(t("در حال بارگذاری ویدئوها..."))
            return
        }

        val query =
            searchInput.text
                .toString()
                .trim()
                .lowercase(Locale.ROOT)

        if (currentFolderName == null && homeTab != HomeTab.FOLDERS) {
            val filtered = allVideos.filter {
                query.isBlank() ||
                    it.name.lowercase(Locale.ROOT).contains(query)
            }
            when (homeTab) {
                HomeTab.ALL -> displayVideoList(
                    sortVideos(filtered), t("🎞 همه ویدئوها"), t("هیچ ویدئویی پیدا نشد.")
                )
                HomeTab.FAVORITES -> displayVideoList(
                    sortVideos(filtered.filter { FavoriteManager.isFavorite(this, it.uri) }),
                    t("⭐ علاقه‌مندی‌ها"), t("هنوز ویدئوی علاقه‌مندی نداری.")
                )
                HomeTab.HISTORY -> displayVideoList(
                    // "Continue watching" is most-recently-watched
                    // first, not highest progress percent first.
                    filtered.filter { PlaybackHistoryManager.getPosition(this, it.uri) > 0L }
                        .sortedWith(
                            compareByDescending<VideoItem> {
                                PlaybackHistoryManager.getUpdatedAt(this, it.uri)
                            }.thenByDescending {
                                PlaybackHistoryManager.getProgressPercent(this, it.uri)
                            }
                        ),
                    t("🕘 ادامه تماشا"), t("هنوز ویدئویی برای ادامه تماشا نیست.")
                )
                HomeTab.FOLDERS -> displayFolders(query)
            }
        } else if (currentFolderName == null) {

            displayFolders(
                query
            )

        } else {

            displayFolderVideos(
                currentFolderKey,
                currentFolderName!!,
                query
            )
        }
    }

    private fun displayFolders(
        query: String
    ) {

        // Group by bucket identity, not display name alone, so
        // same-named folders on different storages stay separate.
        val folders =
            allVideos
                .groupBy {
                    it.folderKey
                }
                .values
                .sortedBy {
                    it.first().folderName.lowercase(Locale.ROOT)
                }

        // folderKey, folderName, matching video count
        val visibleFolders =
            mutableListOf<Triple<String, String, Int>>()

        var visibleVideoCount = 0

        folders.forEach { videos ->

            val folderKey = videos.first().folderKey
            val folderName = videos.first().folderName

            val matchingVideos =
                if (query.isBlank()) {
                    videos
                } else {
                    videos.filter {
                        it.name
                            .lowercase(Locale.ROOT)
                            .contains(query)
                    }
                }

            if (
                query.isNotBlank() &&
                matchingVideos.isEmpty()
            ) {
                return@forEach
            }

            visibleFolders.add(
                Triple(
                    folderKey,
                    folderName,
                    matchingVideos.size
                )
            )

            visibleVideoCount +=
                matchingVideos.size
        }

        if (visibleFolders.isEmpty()) {

            showEmptyMessage(
                if (folders.isEmpty()) {
                    t("هیچ ویدئویی پیدا نشد.")
                } else {
                    t("نتیجه‌ای برای جستجو پیدا نشد.")
                }
            )

        } else if (gridMode) {

            displayFolderGrid(
                visibleFolders
            )

        } else {

            visibleFolders.forEach { item ->

                addFolderItem(
                    item.first,
                    item.second,
                    item.third
                )
            }
        }

        locationText.text =
            t("همه پوشه‌ها")

        backFolderButton.visibility =
            View.GONE

        countText.text =
            if (query.isBlank()) {
                folderSummaryText(
                    folders.size,
                    allVideos.size
                )
            } else {
                searchFolderSummaryText(
                    visibleFolders.size,
                    visibleVideoCount
                )
            }
    }

    private fun folderSummaryText(
        folderCount: Int,
        videoCount: Int
    ): String {

        return if (
            VidoraLanguageManager.isPersian(
                this
            )
        ) {
            "$folderCount پوشه • $videoCount ویدئو"
        } else {
            "$folderCount ${if (folderCount == 1) "folder" else "folders"} • " +
                "$videoCount ${if (videoCount == 1) "video" else "videos"}"
        }
    }

    private fun searchFolderSummaryText(
        folderCount: Int,
        videoCount: Int
    ): String {

        return if (
            VidoraLanguageManager.isPersian(
                this
            )
        ) {
            "$folderCount پوشه • $videoCount ویدئو"
        } else {
            "$folderCount ${if (folderCount == 1) "folder" else "folders"} • " +
                "$videoCount ${if (videoCount == 1) "video" else "videos"}"
        }
    }

    private fun displayFolderGrid(
        folders: List<Triple<String, String, Int>>
    ) {

        displayResponsiveGrid(
            itemCount = folders.size,
            columnCount = calculateFolderGridColumnCount()
        ) { row, index ->

            val folder =
                folders[index]

            addGridFolderItem(
                row,
                folder.first,
                folder.second,
                folder.third
            )
        }
    }

    private fun displayFolderVideos(
        folderKey: String?,
        folderName: String,
        query: String
    ) {

        val videos =
            allVideos
                .filter {
                    // Key is null only for state restored from an
                    // older version that saved just the name.
                    if (folderKey != null) {
                        it.folderKey == folderKey
                    } else {
                        it.folderName == folderName
                    }
                }
                .filter {
                    query.isBlank() ||
                        it.name
                            .lowercase(Locale.ROOT)
                            .contains(query)
                }
                .let {
                    sortVideos(it)
                }

        locationText.text =
            "📁 $folderName"

        backFolderButton.visibility =
            View.VISIBLE

        countText.text =
            videoCountText(
                videos.size
            )

        if (videos.isEmpty()) {

            showEmptyMessage(
                if (query.isBlank()) {
                    t("این پوشه ویدئویی ندارد.")
                } else {
                    t("نتیجه‌ای برای جستجو پیدا نشد.")
                }
            )

            return
        }

        if (gridMode) {

            displayGrid(
                videos
            )

        } else {

            videos.forEach {
                addVideoItem(
                    it,
                    false
                )
            }
        }
    }

    private fun videoCountText(
        count: Int
    ): String {

        return if (
            VidoraLanguageManager.isPersian(
                this
            )
        ) {
            "$count ویدئو"
        } else {
            "$count ${if (count == 1) "video" else "videos"}"
        }
    }

    private fun sortVideos(
        videos: List<VideoItem>
    ): List<VideoItem> {

        return when (sortMode) {

            SortMode.LAST_ACCESS ->
                videos.sortedByDescending {
                    it.dateAdded
                }

            SortMode.NAME ->
                videos.sortedBy {
                    it.name.lowercase(Locale.ROOT)
                }

            SortMode.SIZE ->
                videos.sortedByDescending {
                    it.size
                }

            SortMode.FAVORITES ->
                videos.sortedWith(
                    compareByDescending<VideoItem> {
                        FavoriteManager.isFavorite(
                            this,
                            it.uri
                        )
                    }.thenBy {
                        it.name.lowercase(Locale.ROOT)
                    }
                )
        }
    }

    private fun displayGrid(
        videos: List<VideoItem>
    ) {

        displayResponsiveGrid(
            itemCount = videos.size,
            columnCount = calculateVideoGridColumnCount()
        ) { row, index ->

            addGridVideoItem(
                row,
                videos[index]
            )
        }
    }

    private fun displayResponsiveGrid(
        itemCount: Int,
        columnCount: Int,
        addItem: (
            LinearLayout,
            Int
        ) -> Unit
    ) {

        if (itemCount <= 0) {
            return
        }

        val safeColumnCount =
            columnCount.coerceIn(
                1,
                5
            )

        var row: LinearLayout? =
            null

        repeat(itemCount) { index ->

            if (
                index % safeColumnCount == 0
            ) {

                row =
                    LinearLayout(this).apply {

                        orientation =
                            LinearLayout.HORIZONTAL

                        gravity =
                            Gravity.TOP

                        layoutParams =
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply {

                                topMargin =
                                    dp(2)

                                bottomMargin =
                                    dp(2)
                            }
                    }

                videoContainer.addView(
                    row
                )
            }

            addItem(
                row!!,
                index
            )
        }

        // Pad the last row with spacers, otherwise its items
        // stretch to full width (weight) and look broken.
        val remainder = itemCount % safeColumnCount
        if (remainder != 0) {
            row?.let { lastRow ->
                repeat(safeColumnCount - remainder) {
                    lastRow.addView(
                        View(this),
                        LinearLayout.LayoutParams(
                            0,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            1f
                        ).apply {
                            marginStart = dp(2)
                            marginEnd = dp(2)
                        }
                    )
                }
            }
        }
    }

    private fun isLandscape(): Boolean {

        return resources.configuration.orientation ==
            android.content.res.Configuration.ORIENTATION_LANDSCAPE
    }

    private fun calculateFolderGridColumnCount(): Int {

        return if (isLandscape()) {
            5
        } else {
            3
        }
    }

    private fun calculateVideoGridColumnCount(): Int {

        return if (isLandscape()) {
            3
        } else {
            2
        }
    }

    private fun addFolderItem(
        folderKey: String,
        folderName: String,
        videoCount: Int
    ) {

        val view =
            LayoutInflater.from(this)
                .inflate(
                    R.layout.item_folder,
                    videoContainer,
                    false
                )

        val nameText =
            view.findViewById<TextView>(
                R.id.folderNameText
            )

        val infoText =
            view.findViewById<TextView>(
                R.id.folderInfoText
            )

        nameText.text =
            folderName

        paintFolderIcon(view, folderName)

        infoText.text =
            folderCountText(
                videoCount
            )

        view.setOnClickListener {

            currentFolderKey =
                folderKey

            currentFolderName =
                folderName

            clearSearchSilently()

            displayVideos()
        }

        videoContainer.addView(
            view
        )
    }

    private fun addGridFolderItem(
        parent: LinearLayout,
        folderKey: String,
        folderName: String,
        videoCount: Int
    ) {

        val view =
            LayoutInflater.from(this)
                .inflate(
                    R.layout.item_folder_grid,
                    parent,
                    false
                )

        val nameText =
            view.findViewById<TextView>(
                R.id.folderNameText
            )

        val infoText =
            view.findViewById<TextView>(
                R.id.folderInfoText
            )

        nameText.text =
            folderName

        paintFolderIcon(view, folderName)

        infoText.text =
            folderCountText(
                videoCount
            )

        view.setOnClickListener {

            currentFolderKey =
                folderKey

            currentFolderName =
                folderName

            clearSearchSilently()

            displayVideos()
        }

        val params =
            LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {

                marginStart =
                    dp(2)

                marginEnd =
                    dp(2)
            }

        view.layoutParams =
            params

        parent.addView(
            view
        )
    }


    private fun paintFolderIcon(view: View, folderName: String) {
        val icon = view.findViewById<TextView>(R.id.folderIcon) ?: return
        val colors = intArrayOf(
            0xFF7C5CFF.toInt(), 0xFF00B8D9.toInt(), 0xFFFF4D8D.toInt(),
            0xFFFF8A00.toInt(), 0xFF00B894.toInt(), 0xFF4D7CFF.toInt()
        )
        // Not abs(): abs(Int.MIN_VALUE) stays negative and would
        // index the array out of bounds. (Math.floorMod needs
        // API 24; minSdk is 23.)
        val hash = folderName.hashCode()
        val color = colors[((hash % colors.size) + colors.size) % colors.size]
        icon.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(color, 0xFF1B2347.toInt())
        ).apply { cornerRadius = dp(16).toFloat() }
        icon.elevation = dp(6).toFloat()
    }

    private fun folderCountText(
        count: Int
    ): String {

        return if (
            VidoraLanguageManager.isPersian(
                this
            )
        ) {

            if (count == 1) {
                "۱ ویدئو"
            } else {
                "$count ویدئو"
            }

        } else {

            "$count ${
                if (count == 1) {
                    "video"
                } else {
                    "videos"
                }
            }"
        }
    }

    private fun addGridVideoItem(
        parent: LinearLayout,
        video: VideoItem
    ) {

        val view =
            LayoutInflater.from(this)
                .inflate(
                    R.layout.item_video_grid,
                    parent,
                    false
                )

        bindVideoView(
            view,
            video
        )

        val params =
            LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply {

                marginStart =
                    dp(2)

                marginEnd =
                    dp(2)
            }

        view.layoutParams =
            params

        parent.addView(
            view
        )

        val thumbnail =
            view.findViewById<ImageView>(
                R.id.thumbnailImage
            )

        view.post {

            val width =
                thumbnail.width

            if (width > 0) {

                thumbnail.layoutParams =
                    thumbnail.layoutParams.apply {

                        height =
                            (
                                width * 9 / 16
                            ).coerceAtLeast(
                                dp(40)
                            )
                    }

                thumbnail.requestLayout()
            }
        }
    }

    private fun addVideoItem(
        video: VideoItem,
        includeFolderName: Boolean
    ) {

        val view =
            LayoutInflater.from(this)
                .inflate(
                    R.layout.item_video,
                    videoContainer,
                    false
                )

        bindVideoView(
            view,
            video
        )

        if (includeFolderName) {

            val info =
                view.findViewById<TextView>(
                    R.id.infoText
                )

            info.text =
                "${video.folderName} • ${
                    formatDuration(
                        video.duration
                    )
                } • ${
                    formatFileSize(
                        video.size
                    )
                }"
        }

        videoContainer.addView(
            view
        )
    }

    private fun bindVideoView(
        view: View,
        video: VideoItem
    ) {

        val thumbnail =
            view.findViewById<ImageView>(
                R.id.thumbnailImage
            )

        val nameText =
            view.findViewById<TextView>(
                R.id.nameText
            )

        val infoText =
            view.findViewById<TextView>(
                R.id.infoText
            )

        nameText.text =
            video.name

        val favorite =
            FavoriteManager.isFavorite(
                this,
                video.uri
            )

        infoText.text =
            "${if (favorite) "★ " else ""}${
                formatDuration(
                    video.duration
                )
            } • ${
                formatFileSize(
                    video.size
                )
            }"

        thumbnail.setImageResource(
            android.R.drawable.ic_media_play
        )

        // Cached, pooled and downscaled; the old code started an
        // unbounded new thread with a full-size frame per row.
        ThumbnailLoader.load(
            this,
            video.uri,
            thumbnail
        )

        view.setOnClickListener {

            openVideo(
                video
            )
        }

        view.setOnLongClickListener {

            showVideoMenu(
                video
            )

            true
        }
    }

    private fun showVideoMenu(
        video: VideoItem
    ) {

        val favorite =
            FavoriteManager.isFavorite(
                this,
                video.uri
            )

        val options =
            arrayOf(
                t("پخش"),
                if (favorite) {
                    t("حذف از علاقه‌مندی‌ها")
                } else {
                    t("افزودن به علاقه‌مندی‌ها")
                },
                t("مخفی کردن"),
                t("افزودن به پلی‌لیست"),
                t("تغییر نام"),
                t("اشتراک‌گذاری"),
                t("حذف")
            )

        AlertDialog.Builder(this)
            .setTitle(
                video.name
            )
            .setItems(
                options
            ) { _, which ->

                when (which) {

                    0 ->
                        openVideo(
                            video
                        )

                    1 -> {

                        FavoriteManager.toggle(
                            this,
                            video.uri
                        )

                        displayVideos()
                    }

                    2 -> {

                        HiddenVideoManager.hide(
                            this,
                            video.uri
                        )

                        loadVideos()
                    }

                    3 ->
                        showPlaylistMenu(
                            video
                        )

                    4 ->
                        renameVideo(
                            video
                        )

                    5 ->
                        VideoShareManager.share(
                            this,
                            video.uri
                        )

                    6 ->
                        deleteVideo(
                            video
                        )
                }
            }
            .show()
    }

    private fun openVideo(
        video: VideoItem
    ) {

        val intent =
            Intent(
                this,
                PlayerActivity::class.java
            )

        intent.putExtra(
            PlayerActivity.EXTRA_VIDEO_URI,
            video.uri.toString()
        )

        intent.putExtra(
            PlayerActivity.EXTRA_VIDEO_NAME,
            video.name
        )

        intent.putExtra(
            EXTRA_VIDEO_FOLDER,
            video.folderName
        )

        startActivity(
            intent
        )
    }

    private fun showPlaylistMenu(
        video: VideoItem
    ) {

        try {

            PlaylistDialogManager.showAddToPlaylistDialog(
                this,
                video.uri
            )

        } catch (_: Exception) {

            showTemporaryMessage(
                t("مدیریت پلی‌لیست در دسترس نیست.")
            )
        }
    }

    private fun renameVideo(
        video: VideoItem
    ) {

        val input =
            EditText(this)

        input.setText(
            video.name
        )

        input.selectAll()

        AlertDialog.Builder(this)
            .setTitle(
                t("تغییر نام ویدئو")
            )
            .setView(
                input
            )
            .setNegativeButton(
                t("لغو"),
                null
            )
            .setPositiveButton(
                t("ذخیره")
            ) { _, _ ->

                var newName =
                    input.text
                        .toString()
                        .trim()
                        .replace("/", "_")
                        .replace("\\", "_")

                if (newName.isBlank()) {
                    return@setPositiveButton
                }

                // Keep the original extension if the user removed
                // it; MediaStore otherwise rejects the rename or
                // the file loses its video type.
                val oldExtension =
                    video.name.substringAfterLast('.', "")
                if (oldExtension.isNotBlank() &&
                    !newName.contains('.')
                ) {
                    newName = "$newName.$oldExtension"
                }

                if (newName == video.name) {
                    return@setPositiveButton
                }

                applyRename(video.uri, newName, allowRecoverable = true)
            }
            .show()
    }

    private fun applyRename(
        uri: Uri,
        newName: String,
        allowRecoverable: Boolean
    ) {

        try {

            val rows = contentResolver.update(
                uri,
                android.content.ContentValues().apply {
                    put(
                        MediaStore.Video.Media.DISPLAY_NAME,
                        newName
                    )
                },
                null,
                null
            )

            // The old code ignored the result and reloaded as if
            // the rename had succeeded even when 0 rows changed.
            if (rows > 0) {
                loadVideos()
            } else {
                showTemporaryMessage(
                    t("تغییر نام انجام نشد.")
                )
            }

        } catch (e: Exception) {

            // Android 10+: renaming media owned by another app
            // needs the user's consent through this system dialog;
            // without it rename always failed for such videos.
            // (Guarded instanceof: the class does not exist below
            // API 29, minSdk is 23.)
            if (allowRecoverable &&
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                e is RecoverableSecurityException
            ) {
                pendingRenameUri = uri
                pendingRenameName = newName
                try {
                    startIntentSenderForResult(
                        e.userAction.actionIntent.intentSender,
                        REQUEST_RENAME,
                        null,
                        0,
                        0,
                        0
                    )
                } catch (_: Exception) {
                    pendingRenameUri = null
                    pendingRenameName = null
                    showTemporaryMessage(
                        t("تغییر نام انجام نشد.")
                    )
                }
            } else {
                showTemporaryMessage(
                    t("تغییر نام انجام نشد.")
                )
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(
        requestCode: Int,
        resultCode: Int,
        data: Intent?
    ) {

        super.onActivityResult(requestCode, resultCode, data)

        when (requestCode) {

            REQUEST_RENAME -> {
                val uri = pendingRenameUri
                val name = pendingRenameName
                pendingRenameUri = null
                pendingRenameName = null
                if (resultCode == RESULT_OK &&
                    uri != null && name != null
                ) {
                    applyRename(uri, name, allowRecoverable = false)
                }
            }

            REQUEST_DELETE -> {
                if (resultCode == RESULT_OK) {
                    loadVideos()
                }
            }
        }
    }

    private fun deleteVideo(
        video: VideoItem
    ) {

        AlertDialog.Builder(this)
            .setTitle(
                t("حذف ویدئو")
            )
            .setMessage(
                t(
                    "آیا از حذف این ویدئو مطمئن هستید؟"
                )
            )
            .setNegativeButton(
                t("لغو"),
                null
            )
            .setPositiveButton(
                t("حذف")
            ) { _, _ ->

                try {

                    if (
                        Build.VERSION.SDK_INT >=
                        Build.VERSION_CODES.R
                    ) {

                        val request =
                            MediaStore.createDeleteRequest(
                                contentResolver,
                                listOf(video.uri)
                            )

                        startIntentSenderForResult(
                            request.intentSender,
                            REQUEST_DELETE,
                            null,
                            0,
                            0,
                            0,
                            null
                        )

                    } else {

                        val rows = contentResolver.delete(
                            video.uri,
                            null,
                            null
                        )

                        if (rows > 0) {
                            loadVideos()
                        } else {
                            showTemporaryMessage(
                                t("حذف ویدئو انجام نشد.")
                            )
                        }
                    }

                } catch (_: Exception) {

                    showTemporaryMessage(
                        t("حذف ویدئو انجام نشد.")
                    )
                }
            }
            .show()
    }

    private fun showSortMenu() {

        val options =
            arrayOf(
                t("جدیدترین"),
                t("نام"),
                t("حجم"),
                t("علاقه‌مندی‌ها")
            )

        AlertDialog.Builder(this)
            .setTitle(
                t("مرتب‌سازی")
            )
            .setSingleChoiceItems(
                options,
                sortMode.ordinal
            ) { dialog, which ->

                sortMode =
                    when (which) {

                        1 ->
                            SortMode.NAME

                        2 ->
                            SortMode.SIZE

                        3 ->
                            SortMode.FAVORITES

                        else ->
                            SortMode.LAST_ACCESS
                    }

                updateSortButton()

                dialog.dismiss()

                displayVideos()
            }
            .show()
    }

    private fun openRoot() {

        currentFolderKey =
            null

        currentFolderName =
            null

        clearSearchSilently()

        displayVideos()
    }

    private fun showEmptyMessage(
        message: String
    ) {

        val text =
            TextView(this)

        text.text =
            message

        text.textSize =
            15f

        text.gravity =
            Gravity.CENTER

        text.setTextColor(
            ContextCompat.getColor(
                this,
                R.color.vidora_text_secondary
            )
        )

        text.setPadding(
            16,
            60,
            16,
            60
        )

        videoContainer.addView(
            text
        )
    }

    private fun showTemporaryMessage(
        message: String
    ) {

        Toast.makeText(
            this,
            message,
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun formatDuration(
        duration: Long
    ): String {

        if (duration <= 0L) {
            return "00:00"
        }

        val totalSeconds =
            duration / 1000L

        val seconds =
            totalSeconds % 60L

        val minutes =
            (totalSeconds / 60L) % 60L

        val hours =
            totalSeconds / 3600L

        return if (hours > 0L) {

            String.format(
                Locale.US,
                "%02d:%02d:%02d",
                hours,
                minutes,
                seconds
            )

        } else {

            String.format(
                Locale.US,
                "%02d:%02d",
                minutes,
                seconds
            )
        }
    }

    private fun formatFileSize(
        size: Long
    ): String {

        if (size <= 0L) {
            return "0 MB"
        }

        if (size < 1024L * 1024L) {

            return String.format(
                Locale.US,
                "%.0f KB",
                size / 1024.0
            )
        }

        val mb =
            size / 1024.0 / 1024.0

        return if (mb >= 1024.0) {

            String.format(
                Locale.US,
                "%.1f GB",
                mb / 1024.0
            )

        } else {

            String.format(
                Locale.US,
                "%.1f MB",
                mb
            )
        }
    }

    private fun dp(
        value: Int
    ): Int {

        return (
            value *
                resources.displayMetrics.density
            ).toInt()
    }

    override fun onResume() {

        super.onResume()

        if (skipNextResumeLoad) {
            skipNextResumeLoad = false
            return
        }

        if (hasVideoPermission()) {
            loadVideos()
        }
    }

    companion object {

        private const val DISPLAY_PREFS =
            "vidora_home_settings"

        private const val KEY_GRID_MODE =
            "grid_mode"

        private const val KEY_CURRENT_FOLDER =
            "current_folder"

        private const val KEY_CURRENT_FOLDER_KEY =
            "current_folder_key"

        private const val KEY_HOME_TAB =
            "home_tab"

        private const val REQUEST_DELETE = 8001
        private const val REQUEST_RENAME = 8002

        private const val KEY_SORT_MODE =
            "sort_mode"

        private const val KEY_SEARCH_TEXT =
            "search_text"

        const val EXTRA_VIDEO_FOLDER =
            "com.vidora.player.EXTRA_VIDEO_FOLDER"
    }

    data class VideoItem(
        val uri: Uri,
        val name: String,
        val duration: Long,
        val size: Long,
        val dateAdded: Long,
        val folderName: String,
        val folderKey: String = folderName
    )
}
