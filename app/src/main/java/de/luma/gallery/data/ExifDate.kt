package de.luma.gallery.data

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Setzt nur die Aufnahmezeit in einem vorhandenen EXIF-Block. ExifInterface baut den Block neu auf und verliert dabei
 * Felder, die es nicht kennt (Windows-Stichwörter), und verschiebt Herstellerdaten, deren Verweise dann ins Leere zeigen.
 */
internal object ExifDate {
    // Ganzer Abschnitt in der Datei; tiff: Anfang des eigentlichen EXIF-Blocks darin
    private class Block(val kind: Kind, val start: Long, val end: Long, val tiff: Long, val tiffEnd: Long)
    private enum class Kind { JPEG, PNG, WEBP }
    private val exif = "Exif\u0000\u0000".toByteArray()

    /** false: noch kein EXIF-Block vorhanden, target ist dann nicht angelegt. */
    fun copy(source: File, target: File, date: String, offset: String): Boolean {
        RandomAccessFile(source, "r").use { file ->
            val block = find(file) ?: return false
            if (block.tiffEnd - block.tiff !in 8..16_000_000) throw IOException("EXIF size")
            val old = ByteArray((block.tiffEnd - block.tiff).toInt()); file.seek(block.tiff); file.readFully(old)
            val fresh = try { stamp(old, date, offset) } catch (error: IndexOutOfBoundsException) { throw IOException("EXIF structure", error) }
            val section = section(block.kind, fresh)
            target.outputStream().use { output ->
                fun part(from: Long, to: Long) { file.seek(from); val buffer = ByteArray(65536); var left = to - from
                    while (left > 0) { val count = file.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt()); if (count < 0) throw IOException("End of file"); output.write(buffer, 0, count); left -= count } }
                part(0, block.start); output.write(section); part(block.end, file.length())
            }
            // WebP nennt am Anfang die Gesamtlänge
            if (block.kind == Kind.WEBP) RandomAccessFile(target, "rw").use {
                file.seek(4); val size = Integer.reverseBytes(file.readInt()) + section.size - (block.end - block.start).toInt()
                it.seek(4); it.writeInt(Integer.reverseBytes(size))
            }
        }
        return true
    }

    private fun section(kind: Kind, tiff: ByteArray): ByteArray = when (kind) {
        Kind.JPEG -> { if (tiff.size + 8 > 65535) throw IOException("EXIF size"); ByteBuffer.allocate(tiff.size + 10).putShort(0xffe1.toShort()).putShort((tiff.size + 8).toShort()).put(exif).put(tiff).array() }
        Kind.PNG -> { val body = "eXIf".toByteArray() + tiff; ByteBuffer.allocate(body.size + 8).putInt(tiff.size).put(body).putInt(java.util.zip.CRC32().apply { update(body) }.value.toInt()).array() }
        Kind.WEBP -> ByteBuffer.allocate(8 + tiff.size + tiff.size % 2).order(ByteOrder.LITTLE_ENDIAN).put("EXIF".toByteArray()).putInt(tiff.size).put(tiff).array()
    }

    private fun find(file: RandomAccessFile): Block? {
        val length = file.length(); if (length < 16) return null
        fun bytes(at: Long, count: Int) = ByteArray(count).also { file.seek(at); file.readFully(it) }
        // Manche Programme schreiben die JPEG-Kennung auch in PNG und WebP
        fun body(at: Long, end: Long) = if (end - at >= 6 && bytes(at, 6).contentEquals(exif)) at + 6 else at
        val head = ByteBuffer.wrap(bytes(0, 12))
        if (head.getShort(0) == 0xffd8.toShort()) {
            var at = 2L
            while (at + 4 <= length) {
                val mark = ByteBuffer.wrap(bytes(at, 4)); if (mark.get(0) != 0xff.toByte()) return null
                val type = mark.get(1).toInt() and 255
                if (type == 0xff) { at++; continue }
                if (type == 0xda || type == 0xd9) return null
                val end = at + 2 + (mark.getShort(2).toInt() and 0xffff); if (end > length || end < at + 4) return null
                if (type == 0xe1 && body(at + 4, end) != at + 4) return Block(Kind.JPEG, at, end, at + 10, end)
                at = end
            }
        } else if (head.getLong(0) == 0x89504e470d0a1a0aUL.toLong()) {
            var at = 8L
            while (at + 12 <= length) {
                val mark = ByteBuffer.wrap(bytes(at, 8)); val end = at + 12 + (mark.getInt(0).toLong() and 0xffffffffL); if (end > length) return null
                when (String(mark.array(), 4, 4, Charsets.ISO_8859_1)) { "IEND" -> return null; "eXIf" -> return Block(Kind.PNG, at, end, body(at + 8, end - 4), end - 4) }
                at = end
            }
        } else if (String(head.array(), 0, 4, Charsets.ISO_8859_1) == "RIFF" && String(head.array(), 8, 4, Charsets.ISO_8859_1) == "WEBP") {
            var at = 12L
            while (at + 8 <= length) {
                val mark = ByteBuffer.wrap(bytes(at, 8)).order(ByteOrder.LITTLE_ENDIAN); val size = mark.getInt(4).toLong() and 0xffffffffL
                val end = at + 8 + size + size % 2; if (end > length) return null
                if (String(mark.array(), 0, 4, Charsets.ISO_8859_1) == "EXIF") return Block(Kind.WEBP, at, end, body(at + 8, at + 8 + size), at + 8 + size)
                at = end
            }
        }
        return null
    }

    /** Vorhandene Felder werden an Ort und Stelle überschrieben; fehlende kommen in ein neues Verzeichnis am Ende, alles Übrige bleibt, wo es ist. */
    internal fun stamp(tiff: ByteArray, date: String, offset: String): ByteArray {
        val order = when (String(tiff, 0, 2, Charsets.ISO_8859_1)) { "II" -> ByteOrder.LITTLE_ENDIAN; "MM" -> ByteOrder.BIG_ENDIAN; else -> throw IOException("EXIF header") }
        var out = tiff.copyOf(); var data = ByteBuffer.wrap(out).order(order)
        fun append(bytes: ByteArray): Int { val at = out.size + out.size % 2; out = out.copyOf(at + bytes.size); bytes.copyInto(out, at); data = ByteBuffer.wrap(out).order(order); return at }
        fun short(at: Int) = data.getShort(at).toInt() and 0xffff
        fun entry(directory: Int, tag: Int) = (0 until short(directory)).map { directory + 2 + it * 12 }.firstOrNull { short(it) == tag }
        // pointer: Stelle, an der die Lage des Verzeichnisses steht
        fun add(pointer: Int, tag: Int, type: Int, count: Int, value: Int) {
            val directory = data.getInt(pointer); val entries = (0 until short(directory)).map { index -> ByteArray(12) { data.get(directory + 2 + index * 12 + it) } }
            val next = data.getInt(directory + 2 + entries.size * 12)
            val added = ByteBuffer.allocate(12).order(order).putShort(tag.toShort()).putShort(type.toShort()).putInt(count).putInt(value).array()
            val sorted = (entries + added).sortedBy { ByteBuffer.wrap(it).order(order).getShort().toInt() and 0xffff }
            val fresh = ByteBuffer.allocate(6 + sorted.size * 12).order(order).putShort(sorted.size.toShort()); sorted.forEach(fresh::put); fresh.putInt(next)
            val at = append(fresh.array()); data.putInt(pointer, at)
        }
        if (entry(data.getInt(4), POINTER) == null) { val empty = append(ByteArray(6)); add(4, POINTER, 4, 1, empty) }
        val pointer = entry(data.getInt(4), POINTER)!! + 8
        fun text(tag: Int, value: String) {
            val bytes = value.toByteArray(Charsets.US_ASCII) + 0; val found = entry(data.getInt(pointer), tag)
            if (found == null) { val at = append(bytes); add(pointer, tag, 2, bytes.size, at) }
            else if (short(found + 2) == 2 && data.getInt(found + 4) == bytes.size) { val at = data.getInt(found + 8); if (at < 8 || at + bytes.size > out.size) throw IOException("EXIF structure"); bytes.copyInto(out, at) }
            else { val at = append(bytes); data.putShort(found + 2, 2); data.putInt(found + 4, bytes.size); data.putInt(found + 8, at) }
        }
        text(0x9003, date); text(0x9011, offset)
        // Bruchteile der alten Sekunde gelten nicht mehr
        entry(data.getInt(pointer), 0x9291)?.let { data.putShort(it + 2, 2); data.putInt(it + 4, 2); data.putInt(it + 8, 0); data.put(it + 8, '0'.code.toByte()) }
        return out
    }
    private const val POINTER = 0x8769
}
