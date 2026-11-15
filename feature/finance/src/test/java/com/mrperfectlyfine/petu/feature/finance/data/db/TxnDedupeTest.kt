package com.mrperfectlyfine.petu.feature.finance.data.db

import androidx.room.Room
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.data.model.TxnSource
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Exercises the production SQL rather than the ingestion fake's predicate. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class TxnDedupeTest {
    private val db = Room.inMemoryDatabaseBuilder(
        RuntimeEnvironment.getApplication(), FinanceDatabase::class.java,
    ).allowMainThreadQueries().build()
    private val dao get() = db.txnDao()
    private val time = Instant.parse("2026-10-09T12:00:00Z")

    @After fun close() = db.close()

    private fun spend(amount: Long = 10_000, merchant: String = "DINER") = Txn(
        amountMinor = amount,
        direction = Direction.DEBIT,
        merchant = merchant,
        merchantNormalized = merchant,
        category = Category.RESTAURANTS,
        occurredAt = time,
    )

    private suspend fun nearby(amount: Long, merchant: String = "DINER", accountId: Long? = null) =
        dao.findNearby(Direction.DEBIT, amount, accountId, merchant, time.minusSeconds(180), time.plusSeconds(180))

    @Test fun outgoingSplitMatchesOriginalPaymentRatherThanPersonalShare() = runBlocking {
        val id = dao.upsert(spend(5_000).copy(originalAmountMinor = 10_000))
        assertEquals(id, nearby(10_000)?.id)
        assertNull(nearby(5_000))
    }

    @Test fun receivedShareDoesNotConsumeAnIndependentBankNotification() = runBlocking {
        dao.upsert(spend(5_000).copy(source = TxnSource.NEARBY_SPLIT, originalAmountMinor = 10_000))
        assertNull(nearby(10_000))
        assertNull(nearby(5_000))
    }

    @Test fun unknownMerchantDoesNotWildcardMatchAnotherPurchase() = runBlocking {
        dao.upsert(spend(merchant = ""))
        assertNull(nearby(10_000))
        assertNull(nearby(10_000, merchant = ""))
    }

    @Test fun unsplitCaptureStillMatchesCompatibleMerchantOrKnownAccount() = runBlocking {
        val id = dao.upsert(spend(merchant = "DINER ORDER"))
        assertEquals(id, nearby(10_000)?.id)
        assertNull(nearby(10_000, merchant = "GROCER"))
        dao.deleteById(id)
        val accountId = dao.upsert(spend(merchant = "").copy(accountId = 7))
        assertEquals(accountId, nearby(10_000, merchant = "", accountId = 7)?.id)
        assertNull(nearby(10_000, accountId = 8))
        assertNull(dao.findNearby(Direction.CREDIT, 10_000, 7, "", time.minusSeconds(180), time.plusSeconds(180)))
        assertNull(dao.findNearby(Direction.DEBIT, 10_000, 7, "", time.plusSeconds(1), time.plusSeconds(180)))
    }
}
