@echo off
REM English Coach AI - local AI server (Windows)
cd /d %~dp0
if not exist .venv (
  echo Creating Python environment...
  python -m venv .venv
  call .venv\Scripts\activate
  pip install -r requirements.txt
) else (
  call .venv\Scripts\activate
)
echo.
echo Admin page: http://127.0.0.1:8000/admin
echo Keep this window open while using the AI tutor.
echo.
uvicorn app.main:app --host 0.0.0.0 --port 8000
