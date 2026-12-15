package com.swu.os.facelite.person

data class PeopleCsvRow(
    val name: String,
    val gender: String,
    val age: Int?,
    val label: String,
    val phone: String,
    val note: String,
)

object PeopleCsvParser {
    fun parse(csv: String): List<PeopleCsvRow> {
        val rows = parseRows(csv.removePrefix("\uFEFF"))
        if (rows.isEmpty()) return emptyList()
        val firstCell = rows.first().firstOrNull()?.trim()?.lowercase().orEmpty()
        val hasHeader = firstCell == "name" || firstCell == "姓名"
        return rows.drop(if (hasHeader) 1 else 0).mapNotNull { fields ->
            val name = fields.getOrNull(0)?.trim().orEmpty()
            if (name.isEmpty()) return@mapNotNull null
            val ageText = fields.getOrNull(2)?.trim().orEmpty()
            PeopleCsvRow(
                name = name,
                gender = fields.getOrNull(1)?.trim().orEmpty(),
                age = ageText.toIntOrNull()?.takeIf { it in 1..120 },
                label = fields.getOrNull(3)?.trim().orEmpty(),
                phone = fields.getOrNull(4)?.trim().orEmpty(),
                note = fields.getOrNull(5)?.trim().orEmpty(),
            )
        }
    }

    private fun parseRows(csv: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val row = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var index = 0
        while (index < csv.length) {
            val ch = csv[index]
            when {
                ch == '"' && quoted && index + 1 < csv.length && csv[index + 1] == '"' -> {
                    field.append('"')
                    index++
                }
                ch == '"' -> quoted = !quoted
                ch == ',' && !quoted -> {
                    row += field.toString()
                    field.clear()
                }
                (ch == '\n' || ch == '\r') && !quoted -> {
                    if (ch == '\r' && index + 1 < csv.length && csv[index + 1] == '\n') {
                        index++
                    }
                    row += field.toString()
                    if (row.any { it.isNotEmpty() }) rows += row.toList()
                    row.clear()
                    field.clear()
                }
                else -> field.append(ch)
            }
            index++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) {
            row += field.toString()
            if (row.any { it.isNotEmpty() }) rows += row.toList()
        }
        return rows
    }
}
