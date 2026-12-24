package com.inkorithm53.privategallery

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.Assert.*
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(AndroidJUnit4::class)
class DecoderTest {
    @Test fun nativePngJpegWebp() {
        val b=Bitmap.createBitmap(8,8,Bitmap.Config.ARGB_8888).apply{eraseColor(Color.RED)}
        for(format in listOf(Bitmap.CompressFormat.PNG,Bitmap.CompressFormat.JPEG,Bitmap.CompressFormat.WEBP)) {
            val data=ByteArrayOutputStream().also{assertTrue(b.compress(format,90,it))}.toByteArray()
            val decoded=BitmapFactory.decodeByteArray(data,0,data.size)
            assertEquals(8,decoded.width);assertEquals(8,decoded.height)
        }
    }
    @Test fun ico32Bit() {
        val b=ByteBuffer.allocate(66).order(ByteOrder.LITTLE_ENDIAN)
        b.putShort(2,1);b.putShort(4,1);b.put(6,1);b.put(7,1);b.putShort(10,1);b.putShort(12,32);b.putInt(14,44);b.putInt(18,22)
        b.putInt(22,40);b.putInt(26,1);b.putInt(30,2);b.putShort(34,1);b.putShort(36,32);b.putInt(62,Color.RED)
        assertEquals(Color.RED,ExtraFormats.ico(b.array())!!.getPixel(0,0))
        assertNull(ExtraFormats.ico(byteArrayOf(0,1,2)))
    }
    @Test fun baselineTiff() {
        val b=ByteBuffer.allocate(148).order(ByteOrder.LITTLE_ENDIAN)
        b.put(0,73);b.put(1,73);b.putShort(2,42);b.putInt(4,8);b.putShort(8,10)
        val entries=listOf(256 to 1,257 to 1,258 to 8,259 to 1,262 to 1,273 to 147,277 to 1,278 to 1,279 to 1,284 to 1)
        entries.forEachIndexed{i,(tag,value)->val off=10+12*i;b.putShort(off,tag.toShort());b.putShort(off+2,3);b.putInt(off+4,1);b.putShort(off+8,value.toShort())}
        b.put(147,127.toByte())
        assertEquals(Color.rgb(127,127,127),ExtraFormats.tiff(b.array())!!.getPixel(0,0))
        assertNull(ExtraFormats.tiff(byteArrayOf(0,1,2)))
    }
    @Test fun editingChangesDimensions() {
        val b=Bitmap.createBitmap(8,4,Bitmap.Config.ARGB_8888)
        val r=Images.transform(b,90,false,false)
        assertEquals(4,r.width);assertEquals(8,r.height)
        assertEquals(4,Images.transform(b,0,false,true).width)
    }
}
