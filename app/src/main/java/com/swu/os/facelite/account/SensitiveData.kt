package com.swu.os.facelite.account

object SensitiveData {
    fun maskName(name: String): String {
        val trimmed = name.trim()
        if (trimmed.length <= 1) return trimmed.ifEmpty { "*" }
        return trimmed.first() + "*".repeat(trimmed.length - 1)
    }

    fun maskIdCard(idCard: String): String {
        val value = idCard.trim()
        if (value.length < 8) return "*".repeat(value.length)
        return value.take(3) + "*".repeat(value.length - 7) + value.takeLast(4)
    }

    fun maskPhone(phone: String): String {
        val value = phone.trim()
        if (value.length < 7) return "*".repeat(value.length)
        return value.take(3) + "****" + value.takeLast(4)
    }

    fun avatarText(name: String): String =
        name.trim().take(1).ifEmpty { "我" }
}
