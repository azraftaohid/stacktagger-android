package me.azraftaohid.stacktagger.domain.logic

import java.util.Locale
import me.azraftaohid.stacktagger.domain.model.ImageStack
import me.azraftaohid.stacktagger.domain.model.TagItem

/**
 * Builds the tag inventory CSV: RFC 4180 quoting, formula-injection-safe text cells,
 * [Locale.ROOT] numbers, CRLF line endings and a leading UTF-8 BOM.
 */
object CsvReportFormatter {
    private const val BOM_CODE_POINT = 0xFEFF

    /** UTF-8 byte-order mark written at the start of the report. */
    val BOM: String = Char(BOM_CODE_POINT).toString()
    private const val LINE_END = "\r\n"
    private const val FORMULA_GUARD = "'"
    private val FORMULA_TRIGGERS = charArrayOf('=', '+', '-', '@', '\t', '\r')
    private val QUOTE_TRIGGERS = charArrayOf(',', '"', '\r', '\n')

    val HEADER = listOf(
        "Stack Name",
        "Image Order",
        "Image Title",
        "Tag Label",
        "Sequence Number",
        "Normalized X",
        "Normalized Y",
        "Shape Style",
        "Custom Label"
    )

    fun format(stack: ImageStack): String {
        val imagesById = stack.images.associateBy { it.id }
        val sortedTags = stack.tags.sortedWith(
            compareBy<TagItem> { imagesById[it.imageId]?.displayOrder ?: 0 }
                .thenBy { it.sequenceNumber }
                .thenBy { it.placementOrder }
        )
        val sb = StringBuilder(BOM)
        sb.append(HEADER.joinToString(",") { textCell(it) }).append(LINE_END)
        for (tag in sortedTags) {
            val image = imagesById[tag.imageId]
            val orderNum = (image?.displayOrder ?: 0) + 1
            val row = listOf(
                textCell(stack.name),
                orderNum.toString(),
                textCell(image?.title ?: "Image $orderNum"),
                textCell(tag.label),
                tag.sequenceNumber.toString(),
                formatCoordinate(tag.normalizedX),
                formatCoordinate(tag.normalizedY),
                tag.style.shapeStyle.name,
                tag.isCustomLabel.toString()
            )
            sb.append(row.joinToString(",")).append(LINE_END)
        }
        return sb.toString()
    }

    fun formatCoordinate(value: Float): String = String.format(Locale.ROOT, "%.4f", value)

    /** Escapes one text cell: formula prefix first, then RFC 4180 quoting. */
    fun textCell(value: String): String {
        val guarded = if (value.isNotEmpty() && value[0] in FORMULA_TRIGGERS) {
            FORMULA_GUARD + value
        } else {
            value
        }
        return if (guarded.any { it in QUOTE_TRIGGERS }) {
            "\"" + guarded.replace("\"", "\"\"") + "\""
        } else {
            guarded
        }
    }
}
