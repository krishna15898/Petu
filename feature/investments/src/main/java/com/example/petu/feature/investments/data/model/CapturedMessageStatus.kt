package com.example.petu.feature.investments.data.model

/**
 * Narrower than finance's `RawMessageStatus` - no `SMS` value (that only exists in
 * finance as leftover from a since-removed capture source, ADR-009, which this
 * module has no history to inherit) and no separate "not relevant" split (that
 * distinction backs a "mute sender" review-queue action finance has that isn't in
 * this module's v1 scope).
 */
enum class CapturedMessageStatus { PENDING_MATCH, APPLIED, DISMISSED }
