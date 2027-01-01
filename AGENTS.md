# Agent entry point

Petu is a pre-launch native Kotlin/Compose app with Nutrition, Spends and Period.
Keep work lightweight and coherent. Start here; read only the documents/chapters
needed for the task, plus applicable directory `AGENTS.md` files.

## Read by task

| Task / question | Read next |
| --- | --- |
| Change loop, branches, reviews, CI budget, releases | [SDLC](docs/super-app/SDLC.md) |
| Specialist code review with your AI agent | [Petu reviewer](tools/review/README.md) |
| Coding conventions, product rules, shared UI, fail-fast behavior | [Development](docs/super-app/DEVELOPMENT.md) |
| Plans, delivery status, active work and blockers | maintainer's private project workspace — verify live Git/PR state |
| Reusable pitfalls and measured workflow findings | [Learnings](docs/super-app/LEARNINGS.md) — relevant chapter only |
| Architecture and module boundaries | [Overview](docs/super-app/00-overview.md), [contract](docs/super-app/01-mini-app-contract.md) |
| Durable state, import/export, migrations | [Data and backup](docs/super-app/02-data-and-backup.md) |
| AI, runtime, design system or integrations | [Shared infrastructure](docs/super-app/03-shared-infra.md), relevant [ADR](docs/super-app/adr/) |
| Mini-app behavior | Relevant [feature spec](docs/super-app/04-feature-specs/) |
| Future work and acceptance gaps | Relevant chapter in the maintainer's private project workspace |
| Automated tests and local checks | [TESTING](TESTING.md) |
| Local emulator interaction and whole-app sanity | [Functional testing](docs/super-app/FUNCTIONAL-TESTING.md) |
| Cloud emulator/visual fixture setup | [Cloud UI testing](docs/super-app/CLOUD-UI-TESTING.md) |
| Actions workflow implementation | [.github instructions](.github/AGENTS.md) |
| Play artifact, identity and signing preparation | [Play distribution](docs/super-app/PLAY-PUBLICATION.md) |
| Security-review context | [Threat model](docs/threat-model.md) |
| Maintain any documentation | [Documentation guide](docs/super-app/DOCUMENTATION.md) |

## Essential standing rules

- Trace actual behavior and preserve invariants; update affected code, tests,
  migrations, backups and owning docs in the same PR.
- Ship only Nutrition, Spends and Period. Never restore retired Todo/Notes/Net Worth
  from historical documents; preserve intentional upgrade/old-backup compatibility.
- Fail fast: no automatic app-error retries or cross-provider fallback. Retain input
  and useful errors; explicit user Retry alone starts another failed attempt. The
  owner-authorized bounded Google Health meal-deletion exception is documented in Nutrition.
- Durable user state must survive backup/import. Keep device-bound secrets out of
  archives and never print/commit credentials. Respect saved owner exceptions.
- Reuse shared same-purpose controls; no bare clickable Save/Cancel/Retry/Download
  text. Read Development's scoped UI/AI rules before changing those paths.
  Use a labelled [info icon](docs/super-app/DEVELOPMENT.md#contextual-help)
  for help beside a setting.
  For lists with edit and delete actions, follow the shared
  [item action pattern](docs/super-app/DEVELOPMENT.md#editing-and-deleting-list-items)
  used by Spend categories and Analysis Rules.
- After every app change, build and install the updated APK on a local Android
  emulator from the CLI. Exercise the affected flow, then capture and open actual
  screenshots to inspect the change and adjacent UI before calling the work done.
  Scroll before judging visibility. Embed relevant emulator screenshots directly
  in the GitHub PR description when uploads are available. Record any blocked
  install, inspection, or upload in the PR. Follow the
  [ADB and screenshot procedure](TESTING.md#local-emulator-prerequisite).
- For nearby sharing changes use the [local two-device lab](scripts/two-device/README.md).
  Check delivery at the receiver after time on Home and report manual retries.
- Develop locally/in draft, batch verified changes, resolve conflicts before push.
  Before opening or updating a ready PR, run the applicable Petu specialist
  review passes on the proposed diff. Recheck changed areas after fixes and
  address human feedback before landing. Pass the complete local gate before
  marking the batch ready. Tests and lint stay local.
  After explicit owner approval on main, the release workflow signs the retained PR APK without recompiling it.
  Retain all unit tests. Read SDLC's release/signing procedure.
- Poll review comments, iterate and resolve satisfied threads. Save reusable accepted
  feedback. Ask the owner when a comment conflicts with saved instructions.
- Verify latest-head CI before claiming hosted success. Report local passes and
  genuine integration blockers separately; do not merge without authorization.
- Documentation is organized by topic, not dated append-only entries. Replace stale
  rules at their single owner; keep project plans/progress in Notion and screenshots
  outside Git. Follow the Documentation guide; repository prose has no dated logs.
