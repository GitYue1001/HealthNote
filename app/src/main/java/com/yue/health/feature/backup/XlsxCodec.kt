package com.yue.health.feature.backup

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** 一个待写入 Excel 的工作表：表头 + 行（全部按文本写入）。 */
data class XlsxSheet(
    val name: String,
    val header: List<String>,
    val rows: List<List<String>> = emptyList()
)

/** 读回的工作表：原始行网格（第 0 行一般是表头，已补空串对齐到最大列数）。 */
data class XlsxTable(
    val name: String,
    val rows: List<List<String>>
) {
    fun header(): List<String> = rows.firstOrNull().orEmpty()
    fun dataRows(): List<List<String>> = rows.drop(1).filter { row -> row.any { it.isNotBlank() } }
}

/**
 * 轻量 xlsx 读写（v1.10.0）：不引第三方 Excel 库，用 JDK 自带 ZipStream 手写 / 解析
 * SpreadsheetML，APK 体积增量 ≈ 0；纯 JVM 代码可直接单测。
 *
 * 写入统一用 inlineStr（日期 / 文本原样保留，不丢前导零）；读取兼容 sharedStrings
 * （Excel/WPS 重新保存后常见）与 inlineStr，并解析合并数字、布尔原始值。
 */
object XlsxCodec {

    // ---------------- 写入 ----------------

