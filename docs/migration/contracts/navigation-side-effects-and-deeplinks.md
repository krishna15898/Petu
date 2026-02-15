# Navigation Payload, Side Effects, and Deep-Link Contract

## Purpose
Finalize Epic 5 contract for RN navigation payload boundaries, side-effect orchestration, and deep-link routing.

## 1) Navigation payload standards
1. Route params must be scalar and serializable primitives only.
2. Preferred params:
   - `mealId`
   - `analysisDraftId`
   - `date`
   - `targetName`
3. Forbidden:
   - serialized meal JSON in route strings
   - encoded analysis payload JSON
   - encoded image URI blobs beyond simple local URI references

## 2) Side-effect orchestration ownership
| Workflow | Owner | Trigger | Output |
|---|---|---|---|
| Capture image -> analyze | `useAnalysisController` | user confirms capture | analysis draft created/updated |
| Text input -> analyze | `useTextAnalyze` | submit text | analysis draft created/updated |
| Save analyzed meal | `useAnalysisController` + `mealRepository` | user taps save | persisted meal + query invalidation |
| Update/delete meal | `useMealMutations` | user action on detail screen | repository mutation + cache refresh |
| Backup export/import | `useBackupTransfer` + `backupService` | user action in settings | file write/read + result report |
| Fitbit log sync | `useFitbitLogSync` | meal save/update/delete when enabled | Fitbit API mutation + status event |

## 3) Deep-link table
| Link type | URI pattern | Entry handler | Route target |
|---|---|---|---|
| Fitbit OAuth callback | `petu://fitbit/callback?code=...&state=...` | `fitbitCallbackHandler` | settings/fitbit result state |
| Open meal detail | `petu://meal/{mealId}` | `appLinkHandler` | analysis/detail screen |
| Open daily summary | `petu://log/{date}` | `appLinkHandler` | daily summary screen |

## 4) Deep-link validation rules
- Reject OAuth callback if `state` is missing/mismatched.
- Reject unknown route segments and show safe fallback home screen.
- Validate `mealId`/`date` format before navigation.

## 5) Error handling behavior
- Invalid deep-link payload -> non-fatal toast + fallback route.
- Deep-link parsing errors are logged with sanitized payload metadata only.
- OAuth callback errors surface typed auth errors for reconnect UX.

## 6) Implementation readiness checklist
- [ ] Type-safe route param definitions added for all stacks.
- [ ] Deep-link parser utilities implemented with unit tests.
- [ ] Side-effect owner hooks created and documented.
- [ ] Analytics events defined for deep-link open success/failure.
