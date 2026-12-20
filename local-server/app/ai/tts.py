"""Text-to-speech with Piper (run as a local process)."""
from __future__ import annotations

import os
import shutil
import subprocess
from pathlib import Path

from ..config import settings


def model_status() -> str:
    if not settings.piper_voice or not Path(settings.piper_voice).exists():
        return "missing"
    if not (shutil.which(settings.piper_bin) or Path(settings.piper_bin).exists()):
        return "missing"
    return "ready"


def synthesize(text: str, out: Path) -> Path:
    if model_status() != "ready":
        raise RuntimeError("Piper voice is not set up on the PC.")
    proc = subprocess.run(
        [settings.piper_bin, "--model", settings.piper_voice, "--output_file", str(out)],
        input=text, capture_output=True, text=True, timeout=60,
        creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0) if os.name == "nt" else 0,
    )
    if proc.returncode != 0 or not out.exists():
        raise RuntimeError("Speech synthesis failed")
    return out
