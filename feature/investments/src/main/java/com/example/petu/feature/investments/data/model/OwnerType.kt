package com.example.petu.feature.investments.data.model

/** Discriminates which table a [ValuationSnapshot] (or, from PR5, a captured message's result) belongs to. */
enum class OwnerType { INSTRUMENT, LIABILITY }
