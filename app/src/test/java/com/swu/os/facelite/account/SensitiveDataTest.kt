package com.swu.os.facelite.account

import org.junit.Assert.assertEquals
import org.junit.Test

class SensitiveDataTest {
    @Test
    fun masksSensitiveValues() {
        assertEquals("石**", SensitiveData.maskName("石雨峰"))
        assertEquals("510***********1234", SensitiveData.maskIdCard("510123199901011234"))
        assertEquals("138****1234", SensitiveData.maskPhone("13812341234"))
        assertEquals("石", SensitiveData.avatarText("石雨峰"))
    }
}
