package hu.jozsi.phone.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.provider.ContactsContract
import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Contact photos with a small in-memory LRU cache (no image library).
 * Thumbnails (~96 px) for lists, full-size photo (downsampled to [maxPx]) for the grid and call screen.
 */
object PhotoLoader {
    private const val TAG = "NyaliPhoto"
    private val cache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    /** Keys known to have no photo, so we do not query again. */
    private val missing = LruCache<String, Boolean>(2000)

    private fun key(id: Long, hi: Boolean) = "$id:${if (hi) "h" else "t"}"

    fun cached(id: Long, hi: Boolean): Bitmap? = cache.get(key(id, hi))

    fun knownMissing(id: Long, hi: Boolean): Boolean = missing.get(key(id, hi)) == true

    suspend fun load(ctx: Context, id: Long, hi: Boolean, maxPx: Int = 720): Bitmap? = withContext(Dispatchers.IO) {
        loadBlocking(ctx, id, hi, maxPx)
    }

    fun loadBlocking(ctx: Context, id: Long, hi: Boolean, maxPx: Int = 720): Bitmap? {
        val k = key(id, hi)
        cache.get(k)?.let { return it }
        if (missing.get(k) == true || id <= 0) return null
        if (!Perms.has(ctx, Manifest.permission.READ_CONTACTS)) return null
        val bmp = try {
            val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
            val bytes = ContactsContract.Contacts.openContactPhotoInputStream(ctx.contentResolver, uri, hi)
                ?.use { it.readBytes() }
            bytes?.let { decode(it, maxPx) }
        } catch (e: Exception) {
            Log.w(TAG, "photo load failed", e)
            null
        }
        if (bmp == null) {
            missing.put(k, true)
            // no high-res photo: fall back to the thumbnail
            return if (hi) loadBlocking(ctx, id, false, maxPx) else null
        }
        cache.put(k, bmp)
        return bmp
    }

    private fun decode(bytes: ByteArray, maxPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
