# Fitbit Integration Contract (RN Parity)

## Purpose
Define Fitbit auth/session behavior and food-log integration rules as a platform-neutral contract for RN implementation.

## 1) OAuth and session lifecycle

### Redirect/deep-link contract
- Redirect URI format:
  - Android: `petu://fitbit/callback`
  - iOS: `petu://fitbit/callback`
- Callback payload must include:
  - `code` (required)
  - `state` (required, must match PKCE state)
  - `error` (optional)

### Auth service interface
```ts
interface FitbitAuthService {
  startAuth(): Promise<{ authUrl: string; state: string; codeVerifier: string }>;
  exchangeCode(input: { code: string; state: string }): Promise<FitbitSession>;
  refreshToken(refreshToken: string): Promise<FitbitSession>;
  getSession(): Promise<FitbitSession | null>;
  clearSession(): Promise<void>;
}
```

### Token lifecycle rules
1. Refresh token when access token expiry is within 5 minutes.
2. If refresh fails with auth errors, clear session and force reconnect UX.
3. Persist session in secure storage only.
4. Emit session state machine transitions:
   - `disconnected`
   - `connecting`
   - `connected`
   - `refreshing`
   - `expired`

## 2) Nutrient-to-Fitbit mapping contract

### Canonical mapping
| Internal nutrient | Fitbit field | Unit |
|---|---|---|
| Calories | `calories` | kcal |
| Protein | `protein` | g |
| Carbohydrates | `carbs` | g |
| Fat | `fat` | g |
| Fiber | `fiber` | g |
| Sugar | `sugar` | g |
| Sodium | `sodium` | mg |

### Mapper requirements
- Unknown nutrients are ignored and logged as non-fatal warnings.
- Missing required nutrients for Fitbit payload defaults to `0` (explicit).
- Numeric normalization rounds to Fitbit-supported precision (`max 2 decimals`).
- Food name fallback order: explicit meal name -> analyzed dish name -> `"Petu meal"`.

## 3) API retry/backoff behavior

### Retry policy
- Retry only idempotent operations and safe transient failures.
- Base delay: 500ms, exponential factor 2.0, max 3 retries.
- Jitter: full jitter between `0..currentDelay`.

### Retry-eligible failures
- network timeout
- DNS/connectivity failure
- HTTP 429
- HTTP 5xx

### Non-retry failures
- HTTP 400/401/403/404 validation/auth errors
- malformed request body
- explicit Fitbit validation rejection

## 4) Error taxonomy and user messages

| Error code | Category | UX message |
|---|---|---|
| `fitbit.auth.expired` | auth | "Fitbit session expired. Reconnect to continue syncing." |
| `fitbit.auth.invalid_state` | auth/security | "Connection could not be verified. Please try again." |
| `fitbit.network.unreachable` | network | "No network connection. Try again when online." |
| `fitbit.rate_limited` | server/rate-limit | "Fitbit is busy. Retrying shortly." |
| `fitbit.validation.payload` | validation | "Meal data format is not accepted by Fitbit." |
| `fitbit.server.error` | server | "Fitbit service is temporarily unavailable." |

## 5) Contract test plan

### Required test scenarios
1. OAuth callback with valid `state` exchanges token and persists session.
2. OAuth callback with invalid/missing `state` fails with `fitbit.auth.invalid_state`.
3. Expiring token triggers refresh before food-log mutation.
4. Refresh failure with 401 clears session and emits `expired` state.
5. Nutrient mapper yields deterministic Fitbit payload with rounding/defaults.
6. 429 and 5xx errors retry with exponential backoff and jitter.
7. Non-retry validation errors fail immediately and surface typed error.

### Fixtures
- `fitbit-auth-token-success.json`
- `fitbit-auth-token-refresh-success.json`
- `fitbit-auth-401.json`
- `fitbit-food-log-429.json`
- `fitbit-food-log-validation-error.json`

## 6) Epic 4 done criteria (planning)
- OAuth/deep-link flow documented and testable.
- Mapper rules finalized with field/unit table.
- Retry/error taxonomy finalized.
- Contract test plan complete with fixture list.
