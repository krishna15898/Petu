package com.mrperfectlyfine.petu.feature.finance.domain.rules

import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.data.model.TxnSource
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.RawMessage
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.TemplateParser
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class AnalysisRulesTest {
    @Test fun selectedMessagePrefillsEditableFieldsWithoutFreezingItsAmount() {
        val body = "Sent Rs.55.00 to CORNER SHOP. Ref 12345678"
        val message = RawMessage("notification", "bank", body, Instant.EPOCH, "Messages")
        val rule = AnalysisRules.draftFromMessage(message)
        AnalysisRules.validate(rule)
        assertTrue(rule.name.contains("CORNER SHOP", ignoreCase = true))
        assertEquals(body, rule.exampleMessage)
        assertEquals(AnalysisRules.fingerprint(body), rule.matchText)
        assertEquals(AnalysisRules.availableFields.toSet(), AnalysisRules.fields(rule))
        assertNull(AnalysisRules.directive(rule.prompt, "Amount field"))
        assertFalse(rule.prompt.contains("55"))
        assertNull(rule.sourceId)
        assertNull(rule.sender)
        assertEquals(0, rule.revision)
        assertNotEquals(rule.id, AnalysisRules.draftFromMessage(message).id)
    }

    @Test fun selectorOverridesPromptAndReferenceDraftCarriesTheTransactionAccount() {
        val message = RawMessage("notification", "wallet", "Rs. 244 debited from your wallet.", Instant.EPOCH)
        val txn = Txn(amountMinor = 24400, direction = Direction.DEBIT, merchant = "Swiggy", category = Category.FOOD_DELIVERY,
            accountId = 9, occurredAt = Instant.EPOCH, sourceMessageBody = message.body)
        val draft = AnalysisRules.draftFromMessage(message, txn)
        assertEquals(9L, draft.accountId)
        val typed = AnalysisRules.editPrompt(draft, draft.prompt + "\n  aCcOuNt: Lunch money")
        assertNull(typed.accountId)
        val selected = AnalysisRules.selectAccount(typed, 12)
        assertEquals(12L, selected.accountId)
        assertEquals(draft.prompt, selected.prompt)
        val cleared = AnalysisRules.selectAccount(typed, null)
        assertNull(cleared.accountId)
        assertEquals(draft.prompt, cleared.prompt)
        val correction = AnalysisRules.propose(txn, txn.copy(accountId = null), message, typed)!!
        assertNull(correction.accountId)
        assertNull(AnalysisRules.accountName(correction))
    }

    @Test fun transactionDraftUsesTheOriginalMessageAndTheSavedTransactionValues() {
        val body = "Sent Rs.55.00 to CORNER SHOP. Ref 12345678"
        val txn = Txn(amountMinor = 5500, direction = Direction.DEBIT, merchant = "Water bottle",
            category = Category.GROCERIES, occurredAt = Instant.EPOCH, accountId = 9,
            sourceId = "notification", sourceSender = "bank", sourceMessageBody = body)

        val draft = AnalysisRules.draftFromTransaction(txn)

        AnalysisRules.validate(draft)
        assertEquals("Water bottle messages", draft.name)
        assertEquals(body, draft.exampleMessage)
        assertEquals(AnalysisRules.fingerprint(body), draft.matchText)
        assertEquals("Groceries", AnalysisRules.directive(draft.prompt, "Category"))
        assertEquals("DEBIT", AnalysisRules.directive(draft.prompt, "Direction"))
        assertEquals(9L, draft.accountId)
        assertNull(AnalysisRules.directive(draft.prompt, "Amount field"))
        assertEquals(0, draft.revision)
    }

    @Test fun transactionWithoutAnOriginalMessageRequiresAnExplicitMatchingFormat() {
        val txn = Txn(amountMinor = 5500, direction = Direction.CREDIT, merchant = "Shop refund",
            category = Category.GROCERIES, occurredAt = Instant.EPOCH)

        val draft = AnalysisRules.draftFromTransaction(txn)

        assertEquals("Shop refund messages", draft.name)
        assertEquals("CREDIT", AnalysisRules.directive(draft.prompt, "Direction"))
        assertTrue(draft.matchText.isEmpty())
        assertTrue(draft.exampleMessage.isEmpty())
        assertThrows(IllegalArgumentException::class.java) { AnalysisRules.validate(draft) }
    }

    @Test fun unparsedMessageStillHasAUsefulFormatAndNoGuessedDirection() {
        val message = RawMessage("notification", "bank", "Your account activity needs review.", Instant.EPOCH, "Messages")
        val rule = AnalysisRules.draftFromMessage(message)
        assertEquals("Messages rule", rule.name)
        assertEquals(AnalysisRules.fingerprint(message.body), rule.matchText)
        assertNull(AnalysisRules.directive(rule.prompt, "Direction"))
        AnalysisRules.validate(rule)
    }

    @Test fun invalidReferenceAndMultilineMetadataCannotBecomeBadDirectives() {
        val message = RawMessage("notification", "bank", "Sent Rs.55.00 to CORNER SHOP.", Instant.EPOCH)
        val transaction = Txn(amountMinor = 5500, direction = Direction.DEBIT,
            merchant = "Lunch\nAmount field: 8", category = Category.GROCERIES, occurredAt = Instant.EPOCH)
        val rule = AnalysisRules.draftFromMessage(message, transaction)
        assertNull(AnalysisRules.directive(rule.prompt, "Amount field"))
        for (body in listOf(" ", "x".repeat(8001), "Notification text is unavailable.")) {
            try { AnalysisRules.draftFromMessage(message.copy(body = body)); fail("Invalid source accepted") }
            catch (_: IllegalArgumentException) { }
        }
    }
    @Test fun editorCompactsOnlyExactGeneratedBoilerplateWithoutChangingSavedHistory() {
        val boilerplate = "Analyze matching transaction messages. Return title, category, amountMinor and direction as JSON. " +
            "Amounts are integer minor units of the message currency. Read changing amounts, dates, OTPs and references " +
            "from each new message; never reuse the example's numeric values. " +
            "The field lines below take precedence over other instructions."
        val saved = rule().copy(prompt = "$boilerplate\nCategory: FOOD_DELIVERY\nDirection: DEBIT\nPrefer office lunches.")
        assertEquals("${AnalysisRules.promptIntroduction}\nCategory: FOOD_DELIVERY\nDirection: DEBIT\nPrefer office lunches.",
            AnalysisRules.forEditor(saved).prompt)
        assertEquals("$boilerplate\nCategory: FOOD_DELIVERY\nDirection: DEBIT\nPrefer office lunches.", saved.prompt)
        val customized = saved.copy(prompt = saved.prompt.replace("minor units", "major units"))
        assertEquals(customized.prompt, AnalysisRules.forEditor(customized).prompt)
    }
    private val body = "INR 420 debited from A/c XX1234 to SWIGGY on 22-Jul-26. Ref AB123456."
    private fun message(text: String = body, sender: String = "bank", source: String = "notification") =
        RawMessage(source, sender, text, Instant.parse("2026-10-06T10:00:00Z"))
    private fun rule() = AnalysisRule(id = "swiggy", name = "Swiggy purchases",
        sourceId = "notification", sender = "bank", matchText = AnalysisRules.fingerprint(body),
        fields = "title,category", prompt = "Title: Swiggy order\nCategory: FOOD_DELIVERY\nDirection: DEBIT", exampleMessage = body)

    @Test fun allFieldFormatCanBeSavedWithoutExampleOrFixedDirectives() {
        val editable = AnalysisRules.forEditor(rule()).copy(exampleMessage = "", prompt = "Classify food orders as Food delivery. Read the title, amount and type from each message.")
        AnalysisRules.validate(editable)
        val next = message("INR 1,680.50 debited from A/c XX5678 to SWIGGY on 23-Aug-2026. Ref XY987654.", "another-bank", "another-app")
        assertTrue(AnalysisRules.matches(editable, next, TemplateParser.parse(next)))
        AnalysisRules.validate(editable.copy(matchText = "Paid INR {number} to UBER."))
        assertTrue(runCatching { AnalysisRules.validate(editable.copy(prompt = "Amount field: 0")) }.isFailure)
    }

    @Test fun formatKeepsMeaningWhileAmountsDatesAndReferencesChange() {
        val next = message("INR 1,680.50 debited from A/c XX5678 to SWIGGY on 23-Aug-2026. Ref XY987654.")
        assertTrue(AnalysisRules.matches(rule(), next, TemplateParser.parse(next)))
        listOf(
            message(body.replace("debited", "credited")),
            message(body.replace("SWIGGY", "AMAZON")),
            message(sender = "other-bank"),
            message(source = "other-source"),
        ).forEach { assertFalse(AnalysisRules.matches(rule(), it, TemplateParser.parse(it))) }
        assertFalse(AnalysisRules.matches(rule().copy(enabled = false), next, TemplateParser.parse(next)))
    }

    @Test fun merchantPreferenceCrossesFormatsButSeparatesPurchasesFromCredits() {
        val merchantRule = rule().copy(scope = AnalysisRule.MERCHANT, matchText = "SWIGGY")
        val next = message("Paid INR 620 at SWIGGY. Transaction completed.")
        assertTrue(AnalysisRules.matches(merchantRule, next, TemplateParser.parse(next)))
        val refund = message("INR 620 refunded from SWIGGY.")
        assertFalse(AnalysisRules.matches(merchantRule, refund, TemplateParser.parse(refund)))
    }

    @Test fun promptEditsChangeResultsWithoutRetainingExampleAmount() {
        val edited = rule().copy(fields = "title,category,amount",
            prompt = "Title: Team lunch\nCategory: Office meals\nAmount field: 2")
        val text = "OTP 987654. Balance INR 9000. Paid INR 680 to SWIGGY."
        val result = AnalysisRules.fixedResult(edited, text, "SWIGGY")
        assertEquals("Team lunch", result.title)
        assertEquals("Office meals", result.category)
        assertEquals(68_000L, result.amountMinor)
    }

    private fun spend() = Txn(id = 1, amountMinor = 42_000, direction = Direction.DEBIT,
        merchant = "Swiggy", category = Category.OTHER, occurredAt = Instant.EPOCH,
        source = TxnSource.NOTIFICATION, sourceMessageBody = body)

    @Test fun oneOffAmountAndNoteEditsDoNotProposePermanentValues() {
        val original = spend()
        assertNull(AnalysisRules.propose(original, original.copy(amountMinor = 40_000), message(), null))
        assertNull(AnalysisRules.propose(original, original.copy(note = "Dinner with friends"), message(), null))
    }

    @Test fun amountCorrectionLearnsSourceFieldAndPreservesCustomInstructions() {
        val text = "Balance INR 9000. Paid INR 420 to SWIGGY."
        val original = spend().copy(amountMinor = 900_000, sourceMessageBody = text)
        val existing = rule().copy(fields = "title", prompt = "Title: Swiggy order\nIgnore cashback totals.")
        val proposed = AnalysisRules.propose(original, original.copy(amountMinor = 42_000), message(text), existing)!!
        assertTrue(proposed.prompt.contains("Amount field: 2"))
        assertTrue(proposed.prompt.contains("Ignore cashback totals."))
        assertFalse(proposed.prompt.contains("420"))
        assertEquals(existing.id, proposed.id)
    }

    @Test fun formatSpecificityWinsTiesAndPriorityWinsOverSpecificity() {
        val format = rule()
        val merchant = format.copy(id = "merchant", scope = AnalysisRule.MERCHANT, matchText = "SWIGGY")
        val raw = message()
        val parsed = TemplateParser.parse(raw)
        assertEquals(format, AnalysisRules.find(listOf(merchant, format), raw, parsed))
        val preferred = merchant.copy(priority = 1)
        assertEquals(preferred, AnalysisRules.find(listOf(format, preferred), raw, parsed))
    }

    @Test fun amountExtractionCannotBeMerchantWide() {
        val invalid = rule().copy(scope = AnalysisRule.MERCHANT, matchText = "SWIGGY",
            fields = "amount", prompt = "Amount field: 1\nDirection: DEBIT")
        assertTrue(runCatching { AnalysisRules.validate(invalid) }.isFailure)
    }

    @Test fun numericMerchantNamesAreNotMaskedAsTransactionReferences() {
        assertNotEquals(AnalysisRules.fingerprint(body.replace("SWIGGY", "SWIGGY12345")),
            AnalysisRules.fingerprint(body.replace("SWIGGY", "AMAZON98765")))
        assertFalse(AnalysisRules.sameConditions(
            rule().copy(scope = AnalysisRule.MERCHANT, matchText = "STORE1"),
            rule().copy(scope = AnalysisRule.MERCHANT, matchText = "STORE2"),
        ))
        assertTrue(AnalysisRules.sameConditions(rule().copy(sender = null), rule().copy(sender = "")))
    }

    @Test fun amountFormatAndMerchantCategoryCombinePerField() {
        val amountRule = rule().copy(fields = "amount", prompt = "Amount field: 1")
        val preference = rule().copy(id = "merchant", scope = AnalysisRule.MERCHANT, matchText = "SWIGGY",
            fields = "category", prompt = "Category: Office lunches\nDirection: DEBIT")
        val raw = message()
        val parsed = TemplateParser.parse(raw)
        val matches = AnalysisRules.findMatches(listOf(preference, amountRule), raw, parsed)
        val result = AnalysisRules.fixedResult(matches, body, parsed?.merchantRaw)
        assertEquals(42_000L, result.amountMinor)
        assertEquals("Office lunches", result.category)
        assertEquals(matches, AnalysisRules.decodeAll(AnalysisRules.encodeAll(matches)))
    }

    @Test fun zeroBalanceDoesNotShiftPaymentFieldPosition() {
        val text = "Balance INR 0. Paid INR 420 to SWIGGY."
        val original = spend().copy(amountMinor = 0, sourceMessageBody = text)
        val proposed = AnalysisRules.propose(original, original.copy(amountMinor = 42_000), message(text), null)!!
        assertTrue(proposed.prompt.contains("Amount field: 2"))
        assertEquals(68_000L, AnalysisRules.fixedResult(proposed,
            "Balance INR 5000. Paid INR 680 to SWIGGY.", "SWIGGY").amountMinor)
    }

    @Test fun orderReferencesInTitlesRemainDynamic() {
        val original = spend()
        val proposed = AnalysisRules.propose(original, original.copy(merchant = "Swiggy AB123456"), message(), null)!!
        assertTrue(proposed.prompt.contains("Title: Swiggy {reference:1}"))
        val next = body.replace("AB123456", "XY987654")
        assertEquals("Swiggy XY987654", AnalysisRules.fixedResult(proposed, next, "SWIGGY").title)
    }

    @Test fun amountCorrectionsReuseFormatAcrossMerchantsWithoutWideningPreferences() {
        val text = "Balance INR 9000. Paid INR 420 to SWIGGY."
        val original = spend().copy(amountMinor = 900_000, sourceMessageBody = text)
        val extractor = AnalysisRules.propose(original, original.copy(amountMinor = 42_000), message(text), null)!!
        assertTrue(extractor.matchText.contains("{merchant}"))
        val next = message("Balance INR 5000. Paid INR 680 to UBER.")
        assertTrue(AnalysisRules.matches(extractor, next, TemplateParser.parse(next)))
        assertEquals(68_000L, AnalysisRules.applyParsing(extractor, next, TemplateParser.parse(next))?.amountMinor)
        val category = AnalysisRules.propose(original.copy(amountMinor = 42_000),
            original.copy(amountMinor = 42_000, category = Category.FOOD_DELIVERY), message(text), extractor)!!
        assertNotEquals(extractor.id, category.id)
        assertFalse(category.matchText.contains("{merchant}"))
        assertFalse(AnalysisRules.matches(category, next, TemplateParser.parse(next)))
    }
    @Test fun literalMerchantDigitsRemainSpecificEvenWhenFormatIsEdited() {
        val first = message(body.replace("SWIGGY", "STORE1"))
        val second = message(body.replace("SWIGGY", "STORE2"))
        val literal = rule().copy(matchText = AnalysisRules.formatFor(first, TemplateParser.parse(first), false), exampleMessage = first.body)
        assertTrue(AnalysisRules.matches(literal, first, TemplateParser.parse(first)))
        assertFalse(AnalysisRules.matches(literal, second, TemplateParser.parse(second)))
        assertFalse(AnalysisRules.sameConditions(literal, literal.copy(matchText = literal.matchText.replace("store1", "store2"))))
    }

    @Test fun generalizedMerchantReplacesOnlyParsedOccurrence() {
        val first = message("Payment of INR 420 to PAY.")
        val next = message("Payment of INR 680 to UBER.")
        val amount = rule().copy(fields = "amount", prompt = "Amount field: 1",
            matchText = AnalysisRules.formatFor(first, TemplateParser.parse(first), true), exampleMessage = first.body)
        assertTrue(amount.matchText.startsWith("payment"))
        assertTrue(AnalysisRules.matches(amount, next, TemplateParser.parse(next)))
    }

    @Test fun merchantAmountCorrectionCreatesSeparateFormatRuleAndCategoryCorrectionUsesItsOwner() {
        val text = "Balance INR 9000. Paid INR 420 to SWIGGY."
        val original = spend().copy(amountMinor = 900_000, sourceMessageBody = text)
        val merchant = rule().copy(scope = AnalysisRule.MERCHANT, matchText = "SWIGGY", fields = "category")
        val extractor = AnalysisRules.propose(original, original.copy(amountMinor = 42_000), message(text), merchant)!!
        assertNotEquals(merchant.id, extractor.id)
        assertEquals(AnalysisRule.FORMAT, extractor.scope)
        AnalysisRules.validate(extractor)
        val corrected = original.copy(category = Category.FOOD_DELIVERY)
        assertEquals(merchant, AnalysisRules.correctionOwner(original.copy(analysisRuleJson = AnalysisRules.encodeAll(listOf(extractor, merchant))), corrected))
        assertEquals(merchant.id, AnalysisRules.propose(original, corrected, message(text), merchant)?.id)
    }

    @Test fun deselectedAmountDirectiveDoesNotBlockMerchantRuleOrChangedExample() {
        val merchant = rule().copy(scope = AnalysisRule.MERCHANT, matchText = "SWIGGY", prompt = rule().prompt + "\nAmount field: 99")
        AnalysisRules.validate(merchant)
    }

    @Test fun missingCaptureOriginCannotGenerateUnrestrictedRule() {
        assertNull(AnalysisRules.propose(spend(), spend().copy(category = Category.FOOD_DELIVERY), message(source = "", sender = ""), null))
    }

    @Test fun legacyNumericMerchantFormatMatchesItsOriginalMerchantAfterUpgrade() {
        val first = message(body.replace("SWIGGY", "STORE1"))
        val legacy = rule().copy(exampleMessage = first.body,
            matchText = AnalysisRules.fingerprint(first.body).replace("store1", "store{number}"))
        val next = message(first.body.replace("420", "680").replace("1234", "9876"))
        assertTrue(AnalysisRules.matches(legacy, next, TemplateParser.parse(next)))
        val otherMerchant = message(next.body.replace("STORE1", "STORE2"))
        assertFalse(AnalysisRules.matches(legacy, otherMerchant, TemplateParser.parse(otherMerchant)))
        AnalysisRules.validate(legacy)
    }

    @Test fun correctionOwnerUsesAppliedSnapshotEvenWhenLiveRulesHaveChanged() {
        val applied = rule().copy(id = "captured", fields = "category", revision = 2)
        val original = spend().copy(analysisRuleJson = AnalysisRules.encode(applied))
        val changed = original.copy(category = Category.FOOD_DELIVERY)
        assertEquals(applied, AnalysisRules.correctionOwner(original, changed))
        // A pre-rules spend does not claim a newly created live rule as its owner.
        assertNull(AnalysisRules.correctionOwner(spend(), changed))
    }

    @Test fun mixedOwnedAndUnownedCorrectionsRetainTheSoleAppliedOwner() {
        val applied = rule().copy(id = "captured", fields = "category")
        val original = spend().copy(analysisRuleJson = AnalysisRules.encode(applied))
        assertEquals(applied, AnalysisRules.correctionOwner(original,
            original.copy(category = Category.FOOD_DELIVERY, amountMinor = original.amountMinor + 100)))
        assertNull(AnalysisRules.correctionOwner(original, original.copy(amountMinor = original.amountMinor + 100)))
        val other = applied.copy(id = "other", fields = "amount")
        val twoOwners = original.copy(analysisRuleJson = AnalysisRules.encodeAll(listOf(applied, other)))
        assertNull(AnalysisRules.correctionOwner(twoOwners,
            twoOwners.copy(category = Category.FOOD_DELIVERY, amountMinor = original.amountMinor + 100)))
    }

    @Test fun accountCorrectionIsReviewedAndDoesNotLoseExistingPromptOrFieldPrecedence() {
        val base = Txn(amountMinor = 70300, direction = Direction.DEBIT, merchant = "Swiggy", category = Category.FOOD_DELIVERY,
            occurredAt = Instant.EPOCH, sourceMessageBody = "Rs.703.00 debited from your Swiggy Money.", sourceId = "notification", sourceSender = "Swiggy")
        val existing = rule().copy(accountId = null)
        val corrected = base.copy(accountId = 9)
        val proposed = AnalysisRules.propose(base, corrected, RawMessage("notification", "Swiggy", base.sourceMessageBody!!, Instant.EPOCH), existing)!!
        assertEquals(9L, proposed.accountId)
        val top = existing.copy(id = "top", accountId = null)
        val accountOnly = existing.copy(id = "wallet", accountId = 9)
        val effective = AnalysisRules.effective(listOf(top, accountOnly))
        assertEquals(9L, effective.last().accountId)
        assertTrue(AnalysisRules.fields(effective.last()).isEmpty())
        assertEquals(proposed, AnalysisRules.decode(AnalysisRules.encode(proposed)))
    }

}
