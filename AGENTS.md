# Working in this repo

Petu is a side project mid-refactor from a single-purpose nutrition tracker into a
modular "super app." Read `docs/super-app/00-overview.md` and `docs/super-app/PROGRESS.md`
before touching architecture — they're the source of truth for the plan and for what's
already done.

This is a **pre-launch side project**, not a company codebase. The rules below are
kept deliberately light. Don't add process, tooling, or ceremony beyond what's here —
save full production rigor (strict lint gates, 100% coverage, formal security review,
release signing) for the P10 hardening phase in `05-roadmap.md`, right before the
actual Play Store release. Adding it earlier just slows down a project that's still
finding its shape.

## Keeping this file current

When the user gives a standing instruction during a session — a preference about
process, workflow, or how to handle a recurring situation, not a one-off request —
add it to this file (or `docs/super-app/PROGRESS.md`/other docs if it fits better
there) in the same PR, without waiting to be told "add this to AGENTS.md." The goal
is that a recurring preference only needs to be said once. Keep additions as short
and light as the rest of this file — see the "pre-launch side project" note above.

Separately — and just as automatically — log any concrete improvement to *how* the
app gets built (CI/build time, dev-loop workflow, tooling changes) in
`docs/super-app/LEARNINGS.md`, in the same PR as the change, without being asked.
Include the measured before/after impact when there is one — real numbers from an
actual CI run beat an estimate. This is a different kind of doc than the rule
above: `LEARNINGS.md` is a changelog of process/performance improvements, not
standing rules to follow (those still go here, in `AGENTS.md`).

## The one build-verification oracle: CI

There is no local Android SDK in most agent sandboxes here. **You cannot compile or
run this app locally.** Push your branch and check GitHub Actions (`lintDebug`,
`testDebugUnitTest`, `assembleDebug`, all run in one `./gradlew` invocation) — that's
the only way to know if something actually compiles. Don't claim something builds
without having seen a green CI run.

Gradle parallel execution + build caching are on (`gradle.properties`) specifically
because of the above: every check has to round-trip through CI, so CI wall-clock
time is dev-loop time here. Keep that in mind before adding new modules/dependencies
that would slow it down without real benefit.

Because of this, keep changes to a size where a single CI failure is easy to diagnose.
Prefer several small, independently-buildable PRs over one giant one — see "Slicing"
below.

## Module conventions

- New Gradle modules apply the `petu.*` convention plugins from `build-logic/`
  (`petu.android.library`, `petu.android.feature`, `petu.compose`, `petu.hilt`,
  `petu.room`) — don't hand-write plugin/dependency boilerplate that a convention
  plugin already provides.
- **Never hardcode a dependency coordinate or version.** Everything goes through
  `gradle/libs.versions.toml`.
