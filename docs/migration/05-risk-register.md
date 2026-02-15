# Migration Risk Register

| ID | Risk | Impact | Likelihood | Mitigation | Owner | Status |
|---|---|---|---|---|---|---|
| R1 | Android API coupling in business logic | High | High | Define strict platform adapters + domain contracts before UI migration | TBD | Open |
| R2 | AI model ID/config inconsistencies | High | Medium | Create canonical model catalog + validation + fail-fast handling | TBD | Open |
| R3 | Backup incompatibility across apps | High | Medium | Keep JSON schema versioned and add round-trip compatibility tests | TBD | Open |
| R4 | OAuth deep-link differences (Android/iOS) | High | Medium | Define RN deep-link spec and shared auth service contract | TBD | Open |
| R5 | Sparse tests during migration | High | High | Enforce CI gates by phase and add fixtures/contract tests early | TBD | Open |
| R6 | Scope creep and lack of ownership | Medium | High | Phase-bound roadmap + vertical ownership + DoD | TBD | Open |
| R7 | Offline/local model path unclear | Medium | Medium | Mark offline model as post-parity scope with explicit milestones | TBD | Open |
| R8 | Navigation payload fragility | Medium | Medium | Route-by-ID standard, centralized state management approach | TBD | Open |

## Review cadence
- Update this table in every migration PR.
- Escalate `High impact + High likelihood` items weekly.
