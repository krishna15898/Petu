---
name: petu-development
description: Workflow playbook for working on the Petu Android super-app repo (krishna15898/Petu) — the decision procedure for using Claude Code well on this specific codebase, layered on top of AGENTS.md's standing rules. Covers what to read before touching anything, whether a task is one session's job or safe to split across parallel sessions, when to delegate research to a background subagent instead of burning the main thread's context, and how to land work once you start it. Trigger this whenever picking up roadmap work, starting or resuming a mini-app phase (nutrition/finance/todo/notes/period), deciding between one session or several for a batch of work, investigating a toolchain or dependency question in this repo, or on any request like "work on Petu," "continue the roadmap," "let's do the next phase," "what should I parallelize" — not only when the skill is named explicitly.
---

# Petu development playbook

Petu already has three living docs that are the actual source of truth — this
skill does not repeat their content, it tells you which one to reach for and
when. If this skill and one of those docs ever disagree, the doc wins; come
back and fix this skill.

- **`AGENTS.md`** — standing rules: module conventions, CI-is-the-only-oracle,
  PR slicing, docs-in-the-same-PR, parallel-session mechanics, research
  delegation.
- **`docs/super-app/PROGRESS.md`** — what's actually landed vs. still open.
  The "In progress" and "Remaining" sections are the real backlog; the
  roadmap doc below is the plan, this is the ground truth.
- **`docs/super-app/05-roadmap.md`** — the phase plan, including the
  "Parallelization" note this skill's second step leans on.

This is a pre-launch side project (`AGENTS.md`'s own framing) — use this skill
to move faster and avoid re-deriving things that are already settled, not to
add ceremony. If a step below feels like overhead for a one-line fix, skip it;
it exists for the "pick up a chunk of roadmap work" case.

## 1. Before you touch anything

Read `AGENTS.md`, then `PROGRESS.md`'s "In progress"/"Remaining" sections,
then the relevant phase in `05-roadmap.md`. This takes a couple minutes and
replaces re-deriving architecture decisions from source, or worse, redoing
work someone already flagged as blocked for a reason (an unconfirmed package
id, a missing on-device pass, a real toolchain constraint). If the task
touches a specific mini-app, also skim its `docs/super-app/04-feature-specs/*.md`.

## 2. Is this one session's job, or several?

Default assumption: sequential, one session — most Petu work is a dependency
chain within a phase (schema → UI → backup contributor), and splitting a
chain across sessions just adds handoff overhead with no parallelism to gain.

Reach for a second, parallel session only when both hold:
- The work splits into genuinely independent `:feature:*` phases (no
  cross-feature dependency, per `00-overview.md` rule 1 — e.g. Todo vs. Notes
  vs. Period, not "schema for X" vs. "UI for X").
- Every `:core:*` module each phase needs is actually **merged**, not just
  in-progress — check `PROGRESS.md`, the roadmap doc's phase list is the plan,
  not the current state.

If both hold, follow `AGENTS.md`'s "Parallel sessions" section for the
mechanics (what context to hand each session, and the two shared build files
— `settings.gradle.kts`/`app/build.gradle.kts` — to keep out of parallel
branches until a module's own CI is green). The payoff is overlapping CI
round-trips across features, not making any single feature land faster — see
step 4.

## 3. Research: main thread, or a background agent?

Before inlining an open-ended investigation, ask whether it's a lookup with a
known destination (read this one file, check this one setting) or genuinely
open-ended digging. For the latter — the kind that produced the P8 toolchain
findings in `PROGRESS.md`, or "where else does this pattern show up" before a
repo-wide change — delegate to a background Explore/general-purpose subagent
instead of spending the main session's context on it. `AGENTS.md`'s
"Delegating research to a background agent" section has the concrete examples
for this repo. The main thread is carrying the roadmap's accumulated context;
protect it for the work that actually needs continuity.

## 4. Once you're building

- Treat CI as the only build oracle (`AGENTS.md`) — there is no local Android
  SDK here. Don't claim something compiles without a green run of
  `lintDebug`+`testDebugUnitTest`(+`assembleDebug` on main).
- Slice the phase into small, independently-buildable PRs rather than one
  large diff — this has consistently worked better here (see `AGENTS.md`'s
  "Working the roadmap"), and it's what makes step 2's parallelization safe in
  the first place: small PRs are what keeps the shared-file collision to two
  lines.
- Flag anything needing a real on-device pass instead of merging it yourself
  — AI provider calls, OAuth, navigation, anything hitting a live external
  API — unless the user has explicitly authorized an autonomous
  merge-on-CI-green run for this session. That authorization is scoped to the
  run it was given for, not a standing default.

## 5. Landing it

- Update `PROGRESS.md` in the same PR as the code, not a follow-up docs PR —
  otherwise the tracker drifts from what's actually merged.
- If the change is a real, measured improvement to the build/dev-loop itself
  (CI time, tooling, sandbox workflow) rather than app functionality, log it
  in `docs/super-app/LEARNINGS.md` in the same PR, with the before/after
  numbers when you have them — an estimate is worth less than one real CI run.
- If you notice a recurring preference or workflow decision get made during
  the session that isn't captured in `AGENTS.md` yet, add it there in the same
  PR (that's `AGENTS.md`'s own standing instruction — this skill just makes
  sure you don't forget to check).
