package com.partfinder.app.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent

object BrowserLauncher {
    fun openUrl(context: Context, url: String) {
        if (url.isBlank()) return
        val uri = Uri.parse(url)
        runCatching {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(context, uri)
        }.onFailure {
            val fallback = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(fallback) }
        }
    }
}

object ClipboardHelper {
    fun copyText(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun shareCsv(context: Context, title: String, csv: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, csv)
        }
        context.startActivity(Intent.createChooser(intent, "Export BOM CSV"))
    }
}

object Formatters {
    fun formatPrice(value: Double?): String = when {
        value == null -> "—"
        value < 0.10 -> "$${"%.4f".format(value)}"
        value < 1.0 -> "$${"%.3f".format(value)}"
        else -> "$${"%.2f".format(value)}"
    }

    fun formatCurrency(value: Double): String = "$${"%,.2f".format(value)}"

    fun formatStock(stock: Int): String = when {
        stock <= 0 -> "Out of Stock"
        stock >= 1_000_000 -> "${"%.1f".format(stock / 1_000_000.0)}M"
        stock >= 1_000 -> "${"%,d".format(stock)}"
        else -> stock.toString()
    }
}
