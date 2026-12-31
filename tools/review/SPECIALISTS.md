# Petu specialist reviewers

Use the relevant sections with the [review workflow](README.md). Section names
match the planner's specialist IDs.

## correctness

Trace inputs through branches and returns. Find a concrete wrong result or crash.
Follow changed code through its callers and error paths. Include behavior lost in deletions.

## architecture

Check dependency direction and mini-app isolation. Prefer shared contracts over direct feature imports.
Check module visibility, variant boundaries and ownership of shared contracts.

## security

Check authorization, external input validation, permission scope and credential isolation. Never quote private values.
Trace who can reach external entry points and what enforces access. Check changes against the threat model.

## privacy

Identify disclosure of personal records through diagnostics, exports or permissions. Never repeat values.
Trace data from collection through storage, display, transfer and deletion. Include lock-screen notifications and backup content.

## concurrency

Trace cancellation, out-of-order completion, lifecycle ownership and lost updates.
Check that a cancelled or superseded operation cannot publish results or schedule another attempt.

## persistence

Check schema upgrades, transaction boundaries and preservation of existing user data.
Check what happens to existing records when a write fails or an upgrade is interrupted.

## backup

Trace durable state through export, old imports and recovery. Exclude device credentials.
Compare the export and restore paths and follow defaults for records from older versions.

## compose

Check state restoration, effect keys, recomposition and navigation ownership.
Check state and events after recomposition, navigation away and process recreation.

## ux

Check shared action controls, accessibility semantics, keyboard, scrolling and retained error input.
Verify actions, focus, labels and recovery against Petu's shared UI conventions.

## ai

Reject automatic retries or provider fallback. Check malformed output, cancellation and pinned model state. Respect the documented Health deletion exception.
Trace how explicit retry preserves input and how unavailable providers or models are shown to the user.

## sharing

Trace peer identity, consent, idempotency, restart behavior and receiver state.
Check sender and receiver behavior with synthetic records, including duplicate delivery.

## domain

Check money precision, exact allocation, nutrient unit conversion or inclusive calendar boundaries as applicable.
Check units, rounding, totals and date boundaries against the affected feature specification.

## testing

Identify a specific missing regression scenario for changed behavior. Never assume unseen tests are absent.
Read existing tests and name the assertion that would catch the regression.

## dependencies

Check version compatibility, pinned sources, licenses and attribution.
Check resolved artifacts, source and checksum coverage, licenses and attribution.

## release

Check least privilege, owner-only signing, provenance and unchanged APK promotion. Main must never rebuild.
Trace the exact PR commit through candidate retention and publication. Review local and hosted trust boundaries.

## documentation

Identify a specific contradiction between changed behavior and its documented contract.
Check current behavior, command examples, link targets and the owning guide.
