import hashlib
import json
import os
import sqlite3
import urllib.error
import urllib.request
from datetime import datetime


def _db_path(app_files_dir: str) -> str:
    os.makedirs(app_files_dir, exist_ok=True)
    return os.path.join(app_files_dir, "gemini_offline_cache.db")


def _init_db(db_file: str) -> sqlite3.Connection:
    conn = sqlite3.connect(db_file)
    conn.execute(
        """
        CREATE TABLE IF NOT EXISTS cache_entries (
            cache_key TEXT PRIMARY KEY,
            file_hash TEXT,
            prompt TEXT,
            summary TEXT,
            learning_note TEXT,
            created_at TEXT
        )
        """
    )
    conn.commit()
    return conn


def make_key(text: str, prompt: str) -> tuple[str, str]:
    file_hash = hashlib.sha256(text.encode("utf-8", errors="ignore")).hexdigest()
    combined = f"{file_hash}::{prompt.strip().lower()}"
    cache_key = hashlib.sha256(combined.encode("utf-8")).hexdigest()
    return file_hash, cache_key


def analyze_with_cache(
    app_files_dir: str,
    api_key: str,
    content_text: str,
    prompt: str = "Give a short, clear summary and 3 key learnings.",
    model: str = "gemini-2.5-flash",
) -> str:
    """
    Returns cached summary offline when available; otherwise calls Gemini API,
    saves request + summary + learning locally, and returns the short result.
    """
    conn = _init_db(_db_path(app_files_dir))
    file_hash, cache_key = make_key(content_text, prompt)

    row = conn.execute(
        "SELECT summary, learning_note, created_at FROM cache_entries WHERE cache_key = ?",
        (cache_key,),
    ).fetchone()
    if row:
        conn.close()
        return f"[OFFLINE CACHE • {row[2][:10]}]\n{row[0]}"

    if not api_key or not api_key.strip():
        conn.close()
        return "Add your Gemini API key in Settings first."

    url = (
        f"https://generativelanguage.googleapis.com/v1beta/models/"
        f"{model}:generateContent?key={api_key.strip()}"
    )
    payload = {
        "contents": [
            {
                "parts": [
                    {
                        "text": (
                            f"Task: {prompt}\n"
                            "Keep the summary short, simple, and actionable.\n\n"
                            f"Content:\n{content_text[:12000]}"
                        )
                    }
                ]
            }
        ]
    }

    req = urllib.request.Request(
        url,
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST",
    )

    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            data = json.loads(resp.read().decode("utf-8"))
        summary = (
            data.get("candidates", [{}])[0]
            .get("content", {})
            .get("parts", [{}])[0]
            .get("text", "No summary returned.")
        )
    except urllib.error.HTTPError as e:
        conn.close()
        return f"API error {e.code}: check key or quota."
    except Exception as e:
        conn.close()
        return f"Network error: {e}"

    now = datetime.utcnow().isoformat()
    conn.execute(
        """
        INSERT OR REPLACE INTO cache_entries
        (cache_key, file_hash, prompt, summary, learning_note, created_at)
        VALUES (?, ?, ?, ?, ?, ?)
        """,
        (cache_key, file_hash, prompt, summary, summary[:300], now),
    )
    conn.commit()
    conn.close()
    return summary


def list_saved_learnings(app_files_dir: str, limit: int = 20) -> str:
    conn = _init_db(_db_path(app_files_dir))
    rows = conn.execute(
        "SELECT prompt, learning_note, created_at FROM cache_entries ORDER BY created_at DESC LIMIT ?",
        (limit,),
    ).fetchall()
    conn.close()
    if not rows:
        return "No offline learnings saved yet."
    lines = [f"- ({r[2][:10]}) {r[0]}: {r[1]}" for r in rows]
    return "\n".join(lines)
