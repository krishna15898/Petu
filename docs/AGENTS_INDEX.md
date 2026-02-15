# AGENTS Rules Index

This file is a durable index of agent-rule sources and workflow requirements for this repository.

## AGENTS files discovered in repository tree
- None found on disk via `rg --files -g 'AGENTS.md' -g 'agents.md'` as of 2026-02-15.

## Active instruction sources currently enforced
1. System/developer prompt instructions from the execution environment.
2. User-provided AGENTS instructions in chat context.

## Operational checklist before making changes
1. Attempt to sync latest remote changes (`git pull` or `git fetch` when pull tracking is unavailable).
2. Re-check AGENTS instructions and this index.
3. Update relevant documentation after changes.
4. Use meaningful commit/PR metadata.

## Notes
- In this repo session, `git pull --ff-only` was attempted first, but branch tracking is not configured.
- Fallback sync command used: `git fetch --all --prune`.

## Session update (2026-02-15)
- Re-ran AGENTS file discovery: none present in repository tree.
- Pre-change sync attempt executed: `git pull --ff-only` failed due missing upstream tracking on branch `work`.
- Continued with local-doc updates after confirming no configured remotes/tracking branch in this environment.

## Session update (2026-02-15, main-branch workflow)
- Renamed local branch from `work` to `main` to align with the requested workflow.
- Attempted to link upstream with `git branch --set-upstream-to=origin/main main`; failed because no `origin` remote/branch exists in this environment.
- Attempted `git fetch origin main`; failed because `origin` is not configured.
- Follow-up required once remote URL is available:
  1. `git remote add origin <repo-url>`
  2. `git fetch origin main`
  3. `git branch --set-upstream-to=origin/main main`

## Session update (2026-02-15, Epic 3 continuation)
- Pre-change sync attempted with `git pull --ff-only` (failed: no upstream tracking configured).
- Fallback sync executed with `git fetch --all --prune`.
- Continued by updating migration documentation and task tracking artifacts.

## Session update (2026-02-15, backup import compatibility)
- Pre-change sync attempted with `git pull --ff-only` (no upstream tracking configured on current branch).
- Fallback sync executed: `git fetch --all --prune`.
- Continued with migration-doc updates for backup import compatibility planning and taskboard status refresh.

## Session update (2026-02-15, Epic 4/5/6 continuation)
- Pre-change sync attempted with `git pull --ff-only` (no upstream tracking configured on current branch).
- Fallback sync executed: `git fetch --all --prune`.
- Continued by adding Fitbit contract, navigation/deeplink contract, ViewModel responsibility mapping, CI quality gates/fixtures policy, and taskboard updates.

## Session update (2026-02-15, next-step roadmap)
- Pre-change sync attempted with `git pull --ff-only` (failed due missing upstream tracking).
- Fallback sync executed: `git fetch --all --prune`.
- Added migration execution roadmap and updated taskboard sequencing toward implementation PRs.
