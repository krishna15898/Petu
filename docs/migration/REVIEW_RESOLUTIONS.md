# PR Review Resolutions

## 2026-02-15 review pass

This file tracks explicit follow-ups applied after review comments on migration docs.

### Resolutions applied
1. **Decision status alignment fixed**
   - ADRs were previously marked `Accepted` while still containing open decision language.
   - Updated ADR statuses to `Proposed` and adjusted wording to indicate pending approval.

2. **Taskboard status corrected to avoid premature completion**
   - Reverted checklist items that implied decisions were finalized before team sign-off:
     - RN stack choices
     - ADR completion markers
     - local DB/OAuth/state-management completion states

3. **Architecture doc wording clarified**
   - Replaced “Chosen implementation defaults” with “Proposed implementation defaults (pending sign-off)”.
   - Aligned state management section wording with pending-decision status.

4. **Progress log corrected**
   - Updated in-progress/done notes in `RN_MIGRATION_TASKS.md` to reflect that decisions are drafted and pending final sign-off.

## Follow-up required
- Team sign-off on ADR-0001, ADR-0002, ADR-0003.
- After sign-off, update ADR status to `Accepted` and then re-check corresponding taskboard items.


### 2026-02-15 comment-specific follow-up
- Fixed backup v1 compatibility docs by introducing `MealLogV1` with numeric `id` and `timestamp` and making `BackupBundleV1.meals` use `MealLogV1[]`.
- Added required legacy model-ID migration mapping (e.g., `gemini-1.5-pro-latest` -> `gemini-2.5-flash`) before fail-fast unknown-model validation.
