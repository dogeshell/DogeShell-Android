#!/usr/bin/env python3
"""Build the Android release with its AAR resources and merged SDK manifests."""
import subprocess
from pathlib import Path

if __name__ == "__main__":
    subprocess.run(["gradle", ":app:assembleRelease"], cwd=Path(__file__).resolve().parents[1], check=True)
