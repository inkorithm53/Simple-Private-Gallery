package com.inkorithm53.privategallery
import java.nio.ByteBuffer
import java.nio.ByteOrder

private fun tiff(order:ByteOrder,mode:Int=1,compression:Int=1):ByteArray{
    val b=ByteBuffer.allocate(148).order(order)
    b.put(0,if(order==ByteOrder.LITTLE_ENDIAN)73 else 77)
    b.put(1,b.get(0));b.putShort(2,42);b.putInt(4,8);b.putShort(8,10)
    val tags=listOf(256 to 1,257 to 1,258 to 8,259 to compression,262 to mode,273 to 147,277 to 1,278 to 1,279 to 1,284 to 1)
    tags.forEachIndexed{i,(tag,value)->val off=10+i*12;b.putShort(off,tag.toShort());b.putShort(off+2,3);b.putInt(off+4,1);b.putShort(off+8,value.toShort())}
    b.put(147,127.toByte());return b.array()
}
fun main(){
    for(o in listOf(ByteOrder.LITTLE_ENDIAN,ByteOrder.BIG_ENDIAN)){
        val r=checkNotNull(RasterDecoders.tiff(tiff(o)))
        check(r.width==1 && r.height==1 && r.pixels.single()==0xff7f7f7f.toInt())
        check(RasterDecoders.tiff(tiff(o,0))!!.pixels.single()==0xff808080.toInt())
        check(RasterDecoders.tiff(tiff(o,compression=5))==null)
    }
    check(RasterDecoders.tiff(byteArrayOf(1,2,3))==null)
    check(RasterDecoders.tiff(tiff(ByteOrder.LITTLE_ENDIAN).copyOf(147))==null)
    val ico=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    ico.putInt(0,40);ico.putInt(4,1);ico.putInt(8,2);ico.putShort(12,1);ico.putShort(14,32);ico.putInt(40,0xffff0000.toInt())
    check(RasterDecoders.icoDib(ico.array(),0,44)!!.pixels.single()==0xffff0000.toInt())
    check(RasterDecoders.icoDib(ico.array(),0,43)==null)
    val bad=ico.array().copyOf();ByteBuffer.wrap(bad).order(ByteOrder.LITTLE_ENDIAN).putInt(4,Int.MAX_VALUE)
    check(RasterDecoders.icoDib(bad,0,44)==null)
    println("PASS: TIFF little and big endian, white-is-zero, unsupported compression, malformed/truncated data; ICO DIB pixel, truncation and oversized dimensions.")
}
