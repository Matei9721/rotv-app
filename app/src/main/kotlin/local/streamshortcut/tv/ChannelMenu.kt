package local.streamshortcut.tv

import android.app.AlertDialog
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/** Native channel catalogue, favourites, search, and remote-friendly focus restoration. */
internal class ChannelMenu(
    context: Context,
    private val channels: List<Channel>,
    // Function parameters are callbacks: the menu calls these when the user makes a choice.
    private val onChannelSelected: (Channel) -> Unit,
    private val onOpenSettings: () -> Unit,
) : LinearLayout(context) {
    private val preferences = context.getSharedPreferences("romanian-online-tv", Context.MODE_PRIVATE)
    // Copy Android's saved set. Mutating the instance returned by SharedPreferences is unsafe.
    private val favouriteIds: MutableSet<String> =
        preferences.getStringSet("favourites", emptySet())?.toMutableSet() ?: mutableSetOf()

    private val columnCount = ((resources.configuration.screenWidthDp - 80) / 170).coerceIn(3, 5)
    private val favouriteSection = createColumn()
    private val grid = createColumn()
    private val countLabel = createText("", size = 20, color = TEXT_COLOR)
    private val scroll = ScrollView(context)
    private val searchField = EditText(context)
    private val gridTiles = mutableListOf<ChannelTile>()
    private var firstFavouriteButton: View? = null
    private var channelIdToRestore = ""

    init {
        orientation = VERTICAL
        setBackgroundColor(BACKGROUND_COLOR)
        setPadding(dp(36), dp(24), dp(36), dp(12))
        addView(createHeader())
        addView(createSearchTools())
        createScrollableCatalogue()
        rebuildFavourites()
        rebuildGrid(query = "")
        observeSearchChanges()
    }

    private fun createHeader(): LinearLayout {
        val header = createRow()
        header.gravity = Gravity.CENTER_VERTICAL

        val branding = createColumn()
        val title = createText(context.getString(R.string.app_name), 28, TEXT_COLOR)
        title.setTypeface(null, Typeface.BOLD)
        branding.addView(title)
        branding.addView(createText(context.getString(R.string.menu_subtitle), 14, MUTED_COLOR))
        header.addView(branding, LayoutParams(0, WRAP_CONTENT, 1f))

        val settingsButton = createText(context.getString(R.string.settings), 16, TEXT_COLOR)
        settingsButton.gravity = Gravity.CENTER
        settingsButton.setPadding(dp(20), 0, dp(20), 0)
        settingsButton.background = focusBackground(0xFF192639.toInt())
        settingsButton.isFocusable = true
        settingsButton.isClickable = true
        settingsButton.setOnClickListener {
            hideKeyboard()
            onOpenSettings()
        }
        val settingsLayout = LayoutParams(WRAP_CONTENT, dp(48))
        settingsLayout.marginEnd = dp(18)
        header.addView(settingsButton, settingsLayout)

        val flag = ImageView(context)
        flag.setImageResource(R.drawable.flag_logo)
        header.addView(flag, LayoutParams(dp(50), dp(50)))
        return header
    }

    private fun createSearchTools(): LinearLayout {
        val tools = createRow()
        tools.gravity = Gravity.CENTER_VERTICAL
        tools.setPadding(0, dp(18), 0, dp(12))
        val instructions = createText(context.getString(R.string.menu_controls), 13, MUTED_COLOR)
        tools.addView(instructions, LayoutParams(0, WRAP_CONTENT, 1f))

        searchField.setSingleLine(true)
        searchField.textSize = 15f
        searchField.setTextColor(TEXT_COLOR)
        searchField.setHintTextColor(MUTED_COLOR)
        searchField.setHint(R.string.search_channels)
        searchField.setPadding(dp(14), dp(6), dp(14), dp(6))
        searchField.background = focusBackground(0xFF192639.toInt())
        searchField.setSelectAllOnFocus(true)
        tools.addView(searchField, LayoutParams(dp(210), dp(42)))
        return tools
    }

    private fun createScrollableCatalogue() {
        scroll.isFillViewport = true
        scroll.clipToPadding = false
        scroll.descendantFocusability = FOCUS_AFTER_DESCENDANTS
        val body = createColumn()
        body.addView(favouriteSection)
        countLabel.setTypeface(null, Typeface.BOLD)
        countLabel.setPadding(0, dp(16), 0, dp(12))
        body.addView(countLabel)
        body.addView(grid)
        scroll.addView(body, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(scroll, LayoutParams(MATCH_PARENT, 0, 1f))
    }

    private fun observeSearchChanges() {
        searchField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
                val query = text?.toString() ?: ""
                rebuildGrid(query)
                favouriteSection.visibility = if (query.isEmpty()) VISIBLE else GONE
                scroll.scrollTo(0, 0)
            }

            override fun afterTextChanged(text: Editable?) = Unit
        })
    }

    fun isFavourite(channel: Channel): Boolean {
        return favouriteIds.contains(channel.id)
    }

    fun toggleFavourite(channel: Channel) {
        val focusWasInFavourites = favouriteSection.hasFocus()
        if (isFavourite(channel)) favouriteIds.remove(channel.id)
        else favouriteIds.add(channel.id)

        preferences.edit().putStringSet("favourites", favouriteIds.toSet()).apply()
        updateGridTiles(channel)
        rebuildFavourites()
        if (focusWasInFavourites) focusChannel(channel.id)
    }

    private fun updateGridTiles(channel: Channel) {
        for (tile in gridTiles) {
            if (tile.channelId == channel.id) {
                tile.detailLabel.text = channelDetail(channel)
                tile.watchButton.contentDescription = channelDescription(channel)
            }
        }
    }

    private fun rebuildFavourites() {
        favouriteSection.removeAllViews()
        firstFavouriteButton = null
        val title = createText(context.getString(R.string.favourites), 20, ACCENT_COLOR)
        title.setTypeface(null, Typeface.BOLD)
        title.setPadding(0, dp(10), 0, dp(12))
        favouriteSection.addView(title)

        val savedChannels = channels.filter { channel -> isFavourite(channel) }
        if (savedChannels.isEmpty()) {
            val emptyMessage = createText(context.getString(R.string.favourites_empty), 14, MUTED_COLOR)
            emptyMessage.setPadding(0, dp(4), 0, dp(12))
            favouriteSection.addView(emptyMessage)
            return
        }

        val rail = HorizontalScrollView(context)
        rail.isHorizontalScrollBarEnabled = false
        val items = createRow()
        for (channel in savedChannels) {
            val tile = createTile(channel)
            if (firstFavouriteButton == null) firstFavouriteButton = tile.watchButton
            items.addView(tile.container, LayoutParams(cardWidth(), dp(190)))
        }
        rail.addView(items)
        favouriteSection.addView(rail)
    }

    private fun rebuildGrid(query: String) {
        grid.removeAllViews()
        gridTiles.clear()
        val matches = ChannelCatalogue.search(channels, query)
        val titleId = if (query.trim().isEmpty()) R.string.all_channels else R.string.search_results
        countLabel.text = context.getString(R.string.channel_count, context.getString(titleId), matches.size)

        var rowStart = 0
        while (rowStart < matches.size) {
            val row = createRow()
            for (column in 0 until columnCount) {
                val layout = LayoutParams(0, dp(190), 1f)
                val channelIndex = rowStart + column
                if (channelIndex < matches.size) {
                    val tile = createTile(matches[channelIndex])
                    row.addView(tile.container, layout)
                    gridTiles.add(tile)
                } else {
                    row.addView(View(context), layout) // Keep the last row's columns aligned.
                }
            }
            grid.addView(row)
            rowStart += columnCount
        }

        if (matches.isEmpty()) {
            grid.addView(createText(context.getString(R.string.no_channels), 17, MUTED_COLOR))
        }
    }

    private fun createTile(channel: Channel): ChannelTile {
        val container = createColumn()
        container.tag = channel.id
        container.setPadding(dp(4), dp(4), dp(6), dp(10))

        val watchButton = createColumn()
        watchButton.setPadding(dp(12), dp(12), dp(12), dp(8))
        watchButton.gravity = Gravity.CENTER
        watchButton.background = focusBackground(0xFF172438.toInt())
        watchButton.isFocusable = true
        watchButton.isClickable = true
        watchButton.contentDescription = channelDescription(channel)
        watchButton.tag = channel.id

        val thumbnail = ImageView(context)
        thumbnail.scaleType = ImageView.ScaleType.FIT_CENTER
        thumbnail.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        try {
            thumbnail.setImageDrawable(loadThumbnail(channel.thumbnail))
        } catch (exception: Exception) {
            thumbnail.setImageResource(R.drawable.flag_logo)
        }
        watchButton.addView(thumbnail, LayoutParams(dp(95), dp(55)))

        val nameLabel = createText(channel.name, 17, TEXT_COLOR)
        nameLabel.setTypeface(null, Typeface.BOLD)
        nameLabel.gravity = Gravity.CENTER
        nameLabel.maxLines = 1
        nameLabel.ellipsize = TextUtils.TruncateAt.END
        watchButton.addView(nameLabel, LayoutParams(MATCH_PARENT, dp(29)))

        val detailLabel = createText(channelDetail(channel), 12, MUTED_COLOR)
        detailLabel.gravity = Gravity.CENTER
        watchButton.addView(detailLabel)
        container.addView(watchButton, LayoutParams(MATCH_PARENT, 0, 1f))

        watchButton.setOnClickListener {
            channelIdToRestore = channel.id
            hideKeyboard()
            onChannelSelected(channel)
        }
        watchButton.setOnLongClickListener {
            showChannelOptions(channel, watchButton)
            true
        }
        installRemotePressHandling(watchButton)
        return ChannelTile(channel.id, container, watchButton, detailLabel)
    }

    private fun installRemotePressHandling(watchButton: View) {
        val press = PlaybackPress()
        watchButton.setOnFocusChangeListener { _, _ -> press.reset() }
        watchButton.setOnKeyListener { view, keyCode, event ->
            if (!MainActivity.isSelectKey(keyCode)) {
                false // Let Android move focus or type in search.
            } else {
                if (event.action == KeyEvent.ACTION_DOWN) {
                    press.down(keyCode, event.eventTime, generation = 0, isRepeat = event.repeatCount > 0)
                } else if (event.action == KeyEvent.ACTION_UP) {
                    val action = press.up(keyCode, event.eventTime, generation = 0, isCancelled = event.isCanceled)
                    when (action) {
                        PlaybackPress.Action.HOLD -> view.performLongClick()
                        PlaybackPress.Action.TAP -> view.performClick()
                        PlaybackPress.Action.NONE -> Unit
                    }
                }
                true // This key has been handled; do not also let Android click the tile.
            }
        }
    }

    private fun showChannelOptions(channel: Channel, origin: View) {
        val favouriteAction = if (isFavourite(channel)) R.string.remove_favourite else R.string.add_favourite
        val options = arrayOf(context.getString(favouriteAction), context.getString(R.string.watch_channel))
        val dialog = AlertDialog.Builder(context)
            .setTitle(channel.name)
            .setItems(options) { _, selectedIndex ->
                if (selectedIndex == 0) toggleFavourite(channel) else origin.performClick()
            }
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnDismissListener {
            post {
                if (origin.isAttachedToWindow && origin.isShown) {
                    origin.requestFocus()
                    origin.requestRectangleOnScreen(Rect(0, 0, origin.width, origin.height), true)
                } else {
                    focusChannel(channel.id)
                }
            }
        }
        dialog.show()
        dialog.listView.requestFocus()
        dialog.listView.setSelection(0)
    }

    private fun loadThumbnail(path: String): Drawable? {
        // Read dimensions first. Decode only as much detail as a small TV tile needs.
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        context.assets.open(path).use { input -> BitmapFactory.decodeStream(input, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val scale = min(dp(95).toDouble() / bounds.outWidth, dp(55).toDouble() / bounds.outHeight)
        val decodeWidth = ceil(bounds.outWidth * scale * 2).toInt().coerceAtLeast(1)
        val decodeHeight = ceil(bounds.outHeight * scale * 2).toInt().coerceAtLeast(1)
        var sampleSize = 1
        while (bounds.outWidth / (sampleSize * 2) >= decodeWidth &&
            bounds.outHeight / (sampleSize * 2) >= decodeHeight
        ) {
            sampleSize *= 2
        }

        val options = BitmapFactory.Options()
        options.inSampleSize = sampleSize
        val bitmap = context.assets.open(path).use { input -> BitmapFactory.decodeStream(input, null, options) }
        return if (bitmap == null) null else BitmapDrawable(resources, bitmap)
    }

    private fun channelDetail(channel: Channel): String {
        return when {
            isFavourite(channel) -> context.getString(R.string.favourite)
            channel.sources.size == 1 -> context.getString(R.string.watch_live)
            else -> resources.getQuantityString(
                R.plurals.sources_available, channel.sources.size, channel.sources.size,
            )
        }
    }

    private fun channelDescription(channel: Channel): String {
        val descriptionId = if (isFavourite(channel)) {
            R.string.favourite_channel_description
        } else {
            R.string.channel_description
        }
        return context.getString(descriptionId, channel.name)
    }

    fun selectedChannelId(): String = channelIdToRestore

    fun searchQuery(): String = searchField.text.toString()

    fun restoreState(query: String, channelId: String) {
        searchField.setText(query)
        channelIdToRestore = channelId
    }

    fun restoreFocus() {
        post { focusChannel(channelIdToRestore) }
    }

    private fun focusChannel(channelId: String) {
        val favouriteButton = firstFavouriteButton
        if (channelId.isEmpty() && favouriteButton != null && favouriteButton.isShown) {
            favouriteButton.requestFocus()
            return
        }
        for (tile in gridTiles) {
            if (tile.channelId == channelId && tile.watchButton.isShown) {
                tile.watchButton.requestFocus()
                return
            }
        }
        for (tile in gridTiles) {
            if (tile.watchButton.isShown) {
                tile.watchButton.requestFocus()
                return
            }
        }
        searchField.requestFocus()
    }

    private fun hideKeyboard() {
        val keyboard = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        keyboard.hideSoftInputFromWindow(windowToken, 0)
    }

    private fun roundedBackground(color: Int, focused: Boolean): GradientDrawable {
        val background = GradientDrawable()
        background.setColor(color)
        background.cornerRadius = dp(10).toFloat()
        val borderWidth = dp(if (focused) 3 else 1)
        val borderColor = if (focused) ACCENT_COLOR else 0xFF28394E.toInt()
        background.setStroke(borderWidth, borderColor)
        return background
    }

    private fun focusBackground(normalColor: Int): Drawable {
        val background = StateListDrawable()
        background.addState(
            intArrayOf(android.R.attr.state_focused), roundedBackground(0xFF26465A.toInt(), true),
        )
        background.addState(
            intArrayOf(android.R.attr.state_pressed), roundedBackground(0xFF26465A.toInt(), true),
        )
        background.addState(intArrayOf(), roundedBackground(normalColor, false))
        return background
    }

    private fun cardWidth(): Int = (resources.displayMetrics.widthPixels - dp(72)) / columnCount

    private fun createColumn(): LinearLayout {
        val column = LinearLayout(context)
        column.orientation = VERTICAL
        return column
    }

    private fun createRow(): LinearLayout {
        val row = LinearLayout(context)
        row.orientation = HORIZONTAL
        return row
    }

    private fun createText(value: String, size: Int, color: Int): TextView {
        val label = TextView(context)
        label.text = value
        label.textSize = size.toFloat()
        label.setTextColor(color)
        return label
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    /** Named view references avoid depending on a tile's child positions (0, 1, 2...). */
    private data class ChannelTile(
        val channelId: String,
        val container: LinearLayout,
        val watchButton: LinearLayout,
        val detailLabel: TextView,
    )

    companion object {
        private val ACCENT_COLOR = 0xFF62E0B4.toInt()
        private val BACKGROUND_COLOR = 0xFF0C1421.toInt()
        private val TEXT_COLOR = 0xFFF2F6FB.toInt()
        private val MUTED_COLOR = 0xFF9AABC0.toInt()
    }
}
