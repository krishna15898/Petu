---
name: petu
description: >
  Figure out what to work on next in the Petu Android super-app monorepo by reading
  its roadmap tracker (docs/super-app/PROGRESS.md) and checking live repo/PR state.
  Use this whenever the user asks "what's next", "what should I work on", "where did
  we leave off", "what's the status of Petu/the app/this project", or gives any
  similarly open-ended resume-work prompt in this repo. Also worth reaching for
  proactively at the start of a session here, before diving into a specific request,
  so work picks up from the actual current state rather than a stale assumption.
---

# Petu: resume-work entry point

Petu is the mid-refactor Android "super-app" at the root of this repo. This skill
answers one question well: **given the actual current state of the repo, what
should happen next?** It deliberately does not restate engineering conventions -
those live in `AGENTS.md` at the repo root, the single source of truth for how to
work here (module boundaries, testing approach, docs-update habits, git/PR
workflow). Read `AGENTS.md` once per session if you haven't already; this skill
assumes it rather than duplicating it.

## Steps

1. **Read the roadmap tracker**: `docs/super-app/PROGRESS.md`. It has three
   sections that matter most: "Completed", "In progress" (work that has landed on
   a branch but isn't in a PR yet, or a PR not yet merged - read the most recent
   entries first, since later bullets on the same file/feature supersede earlier
   ones), and "Remaining" (not started, including anything explicitly blocked and
   on what). The release checklist near the end only matters once "Remaining" is
   empty.

2. **Check live repo state** - PROGRESS.md can lag reality by a few commits:
   - `git status` and `git branch --show-current` - any uncommitted work already
     in flight?
   - `git log --oneline -10` on the current branch - does it match what
     PROGRESS.md's "In progress" section describes, or has more landed since the
     doc was last updated?
   - If there's a designated feature branch for ongoing work, check whether its
     last PR already merged (GitHub MCP `pull_request_read` with method
     `get_check_runs` - not the legacy `get_status` method, which has been
     observed reporting "pending" on CI that actually already succeeded). A
     merged PR means that branch's prior history is done - follow-up work
     restarts the branch from the latest default branch rather than stacking new
     commits on already-merged history (see the repo's git workflow instructions
     for the exact commands, and check first whether the branch tip is already an
     ancestor of the latest default branch - if so no restart is actually needed).
   - Any open PR still awaiting CI or review right now?

3. **Cross-reference deeper docs only if needed** - if PROGRESS.md references a
   phase (P8, P9, ...) or an ADR without enough context to judge what "next"
   actually means, check `docs/super-app/05-roadmap.md` (phase definitions) and
   `docs/super-app/00-overview.md` (architecture) rather than guessing.

4. **Report, don't dump.** A few lines on where things stand, then a concrete
   recommendation: the single obvious next step if there is one, or a short list
   of independent candidates if a few equally-valid options exist (e.g. "finish
   the flagged on-device verification for X" vs. "start the next unblocked
   roadmap item Y"). Name anything that's blocked and on what, rather than
   silently omitting it.

Keep the report proportional to what actually changed - a repo that's mid-feature
with one open PR needs a short, specific answer, not a full re-summary of the
entire roadmap.
