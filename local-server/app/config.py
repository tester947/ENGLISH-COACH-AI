"""Server configuration. Values come from environment variables or a `.env` file
next to this project (KEY=VALUE per line)."""
from __future__ import annotations

import os
from dataclasses import dataclass, field
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def _load_dotenv() -> None:
    env = ROOT / ".env"
    if not env.exists():
        return
    for line in env.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        os.environ.setdefault(k.strip(), v.strip().strip('"'))


_load_dotenv()


def _env(name: str, default: str = "") -> str:
    return os.environ.get(name, default)


@dataclass
class Settings:
    host: str = _env("EC_HOST", "0.0.0.0")
    port: int = int(_env("EC_PORT", "8000"))
    data_dir: Path = Path(_env("EC_DATA_DIR", str(ROOT / "data")))
    models_dir: Path = Path(_env("EC_MODELS_DIR", str(ROOT / "models")))

    # LLM (Ollama stays bound to localhost; only this server talks to it)
    ollama_host: str = _env("EC_OLLAMA_HOST", "http://127.0.0.1:11434")
    llm_model: str = _env("EC_LLM_MODEL", "qwen3:4b")

    # whisper.cpp
    whisper_bin: str = _env("EC_WHISPER_BIN", "whisper-cli")
    whisper_model: str = _env("EC_WHISPER_MODEL", "")  # e.g. F:\EnglishCoach\models\ggml-base.en.bin
    whisper_threads: int = int(_env("EC_WHISPER_THREADS", "4"))

    # Piper
    piper_bin: str = _env("EC_PIPER_BIN", "piper")
    piper_voice: str = _env("EC_PIPER_VOICE", "")  # e.g. F:\EnglishCoach\models\en_US-lessac-medium.onnx

    # Limits (blueprint 2.3 and 10)
    free_seconds_per_day: int = int(_env("EC_FREE_SECONDS", "300"))       # 5 minutes
    premium_seconds_per_day: int = int(_env("EC_PREMIUM_SECONDS", "1800"))  # 30 minutes
    text_turn_seconds: int = int(_env("EC_TEXT_TURN_SECONDS", "10"))
    max_audio_seconds: float = float(_env("EC_MAX_AUDIO_SECONDS", "31"))
    max_audio_bytes: int = int(_env("EC_MAX_AUDIO_BYTES", str(2 * 1024 * 1024)))
    max_message_chars: int = 1500
    requests_per_minute: int = int(_env("EC_RPM", "30"))
    llm_timeout: float = float(_env("EC_LLM_TIMEOUT", "120"))
    pairing_code_ttl: int = 300

    # Optional Google Play subscription verification (service account JSON path)
    play_service_account: str = _env("EC_PLAY_SERVICE_ACCOUNT", "")
    play_package_name: str = _env("EC_PLAY_PACKAGE", "com.englishcoach.ai")
    premium_grace_days: int = 35

    version: str = "1.0.0"
    extra: dict = field(default_factory=dict)

    @property
    def db_path(self) -> Path:
        return self.data_dir / "english_coach.db"

    @property
    def tmp_dir(self) -> Path:
        return self.data_dir / "tmp"


settings = Settings()
settings.data_dir.mkdir(parents=True, exist_ok=True)
settings.tmp_dir.mkdir(parents=True, exist_ok=True)
