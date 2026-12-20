# English Coach AI – local PC server

Runs the AI tutor on your own Windows PC. The phone talks to it over your private Wi-Fi.
No cloud AI is used.

## 1. Install the models (once)

1. **Ollama + Qwen**: install from https://ollama.com/download, then in PowerShell:
   `ollama pull qwen3:4b`
2. **whisper.cpp** (speech-to-text): build it following the current Windows instructions at
   https://github.com/ggml-org/whisper.cpp and download `ggml-base.en.bin`.
3. **Piper** (tutor voice, optional – the phone's own voice is used otherwise): download the
   Windows release and an English voice (`.onnx` + `.onnx.json`) from the OHF-Voice Piper project.
   Check the voice's licence before commercial use.

## 2. Configure and start

```
copy .env.example .env      (edit the paths)
start_server.bat
```

Open **http://127.0.0.1:8000/admin** on the PC. It shows model status, the address phones
should use, paired phones (with Revoke) and a **New pairing code** button.

When Windows Firewall asks, allow access on **Private networks only**. Never forward the port
on your router.

## 3. Pair the phone

App → Profile → Local PC pairing → enter the address shown on the admin page
(e.g. `192.168.1.20:8000`) and the 6-character code (valid 5 minutes).

## API

`/health`, `/v1/pair/start` (PC only), `/v1/pair/confirm`, `/v1/categories`, `/v1/plans`,
`/v1/ai/chat`, `/v1/ai/correct`, `/v1/ai/transcribe` (16 kHz WAV, ≤30 s), `/v1/ai/speak`,
`/v1/ai/evaluate`, `/v1/usage`, `/v1/entitlement`, `/v1/progress`, `/v1/mistakes`,
`DELETE /v1/me`, `/v1/admin/models` (PC only).

Security: one-time pairing codes, revocable per-device tokens (stored hashed), admin only from
localhost, request/audio size and duration limits, per-user rate limit, one inference at a time,
raw audio deleted right after transcription, daily AI seconds enforced server-side
(free 5 min, Premium 30 min).

## Tests

```
pip install -r requirements-dev.txt
pytest
```
