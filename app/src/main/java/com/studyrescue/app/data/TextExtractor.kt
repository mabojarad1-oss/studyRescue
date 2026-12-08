package com.studyrescue.app.data

import android.util.Xml
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.text.Normalizer
import java.util.zip.ZipFile

fun normalize(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC)
    .replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "")
    .replace(Regex("[أإآ]"), "ا").replace('ى', 'ي').replace('ة', 'ه')
    .lowercase().replace(Regex("\\s+"), " ").trim()

/** Returns (page or slide or part number, text), plus a status. */
fun extract(file: File, type: String): Pair<List<Pair<Int, String>>, String> = when (type) {
    "pdf" -> PDDocument.load(file).use { doc ->
        val stripper = PDFTextStripper()
        val pages = (1..doc.numberOfPages).map {
            stripper.startPage = it
            stripper.endPage = it
            it to stripper.getText(doc).trim()
        }
        val empty = pages.count { it.second.length < 20 }
        pages to when (empty) { 0 -> "OK"; pages.size -> "OCR"; else -> "PARTIAL" }
    }
    else -> ZipFile(file).use { zip ->
        val slide = Regex("ppt/slides/slide(\\d+)\\.xml")
        val parts = if (type == "docx") {
            val entry = requireNotNull(zip.getEntry("word/document.xml"))
            zip.getInputStream(entry).use { xmlText(it) }.chunked(3000)
        } else {
            zip.entries().asSequence().filter { slide.matches(it.name) }
                .sortedBy { slide.find(it.name)!!.groupValues[1].toInt() }
                .map { e -> zip.getInputStream(e).use { xmlText(it) } }.toList()
        }
        parts.mapIndexed { i, t -> i + 1 to t.trim() } to "OK"
    }
}

private fun xmlText(input: InputStream): String {
    val parser = Xml.newPullParser()
    parser.setInput(input, null)
    val out = StringBuilder()
    var inText = false
    while (parser.next() != XmlPullParser.END_DOCUMENT) {
        val tag = parser.name?.substringAfter(':')
        when (parser.eventType) {
            XmlPullParser.START_TAG -> when (tag) {
                "t" -> inText = true
                "tab", "br" -> out.append(' ')
            }
            XmlPullParser.TEXT -> if (inText) out.append(parser.text)
            XmlPullParser.END_TAG -> when (tag) {
                "t" -> inText = false
                "p" -> out.append('\n')
            }
        }
    }
    return out.toString()
}
