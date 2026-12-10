package com.postbox.shared.notification

import com.postbox.shared.storage.PlatformContext
import com.postbox.shared.sync.ParcelStatusChange

interface StatusChangeNotifier {
    fun notifyStatusChanges(changes: List<ParcelStatusChange>)
}

expect fun createStatusChangeNotifier(context: PlatformContext): StatusChangeNotifier
