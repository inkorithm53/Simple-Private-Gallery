// SPDX-License-Identifier: GPL-3.0-only
package com.inkorithm53.privategallery
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

data class Raster(val width:Int,val height:Int,val pixels:IntArray)
object RasterDecoders {
    fun icoDib(data:ByteArray,offset:Int,len:Int):Raster? = runCatching {
        require(offset>=0 && len>=40 && offset.toLong()+len<=data.size)
        val b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        val header=b.getInt(offset)
        require(header>=40 && header<=len)
        val w=b.getInt(offset+4);val h=b.getInt(offset+8)/2
        val start=offset+header
        require(w in 1..256 && h in 1..256 && b.getShort(offset+14).toInt()==32 && b.getInt(offset+16)==0 && start.toLong()+w*h*4<=offset.toLong()+len)
        val pixels=IntArray(w*h)
        for(y in 0 until h) for(x in 0 until w) pixels[(h-1-y)*w+x]=b.getInt(start+(y*w+x)*4)
        // Older icons may use AND mask instead of alpha. Honor it when present.
        if(pixels.all{it ushr 24==0}) {
            val maskStart=start+w*h*4; val stride=((w+31)/32)*4
            val hasMask=maskStart.toLong()+stride*h<=offset.toLong()+len
            for(y in 0 until h) for(x in 0 until w){
                val i=(h-1-y)*w+x
                val transparent=hasMask && ((data[maskStart+y*stride+x/8].toInt() and 255) and (128 shr (x%8)))!=0
                if(!transparent) pixels[i]=pixels[i] or 0xff000000.toInt()
            }
        }
        Raster(w,h,pixels)
    }.getOrNull()
    // Baseline 8-bit, contiguous, uncompressed TIFF strips. Other encodings deliberately fail closed.
    fun tiff(data:ByteArray):Raster? = runCatching {
        require(data.size>=8)
        val b=ByteBuffer.wrap(data).order(when(String(data,0,2,Charsets.US_ASCII)){"II"->ByteOrder.LITTLE_ENDIAN;"MM"->ByteOrder.BIG_ENDIAN;else->error("Byte order")})
        require(b.getShort(2).toInt()==42)
        val ifd=b.getInt(4); require(ifd>=8 && ifd.toLong()+2<=data.size)
        val count=b.getShort(ifd).toInt() and 65535; require(ifd.toLong()+2+count*12<=data.size)
        val tags=mutableMapOf<Int,IntArray>()
        for(i in 0 until count){
            val off=ifd+2+i*12; val tag=b.getShort(off).toInt() and 65535
            val type=b.getShort(off+2).toInt(); val n=b.getInt(off+4); val unit=when(type){3->2;4->4;else->continue}
            if(n !in 1..65536) continue
            val start=if(n.toLong()*unit<=4) off+8 else b.getInt(off+8)
            if(start<0 || start.toLong()+n.toLong()*unit>data.size) continue
            tags[tag]=IntArray(n){j->if(unit==2) b.getShort(start+j*2).toInt() and 65535 else b.getInt(start+j*4)}
        }
        fun get(tag:Int,default:Int=0)=tags[tag]?.firstOrNull() ?: default
        val w=get(256); val h=get(257); val samples=get(277,1); val mode=get(262); val rows=get(278,h)
        require(w>0 && h>0 && w.toLong()*h<=8_000_000 && rows>0 && get(259,1)==1 && get(284,1)==1 && get(274,1)==1)
        require(tags[258]?.all{it==8}==true && ((mode in 0..1 && samples==1)||(mode==2 && samples in 3..4)))
        val offsets=checkNotNull(tags[273]); val lengths=checkNotNull(tags[279]); val pixels=IntArray(w*h)
        var y=0
        for(i in offsets.indices){
            if(y>=h) break
            val lines=min(rows,h-y); val offset=offsets[i]; val needed=w.toLong()*lines*samples
            require(i<lengths.size && offset>=0 && needed<=lengths[i] && offset.toLong()+needed<=data.size)
            var pos=offset
            for(j in 0 until lines) for(x in 0 until w) {
                val r=data[pos++].toInt() and 255
                val color=if(mode==2){val g=data[pos++].toInt() and 255;val bl=data[pos++].toInt() and 255;val a=if(samples==4)data[pos++].toInt() and 255 else 255;(a shl 24) or (r shl 16) or (g shl 8) or bl}
                else { val v=if(mode==0)255-r else r; (0xff000000.toInt() or (v shl 16) or (v shl 8) or v) }
                pixels[(y+j)*w+x]=color
            }
            y+=lines
        }
        require(y==h)
        Raster(w,h,pixels)
    }.getOrNull()
}
