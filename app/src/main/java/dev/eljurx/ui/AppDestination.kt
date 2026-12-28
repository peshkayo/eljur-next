package dev.eljurx.ui

import android.content.Context
import android.content.Intent

internal enum class AppDestination(val route: String) {
    SCHEDULE("schedule"), HOMEWORK("homework"), MARKS("marks"), MESSAGES("messages");

    fun intent(context: Context) = Intent(context, MainActivity::class.java).apply {
        action = "${context.packageName}.OPEN_$name"
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
    }

    companion object {
        fun from(context: Context, intent: Intent) =
            entries.firstOrNull { intent.action == "${context.packageName}.OPEN_${it.name}" }
    }
}
