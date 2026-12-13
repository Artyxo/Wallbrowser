package com.wallbrowser.app

import android.app.Application
import android.app.WallpaperManager
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen { BROWSE, FILTERS, DETAIL }

data class UiState(
    val screen: Screen = Screen.BROWSE,
    val filters: Filters = Filters(),
    val items: List<Wall> = emptyList(),
    val page: Int = 0,
    val lastPage: Int = 1,
    val seed: String? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val searchId: Int = 0,
    val index: Int = 0,
    val apiKey: String = "",
    val busy: String? = null
)

class WallVM(app: Application) : AndroidViewModel(app) {
    private val ctx: Context = app.applicationContext
    private val prefs = ctx.getSharedPreferences("wall_prefs", Context.MODE_PRIVATE)
    private val _ui = MutableStateFlow(UiState(apiKey = prefs.getString("api_key", "") ?: ""))
    val ui: StateFlow<UiState> = _ui.asStateFlow()
    private var job: Job? = null

    init {
        search()
    }

    fun search() {
        job?.cancel()
        _ui.update {
            it.copy(
                items = emptyList(), page = 0, lastPage = 1, seed = null, error = null,
                searchId = it.searchId + 1, loading = true, index = 0
            )
        }
        fetch(1)
    }

    private fun fetch(page: Int) {
        val st = _ui.value
        job = viewModelScope.launch {
            try {
                val r = withContext(Dispatchers.IO) { Api.search(st.filters, page, st.seed, st.apiKey) }
                _ui.update {
                    it.copy(
                        items = if (page == 1) r.items else (it.items + r.items).distinctBy { w -> w.id },
                        page = page,
                        lastPage = r.lastPage,
                        seed = r.seed ?: it.seed,
                        loading = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _ui.update { it.copy(loading = false, error = e.message ?: "Network error") }
            }
        }
    }

    fun loadMore() {
        val s = _ui.value
        if (s.loading || s.error != null || s.items.isEmpty() || s.page >= s.lastPage) return
        _ui.update { it.copy(loading = true) }
        fetch(s.page + 1)
    }

    fun retry() {
        val s = _ui.value
        _ui.update { it.copy(error = null) }
        if (s.page == 0) search() else loadMore()
    }

    fun setFilters(f: Filters) {
        _ui.update { it.copy(filters = f) }
    }

    fun quickSort(sorting: String) {
        _ui.update { it.copy(filters = it.filters.copy(sorting = sorting)) }
        search()
    }

    fun submitQuery(q: String) {
        _ui.update { it.copy(filters = it.filters.copy(q = q)) }
        search()
    }

    fun setKey(k: String) {
        prefs.edit().putString("api_key", k).apply()
        _ui.update { it.copy(apiKey = k) }
    }

    fun openFilters() {
        _ui.update { it.copy(screen = Screen.FILTERS) }
    }

    fun applyFilters() {
        _ui.update { it.copy(screen = Screen.BROWSE) }
        search()
    }

    fun resetFilters() {
        _ui.update { it.copy(filters = Filters()) }
    }

    fun open(i: Int) {
        _ui.update { it.copy(screen = Screen.DETAIL, index = i) }
    }

    fun onPage(i: Int) {
        _ui.update { it.copy(index = i) }
        if (i >= _ui.value.items.size - 5) loadMore()
    }

    fun back() {
        _ui.update { it.copy(screen = Screen.BROWSE) }
    }

    private fun toast(msg: String) {
        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
    }

    fun setWallpaper(w: Wall, which: Int) {
        viewModelScope.launch {
            _ui.update { it.copy(busy = "Setting wallpaper...") }
            try {
                withContext(Dispatchers.IO) {
                    val bytes = Api.download(w.path)
                    val bmp = decodeBitmap(bytes)
                    WallpaperManager.getInstance(ctx).setBitmap(bmp, null, true, which)
                }
                toast("Wallpaper set")
            } catch (e: Exception) {
                toast("Failed: " + (e.message ?: "error"))
            }
            _ui.update { it.copy(busy = null) }
        }
    }

    fun save(w: Wall, onSaved: ((Uri, String) -> Unit)?) {
        viewModelScope.launch {
            _ui.update { it.copy(busy = "Saving...") }
            try {
                val res = withContext(Dispatchers.IO) { saveBytes(w, Api.download(w.path)) }
                if (onSaved == null) toast("Saved to Pictures/Wallpapers") else onSaved(res.first, res.second)
            } catch (e: Exception) {
                toast("Failed: " + (e.message ?: "error"))
            }
            _ui.update { it.copy(busy = null) }
        }
    }

    private fun saveBytes(w: Wall, bytes: ByteArray): Pair<Uri, String> {
        val png = w.path.endsWith(".png", ignoreCase = true)
        val mime = if (png) "image/png" else "image/jpeg"
        val ext = if (png) "png" else "jpg"
        val values = ContentValues()
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "wallhaven-" + w.id + "." + ext)
        values.put(MediaStore.Images.Media.MIME_TYPE, mime)
        values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Wallpapers")
        values.put(MediaStore.Images.Media.IS_PENDING, 1)
        val resolver = ctx.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw RuntimeException("Could not create file")
        val out = resolver.openOutputStream(uri) ?: throw RuntimeException("Could not write file")
        out.use { it.write(bytes) }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return Pair(uri, mime)
    }
}
