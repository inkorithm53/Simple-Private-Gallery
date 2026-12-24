package com.inkorithm53.privategallery

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.*
import org.junit.Test

class RasterTest {
    private fun tiff(order:ByteOrder,mode:Int=1,compression:Int=1):ByteArray {
        val b=ByteBuffer.allocate(148).order(order)
        b.put(0,if(order==ByteOrder.LITTLE_ENDIAN)73 else 77)
        b.put(1,b.get(0));b.putShort(2,42);b.putInt(4,8);b.putShort(8,10)
        val tags=listOf(256 to 1,257 to 1,258 to 8,259 to compression,262 to mode,273 to 147,277 to 1,278 to 1,279 to 1,284 to 1)
        tags.forEachIndexed{i,(tag,value)->val off=10+i*12;b.putShort(off,tag.toShort());b.putShort(off+2,3);b.putInt(off+4,1);b.putShort(off+8,value.toShort())}
        b.put(147,127.toByte());return b.array()
    }
    @Test fun tiffEndiannessAndInvertedGray() {
        for(order in listOf(ByteOrder.LITTLE_ENDIAN,ByteOrder.BIG_ENDIAN)){
            val r=checkNotNull(RasterDecoders.tiff(tiff(order)))
            assertEquals(1,r.width);assertEquals(1,r.height);assertEquals(0xff7f7f7f.toInt(),r.pixels.single())
            assertEquals(0xff808080.toInt(),RasterDecoders.tiff(tiff(order,0))!!.pixels.single())
            assertNull(RasterDecoders.tiff(tiff(order,compression=5)))
        }
    }
    @Test fun malformedTiff() {
        assertNull(RasterDecoders.tiff(byteArrayOf(1,2,3)))
        assertNull(RasterDecoders.tiff(tiff(ByteOrder.LITTLE_ENDIAN).copyOf(147)))
    }
    @Test fun icoPixelAndBounds(){
        val b=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        b.putInt(0,40);b.putInt(4,1);b.putInt(8,2);b.putShort(12,1);b.putShort(14,32);b.putInt(40,0xffff0000.toInt())
        assertEquals(0xffff0000.toInt(),RasterDecoders.icoDib(b.array(),0,44)!!.pixels.single())
        assertNull(RasterDecoders.icoDib(b.array(),0,43))
        b.putInt(4,Int.MAX_VALUE);assertNull(RasterDecoders.icoDib(b.array(),0,44))
    }
}
