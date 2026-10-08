# Documentation guide

## Entry point and context budget

Start at root `AGENTS.md`; read only relevant guides and chapters. Locate topics
with `rg '^## ' <file>` and follow links when their detail is needed. Keep the router
short and avoid duplicating rules across skills or guides.

## Ownership

| Information | Single owner |
| --- | --- |
| Task routing and essential constraints | Root `AGENTS.md` |
| Branches, reviews, CI budget and release procedure | `SDLC.md` |
| Coding, shared UI, fail-fast behavior and product invariants | `DEVELOPMENT.md` |
| Reusable engineering pitfalls | `LEARNINGS.md`, relevant topic |
| Current architecture, contracts and persistence | `00-overview.md` through `03-shared-infra.md` |
| Current mini-app behavior | `04-feature-specs/<feature>.md` |
| Decision rationale and supersession | `adr/ADR-*.md` |
| Minimal automated checks | Root `TESTING.md` |
| Emulator interaction and sanity procedure | `FUNCTIONAL-TESTING.md` |
| Cloud emulator/fixture setup | `CLOUD-UI-TESTING.md` |
| Actions implementation | `.github/AGENTS.md` |
| Security boundaries | `docs/threat-model.md` |
| Original plans, completed steps, active work, next work and acceptance evidence | [Notion project](https://app.notion.com/p/3f3c522b1f6881aeb585d5f404fbe6c9) |
| Change-specific screenshots | GitHub image uploads embedded directly in PR descriptions; never Git or routine Notion galleries |

Paths are relative to this directory unless qualified. Project management belongs
in Notion; repository docs contain current app, development and agent information.

## Chapter format

Use a descriptive title, short purpose and stable topic chapters. Write concise,
searchable instructions and small comparison tables. No dated updates, session
logs, temporary workspace paths or project status in repository prose. Protocol and
format examples may contain dates required to explain their contract.

Keep ADR rationale and alternatives, but state the current decision first. Summarize
superseded choices without leaving contradictory instructions operative. Move future
product proposals and historical acceptance records into Notion.

## Maintenance loop

1. Find the information owner and update it instead of adding another copy.
2. Trace source and live Git/PR state. Distinguish merged code, active branch work,
   deferred ideas and unverified integrations in the relevant Notion chapter.
3. Update affected contracts and reusable rules with code. Update Notion chapters in
   place and move finished outcomes into Completed steps.
4. Preserve owner decisions and exceptions. When review feedback conflicts with
   saved instructions, ask which to follow and continue independent work.
5. Check links and contradictions locally; synchronize the root router and skill
   pointers after moves. No hosted link-check job is needed.
6. Upload sanitized screenshots directly into PR descriptions, outside Git. Do not
   create routine Notion screenshot galleries. If attachment upload is unavailable,
   report the limitation rather than choosing an external image host. Verify Notion
   text/history migrations and nesting before removing repository originals.

## Precedence

Current user instructions override repository guidance. Applicable `AGENTS.md` files
provide standing rules; linked guides provide scoped detail. Source establishes what
exists. Investigate mismatches and update the stale owner rather than following
historical plans or silently changing scope.
