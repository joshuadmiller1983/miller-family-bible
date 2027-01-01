#!/usr/bin/env python3
"""Copy the User Edition 1.2 bundled data into apple/Resources without changing it."""
import hashlib
import pathlib
import shutil

ROOT = pathlib.Path(__file__).resolve().parents[1]
DEST = ROOT / "apple" / "Resources"
SOURCES = {
    ROOT / "app/src/main/assets/scripture.db": DEST / "scripture.db",
    ROOT / "app/src/main/assets/study.bin.gz": DEST / "study.bin.gz",
    ROOT / "app/src/user/assets/builtin-notes.json.gz": DEST / "builtin-notes.json.gz",
}
for folder in ("references", "studies"):
    for path in (ROOT / "app/src/main/assets" / folder).glob("*.json"):
        SOURCES[path] = DEST / folder / path.name

def digest(path: pathlib.Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()

def main() -> None:
    for source, dest in SOURCES.items():
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(source, dest)
        if digest(source) != digest(dest):
            raise SystemExit(f"copy changed {source}")
        print(f"{digest(dest)}  {dest.relative_to(ROOT)}")

if __name__ == "__main__":
    main()
