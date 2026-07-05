# Feature Spec — Notes (`:feature:notes`)

Quick capture with markdown and full-text search. Small by design; its architectural
contribution is proving Room FTS inside a per-feature database.

## Data model (`notes.db`)

```kotlin
@Entity data class Note(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val title: String,             // may be blank; list falls back to first body line
    val body: String,              // markdown source of truth
    val isPinned: Boolean,
    val isArchived: Boolean,
    val createdAt: Instant, val updatedAt: Instant,
)

@Entity @Fts4(contentEntity = Note::class)
data class NoteFts(val title: String, val body: String)
```

FTS4 with `contentEntity` keeps the index in sync automatically; search runs
`MATCH` with prefix queries (`term*`) and snippets for result previews.

## Editing & rendering

- v1 is **markdown-in-plain-editor**: a `TextField` for editing, rendered markdown
  in view mode (small in-house renderer for the common subset — headings, bold/
  italic, lists, checkboxes, links — rather than a heavyweight dependency; the
  renderer lives in the feature, promotable to `:core:designsystem` if another app
  wants it).
- Checkbox lines (`- [ ]`) are toggleable in view mode (nice-to-have, v1.1).
- Autosave on pause/exit; no explicit save button.

## Screens

| Screen | Contents |
|---|---|
| Notes home (entry) | Pinned section + reverse-chronological list, search field (FTS), FAB new note |
| Editor/viewer | View-mode rendering ⇄ edit toggle; pin, archive, delete, share-as-text |
| Archive | Archived notes, restore |

Dashboard card: pinned note (or latest note) title + first line; tap → that note.

## MiniApp wiring

- No permissions, no workers.
- `backupContributor`: domain `notes` v1 — all notes (FTS index rebuilt on import).
- Future AI hooks (explicitly out of v1 scope): summarize note, "ask my notes"
  (would be `LlmTask`s like everything else).
