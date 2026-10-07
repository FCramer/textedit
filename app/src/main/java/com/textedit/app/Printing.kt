package com.textedit.app

import android.annotation.SuppressLint
import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.text.TextUtils
import android.webkit.WebView
import android.webkit.WebViewClient
import com.textedit.app.data.Settings

/** Prints plain text by laying it out as preformatted HTML in an off-screen WebView. */
object Printing {
    // The WebView must stay referenced until the print framework has taken the document.
    private var pending: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    fun print(context: Context, title: String, text: String, settings: Settings) {
        val wrap = if (settings.wrapLines) "pre-wrap" else "pre"
        val html = """
            <!doctype html><html><head><meta charset="utf-8"><style>
              @page { margin: 16mm; }
              body { margin: 0; }
              pre { font-family: monospace; font-size: 10pt; line-height: 1.35;
                    white-space: $wrap; overflow-wrap: anywhere; tab-size: ${settings.tabWidth}; }
            </style></head><body><pre>${TextUtils.htmlEncode(text)}</pre></body></html>
        """.trimIndent()
        val webView = WebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String?) {
                val manager = context.getSystemService(PrintManager::class.java) ?: return
                manager.print(
                    title,
                    view.createPrintDocumentAdapter(title),
                    PrintAttributes.Builder().build(),
                )
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        pending = webView
    }
}
