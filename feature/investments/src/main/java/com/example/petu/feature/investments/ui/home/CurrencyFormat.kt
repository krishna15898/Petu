package com.example.petu.feature.investments.ui.home

import java.text.NumberFormat
import java.util.Locale

private val rupeeFormat: NumberFormat = NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-IN"))

/** 828000 (paise) -> "₹8,280". Whole rupees only - own copy of finance's formatter, not shared (ADR-010). */
fun formatMinorAsRupees(amountMinor: Long): String = "₹${rupeeFormat.format(amountMinor / 100)}"
