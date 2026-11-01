---
name: petu
description: Work on Petu's native Android mini-apps, roadmap, development workflow or status. Start with the repository agent router and read only task-relevant guides.
---

# Petu development playbook

## Orientation

Read root `AGENTS.md` and select documents using its task map. Follow `SDLC.md` for
changes/review and `DOCUMENTATION.md` for upkeep; this skill does not duplicate them.
Check live main/branch/open PRs before reporting status or deciding what comes next.
For a status question, answer it directly and recommend a concrete next step; do
not start unrelated implementation. Trace the actual production path before edits. 

## Verification and handoff

Use `TESTING.md` for distinct automated checks and `FUNCTIONAL-TESTING.md` for the
required final-APK emulator run and UI screenshot evidence. Cloud setup/limitations
belong in `CLOUD-UI-TESTING.md`. Keep app changes local/in draft until coherent and
verified; preserve the review polling/iteration loop in SDLC. Local success is not
hosted CI success or authority to merge. Update the single owning document in the
same PR rather than appending a dated session log here. Keep plans/progress and
screenshot evidence in Notion or PR attachments, outside Git.

## Research and task slicing

Read the relevant spec/ADR chapter rather than preloading every doc. Use code/Git/PR
history for a specific past implementation; the Notion project gives current status. Prefer
one session for dependent work. Independent slices may use parallel sessions only
when dependencies are landed and the active environment permits delegation; follow
SDLC's coordination rules. Save reusable research findings at their topic owner,
including negative conclusions and genuine blockers, without creating another diary.
