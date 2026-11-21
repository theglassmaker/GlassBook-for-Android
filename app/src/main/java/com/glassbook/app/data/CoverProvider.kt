package com.glassbook.app.data

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Covers, read-only, at content://<package>.covers/<file name>.
 *
 * Android Auto only loads artwork from content:// addresses, and the lock
 * screen and notification read the same addresses through Media3's bitmap
 * loader. It serves files from the covers folder and nothing else: the name in
 * the address must be a plain file name that exists there, so `..` or a path
 * can't reach anything outside it. Writing, inserting and querying are refused.
 *
 * Exported, because the car's media host is another app and has to be able to
 * open these. That means any app on the phone can read a book cover by name,
 * which is the whole of what's here.
 */
class CoverProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("Covers are read-only")
        val name = uri.lastPathSegment ?: throw FileNotFoundException()
        if (name.contains('/') || name.contains("..")) throw FileNotFoundException()
        val dir = File(context?.filesDir ?: throw FileNotFoundException(), CoverStore.DIR)
        val file = File(dir, name)
        if (file.parentFile?.canonicalPath != dir.canonicalPath || !file.isFile) throw FileNotFoundException()
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String = "image/*"

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        fun authority(context: Context) = "${context.packageName}.covers"

        /** The address for a stored cover, or null for a book without one. */
        fun uriFor(context: Context, coverPath: String?): Uri? {
            val name = coverPath?.let { File(it).name }?.takeIf { it.isNotBlank() } ?: return null
            return Uri.Builder()
                .scheme("content")
                .authority(authority(context))
                .appendPath(name)
                .build()
        }
    }
}
