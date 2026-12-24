// SPDX-License-Identifier: GPL-3.0-only
package com.inkorithm53.privategallery

import android.content.Context
import android.graphics.*
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import com.caverock.androidsvg.SVG
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.*

object Images {
    private val thumbs = object:LruCache<String,Bitmap>(32*1024*1024) {
        override fun sizeOf(key:String,value:Bitmap)=value.allocationByteCount
    }
    fun clear() = thumbs.evictAll()
    private fun bytes(input: InputStream, max: Int): ByteArray {
        val out=java.io.ByteArrayOutputStream(); val buffer=ByteArray(65536)
        while(true) { val n=input.read(buffer); if(n<0) break; require(out.size().toLong()+n<=max) { "Image exceeds decoder limit." }; out.write(buffer,0,n) }
        return out.toByteArray()
    }
    fun thumbnail(context:Context,p:Photo,limit:Int=256):Bitmap? {
        val key="${p.key}|${p.date}|${p.size}|$limit"
        thumbs.get(key)?.let{return it}
        return decode(context,p,limit)?.also { thumbs.put(key,it) }
    }
    fun decode(context:Context,p:Photo,limit:Int=2048):Bitmap? = try {
        val r=context.contentResolver
        if(p.extension=="svg" || p.mime=="image/svg+xml") {
            val xml=checkNotNull(r.openInputStream(p.uri)).use { bytes(it,4*1024*1024) }.toString(Charsets.UTF_8)
            require(!Regex("<!DOCTYPE|<!ENTITY",RegexOption.IGNORE_CASE).containsMatchIn(xml))
            // The bundled SVG renderer has no custom external resource resolver.
            val svg=SVG.getFromString(xml)
            val w=svg.documentWidth.takeIf{it.isFinite() && it>0} ?: svg.documentViewBox?.width() ?: 512f
            val h=svg.documentHeight.takeIf{it.isFinite() && it>0} ?: svg.documentViewBox?.height() ?: 512f
            val scale=min(1f,limit/max(w,h))
            val bw=(w*scale).roundToInt().coerceIn(1,limit)
            val bh=(h*scale).roundToInt().coerceIn(1,limit)
            Bitmap.createBitmap(bw,bh,Bitmap.Config.ARGB_8888).also { svg.renderToCanvas(Canvas(it),RectF(0f,0f,bw.toFloat(),bh.toFloat())) }
        } else if(p.extension in Formats.raw) {
            val raw=runCatching { checkNotNull(r.openInputStream(p.uri)).use { ExifInterface(it).thumbnailBytes } }.getOrNull()
            raw?.let { scale(BitmapFactory.decodeByteArray(it,0,it.size),limit) }
                ?: native(context,p.uri,limit)
        } else {
            native(context,p.uri,limit) ?: when(p.extension) {
                "tif","tiff","ico" -> {
                    val data=checkNotNull(r.openInputStream(p.uri)).use { bytes(it,32*1024*1024) }
                    val decoded=if(p.extension=="ico") ExtraFormats.ico(data) else ExtraFormats.tiff(data)
                    scale(decoded,limit)
                }
                else -> null
            }
        }
    } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null }
    private fun scale(b:Bitmap?,limit:Int):Bitmap? {
        b ?: return null
        if(max(b.width,b.height)<=limit) return b
        val ratio=limit.toFloat()/max(b.width,b.height)
        return Bitmap.createScaledBitmap(b,max(1,(b.width*ratio).toInt()),max(1,(b.height*ratio).toInt()),true)
    }
    private fun native(context:Context,uri:Uri,limit:Int):Bitmap? {
        val r=context.contentResolver
        if(Build.VERSION.SDK_INT>=28) {
            try {
                return ImageDecoder.decodeBitmap(ImageDecoder.createSource(r,uri)) { decoder,info,_ ->
                    val w=info.size.width; val h=info.size.height
                    val ratio=min(1f,limit.toFloat()/max(w,h))
                    decoder.setTargetSize(max(1,(w*ratio).toInt()),max(1,(h*ratio).toInt()))
                    decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } catch(_: Exception) { }
        }
        return try {
            val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,opts) }
            if(opts.outWidth<=0 || opts.outHeight<=0) return null
            var sample=1
            while(max(opts.outWidth,opts.outHeight)/sample>limit*2) sample*=2
            opts.inJustDecodeBounds=false; opts.inSampleSize=sample
            val b=r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,opts) } ?: return null
            val exif=runCatching { r.openInputStream(uri)?.use { ExifInterface(it) } }.getOrNull()
            val matrix=Matrix()
            when(exif?.getAttributeInt(ExifInterface.TAG_ORIENTATION,1)) {
                2 -> matrix.setScale(-1f,1f)
                3 -> matrix.setRotate(180f)
                4 -> matrix.setScale(1f,-1f)
                5 -> { matrix.setRotate(90f); matrix.postScale(-1f,1f) }
                6 -> matrix.setRotate(90f)
                7 -> { matrix.setRotate(270f); matrix.postScale(-1f,1f) }
                8 -> matrix.setRotate(270f)
            }
            scale(if(matrix.isIdentity) b else Bitmap.createBitmap(b,0,0,b.width,b.height,matrix,true),limit)
        } catch(_: Exception) { null }
    }
    fun animation(context:Context,p:Photo):Drawable? {
        if(Build.VERSION.SDK_INT<28 || p.extension !in setOf("gif","webp","apng","png")) return null
        return runCatching {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.contentResolver,p.uri)) { decoder,info,_ ->
                val ratio=min(1f,2048f/max(info.size.width,info.size.height))
                decoder.setTargetSize(max(1,(info.size.width*ratio).toInt()),max(1,(info.size.height*ratio).toInt()))
            }.takeIf { it is AnimatedImageDrawable }
        }.getOrNull()
    }
    fun transform(b:Bitmap,rotation:Int,flip:Boolean,crop:Boolean):Bitmap {
        val source=if(crop) { val side=min(b.width,b.height); Bitmap.createBitmap(b,(b.width-side)/2,(b.height-side)/2,side,side) } else b
        val m=Matrix().apply { postRotate(rotation.toFloat()); if(flip) postScale(-1f,1f) }
        return if(m.isIdentity) source else Bitmap.createBitmap(source,0,0,source.width,source.height,m,true)
    }
    fun metadata(context:Context,p:Photo):List<Pair<String,String>> {
        val details=mutableListOf("Filename" to p.name,"Format" to p.mime,"Size" to "${p.size} bytes","Folder" to p.album)
        if(p.width>0) details.add("Dimensions" to "${p.width} × ${p.height}")
        runCatching {
            context.contentResolver.openInputStream(p.uri)?.use { input ->
                val e=ExifInterface(input)
                listOf("Camera" to ExifInterface.TAG_MODEL,"Manufacturer" to ExifInterface.TAG_MAKE,"Date captured" to ExifInterface.TAG_DATETIME_ORIGINAL,"Exposure" to ExifInterface.TAG_EXPOSURE_TIME,"ISO" to ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,"Focal length" to ExifInterface.TAG_FOCAL_LENGTH).forEach { (label,tag) -> e.getAttribute(tag)?.let{details.add(label to it)} }
                e.latLong?.let{details.add("GPS coordinates" to "${it[0]}, ${it[1]}")}
            }
        }
        return details
    }
}
object ExtraFormats {
    fun ico(data:ByteArray):Bitmap? = runCatching {
        val b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        require(data.size>=22 && b.getShort(0).toInt()==0 && b.getShort(2).toInt()==1)
        val count=b.getShort(4).toInt() and 65535; require(count in 1..256 && 6+count*16<=data.size)
        val entries=(0 until count).map { 6+16*it }.sortedByDescending { (data[it].toInt() and 255).let { v->if(v==0)256 else v } }
        for(e in entries){
            val len=b.getInt(e+8); val offset=b.getInt(e+12)
            if(len<=0 || offset<0 || offset.toLong()+len>data.size) continue
            val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeByteArray(data,offset,len,bounds)
            if(bounds.outWidth in 1..256 && bounds.outHeight in 1..256) BitmapFactory.decodeByteArray(data,offset,len)?.let{return it}
            RasterDecoders.icoDib(data,offset,len)?.let{return Bitmap.createBitmap(it.pixels,it.width,it.height,Bitmap.Config.ARGB_8888)}

        }
        null
    }.getOrNull()
    fun tiff(data:ByteArray):Bitmap? = RasterDecoders.tiff(data)?.let { Bitmap.createBitmap(it.pixels,it.width,it.height,Bitmap.Config.ARGB_8888) }
}
