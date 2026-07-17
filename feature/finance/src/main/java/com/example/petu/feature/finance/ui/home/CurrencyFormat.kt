package com.example.petu.feature.finance.ui.home

import java.text.NumberFormat
import java.util.Locale

private val rupeeFormat: NumberFormat = NumberFormat.getIntegerInstance(Locale.forLanguageTag("en-IN"))

/** 828000 (paise) -> "₹8,280". Whole rupees only - a personal ledger doesn't need paise precision. */
fun formatMinorAsRupees(amountMinor: Long): String = "₹${rupeeFormat.format(amountMinor / 100)}"
