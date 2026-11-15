package com.mrperfectlyfine.petu.feature.period.ui.home

import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerLink
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerRecord
import com.mrperfectlyfine.petu.feature.period.domain.sharing.PeriodSharedRecord
import com.mrperfectlyfine.petu.feature.period.domain.sharing.periodPartnerJson

internal data class PartnerCalendarData(
    val linkId: String,
    val name: String,
    val sharing: Boolean,
    val cycles: List<CycleEntry>,
    val symptoms: List<PeriodSharedRecord.Symptoms>,
) {
    val hasSharedHistory: Boolean get() = sharing && (cycles.isNotEmpty() || symptoms.isNotEmpty())
}

/** Received records remain read-only and never enter the owner's repository/settings. */
internal fun partnerCalendarData(links: List<PeriodPartnerLink>, records: List<PeriodPartnerRecord>): PartnerCalendarData? {
    val link = links.firstOrNull { it.status == PeriodPartnerLink.ACCEPTED } ?: return null
    val shared = if (link.remoteSharing) records.filter { it.linkId == link.linkId }.mapNotNull { row ->
        row.contentJson?.let { periodPartnerJson.decodeFromString(PeriodSharedRecord.serializer(), it) }
    } else emptyList()
    return PartnerCalendarData(link.linkId, link.peerName, link.remoteSharing,
        shared.filterIsInstance<PeriodSharedRecord.Cycle>().map { CycleEntry(it.sourceId, it.startDate, it.endDate) },
        shared.filterIsInstance<PeriodSharedRecord.Symptoms>())
}
