package com.mrperfectlyfine.petu.feature.finance.domain.rules

import com.mrperfectlyfine.petu.feature.finance.data.model.Account
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.data.model.Category
import com.mrperfectlyfine.petu.feature.finance.data.model.Direction
import com.mrperfectlyfine.petu.feature.finance.data.model.Txn
import com.mrperfectlyfine.petu.feature.finance.data.model.builtInCategoryForLabel
import com.mrperfectlyfine.petu.feature.finance.data.model.label
import com.mrperfectlyfine.petu.feature.finance.data.model.normalizeCustomCategoryLabel
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.RawMessage
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.MerchantNormalizer
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.ParsedTxn
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.TemplateParser
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.time.Instant
import java.util.Locale
import java.util.UUID

@Serializable
data class RuleAnalysisResult(
    val title: String? = null,
    val category: String? = null,
    /** Minor units of the original message currency, never a cached example amount. */
    val amountMinor: Long? = null,
    val direction: String? = null,
)

data class MessageAmount(val amountMinor: Long, val currency: String)

object AnalysisRules {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val availableFields = listOf("title", "category", "amount", "direction")
    const val promptIntroduction = "When the message matches this format:"
    const val MAX_EXAMPLE_LENGTH = 8_000

    /** A missing source message leaves the matching format for the user to supply. */
    fun draftFromTransaction(txn: Txn): AnalysisRule {
        val body = txn.sourceMessageBody
        if (!body.isNullOrBlank() && body != "Notification text is unavailable.") {
            return draftFromMessage(
                RawMessage(txn.sourceId ?: "notification", txn.sourceSender.orEmpty(), body,
                    Instant.ofEpochMilli(txn.originalOccurredAtEpochMs ?: txn.occurredAt.toEpochMilli()),
                    "Saved transaction"),
                txn,
            )
        }
        val merchant = txn.merchant.trim().lineSequence().joinToString(" ")
        val category = (txn.customCategory ?: txn.category.label).lineSequence().joinToString(" ")
        return AnalysisRule(
            id = UUID.randomUUID().toString(),
            name = merchant.take(80).takeIf { it.isNotBlank() }?.let { "$it messages" }.orEmpty(),
            accountId = txn.accountId,
            matchText = "",
            fields = availableFields.joinToString(","),
            prompt = "$promptIntroduction\nCategory: $category\nDirection: ${txn.direction.name}",
            exampleMessage = "",
        )
    }

