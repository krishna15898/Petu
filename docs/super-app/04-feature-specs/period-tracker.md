# Feature Spec — Period (`:feature:period`)

## Current behavior

Period owns cycle entries, symptom logs, calendar projections, history and settings.
It has no feature-module dependencies and no AI task. Its backup contributor exports
cycles, symptoms, settings and partner-sharing history/state. Optional partner
sharing uses the common People and Sharing directory and existing nearby transport.
Period has no reminders or app-owned notification/permission gates.

## Persistence and calculations

Cycle entries carry start and optional end dates. Symptom tags and optional notes
are stored per day; draft edits commit atomically only on Save. Cycle/period length
settings support overrides. Estimates are descriptive, not a medical guarantee.
Use the exported Room schema and domain model as the source of field definitions.

Cycle and period-length overrides must be positive whole numbers. Invalid values
from older stored data do not drive estimates or logging defaults. Calendar day
expansion is limited to the visible month, including for long historical periods.
New logs and edits reject a start date already used by another period, with a
message in the open editor; the existing records and the selected date remain
intact. Editing a record while retaining its own start date is valid. Older backup
records remain restorable without deleting duplicate historical rows.
New period start dates must be today or earlier, enforced by the shared picker
and persistence. Existing future-dated rows survive restore and can be corrected
in history. Summaries and estimates use periods that have already started; when
only future rows exist, they describe the saved future date instead of claiming
that no periods were logged.

Symptoms can be logged only for today or earlier, enforced by calendar actions,
the shared date picker, Save and persistence. Restored future-dated symptom records
remain intact and deletable; new or edited symptom entries cannot be saved on a
future date. An open draft retains its date, tags and note across local-day changes,
with Save disabled if its date becomes future.

## Screen interactions

Current interaction rules from device feedback:
- The calendar is the sole creation entry point. Tapping a date opens its
  **Log period** / **Edit period** and **Log symptoms** / **Edit symptoms** actions. Home, cycle history
  and symptom history have no separate creation buttons; history rows remain
  editable and deletable. History and settings retain their header shortcuts.
- The whole calendar box, including its centered month/year, weekdays and grid,
  supports month swipes. A completed horizontal swipe left opens one next month;
  right opens one previous month, including in RTL. Vertical gestures still scroll and
  date taps keep their logging actions. Previous/Next arrows remain available.
  The browsed month survives rotation and process recreation.
- Relative cycle days, countdowns, today's calendar highlight, ongoing-period
  shading and start-date limits follow the shared local date at midnight and on
  foregrounding. A day or time-zone change keeps the absolute browsed month and
  selected dates, open editor drafts and unsaved settings fields intact.
- A new period starts with the configured or history-based period length. The
  start and end dates are editable with the shared date picker. The start must be
  today or earlier and the end cannot precede it. Moving the start preserves the
  current draft duration, including a manually changed end. Save commits both
  endpoints for a completed period. Existing ongoing periods keep their absent end
  until the user sets an end date or clears **Period is ongoing**. Selecting an end
  date turns ongoing off; enabling it saves no end date. Cancel leaves the existing period unchanged. Open history edits and
  their date drafts survive rotation and process recreation.
- Period detail screens live inside the shell scaffold, so they must not add a second
  system-bar top inset. Keep the title close to the normal Petu detail-screen top.
- **Log symptoms** / **Edit symptoms** opens the **Symptoms** modal with date selection, the shared `PetuMultiSelectField` dropdown,
  removable selected-symptom chips and an optional note. Tags and note remain a
  draft until **Save** commits the entire day atomically; cancelling or dismissing
  leaves existing logs unchanged. Tapping a
  history day edits that day's saved selection. The calendar's symptom
  action opens this same modal over the calendar for the selected day. Cancel,
  Back or outside dismissal remains on the calendar without navigation. Only a
  successful save opens Symptoms history; failed saves retain the modal and draft.
  Successful saves close the editor, request automatic backup and retain the saved
  note in history. Editing from history stays on that page.
  An open symptom draft retains its date, selected tags and note after process
  recreation. Cancel, dismissal, date switching and successful Save clear that draft.
- Older entries may contain distinct notes in multiple rows for the same day or tag.
  History shows every distinct nonblank note, labelled by its symptoms when several
  notes exist; a shared single note keeps the compact display. For a day with distinct
  saved notes, the editor explains that changing its note field applies one note to
  every selected symptom.
  An unchanged Save preserves every saved row and note. Changing only the selection
  retains every row for surviving tags, gives new tags the draft note and removes
  deselected tags. Editing the day note applies it to the complete saved selection.
