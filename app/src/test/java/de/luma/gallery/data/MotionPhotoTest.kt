package de.luma.gallery.data

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MotionPhotoTest {
    // JPEG-Anfang mit APP1-Segment, wie Kameras das XMP ablegen
    private fun head(xmp: String) = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte(), 0, 0) +
        "http://ns.adobe.com/xap/1.0/\u0000<x:xmpmeta xmlns:x=\"adobe:ns:meta/\">$xmp</x:xmpmeta>".toByteArray(Charsets.ISO_8859_1) + ByteArray(64)

    private fun container(vararg items: String) = "<rdf:Description Camera:MotionPhoto=\"1\" Camera:MotionPhotoVersion=\"1\"><Container:Directory><rdf:Seq>" +
        items.joinToString("") { "<rdf:li rdf:parseType=\"Resource\"><Container:Item $it/></rdf:li>" } + "</rdf:Seq></Container:Directory></rdf:Description>"

    @Test fun googleMotionPhotoUsesVideoLengthFromFileEnd() {
        val xmp = container("Item:Mime=\"image/jpeg\" Item:Semantic=\"Primary\" Item:Length=\"0\" Item:Padding=\"0\"",
            "Item:Mime=\"video/mp4\" Item:Semantic=\"MotionPhoto\" Item:Length=\"1000\" Item:Padding=\"0\"")
        assertEquals(MotionPhoto.Video(4000, 1000), MotionPhoto.fromXmp(head(xmp), 5000))
    }

    @Test fun googleMotionPhotoSkipsItemsBehindTheVideo() {
        val xmp = container("Item:Mime=\"image/jpeg\" Item:Semantic=\"Primary\" Item:Length=\"0\" Item:Padding=\"0\"",
            "Item:Mime=\"video/mp4\" Item:Semantic=\"MotionPhoto\" Item:Length=\"1000\"",
            "Item:Mime=\"image/jpeg\" Item:Semantic=\"GainMap\" Item:Length=\"300\" Item:Padding=\"20\"")
        assertEquals(MotionPhoto.Video(3680, 1000), MotionPhoto.fromXmp(head(xmp), 5000))
    }

    @Test fun elementStyleXmpIsRead() {
        val xmp = "<rdf:Description><GCamera:MotionPhoto>1</GCamera:MotionPhoto><Container:Directory><rdf:Seq>" +
            "<rdf:li rdf:parseType=\"Resource\"><Container:Item><Item:Mime>image/jpeg</Item:Mime><Item:Semantic>Primary</Item:Semantic></Container:Item></rdf:li>" +
            "<rdf:li rdf:parseType=\"Resource\"><Container:Item><Item:Mime>video/mp4</Item:Mime><Item:Length>700</Item:Length></Container:Item></rdf:li>" +
            "</rdf:Seq></Container:Directory></rdf:Description>"
        assertEquals(MotionPhoto.Video(1300, 700), MotionPhoto.fromXmp(head(xmp), 2000))
    }

    @Test fun microVideoOffsetCountsFromFileEnd() {
        val xmp = "<rdf:Description GCamera:MicroVideo=\"1\" GCamera:MicroVideoVersion=\"1\" GCamera:MicroVideoOffset=\"1500\" GCamera:MicroVideoPresentationTimestampUs=\"966000\"/>"
        assertEquals(MotionPhoto.Video(2500, 1500), MotionPhoto.fromXmp(head(xmp), 4000))
    }

    @Test fun offsetsOutsideTheFileAreRejected() {
        assertNull(MotionPhoto.fromXmp(head("<rdf:Description GCamera:MicroVideo=\"1\" GCamera:MicroVideoOffset=\"9000\"/>"), 4000))
        assertNull(MotionPhoto.fromXmp(head("<rdf:Description GCamera:MicroVideo=\"1\" GCamera:MicroVideoOffset=\"4000\"/>"), 4000))
        assertNull(MotionPhoto.fromXmp(head(container("Item:Mime=\"image/jpeg\" Item:Length=\"0\"", "Item:Mime=\"video/mp4\" Item:Length=\"6000\"")), 5000))
        assertNull(MotionPhoto.fromXmp(head("<rdf:Description GCamera:MicroVideo=\"1\" GCamera:MicroVideoOffset=\"100\"/>"), 0))
    }

    @Test fun withoutXmpOrFlagThereIsNoVideo() {
        assertNull(MotionPhoto.fromXmp(ByteArray(4096) { (it * 31).toByte() }, 10_000))
        assertNull(MotionPhoto.fromXmp(ByteArray(0), 10_000))
        assertNull(MotionPhoto.fromXmp(head("<rdf:Description Camera:MotionPhoto=\"0\" GCamera:MicroVideoOffset=\"100\"/>"), 10_000))
        assertFalse(MotionPhoto.flagged("<x Camera:MotionPhotoVersion=\"1\"/>"))
        assertTrue(MotionPhoto.flagged("<x GCamera:MotionPhoto=\"1\"/>"))
    }

    @Test fun samsungTrailerPointsBehindTheMarker() {
        val name = "MotionPhoto_Data".toByteArray(Charsets.ISO_8859_1)
        val mp4 = byteArrayOf(0, 0, 0, 24) + "ftypmp42".toByteArray(Charsets.ISO_8859_1) + ByteArray(28)
        val entry = ByteBuffer.allocate(8 + name.size + mp4.size).order(ByteOrder.LITTLE_ENDIAN)
            .putShort(0).putShort(0x0a30).putInt(name.size).put(name).put(mp4).array()
        val photo = ByteArray(100)
        val dir = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN).put("SEFH".toByteArray()).putInt(107).putInt(1)
            .putShort(0).putShort(0x0a30).putInt(entry.size).putInt(entry.size).array()
        val end = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putInt(dir.size).put("SEFT".toByteArray()).array()
        val file = photo + entry + dir + end
        val entries = MotionPhoto.samsungEntries(file.copyOfRange(file.size - 64, file.size), file.size.toLong())
        assertEquals(listOf(MotionPhoto.Video(100, entry.size.toLong())), entries)
        val video = MotionPhoto.samsungVideo(file.copyOfRange(100, 124), entries.single())!!
        assertEquals(MotionPhoto.Video(124, mp4.size.toLong()), video)
        assertEquals(0, MotionPhoto.mp4Shift(file.copyOfRange(video.start.toInt(), video.start.toInt() + 8)))
        // XMP-Längen, die auf den Marker statt auf das MP4 zeigen, werden bis zum MP4 vorgerückt
        assertEquals(24, MotionPhoto.mp4Shift(file.copyOfRange(100, 164)))
        assertNull(MotionPhoto.samsungVideo(ByteArray(24), entries.single()))
        assertTrue(MotionPhoto.samsungEntries(photo, 100).isEmpty())
    }
}
