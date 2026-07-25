package com.example.petu.feature.finance.domain.ingestion.sms

import android.content.Context
import android.provider.Telephony
import com.example.petu.feature.finance.domain.ingestion.RawMessage
import com.example.petu.feature.finance.domain.ingestion.TransactionSource
import com.example.petu.feature.finance.domain.ingestion.TransactionSourceIds
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject

/**
 * `petuFull`-flavor-only capture path (ADR-005): full historical backfill via
 * `content://sms/inbox` + `READ_SMS`, since the Play ban on that permission only
 * applies to apps actually distributed through the Play Store. No `RECEIVE_SMS`
 * broadcast receiver (rejected in the ADR - still a restricted permission with the
 * same Play problem, plus receiver-priority fragility); [events] returns nothing,
 * relying on [NotificationListenerSource][com.example.petu.feature.finance.domain.ingestion.notification.NotificationListenerServiceImpl]'s
 * live capture plus this source's periodic re-scan (`FinanceIngestWorker`) to cover
 * what a live receiver would otherwise catch.
 */
class SmsInboxSourceImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : TransactionSource {

    override val id: String = TransactionSourceIds.SMS_INBOX

    override fun events(): Flow<RawMessage> = emptyFlow()

    override suspend fun backfill(since: Instant): List<RawMessage> = withContext(Dispatchers.IO) {
        val messages = mutableListOf<RawMessage>()
        val projection = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        val selection = "${Telephony.Sms.DATE} > ?"
        val selectionArgs = arrayOf(since.toEpochMilli().toString())

        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            "${Telephony.Sms.DATE} ASC",
        )?.use { cursor ->
            val addressIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
            while (cursor.moveToNext()) {
                val address = cursor.getString(addressIndex) ?: continue
                val body = cursor.getString(bodyIndex) ?: continue
                val date = cursor.getLong(dateIndex)
                messages.add(
                    RawMessage(
                        sourceId = TransactionSourceIds.SMS_INBOX,
                        sender = address,
                        body = body,
                        postedAt = Instant.ofEpochMilli(date),
                    ),
                )
            }
        }
        messages
    }
}
