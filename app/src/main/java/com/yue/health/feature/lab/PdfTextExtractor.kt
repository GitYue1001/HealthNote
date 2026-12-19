package com.yue.health.feature.lab

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import java.io.File

/**
 * 用 PDFBox-Android 按页提取 PDF 文本（保留页码）。
 * 使用前须先调用 [init]（App 启动时做一次字体资源初始化）。
 */
object PdfTextExtractor {

    /** 全局初始化（PDFBox 资源加载器需要 Android Context，App.onCreate 调用一次）。 */
    fun init(context: android.content.Context) {
        com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(context.applicationContext)
    }

    data class PageText(val page: Int, val text: String)

    /** 按页提取文本；损坏 / 非 PDF 文件抛异常，由上层捕获降级。 */
    fun extract(file: File): List<PageText> {
        PDDocument.load(file).use { doc ->
            val stripper = PDFTextStripper()
            return (1..doc.numberOfPages).map { page ->
                stripper.startPage = page
                stripper.endPage = page
                PageText(page, stripper.getText(doc))
            }
        }
    }

    fun pageCount(file: File): Int =
        PDDocument.load(file).use { it.numberOfPages }
}
