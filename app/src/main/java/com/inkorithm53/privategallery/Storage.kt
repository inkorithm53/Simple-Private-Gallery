// SPDX-License-Identifier: GPL-3.0-only
package com.inkorithm53.privategallery

import android.content.*
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import androidx.room.*
import androidx.room.Entity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class Photo(val uri: Uri, val name: String, val album: String, val size: Long,
    val date: Long, val mime: String, val width: Int = 0, val height: Int = 0,
    val document: Boolean = false, val parent: Uri? = null) {
    val extension get() = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    val key get() = uri.toString()
}
object Formats {
    val extensions = setOf("jpg","jpeg","jpe","png","apng","gif","webp","bmp","dib","heic","heif","avif","tif","tiff","svg","ico","dng","cr2","cr3","nef","nrw","arw","sr2","raf","orf","rw2")
    val raw = setOf("dng","cr2","cr3","nef","nrw","arw","sr2","raf","orf","rw2")
    fun accepts(name: String, mime: String?) = mime?.startsWith("image/") == true || name.substringAfterLast('.', "").lowercase(Locale.ROOT) in extensions
    fun local(uri: Uri) = uri.scheme == "content" && uri.pathSegments.firstOrNull() != "picker" && uri.authority in setOf("media","com.android.externalstorage.documents","com.android.providers.downloads.documents","com.android.providers.media.documents")
}
enum class Sort { NEWEST, OLDEST, NAME, SIZE, FORMAT }
fun sortedPhotos(items: List<Photo>, sort: Sort): List<Photo> = when(sort) {
    Sort.NEWEST -> items.sortedByDescending { it.date }
    Sort.OLDEST -> items.sortedBy { it.date }
    Sort.NAME -> items.sortedBy { it.name.lowercase(Locale.ROOT) }
    Sort.SIZE -> items.sortedByDescending { it.size }
    Sort.FORMAT -> items.sortedWith(compareBy({ it.extension },{ it.name.lowercase(Locale.ROOT) }))
}

@Entity(tableName = "flags")
data class Flag(@PrimaryKey val id: String, val kind: String)
@Dao interface Flags {
    @Query("SELECT * FROM flags") suspend fun all(): List<Flag>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(flag: Flag)
    @Query("DELETE FROM flags WHERE id = :id") suspend fun remove(id: String)
}
@Database(entities = [Flag::class], version = 1, exportSchema = false)
abstract class GalleryDb : RoomDatabase() { abstract fun flags(): Flags }

class Storage(private val context: Context) {
    private val resolver = context.contentResolver
    fun trees(): List<Uri> = resolver.persistedUriPermissions.filter { it.isReadPermission && Formats.local(it.uri) && DocumentsContract.isTreeUri(it.uri) }.map { it.uri }
    fun addTree(uri: Uri) {
        require(Formats.local(uri)) { "Only local Android storage folders are supported." }
        try { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        catch (_: SecurityException) { resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }
    fun forgetTree(uri: Uri) {
        val grant = resolver.persistedUriPermissions.firstOrNull { it.uri == uri } ?: return
        val flags = (if(grant.isReadPermission) Intent.FLAG_GRANT_READ_URI_PERMISSION else 0) or (if(grant.isWritePermission) Intent.FLAG_GRANT_WRITE_URI_PERMISSION else 0)
        resolver.releasePersistableUriPermission(uri, flags)
    }
    suspend fun scan(): List<Photo> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Photo>()
        try {
            val collection = if(Build.VERSION.SDK_INT >= 29) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL) else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val cols = arrayOf("_id","_display_name","bucket_display_name","_size","date_modified","mime_type","width","height") + if(Build.VERSION.SDK_INT>=29) arrayOf("relative_path") else emptyArray()
            resolver.query(collection,cols,null,null,null)?.use { c ->
                while(c.moveToNext()) {
                    val id=c.getLong(0); val name=c.getString(1) ?: "Image $id"
                    val folder=if(Build.VERSION.SDK_INT>=29) c.getString(8)?.trimEnd('/') else null
                    result.add(Photo(ContentUris.withAppendedId(collection,id),name,folder?.takeIf{it.isNotBlank()} ?: c.getString(2) ?: "Pictures",
                        c.getLong(3),c.getLong(4)*1000,c.getString(5) ?: "image/*",c.getInt(6),c.getInt(7)))
                }
            }
        } catch (_: SecurityException) { } catch (_: IllegalArgumentException) { }
        // Selected folder access also discovers formats not indexed by MediaStore.
        val known = result.mapTo(mutableSetOf()){it.key}
        for(tree in trees()) {
            val root = DocumentFile.fromTreeUri(context, tree) ?: continue
            val queue = ArrayDeque<Pair<DocumentFile,String>>()
            queue.add(root to (root.name ?: "Folder"))
            val seen = mutableSetOf<String>()
            while(queue.isNotEmpty() && seen.size < 100000) {
                val (dir,path) = queue.removeFirst()
                if(!seen.add(dir.uri.toString())) continue
                val children = try { dir.listFiles() } catch (_: Exception) { emptyArray() }
                for(child in children) {
                    val name = child.name ?: continue
                    if(child.isDirectory) queue.add(child to "$path/$name")
                    else if(child.isFile && Formats.accepts(name,child.type)) {
                        // Do not deduplicate by filename: different files can have identical names and sizes.
                        val mapped = if(Build.VERSION.SDK_INT>=29) runCatching { MediaStore.getMediaUri(context,child.uri) }.getOrNull() else null
                        if((mapped==null || mapped.toString() !in known) && known.add(child.uri.toString())) result.add(Photo(child.uri,name,path,child.length(),child.lastModified(),child.type ?: "image/*",document=true,parent=dir.uri))
                    }
                }
            }
        }
        result.distinctBy { it.key }
    }
    fun fromUri(uri: Uri): Photo? {
        if(!Formats.local(uri)) return null
        return try {
            resolver.query(uri,arrayOf("_display_name","_size"),null,null,null)?.use { c ->
                if(c.moveToFirst()) Photo(uri,c.getString(0) ?: "Image","Opened image",c.getLong(1),0,resolver.getType(uri) ?: "image/*",document=DocumentsContract.isDocumentUri(context,uri)) else null
            }
        } catch (_: Exception) { null }
    }
    fun rename(photo: Photo, name: String) {
        require(name.isNotBlank() && name != "." && name != ".." && '/' !in name && '\\' !in name && name.none { it.isISOControl() }) { "Invalid filename." }
        if(photo.document) checkNotNull(DocumentsContract.renameDocument(resolver,photo.uri,name)) { "Provider refused rename." }
        else check(resolver.update(photo.uri,ContentValues().apply{put(MediaStore.MediaColumns.DISPLAY_NAME,name)},null,null)>0) { "Could not rename." }
    }
    fun delete(photo: Photo) {
        if(photo.document) check(DocumentsContract.deleteDocument(resolver,photo.uri)) { "Provider refused deletion." }
        else check(resolver.delete(photo.uri,null,null)>0) { "Could not delete." }
    }
    fun copy(photo: Photo, tree: Uri): Uri {
        require(Formats.local(tree)) { "Only local folders are supported." }
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val uri = checkNotNull(DocumentsContract.createDocument(resolver,root,photo.mime,photo.name)) { "Could not create file." }
        try {
            checkNotNull(resolver.openInputStream(photo.uri)).use { input ->
                checkNotNull(resolver.openOutputStream(uri,"w")).use { output -> input.copyTo(output) }
            }
            return uri
        } catch(e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver,uri) }; throw e
        }
    }
}
