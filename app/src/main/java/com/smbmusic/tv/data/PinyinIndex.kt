package com.smbmusic.tv.data

import net.sourceforge.pinyin4j.PinyinHelper

/**
 * 歌名拼音索引：支持「拼音全拼」与「首字母」匹配。
 * 例：「晴天」→ 全拼 qingtian，首字母 qt。
 */
object PinyinIndex {

    data class Entry(val full: String, val initials: String)

    /** 单条标题的索引，供界面提前在后台线程算好 */
    fun build(title: String): Entry {
        val full = StringBuilder()
        val initials = StringBuilder()
        title.forEach { ch ->
            val syllables = runCatching { PinyinHelper.toHanyuPinyinStringArray(ch) }.getOrNull()
            val first = syllables?.firstOrNull()
            if (first != null) {
                val plain = first.filter { it in 'a'..'z' || it in '0'..'9' }
                if (plain.isNotEmpty()) {
                    full.append(plain)
                    initials.append(plain[0])
                    return@forEach
                }
            }
            val lower = ch.lowercaseChar()
            if (lower in 'a'..'z' || lower in '0'..'9') {
                full.append(lower)
                initials.append(lower)
            }
        }
        return Entry(full.toString(), initials.toString())
    }

    fun matches(title: String, query: String, entry: Entry? = null): Boolean {
        val q = query.lowercase().trim()
        if (q.isEmpty()) return false
        if (title.lowercase().contains(q)) return true
        val index = entry ?: build(title)
        return index.full.contains(q) || index.initials.contains(q)
    }
}
