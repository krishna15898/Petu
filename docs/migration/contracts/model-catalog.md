# Model Catalog and Provider Capability Matrix

## Goals
- Single source of truth for model IDs and metadata.
- Remove invalid defaults and ambiguous fallbacks.
- Define capabilities to drive UI and execution logic.

## Canonical IDs
| ID | Display name | Provider | Mode | Status |
|---|---|---|---|---|
| `gemini-2.5-flash` | Gemini 2.5 Flash | Gemini | online | active |
| `gemini-2.5-pro` | Gemini 2.5 Pro | Gemini | online | active |
| `gpt-4o` | GPT-4o | OpenAI | online | active |
| `gpt-5` | GPT-5 | OpenAI | online | active |
| `local-gemma-2b` | Gemma 2B | Local | offline | planned |
| `local-phi-2` | Phi-2 | Local | offline | planned |

## Default selection
- **Default model ID:** `gemini-2.5-flash`
- Rationale: fastest and available in catalog.

## Provider capability matrix
| Provider | supportsImage | supportsText | supportsEditPrompt | supportsOffline |
|---|---:|---:|---:|---:|
| Gemini | yes | yes | yes | no |
| OpenAI | yes | yes | yes | no |
| Local | planned | planned | planned | yes |

## Validation rules for analysis responses
Response must satisfy:
1. `foodName`: non-empty string.
2. `nutrients`: array.
3. Each nutrient item includes `name`, `amount` (number), `unit`.
4. Missing nutrients from app-required list are filled with `amount = 0` by normalizer.
5. Parsing failures return typed `ParsingError` and should not persist partial data.

## Error handling policy
- Unknown model IDs: fail fast with user-facing configuration error.
- Unsupported operation on selected provider: block action with actionable message.
- Do not silently swap to another provider without explicit user override.

## Local/offline roadmap (non-goals for parity v1)
- v1 parity excludes full offline model runtime.
- Keep local model entries as `planned` until:
  1. model packaging strategy finalized,
  2. memory/perf benchmarks pass,
  3. test matrix added for low-end devices.
