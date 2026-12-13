package com.wallbrowser.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

data class Wall(
    val id: String,
    val url: String,
    val path: String,
    val thumb: String,
    val resolution: String,
    val fileSize: Long,
    val views: Int,
    val favorites: Int,
    val category: String,
    val purity: String
)

data class Filters(
    val q: String = "",
    val general: Boolean = true,
    val anime: Boolean = true,
    val people: Boolean = true,
    val sfw: Boolean = true,
    val sketchy: Boolean = false,
    val nsfw: Boolean = false,
    val sorting: String = "date_added",
    val order: String = "desc",
    val topRange: String = "1M",
    val atleast: String = "",
    val ratios: String = "",
    val colors: String = "",
    val hideAi: Boolean = true
)

data class SearchResult(val items: List<Wall>, val lastPage: Int, val seed: String?)

object Api {
    private val client = OkHttpClient()
    private const val UA = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"

    private fun b(v: Boolean) = if (v) "1" else "0"

    fun search(f: Filters, page: Int, seed: String?, key: String): SearchResult {
        val hasKey = key.isNotBlank()
        val cats = if (!f.general && !f.anime && !f.people) "100" else b(f.general) + b(f.anime) + b(f.people)
        var sfw = f.sfw
        val sketchy = f.sketchy
        val nsfw = f.nsfw && hasKey
        if (!sfw && !sketchy && !nsfw) sfw = true
        val purity = b(sfw) + b(sketchy) + b(nsfw)

        val ub = HttpUrl.Builder().scheme("https").host("wallhaven.cc").addPathSegments("api/v1/search")
            .addQueryParameter("categories", cats)
            .addQueryParameter("purity", purity)
            .addQueryParameter("sorting", f.sorting)
            .addQueryParameter("order", f.order)
            .addQueryParameter("page", page.toString())
            .addQueryParameter("ai_art_filter", b(f.hideAi))
        if (f.q.isNotBlank()) ub.addQueryParameter("q", f.q.trim())
        if (f.sorting == "toplist") ub.addQueryParameter("topRange", f.topRange)
        if (f.atleast.isNotBlank()) ub.addQueryParameter("atleast", f.atleast.trim())
        if (f.ratios.isNotBlank()) ub.addQueryParameter("ratios", f.ratios)
        if (f.colors.isNotBlank()) ub.addQueryParameter("colors", f.colors)
        if (f.sorting == "random" && !seed.isNullOrBlank()) ub.addQueryParameter("seed", seed)

        val rb = Request.Builder().url(ub.build()).header("User-Agent", UA)
        if (hasKey) rb.header("X-API-Key", key.trim())

        val body = client.newCall(rb.build()).execute().use { r ->
            if (r.code == 401) throw RuntimeException("API key rejected. Check it in Filters.")
            if (r.code == 429) throw RuntimeException("Too many requests. Wait a few seconds and retry.")
            if (!r.isSuccessful) throw RuntimeException("Server error " + r.code)
            r.body?.string() ?: throw RuntimeException("Empty response")
        }

        val json = JSONObject(body)
        val data = json.getJSONArray("data")
        val items = ArrayList<Wall>()
        for (i in 0 until data.length()) {
            val o = data.getJSONObject(i)
            val thumbs = o.optJSONObject("thumbs")
            items.add(
                Wall(
                    id = o.getString("id"),
                    url = o.optString("url"),
                    path = o.getString("path"),
                    thumb = thumbs?.optString("large") ?: o.getString("path"),
                    resolution = o.optString("resolution"),
                    fileSize = o.optLong("file_size"),
                    views = o.optInt("views"),
                    favorites = o.optInt("favorites"),
                    category = o.optString("category"),
                    purity = o.optString("purity")
                )
            )
        }
        val meta = json.optJSONObject("meta")
        val last = meta?.optInt("last_page", 1) ?: 1
        val newSeed = if (meta == null || meta.isNull("seed")) null else meta.optString("seed")
        return SearchResult(items, last, newSeed)
    }

    fun download(url: String): ByteArray {
        val req = Request.Builder().url(url).header("User-Agent", UA).build()
        client.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw RuntimeException("Download failed (" + r.code + ")")
            return r.body?.bytes() ?: throw RuntimeException("Empty download")
        }
    }
}

fun decodeBitmap(bytes: ByteArray, maxDim: Int = 4096): Bitmap {
    val o = BitmapFactory.Options()
    o.inJustDecodeBounds = true
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
    var sample = 1
    while (o.outWidth / sample > maxDim || o.outHeight / sample > maxDim) sample *= 2
    val o2 = BitmapFactory.Options()
    o2.inSampleSize = sample
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o2)
        ?: throw RuntimeException("Could not decode image")
}
