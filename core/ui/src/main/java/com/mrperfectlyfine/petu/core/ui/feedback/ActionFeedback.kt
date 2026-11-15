package com.mrperfectlyfine.petu.core.ui.feedback

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * App-wide, short-lived confirmation messages for user-triggered mutations.
 *
 * Kept as a tiny event stream rather than screen-local snackbars so a confirmation
 * survives immediate navigation (for example: Save -> pop editor).
 */
@Singleton
class ActionFeedback @Inject constructor() {
    private val events = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = events.receiveAsFlow()

    fun show(message: String) {
        events.trySend(message)
    }
}
