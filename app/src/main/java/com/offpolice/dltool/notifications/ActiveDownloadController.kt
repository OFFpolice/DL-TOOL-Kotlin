package com.offpolice.dltool.notifications

import java.util.concurrent.atomic.AtomicReference

object ActiveDownloadController {

    private val cancelHandler = AtomicReference<(() -> Unit)?>(null)

    fun registerCancelHandler(handler: () -> Unit) {
        cancelHandler.set(handler)
    }

    fun clearCancelHandler(handler: () -> Unit) {
        cancelHandler.compareAndSet(handler, null)
    }

    fun requestCancel(): Boolean {
        val handler = cancelHandler.get() ?: return false
        handler.invoke()
        return true
    }
}