- Main Settings embeds Period’s feature-owned settings group. Separate Average
  cycle length and Average period length rows show the current effective number
  of days and open editable modals with history-based hints. Defaults are 28/5 days
  when history is insufficient. Save closes only after successful persistence;
  failures retain the draft, and Cancel discards it. Modal drafts survive recreation.
  Partner sharing opens directly. The gear shortcut reuses the same settings group.
- Period and symptom-history rows use human-readable dates: `d MMM` for the current year and
  `d MMM yyyy` for other years, not raw ISO `yyyy-MM-dd`.
- Home and dashboard summaries distinguish a future, today's and overdue period
  estimate. Settings saves preserve an unsaved edit in the other length field.
- Primary actions use the shared theme-tinted `PetuPillButton`; secondary actions
  use the shared tinted outlined variant rather than bespoke white pills.

## Partner sharing

Period settings links to Partner sharing. There is one active partner connection
or invitation at a time. A saved, approved person must explicitly accept a Period
invitation. People approval establishes device trust. The pending invitation shows
an app-wide prompt and, when notifications are allowed, a notification that opens
the prompt. Accepting allows the recipient to view the inviter's history. Only
the inviter can opt in to sharing saved dates, symptoms and notes, including later
edits and deletions, over nearby Wi-Fi or Bluetooth. The recipient's history stays private.
Received partner history remains separate from personal logging and estimates.
The main calendar shows **My calendar** and **Partner's calendar** only when an
accepted partner is sharing and at least one received period/symptom record exists.
Otherwise it shows only the owner's normal calendar, without a switch or connection
hint. Sharing off, removal or loss of all received records returns to the owner's
view and hides the switch. The partner view shows received periods, symptom days and
notes, estimated future periods, ovulation and fertile windows with the same
calendar colours and health limitations. Partner date details are read-only.
Estimates use only the partner's consented shared cycle history and normal defaults;
the owner's length overrides never affect them, and the partner's own length
settings are not transmitted. The UI explains this distinction. Sharing off hides
received dates/notes immediately; ending the link returns to the owner's calendar.
The browsed month and selected view survive recreation without writing or merging
partner rows into personal history.

Turning own sharing off removes the receiver's copy when the devices next connect.
Ending the connection clears received history on this device immediately and sends
revocation to the partner. Show pending removal truthfully: offline copies remain
until the control message reaches the other device. A changed device requires a
new invitation; a missing approval pauses transfer and retains the End action.

Links bind immutable identifiers, directional stream identities and approved peer
keys. Consent generations, record revisions, durable unlink/delete tombstones and
transfer-digest receipts reject conflicting or stale messages without reviving
history. Acceptance and consent must be acknowledged before dependent health
records can be delivered. A genuine failed delivery stays paused through restart until explicit Retry;
Period Retry can use another available route and affects only Period deliveries. A missing
mutual People approval is a setup wait, not a required Retry step: discovery uses a
fresh challenge and a pinned-key authenticated approval proof to resume only Period
deliveries marked as waiting for approval. Plain advertisements, changed keys,
replayed proofs and rejected domain payloads cannot resume work. Existing persisted
approval markers remain compatible with backups. **Send now** remains an explicit
fallback for a companion still using the older hello exchange. Partnership acceptance
and the inviter's history-sharing consent remain separate requirements.
Delivery eligibility reads links, queued controls and statuses in one Room
transaction, so concurrent opt-in or opt-out cannot discard a newly queued consent
message against an older link generation. Network transmission runs afterward.
An entry exceeding the nearby wire budget remains saved locally with a useful
sharing error; unchanged failed entries are not automatically regenerated.

Room version 2 adds partner links, received records, sent-record state, outbox and
receipts without changing personal cycle/symptom rows. Period backup version 2
covers these tables; version 1 imports default to empty archived sharing state.
Same-device import preserves the current own-sharing choice, receipts and ended-link
state. Peer consent uses its newest generation, with only that generation's received
records, so neither older nor newer archives can retain revoked copies. Fresh-device
restore retains historical received rows but disconnects old links and blocks
foreign deliveries. Old-device deliveries do not appear as retries on this device.
A new approved invitation and acceptance is required. The original outgoing
Invite in the retained outbox establishes the inviter's role without a schema or
backup change. Existing reverse sharing is turned off and its revocation queued;
the inviter clears reverse history and acknowledges legacy reverse messages without
applying their contents. Global
import/rollback blocks publication; rollback restores the exact staged pre-import
partner state. User commands queued before an import retain their drafts and report
the changed data instead of applying to restored rows.


## Scope

Product proposals and future analytics belong in the Notion project, not this spec.
