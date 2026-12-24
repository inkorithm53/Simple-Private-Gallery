package com.inkorithm53.privategallery

import org.junit.Assert.*
import org.junit.Test

class FormatsTest {
    @Test fun recognizedExtensions() {
        listOf("JPEG","png","webp","gif","BMP","AVIF","HEIC","TIFF","svg","ico","DNG","CR2","CR3","NEF","ARW","RAF","ORF","RW2").forEach {
            assertTrue(it,Formats.accepts("image."+it,"application/octet-stream"))
        }
    }
    @Test fun mimeAndNonImages() {
        assertTrue(Formats.accepts("unknown","image/x-custom"))
        assertFalse(Formats.accepts("program.apk","application/vnd.android.package-archive"))
        assertFalse(Formats.accepts("data.txt",null))
        assertFalse(Formats.accepts("image.jpg.exe",null))
    }
    @Test fun rawSubset() { assertTrue(Formats.extensions.containsAll(Formats.raw)); assertFalse("jpg" in Formats.raw) }
}
