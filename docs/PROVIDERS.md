# Provider Setup Guide

## DeepSeek (Recommended)

**Cost:** ¥1/M tokens (~$0.14, sangat murah)

1. Daftar: https://platform.deepseek.com
2. Top-up minimum ¥10
3. Create API key
4. Paste di EI Reader Settings
5. Model: `deepseek-chat`

## GLM-4

**Cost:** Gratis 1M tokens/day

1. Daftar: https://open.bigmodel.cn
2. Create API key
3. Model: `glm-4-flash`

## Groq

**Cost:** Gratis (14k tokens/min limit)

1. Daftar: https://console.groq.com
2. Create API key
3. Model: `llama-3.3-70b-versatile`

## OpenRouter

**Cost:** Varies (bisa pake model gratis atau paid)

1. Daftar: https://openrouter.ai
2. Add credits (opsional, ada free models)
3. Create API key
4. Model: `deepseek/deepseek-chat` atau lainnya

## 9Router Local

**Cost:** Gratis (local gateway)

1. Install 9Router: https://github.com/9router/9router
2. Run: `9router --port 20128`
3. Base URL: `http://192.168.x.x:20128/v1` (ganti dengan IP lokal PC)
4. Model: `9router/Cheap-Paid`

## Custom Endpoint

Masukkan base URL OpenAI-compatible API + API key + model name.

**Format:**
- Base URL: `https://api.example.com/v1`
- API Key: `sk-...`
- Model: `model-name`

## Tuning for slow or free endpoints

`Settings → Translation → Advanced limits` (global) and the profile edit dialog
(per endpoint, blank = follow global).

| Endpoint kind | Timeout | Attempts | Max chars/request | Concurrency |
|---|---|---|---|---|
| Slow free gateway | 600 s | 4–6 | 1500–2000 | 1 |
| OpenRouter `:free` models | 300–600 s | 4 | 1500–2500 | 1–2 |
| Paid APIs | 120–180 s | 6 | 4000–6000 | 4–6 |
| Gemini free / Google Translate | 180 s | 4 | 3000–4000 | 2–4 |
| Ollama / LM Studio local | 600 s | 3 | 3000–4000 | 1 |

- Auto `max output tokens` is 4096; the automatic chunk budget is capped at 4000 characters so prompt + input fit an 8k-token context. An explicit character limit still wins.
- A request that times out is split (up to three levels) instead of being resent with the same body.
- The per-chapter budget is `max(300 s, 2 × timeout)`, so a 600 s timeout is not cut off at 300 s.
- Several keys for one provider are newline-separated and rotate (round-robin on by default; toggle in Settings → Translation → "Advanced limits" → "Round-robin keys"); auth/quota/rate-limit failures move to the next key of the same profile, never to another profile.

---

## Testing Connection

Di Settings screen EI Reader, tap "Test Connection" untuk verify API key valid.