- Dependency direction is one-way: `:feature:*` → `:core:*`, never the reverse;
  `:feature:*` never depends on another `:feature:*` (see `00-overview.md`'s
  numbered dependency rules — they're enforced by convention, not just convention).
- Cross-module return types use `AppResult`/`AppError` (`:core:common`). Plain
  `kotlin.Result` is fine *inside* a single module.
- New screens/features use `PetuViewModel<State, Effect>` (`:core:ui`), not a bespoke
  ViewModel base.
- Routes are type-safe `@Serializable` classes/objects (`ui/navigation/NavRoutes.kt`),
  not string constants.

## Working the roadmap

- `docs/super-app/05-roadmap.md` is the phase plan; `PROGRESS.md` tracks what's
  actually landed. Update `PROGRESS.md` in the **same PR** as the code it
  describes, not as a separate follow-up docs-only PR — otherwise the tracker
  drifts out of sync with what's actually merged, and it splits review across
  two PRs for one logical change.
- While a phase/sub-slice's PR is still open, keep pushing follow-up commits to
  that same branch/PR instead of opening a new one for every increment. Open a
  new PR when starting a genuinely new slice, or once the current one has
  merged — not for every small addition within one still-open unit of work.
- Phases (and PRs within a phase) should be **behavior-preserving** unless the
  roadmap explicitly says otherwise for that phase. Don't mix a refactor with a
  new feature in the same PR.
- When a phase is large (P4 has been: contract module, type-safe nav, mini-app
  wiring, Fitbit extraction, physical module move), split it into a stack of small
  PRs, each buildable and reviewable on its own. This has consistently worked better
  than one big PR — do it by default, not just when asked.
- Flag in the PR description anything that needs a **real on-device test** and can't
  be verified by CI alone (AI provider calls, OAuth flows, navigation changes,
  anything hitting a real external API). Don't merge those yourself — wait for
  confirmation.
  - Exception: when the user explicitly asks for an autonomous merge-and-continue run
    ("merge on CI regardless", "run the roadmap unattended"), that's a deliberate,
    one-time override for that run — merge on CI-green without waiting, and keep
    moving to the next phase without pausing between them. It does not change the
    default above. Outside of an explicitly-requested autonomous run, still flag and
    wait, even if a previous run merged without one.
- Don't add contract fields, abstractions, or dependencies for a phase that hasn't
  arrived yet (e.g. don't wire `WorkManager`/permissions/notifications into
  `:core:miniapp` until a phase actually needs them). Optional fields with sane
  defaults can be added later without breaking anything — that's cheaper than
  guessing the shape now.

## Parallel sessions

Most of this repo has been built by one continuously-running session working the
roadmap sequentially — that's a habit, not a constraint. `05-roadmap.md`'s
"Parallelization" note already lays out the rule: once a phase's `:core:*`
dependencies are actually merged (check `PROGRESS.md`, not just the roadmap doc),
independent `:feature:*` phases have no cross-dependency (rule 1, `00-overview.md`)
and can be handed to separate sessions/agents at the same time, each on its own
branch.

When more than one session is running at once:
- Give each one `AGENTS.md` + `PROGRESS.md` + the relevant `04-feature-specs/*.md`
  to start from — that's the full context handoff; no shared conversation history
  needed.
- Don't let a parallel session touch `settings.gradle.kts`'s `include(...)` or
  `app/build.gradle.kts`'s `implementation(project(...))`. Land the module fully in
  its own PR first; add those two registration lines as a separate, quick step once
  its CI is green. That's the only real shared-file collision between independent
  phases.
- `PROGRESS.md` is the other file every phase touches. Conflicts there are usually
  a trivial rebase (it's append-mostly, one row per phase), but confirm a phase's
  prerequisites are actually merged, not just in-progress, before starting a second
  session on top of it.
- The win is overlapping CI round-trips across independent features, not making any
  one feature build faster — CI is still the only build oracle (see above), so each
  session still pays its own several-minute feedback loop per push.

## Delegating research to a background agent

Claude Code sessions already default to spawning a subagent (Explore for a pure
lookup, general-purpose for broader multi-step research) once a research task
would take more than a few file reads/greps, to keep the main thread's context
free for the actual roadmap work. In this repo, delegate by default rather than
inlining it for:
- Toolchain/dependency compatibility questions (e.g. "does litertlm-android
  0.14.0 support X", "what does AGP 9's new DSL change") — exactly the kind of
  investigation that produced the P8 toolchain findings in `PROGRESS.md`.
- Reconstructing why something is the way it is from `PROGRESS.md`/`LEARNINGS.md`/
  git history, when the answer isn't already in the doc you're reading.
- Searching for every usage of a pattern before changing it repo-wide (e.g. every
  `BaseViewModel` holdout, every hardcoded dependency version).
Keep it inline (don't delegate) for a targeted single-file read or a lookup you
already know the answer's location for — the point is protecting context on
genuinely open-ended digging, not adding ceremony to quick checks.

## Docs

- `docs/super-app/*.md` are living specs, not a one-time planning artifact. If an
  implementation deviates from what a doc says (and the deviation is real, not a
  typo), update the doc in the same PR.
- Prefer updating an existing doc over creating a new one. This repo already has a
  `docs/migration/` folder from an earlier, abandoned React Native exploration —
  don't repeat that pattern of parallel, drifting doc trees.
