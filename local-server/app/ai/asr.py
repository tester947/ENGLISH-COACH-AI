"""Speech-to-text with whisper.cpp (run as a local process)."""
from __future__ import annotations

import os
import shutil
import subprocess
import wave
from pathlib import Path

from ..config import settings
from .llm import inference_lock


def wav_duration(path: Path) -> float:
    with wave.open(str(path), "rb") as w:
        return w.getnframes() / float(w.getframerate() or 16000)


def model_status() -> str:
    if not settings.whisper_model or not Path(settings.whisper_model).exists():
        return "missing"
    if not (shutil.which(settings.whisper_bin) or Path(settings.whisper_bin).exists()):
        return "missing"
    return "ready"


def transcribe(path: Path) -> str:
    if model_status() != "ready":
        raise RuntimeError("Speech recognition is not set up on the PC (whisper.cpp model missing).")
    cmd = [settings.whisper_bin, "-m", settings.whisper_model, "-f", str(path), "-l", "en",
           "-t", str(settings.whisper_threads), "-nt", "-np"]
    with inference_lock:
        proc = subprocess.run(cmd, capture_output=True, text=True, timeout=120,
                              creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0) if os.name == "nt" else 0)
    if proc.returncode != 0:
        raise RuntimeError("Transcription failed")
    text = " ".join(line.strip() for line in proc.stdout.splitlines() if line.strip())
    # whisper marks silence/noise like [BLANK_AUDIO] or (music)
    for marker in ("[BLANK_AUDIO]", "[ Silence ]", "(silence)", "[MUSIC]"):
        text = text.replace(marker, "")
    return text.strip()
