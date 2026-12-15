package com.swu.os.facelite.person

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PeopleCsvParserTest {
    @Test
    fun parsesBomHeaderQuotesAndEscapedQuotes() {
        val csv = "\uFEFFname,gender,age,label,phone,note\r\n" +
            "\"王,小明\",男,32,A-01,13800138000,\"备注含\"\"引号\"\"\"\r\n"

        val rows = PeopleCsvParser.parse(csv)

        assertEquals(1, rows.size)
        assertEquals("王,小明", rows.first().name)
        assertEquals(32, rows.first().age)
        assertEquals("备注含\"引号\"", rows.first().note)
    }

    @Test
    fun ignoresBlankRowsAndInvalidAge() {
        val csv = "姓名,性别,年龄,编号,手机号,备注\n" +
            "\n" +
            "李四,女,999,B-02,,测试\n"

        val rows = PeopleCsvParser.parse(csv)

        assertEquals(1, rows.size)
        assertNull(rows.first().age)
    }

    @Test
    fun acceptsHeaderlessCsv() {
        val rows = PeopleCsvParser.parse("赵六,,25,C-03,13900139000,普通人员")

        assertEquals(1, rows.size)
        assertEquals("赵六", rows.first().name)
        assertEquals("C-03", rows.first().label)
    }
}