    fun write(sheets: List<XlsxSheet>): ByteArray {
        require(sheets.isNotEmpty()) { "至少需要一个工作表" }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            put(zip, "[Content_Types].xml", contentTypes(sheets.size))
            put(zip, "_rels/.rels", rootRels())
            put(zip, "xl/workbook.xml", workbook(sheets))
            put(zip, "xl/_rels/workbook.xml.rels", workbookRels(sheets.size))
            put(zip, "xl/styles.xml", STYLES_XML)
            sheets.forEachIndexed { idx, sheet ->
                put(zip, "xl/worksheets/sheet${idx + 1}.xml", worksheet(sheet))
            }
        }
        return out.toByteArray()
    }

    private fun put(zip: ZipOutputStream, name: String, text: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(text.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }

    private fun contentTypes(count: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        append("""<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>""")
        append("""<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
        for (i in 1..count) {
            append("""<Override PartName="/xl/worksheets/sheet$i.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""")
        }
        append("</Types>")
    }

    private fun rootRels(): String =
        """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
            """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""" +
            """<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>""" +
            """</Relationships>"""

    private fun workbook(sheets: List<XlsxSheet>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("<sheets>")
        sheets.forEachIndexed { i, sheet ->
            val safeName = sheet.name.take(31).replace(Regex("[\\[\\]:*?/\\\\]"), "_")
            append("""<sheet name="${xmlEscape(safeName)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""")
        }
        append("</sheets></workbook>")
    }

    private fun workbookRels(count: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        for (i in 1..count) {
            append("""<Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet$i.xml"/>""")
        }
        append("""<Relationship Id="rId${count + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("</Relationships>")
    }

    private fun worksheet(sheet: XlsxSheet): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        val allRows = listOf(sheet.header) + sheet.rows
        allRows.forEachIndexed { rIdx, row ->
            val rowNum = rIdx + 1
            append("""<row r="$rowNum">""")
            val style = if (rIdx == 0) """ s="1"""" else ""
            row.forEachIndexed { cIdx, value ->
                if (value.isNotEmpty()) {
                    append("""<c r="${colName(cIdx)}$rowNum"$style t="inlineStr"><is><t xml:space="preserve">""")
                    append(xmlEscape(value))
                    append("</t></is></c>")
                }
            }
            append("</row>")
        }
        append("</sheetData></worksheet>")
    }

    private val STYLES_XML = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""" +
        """<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""" +
        """<fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>""" +
        """<fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill></fills>""" +
        """<borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>""" +
        """<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>""" +
        """<cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1"/></cellXfs>""" +
        """<cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles>""" +
        """</styleSheet>"""

    // ---------------- 读取 ----------------

    fun read(bytes: ByteArray): List<XlsxTable> {
        val entries = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zin ->
            var entry = zin.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && (entry.name.endsWith(".xml") || entry.name.endsWith(".rels"))) {
                    entries[entry.name] = zin.readBytes()
                }
                entry = zin.nextEntry
            }
        }
        fun text(name: String): String? = entries[name]?.toString(Charsets.UTF_8)

        val shared = parseSharedStrings(text("xl/sharedStrings.xml"))
        val relTargets = parseRels(text("xl/_rels/workbook.xml.rels"))
        val sheetRefs = parseWorkbookSheets(text("xl/workbook.xml"))
        val resolved: List<Pair<String, String>> = if (sheetRefs.isNotEmpty()) {
            sheetRefs.mapNotNull { (name, rid) ->
                val target = relTargets[rid] ?: return@mapNotNull null
                name to resolveTarget(target)
            }
        } else {
            entries.keys.filter { it.matches(Regex("xl/worksheets/sheet\\d+\\.xml")) }
                .sortedBy { it.filter { ch -> ch.isDigit() }.toIntOrNull() ?: 0 }
                .map { it.substringAfterLast('/').removeSuffix(".xml") to it }
        }
        return resolved.map { (name, path) ->
            XlsxTable(name = name, rows = parseSheet(text(path).orEmpty(), shared))
        }
    }

    private fun parseSharedStrings(xml: String?): List<String> {
        if (xml.isNullOrEmpty()) return emptyList()
        val si = Regex("<si\\b[^>]*>(.*?)</si>", setOf(RegexOption.DOT_MATCHES_ALL))
        val tTag = Regex("<t\\b[^>]*>(.*?)</t>", setOf(RegexOption.DOT_MATCHES_ALL))
        return si.findAll(xml).map { m ->
            tTag.findAll(m.groupValues[1]).joinToString("") { decodeXml(it.groupValues[1]) }
        }.toList()
    }

    private fun parseRels(xml: String?): Map<String, String> {
        if (xml.isNullOrEmpty()) return emptyMap()
        val rel = Regex("<Relationship\\b([^>]*?)/?>")
        val out = HashMap<String, String>()
        rel.findAll(xml).forEach { m ->
            val attrs = m.groupValues[1]
            val id = attr(attrs, "Id") ?: return@forEach
            val target = attr(attrs, "Target") ?: return@forEach
            out[id] = target
        }
        return out
    }

    private fun parseWorkbookSheets(xml: String?): List<Pair<String, String>> {
        if (xml.isNullOrEmpty()) return emptyList()
        val tag = Regex("<sheet\\b([^>]*?)/?>")
        return tag.findAll(xml).mapNotNull { m ->
            val attrs = m.groupValues[1]
            val name = attr(attrs, "name") ?: return@mapNotNull null
            val rid = attr(attrs, "r:id") ?: attrs.split("\\s+".toRegex())
                .firstOrNull { it.startsWith("r:id=") || it.startsWith("ns0:id=") }
                ?.substringAfter("=")?.trim('"', '\'') ?: return@mapNotNull null
            name to rid
        }.toList()
    }

    private fun resolveTarget(target: String): String {
        val t = target.removePrefix("/")
        return when {
            t.startsWith("xl/") -> t
            t.startsWith("worksheets/") -> "xl/$t"
            else -> "xl/$t"
        }
    }

    private fun parseSheet(xml: String, shared: List<String>): List<List<String>> {
        if (xml.isEmpty()) return emptyList()
        val rowRe = Regex("<row\\b[^>]*>(.*?)</row>", setOf(RegexOption.DOT_MATCHES_ALL))
        val cellRe = Regex("<c\\b([^>]*?)(?:/>|>(.*?)</c>)", setOf(RegexOption.DOT_MATCHES_ALL))
        val grid = ArrayList<MutableList<String>>()
        rowRe.findAll(xml).forEach { rm ->
            val cells = ArrayList<String>()
            cellRe.findAll(rm.groupValues[1]).forEach { cm ->
                val attrs = cm.groupValues[1]
                val body = cm.groups[2]?.value.orEmpty()
                val ref = attr(attrs, "r")
                val col = ref?.let { colIndexOf(it) } ?: cells.size
                while (cells.size < col) cells.add("")
                val type = attr(attrs, "t").orEmpty()
                val value = when (type) {
                    "s" -> {
                        val idx = rawValue(body).trim().toDoubleOrNull()?.toInt()
                        if (idx != null && idx in shared.indices) shared[idx] else ""
                    }
                    "inlineStr" -> Regex("<t\\b[^>]*>(.*?)</t>", setOf(RegexOption.DOT_MATCHES_ALL))
                        .findAll(body).joinToString("") { decodeXml(it.groupValues[1]) }
                    else -> decodeXml(rawValue(body))
                }
                if (cells.size == col) cells.add(value) else cells[col] = value
            }
            grid.add(cells)
        }
        val width = grid.maxOfOrNull { it.size } ?: 0
        return grid
            .map { row -> List(width) { i -> row.getOrElse(i) { "" } } }
            .let { rows -> rows.dropLastWhile { r -> r.all { it.isBlank() } } }
    }

    private fun rawValue(body: String): String =
        Regex("<v\\b[^>]*>(.*?)</v>", setOf(RegexOption.DOT_MATCHES_ALL))
            .find(body)?.groupValues?.get(1).orEmpty()

    private fun attr(attrs: String, name: String): String? =
        Regex("(?:^|\\s)${Regex.escape(name)}=\"([^\"]*)\"").find(attrs)?.groupValues?.get(1)
            ?.let(::decodeXml)
            ?: Regex("(?:^|\\s)${Regex.escape(name)}='([^']*)'").find(attrs)?.groupValues?.get(1)
                ?.let(::decodeXml)

    // ---------------- 通用纯函数 ----------------

    /** 列号 → Excel 列名：0→A，25→Z，26→AA。 */
    fun colName(index: Int): String {
        require(index >= 0) { "列号不能为负" }
        var n = index
        val sb = StringBuilder()
        while (true) {
            sb.insert(0, ('A' + n % 26))
            n = n / 26 - 1
            if (n < 0) break
        }
        return sb.toString()
    }

    /** 单元格引用（如 C7）→ 0 基列号。 */
    fun colIndexOf(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') col = col * 26 + (ch - 'A' + 1)
            else if (ch in 'a'..'z') col = col * 26 + (ch - 'a' + 1)
            else if (col > 0) break
        }
        return (col - 1).coerceAtLeast(0)
    }

    fun xmlEscape(s: String): String = buildString(s.length) {
        for (ch in s) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    fun decodeXml(s: String): String {
        if ('&' !in s) return s
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '&') {
                val semi = s.indexOf(';', i + 1)
                if (semi > i) {
                    val entity = s.substring(i + 1, semi)
                    val decoded: String? = when {
                        entity == "amp" -> "&"
                        entity == "lt" -> "<"
                        entity == "gt" -> ">"
                        entity == "quot" -> "\""
                        entity == "apos" -> "'"
                        entity.startsWith("#x") || entity.startsWith("#X") ->
                            entity.substring(2).toIntOrNull(16)?.let { code -> String(Character.toChars(code)) }
                        entity.startsWith("#") ->
                            entity.substring(1).toIntOrNull()?.let { code -> String(Character.toChars(code)) }
                        else -> null
                    }
                    if (decoded != null) {
                        out.append(decoded)
                        i = semi + 1
                        continue
                    }
                }
            }
            out.append(ch)
            i++
        }
        return out.toString()
    }
}
