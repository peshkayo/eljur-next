package dev.eljurx.ui.messages

import dev.eljurx.data.MessagePreview
import dev.eljurx.data.hasNextPage

internal data class InboxPages(
    val messages: List<MessagePreview> = emptyList(),
    val nextPage: Int? = 1,
) {
    fun append(page: List<MessagePreview>, total: Int): InboxPages {
        val number = nextPage ?: return this
        val knownIds = messages.mapTo(mutableSetOf()) { it.id }
        val added = page.filter { knownIds.add(it.id) }
        return InboxPages(
            messages + added,
            (number + 1).takeIf { added.isNotEmpty() && hasNextPage(number, page.size, total) },
        )
    }

    fun matching(query: String): List<MessagePreview> {
        val words = query.trim().normalized().split(Regex("\\s+")).filter(String::isNotEmpty)
        if (words.isEmpty()) return messages
        return messages.filter { message ->
            val text = "${message.sender} ${message.subject} ${message.shortText}".normalized()
            words.all { it in text }
        }
    }
}

private fun String.normalized() = lowercase().replace('ё', 'е')
