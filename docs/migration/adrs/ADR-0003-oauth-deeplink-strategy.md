# ADR-0003: OAuth and Deep-Link Strategy (Fitbit)

## Status
Accepted

## Context
Current Fitbit integration uses Android activity callback handling with custom scheme redirect. RN version must support both Android and iOS with consistent token lifecycle management.

## Decision (proposed)
- Keep custom scheme callback for parity: `petuapp://logincallback`.
- Centralize callback parsing and token exchange in a platform-neutral Fitbit auth service.
- Store tokens via secure storage adapter with refresh-on-demand and startup refresh strategy.

## Consequences
### Positive
- Cross-platform parity and single auth orchestration layer.
- Easier automated testing of token lifecycle.

### Negative
- Deep-link config must be maintained in two native projects.
- Extra complexity around edge cases (app cold start, duplicate callback events).

## Alternatives considered
- Universal Links/App Links only
- Web auth broker wrapper library defaults

## Open questions
- Should we introduce backend-assisted OAuth later to avoid client secret distribution risk?