    /** A new, reviewable draft; never copies a fixed sample amount or edits a saved rule. */
    fun draftFromMessage(message: RawMessage, transaction: Txn? = null): AnalysisRule {
        require(message.body.isNotBlank() && message.body != "Notification text is unavailable.") { "Choose a message with readable text." }
        require(message.body.length <= MAX_EXAMPLE_LENGTH) { "This message is too long for a rule. Choose a shorter message or create a blank rule." }
        val parsed = TemplateParser.parse(message)
        val merchant = (transaction?.merchant?.trim()?.takeIf(String::isNotBlank)
            ?: parsed?.merchantRaw?.trim()?.takeIf(String::isNotBlank))
            ?.lineSequence()?.joinToString(" ")
        val title = merchant?.let { titleTemplate(it, message.body) }
        val direction = transaction?.direction ?: parsed?.direction
        val name = merchant?.take(80)?.let { "$it messages" }
            ?: message.sourceLabel.takeIf { it.isNotBlank() && it !in setOf("Captured message", "Saved transaction") }
                ?.lineSequence()?.joinToString(" ")?.take(80)?.let { "$it rule" } ?: "Message rule"
        val format = formatFor(message, parsed, generalizeMerchant = false)
        require(format.length <= MAX_EXAMPLE_LENGTH) { "This message's format is too long for a rule. Choose another message or create a blank rule." }
        val category = (transaction?.customCategory ?: transaction?.category?.label ?: Category.OTHER.label)
            .lineSequence().joinToString(" ")
        return AnalysisRule(
            id = UUID.randomUUID().toString(), name = name,
            accountId = transaction?.accountId,
            matchText = format,
            fields = availableFields.joinToString(","),
            prompt = buildString {
                append(promptIntroduction)
                title?.let { append("\nTitle: $it") }
                append("\nCategory: $category")
                direction?.let { append("\nDirection: ${it.name}") }
            },
            exampleMessage = message.body,
        )
    }
    private const val oldGeneratedIntroduction =
        "Analyze matching transaction messages. Return title, category, amountMinor and direction as JSON. " +
            "Amounts are integer minor units of the message currency. Read changing amounts, dates, OTPs and references " +
            "from each new message; never reuse the example's numeric values. " +
            "The field lines below take precedence over other instructions."
    private const val oldBlankIntroduction =
        "Analyze matching transaction messages. Return title, category, amountMinor and direction as JSON.\n" +
            "Read values from each new message. Never reuse example amounts, dates, OTPs or references.\n" +
            "Classify the transaction using the instructions below."
    /** Remove only exact app-generated boilerplate; custom prose and history remain untouched. */
    private fun editablePrompt(prompt: String): String =
        listOf(oldGeneratedIntroduction, oldBlankIntroduction).firstOrNull { prompt.startsWith(it) }
            ?.let { "$promptIntroduction\n${prompt.removePrefix(it).trimStart()}" } ?: prompt
    /** Editor defaults. Historical snapshots stay unchanged until an explicit save. */
    fun forEditor(rule: AnalysisRule): AnalysisRule = rule.copy(
        scope = AnalysisRule.FORMAT,
        matchText = if (rule.scope == AnalysisRule.MERCHANT) fingerprint(rule.exampleMessage) else rule.matchText,
        sourceId = null, sender = null, priority = 0,
        fields = availableFields.joinToString(","),
        prompt = editablePrompt(rule.prompt),
    )
    private val monetaryValue = Regex(
        """(rs\.?|inr|₹|sgd|usd|\$|eur|€|gbp|£|aed|thb|฿)\s*([0-9]+(?:,[0-9]{2,3})*(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE,
    )
    private val monthDate = Regex(
        """\b\d{1,2}[-\s](?:jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[-\s]\d{2,4}\b""",
        RegexOption.IGNORE_CASE,
    )
    private val reference = Regex(
        """((?:\bref(?:erence)?|\butr|\btxn(?:\s+id)?|\border(?:\s+id)?)[\s:#.-]+)([a-z0-9-]{4,})""",
        RegexOption.IGNORE_CASE,
    )
    private val number = Regex("""\d+(?:[,.]\d+)*""")

    fun fingerprint(body: String): String {
        val range = TemplateParser.merchantRange(body)
        // Protect literal merchant digits in both examples and saved placeholder formats.
        val protected = range?.let { body.substring(it).takeUnless { name -> name.contains("{") } }
        val text = if (protected != null) body.replaceRange(checkNotNull(range), "{literalmerchant}") else body
        val normalized = normalizeFormat(text)
        return if (protected != null) normalized.replace("{literalmerchant}", protected.lowercase(Locale.ROOT)) else normalized
    }

    private fun normalizeFormat(body: String): String = body.trim().lowercase(Locale.ROOT)
        .replace(monthDate, "{date}")
        .replace(reference) { it.groupValues[1] + "{reference}" }
        .replace(number, "{number}")
        .replace(Regex("""\s+"""), " ")

    fun formatFor(message: RawMessage, parsed: ParsedTxn?, generalizeMerchant: Boolean): String {
        val merchant = parsed?.merchantRaw?.takeIf { it.isNotBlank() }
        val range = TemplateParser.merchantRange(message.body)
        val body = if (generalizeMerchant && merchant != null && range != null &&
            message.body.substring(range).equals(merchant, true))
            message.body.replaceRange(range, "{merchant}") else message.body
        return fingerprint(body)
    }

    /** Older saved formats masked merchant digits; recover their literal identity
     * from the saved example without rewriting user prompts or version snapshots. */
    private fun formatPattern(rule: AnalysisRule): String {
        val saved = fingerprint(rule.matchText)
        val legacyExample = normalizeFormat(rule.exampleMessage)
        val literalExample = fingerprint(rule.exampleMessage)
        return if (saved == legacyExample && legacyExample != literalExample) literalExample else saved
    }

    fun fields(rule: AnalysisRule): Set<String> = rule.fields.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun sameConditions(first: AnalysisRule, second: AnalysisRule): Boolean =
        first.scope == second.scope &&
            first.sourceId.orEmpty().trim() == second.sourceId.orEmpty().trim() &&
            first.sender.orEmpty().trim().equals(second.sender.orEmpty().trim(), true) &&
            (if (first.scope == AnalysisRule.FORMAT)
                formatPattern(first) == formatPattern(second)
            else MerchantNormalizer.normalize(first.matchText) == MerchantNormalizer.normalize(second.matchText) &&
                directive(first.prompt, "Direction").equals(directive(second.prompt, "Direction"), true))

    fun matches(rule: AnalysisRule, message: RawMessage, parsed: ParsedTxn?): Boolean {
        if (!rule.enabled) return false
        if (!rule.sourceId.isNullOrBlank() && rule.sourceId != message.sourceId) return false
        if (!rule.sender.isNullOrBlank() && !rule.sender.equals(message.sender, ignoreCase = true)) return false
        return when (rule.scope) {
            AnalysisRule.FORMAT -> {
                val pattern = formatPattern(rule)
                val variableMerchant = pattern.contains("{merchant}")
                (!variableMerchant || !parsed?.merchantRaw.isNullOrBlank()) &&
                    formatFor(message, parsed, variableMerchant) == pattern
            }
            AnalysisRule.MERCHANT -> {
                val merchant = parsed?.merchantRaw?.let(MerchantNormalizer::normalize).orEmpty()
                merchant.isNotBlank() && merchant == MerchantNormalizer.normalize(rule.matchText) &&
                    parsed?.direction?.name.equals(directive(rule.prompt, "Direction"), true)
            }
            else -> false
        }
    }

    /** Explicit priority, then format specificity, then stable ID. Equally specific overlaps are rejected on save. */
    private val precedence = compareByDescending<AnalysisRule> { it.priority }
                .thenByDescending { when {
                    it.scope == AnalysisRule.FORMAT && !formatPattern(it).contains("{merchant}") -> 3
                    it.scope == AnalysisRule.MERCHANT -> 2
                    else -> 1
                } }
                .thenByDescending { if (!it.sender.isNullOrBlank()) 1 else 0 }
                .thenByDescending { if (!it.sourceId.isNullOrBlank()) 1 else 0 }
                .thenBy { it.id }

    fun findMatches(rules: List<AnalysisRule>, message: RawMessage, parsed: ParsedTxn?): List<AnalysisRule> {
        val formats = rules.filter { it.scope == AnalysisRule.FORMAT && matches(it, message, parsed) }.sortedWith(precedence)
        val corrected = effective(formats).fold(parsed) { result, rule -> applyParsing(rule, message, result) ?: result }
        val candidates = rules.filter { matches(it, message, corrected) }.sortedWith(precedence)
        val contributing = effective(candidates).map { it.id }.toSet()
        return candidates.filter { it.id in contributing }
    }

    fun find(rules: List<AnalysisRule>, message: RawMessage, parsed: ParsedTxn?): AnalysisRule? =
        findMatches(rules, message, parsed).firstOrNull()

    /** Precedence is per field so a format's amount correction can coexist with a merchant category. */
    fun effective(rules: List<AnalysisRule>): List<AnalysisRule> {
        val claimed = mutableSetOf<String>()
        var accountClaimed = false
        return rules.mapNotNull { rule ->
            val remaining = fields(rule) - claimed
            claimed.addAll(remaining)
            val account = rule.accountId?.takeUnless { accountClaimed }
            if (account != null) accountClaimed = true
            rule.copy(fields = remaining.joinToString(","), accountId = account)
                .takeIf { remaining.isNotEmpty() || account != null }
        }
    }

    fun amounts(body: String): List<MessageAmount> = monetaryValue.findAll(body).mapNotNull { match ->
        val amount = runCatching { BigDecimal(match.groupValues[2].replace(",", "")).movePointRight(2).longValueExact() }.getOrNull()
        amount?.takeIf { it >= 0 }?.let {
            val currency = when (val raw = match.groupValues[1].uppercase(Locale.ROOT)) {
                "RS", "RS.", "INR", "₹" -> "INR"
                "$" -> "USD"
                "€" -> "EUR"
                "£" -> "GBP"
                "฿" -> "THB"
                else -> raw
            }
            MessageAmount(it, currency)
        }
    }.toList()

    fun directive(prompt: String, key: String): String? = prompt.lineSequence()
        .firstOrNull { it.trim().startsWith("$key:", ignoreCase = true) }
        ?.substringAfter(":")?.trim()?.takeIf { it.isNotBlank() }

    fun accountName(rule: AnalysisRule): String? = directive(rule.prompt, "Account")

    fun resolveNamedAccount(rule: AnalysisRule, accounts: List<Account>): AnalysisRule {
        if (rule.accountId != null) return rule
        val name = accountName(rule) ?: return rule
        val account = accounts.singleOrNull { !it.isArchived && it.name.trim().equals(name, ignoreCase = true) }
        return if (account == null) rule else rule.copy(accountId = account.id)
    }

    fun withoutAccountDirective(prompt: String): String {
        if (!prompt.contains("Account:", ignoreCase = true)) return prompt
        return prompt.lineSequence().filterNot { it.trimStart().startsWith("Account:", ignoreCase = true) }.joinToString("\n")
    }

    fun selectAccount(rule: AnalysisRule, id: Long?): AnalysisRule = rule.copy(
        accountId = id,
        prompt = withoutAccountDirective(rule.prompt).ifBlank { promptIntroduction },
    )

    fun editPrompt(rule: AnalysisRule, prompt: String): AnalysisRule = rule.copy(
        prompt = prompt,
        accountId = rule.accountId.takeIf { directive(prompt, "Account").equals(accountName(rule), ignoreCase = true) },
    )

    private fun titleTemplate(title: String, body: String): String? {
        var template = title
        val references = reference.findAll(body).map { it.groupValues[2] }.toList()
        references.forEachIndexed { index, value ->
            if (template.contains(value, ignoreCase = true)) {
                if (references.count { it.equals(value, true) } != 1) return null
                template = template.replace(value, "{reference:${index + 1}}", ignoreCase = true)
            }
        }
        val values = number.findAll(body).map { it.value }.toList()
        val matches = number.findAll(template).filter { match ->
            // Do not turn placeholder indices into further placeholders.
            template.substring(0, match.range.first).lastIndexOf("{") <= template.substring(0, match.range.first).lastIndexOf("}")
        }.toList().asReversed()
        matches.forEach { match ->
            val positions = values.mapIndexedNotNull { index, value -> (index + 1).takeIf { value == match.value } }
            if (positions.size != 1) return null
            template = template.replaceRange(match.range, "{number:${positions.single()}}")
        }
        return template
    }

    private fun renderTitle(template: String, body: String, merchant: String?): String? {
        val numbers = number.findAll(body).map { it.value }.toList()
        val references = reference.findAll(body).map { it.groupValues[2] }.toList()
        val value = Regex("""\{(number|reference):(\d+)\}""").replace(template) { match ->
            val index = match.groupValues[2].toIntOrNull()?.minus(1) ?: -1
            (if (match.groupValues[1] == "number") numbers else references).getOrNull(index) ?: match.value
        }.replace("{merchant}", merchant.orEmpty())
        return value.trim().take(120).takeIf { it.isNotBlank() && !Regex("""\{(?:number|reference):\d+\}""").containsMatchIn(it) }
    }

    fun fixedResult(rule: AnalysisRule, message: String, merchant: String?): RuleAnalysisResult {
        val fields = fields(rule)
        return RuleAnalysisResult(
            title = if ("title" in fields) directive(rule.prompt, "Title")
                ?.let { renderTitle(it, message, merchant) } else null,
            category = if ("category" in fields) directive(rule.prompt, "Category") else null,
            amountMinor = if ("amount" in fields) directive(rule.prompt, "Amount field")?.toIntOrNull()
                ?.let { amounts(message).getOrNull(it - 1)?.amountMinor } else null,
            direction = if ("direction" in fields) directive(rule.prompt, "Direction") else null,
        )
    }

    fun fixedResult(rules: List<AnalysisRule>, message: String, merchant: String?): RuleAnalysisResult =
        effective(rules).fold(RuleAnalysisResult()) { result, rule ->
            combine(result, fixedResult(rule, message, merchant))
        }

    fun combine(first: RuleAnalysisResult, second: RuleAnalysisResult) = RuleAnalysisResult(
        title = first.title ?: second.title,
        category = first.category ?: second.category,
        amountMinor = first.amountMinor ?: second.amountMinor,
        direction = first.direction ?: second.direction,
    )

    fun applyParsing(rule: AnalysisRule, message: RawMessage, parsed: ParsedTxn?): ParsedTxn? {
        val fixed = fixedResult(rule, message.body, parsed?.merchantRaw)
        val value = directive(rule.prompt, "Amount field")?.toIntOrNull()
            ?.let { amounts(message.body).getOrNull(it - 1) }
            ?.takeIf { "amount" in fields(rule) }
        val base = parsed ?: value?.let {
            ParsedTxn(amountMinor = it.amountMinor, currency = it.currency, direction = Direction.DEBIT, merchantRaw = null)
        } ?: return null
        return base.copy(
            amountMinor = value?.amountMinor ?: base.amountMinor,
            currency = value?.currency ?: base.currency,
            direction = fixed.direction?.let { raw -> Direction.entries.firstOrNull { it.name.equals(raw, true) } } ?: base.direction,
        )
    }

    fun category(label: String): Pair<Category, String?> {
        val cleaned = normalizeCustomCategoryLabel(label)
        val builtIn = Category.entries.firstOrNull { it.name.equals(cleaned, true) } ?: builtInCategoryForLabel(cleaned)
        return if (builtIn != null) builtIn to null else Category.OTHER to cleaned.takeIf { it.isNotBlank() }
    }

    fun validate(rule: AnalysisRule) {
        require(rule.accountId == null || rule.accountId > 0) { "Choose a valid account." }
        require(rule.id.isNotBlank() && rule.name.isNotBlank()) { "Give this rule a name." }
        require(rule.name.length <= 120 && rule.prompt.length in 1..16_000) { "Keep the name under 120 characters and the prompt under 16,000." }
        require(rule.scope in setOf(AnalysisRule.FORMAT, AnalysisRule.MERCHANT)) { "Choose a matching scope." }
        require(rule.matchText.isNotBlank() && rule.matchText.length <= 8_000) { "Provide the message format or merchant to match." }
        require(rule.exampleMessage.length <= MAX_EXAMPLE_LENGTH) { "Keep the saved message under 8,000 characters." }
        require((fields(rule).isNotEmpty() || rule.accountId != null) && fields(rule).all { it in availableFields }) { "Select the fields this rule can change." }
        directive(rule.prompt, "Amount field")?.takeIf { "amount" in fields(rule) }?.let { value ->
            require(value.toIntOrNull()?.let { it > 0 } == true) { "Amount field must be a positive index, counting currency amounts from 1." }
            require(rule.scope == AnalysisRule.FORMAT) { "Amount extraction must match a message format." }
        }
        directive(rule.prompt, "Direction")?.let { value ->
            require(Direction.entries.any { it.name.equals(value, true) }) { "Direction must be DEBIT or CREDIT." }
        }
        if (rule.scope == AnalysisRule.MERCHANT) {
            require(directive(rule.prompt, "Direction") != null) { "Merchant rules need a Direction line to distinguish purchases from credits." }
            require("amount" !in fields(rule)) { "Use message-format scope for amount corrections." }
        }
    }

    fun decode(snapshot: String?): AnalysisRule? = decodeAll(snapshot).firstOrNull()
    fun decodeAll(snapshot: String?): List<AnalysisRule> = snapshot?.let {
        runCatching {
            if (it.trimStart().startsWith("[")) json.decodeFromString(ListSerializer(AnalysisRule.serializer()), it)
            else listOf(json.decodeFromString(AnalysisRule.serializer(), it))
        }.getOrNull()
    }.orEmpty()
    fun encode(rule: AnalysisRule): String = json.encodeToString(AnalysisRule.serializer(), rule)
    fun encodeAll(rules: List<AnalysisRule>): String? = when (rules.size) {
        0 -> null
        1 -> encode(rules.single())
        else -> json.encodeToString(ListSerializer(AnalysisRule.serializer()), rules)
    }

    fun correctionOwner(original: Txn, corrected: Txn): AnalysisRule? {
        val matches = decodeAll(original.analysisRuleJson)
        val changed = buildSet {
            if (original.merchant != corrected.merchant) add("title")
            if (original.category != corrected.category || original.customCategory != corrected.customCategory) add("category")
            if (original.amountMinor != corrected.amountMinor && original.sourceCurrency == null) add("amount")
            if (original.direction != corrected.direction) add("direction")
            if (original.accountId != corrected.accountId) add("account")
        }
        val owners = changed.mapNotNull { field -> effective(matches).firstOrNull { if (field == "account") it.accountId != null else field in fields(it) }?.id }.distinct()
        return owners.singleOrNull()?.let { id -> matches.firstOrNull { it.id == id } }
            ?: matches.firstOrNull().takeIf { changed == setOf("account") }
    }

    fun propose(original: Txn, corrected: Txn, message: RawMessage, existing: AnalysisRule?): AnalysisRule? {
        if (message.sourceId.isBlank() || message.sender.isBlank()) return null
        if (original.sourceMessageBody.isNullOrBlank() || original.splitGroupId != null || original.source == com.mrperfectlyfine.petu.feature.finance.data.model.TxnSource.NEARBY_SPLIT) return null
        val changed = buildList {
            if (original.merchant != corrected.merchant) add("title")
            if (original.category != corrected.category || original.customCategory != corrected.customCategory) add("category")
            if (original.amountMinor != corrected.amountMinor && original.sourceCurrency == null) add("amount")
            if (original.direction != corrected.direction) add("direction")
            if (original.accountId != corrected.accountId) add("account")
        }
        if (changed.isEmpty()) return null
        val amountField = amounts(message.body).mapIndexedNotNull { index, value ->
            (index + 1).takeIf { value.currency == "INR" && value.amountMinor == corrected.amountMinor }
        }.singleOrNull()
        val title = titleTemplate(corrected.merchant, message.body)
        val learnable = changed.filter { field ->
            when (field) {
                "account" -> corrected.accountId != null || existing?.accountId != null || existing?.let(::accountName) != null
                "amount" -> amountField != null
                "title" -> title != null
                else -> true
            }
        }
        if (learnable.isEmpty()) return null
        // A personal correction must not silently widen an existing cross-merchant extractor.
        val reusable = existing?.takeUnless {
            (it.scope == AnalysisRule.MERCHANT && "amount" in learnable) ||
            it.scope == AnalysisRule.FORMAT && fingerprint(it.matchText).contains("{merchant}") &&
                learnable.any { field -> field == "title" || field == "category" || field == "account" }
        }
        val directives = buildList {
            if ("title" in learnable) add("Title: $title")
            if ("category" in learnable || reusable == null) add("Category: ${corrected.customCategory ?: corrected.category.label}")
            if ("amount" in learnable) add("Amount field: $amountField")
            if ("direction" in learnable || reusable == null) add("Direction: ${corrected.direction.name}")
        }
        var prompt = reusable?.prompt ?: promptIntroduction
        directives.forEach { line ->
            val key = line.substringBefore(":")
            val previous = prompt.lineSequence().firstOrNull { it.trim().startsWith("$key:", true) }
            prompt = if (previous != null) prompt.replace(previous, line) else prompt.trimEnd() + "\n" + line
        }
        return (reusable ?: AnalysisRule(
            id = UUID.randomUUID().toString(),
            name = "${corrected.merchant.take(80)} messages",
            sourceId = message.sourceId.takeIf { it.isNotBlank() },
            sender = message.sender.takeIf { it.isNotBlank() },
            matchText = formatFor(message, TemplateParser.parse(message), learnable.none { it == "title" || it == "category" || it == "account" }),
            fields = "",
            prompt = "",
            exampleMessage = message.body,
        )).copy(
            fields = (reusable?.let(::fields).orEmpty() + learnable.filter { it != "account" }).joinToString(","),
            prompt = if ("account" in learnable) withoutAccountDirective(prompt).ifBlank { promptIntroduction } else prompt,
            accountId = if ("account" in learnable) corrected.accountId else reusable?.accountId,
            exampleMessage = message.body,
        )
    }
}
