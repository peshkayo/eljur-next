package dev.eljurx.ui.messages

import dev.eljurx.data.MessagePreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InboxPagesTest {
    @Test
    fun searchesPreviewsAcrossPagesAndCombinesWords() {
        val first = (1..50).map { preview(it) }
        val matching = preview(51).copy(sender = "Семён Иванов", subject = "Экскурсия", shortText = "Начало в субботу")
        val inbox = InboxPages().append(first, 51).append(listOf(matching), 51)

        assertEquals(listOf(matching), inbox.matching("семен субботу ЭКСКУРСИЯ"))
        assertEquals(emptyList<MessagePreview>(), inbox.matching("Семён воскресенье"))
        assertEquals(51, inbox.matching(" ").size)
        assertNull(inbox.nextPage)
    }

    @Test
    fun stopsWhenTheServerKeepsReturningTheSamePage() {
        val page = (1..50).map { preview(it) }
        val first = InboxPages().append(page, -1)
        val repeated = first.append(page, -1)

        assertEquals(2, first.nextPage)
        assertEquals(page, repeated.messages)
        assertNull(repeated.nextPage)
    }

    @Test
    fun keepsNewMessagesWhenPageBoundariesOverlap() {
        val first = InboxPages().append((1..50).map { preview(it) }, 52)
        val second = first.append(listOf(preview(50), preview(51), preview(52)), 52)

        assertEquals((1..52).map(Int::toString), second.messages.map { it.id })
        assertNull(second.nextPage)
    }

    private fun preview(id: Int) = MessagePreview(
        id.toString(), date = "", subject = "Урок", shortText = "", unread = false,
        sender = "Учитель", withFiles = false,
    )
}
