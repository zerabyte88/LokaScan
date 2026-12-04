package com.local.lokascan

import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

const val MIME_PDF = "application/pdf"
const val MIME_DOCX =
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"

object DocxWriter {
    private val ILLEGAL_FILE_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F]""")
    private val MULTI_UNDERSCORES = Regex("""_+""")
    private val TRAILING_DOC_EXTENSION = Regex("""(?i)(\.docx|\.pdf)+$""")
    private const val MAX_STEM_LENGTH = 100

    fun escapeXml(text: String): String {
        if (text.isEmpty()) return ""
        val sb = StringBuilder(text.length + 16)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch.isHighSurrogate()) {
                if (i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                    sb.append(ch).append(text[i + 1])
                    i += 2
                    continue
                }
                i++
                continue
            }
            if (ch.isLowSurrogate()) {
                i++
                continue
            }
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                '\t', '\n', '\r' -> sb.append(ch)
                else -> {
                    val code = ch.code
                    if (code >= 0x20 && code != 0xFFFE && code != 0xFFFF) {
                        sb.append(ch)
                    }
                }
            }
            i++
        }
        return sb.toString()
    }

    fun defaultDocxStem(originalDisplayName: String, timestamp: String): String {
        val withoutExtension = originalDisplayName.trim().replace(TRAILING_DOC_EXTENSION, "")
        val cleaned = withoutExtension
            .replace(ILLEGAL_FILE_CHARS, "_")
            .replace(MULTI_UNDERSCORES, "_")
            .trim { it == '.' || it == '_' || it.isWhitespace() }
            .take(MAX_STEM_LENGTH)
            .trimEnd('.', '_', ' ')
        return cleaned.ifBlank { "LokaScan_$timestamp" }
    }

    fun sanitizeDocxFileName(rawName: String, timestamp: String): String =
        "${defaultDocxStem(rawName, timestamp)}.docx"

    fun writePagesToDocx(pagesText: List<String>, outputStream: OutputStream) {
        val zip = ZipOutputStream(outputStream, StandardCharsets.UTF_8)
        writeZipEntry(zip, "[Content_Types].xml", CONTENT_TYPES_XML)
        writeZipEntry(zip, "_rels/.rels", ROOT_RELS_XML)
        writeZipEntry(zip, "word/_rels/document.xml.rels", DOCUMENT_RELS_XML)
        writeZipEntry(zip, "word/styles.xml", STYLES_XML)
        writeZipEntry(zip, "word/document.xml", buildDocumentXml(pagesText))
        zip.finish()
        zip.flush()
    }

    private fun buildDocumentXml(pagesText: List<String>): String {
        val sb = StringBuilder(1024)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append('\n')
        sb.append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
        sb.append("<w:body>")

        if (pagesText.isEmpty()) {
            sb.append("<w:p/>")
        } else {
            pagesText.forEachIndexed { pageIndex, rawPage ->
                if (pageIndex > 0) {
                    sb.append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
                }
                val normalized = rawPage.replace("\r\n", "\n").replace('\r', '\n')
                val lines = normalized.split('\n')
                for (line in lines) {
                    if (line.isEmpty()) {
                        sb.append("<w:p/>")
                    } else {
                        sb.append("""<w:p><w:r><w:t xml:space="preserve">""")
                        sb.append(escapeXml(line))
                        sb.append("</w:t></w:r></w:p>")
                    }
                }
            }
        }

        sb.append(SECTION_PROPERTIES_XML)
        sb.append("</w:body></w:document>")
        return sb.toString()
    }

    private fun writeZipEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private const val CONTENT_TYPES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

    private const val ROOT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private const val DOCUMENT_RELS_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private const val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault>
      <w:rPr>
        <w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Calibri"/>
        <w:sz w:val="22"/>
        <w:szCs w:val="22"/>
      </w:rPr>
    </w:rPrDefault>
    <w:pPrDefault>
      <w:pPr>
        <w:spacing w:after="120" w:line="276" w:lineRule="auto"/>
      </w:pPr>
    </w:pPrDefault>
  </w:docDefaults>
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
    <w:qFormat/>
  </w:style>
</w:styles>"""

    private const val SECTION_PROPERTIES_XML =
        """<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440" w:header="720" w:footer="720" w:gutter="0"/></w:sectPr>"""
}
