# ADR-0001: React Native State Management

## Status
Proposed

## Context
The migrated app needs predictable state handling across async AI analysis, meal persistence, backup settings, and Fitbit auth flows. The current Android app mixes local UI state and orchestration in ViewModels.

## Decision (proposed)
Use:
- React Query for async server/data-fetching state.
- Zustand for cross-screen client state where needed.
- Local component state for form-only ephemeral edits.

## Consequences
### Positive
- Clear split between remote/cache and local UI state.
- Lightweight API and lower boilerplate than full Redux.

### Negative
- Two-state-tool mental model for contributors.
- Requires conventions to avoid duplicated source of truth.

## Alternatives considered
- Redux Toolkit only
- Zustand only
- MobX

## Open questions
- Do we require offline-first cache persistence plugin for React Query in phase 1?
