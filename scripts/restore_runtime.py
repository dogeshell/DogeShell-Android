"""Restore the two release-sized ARM64 inputs from the signed DogeShell v1 APK."""
import argparse
import hashlib
from pathlib import Path
from tempfile import NamedTemporaryFile
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1] / "app/src/main"
ASSETS = {
    "assets/bootstrap.zip": ("assets/bootstrap.zip", "c8d702b6f742935001c37cda81b8ac69504a95d5cf28f2899532dd8cd4b057eb", 0o644),
    "lib/arm64-v8a/libdogetunnel.so": ("jniLibs/arm64-v8a/libdogetunnel.so", "965e2f9b92482249e15021346ece9dddf768691bce696b38b64744fac267c671", 0o755),
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path)
    apk = parser.parse_args().apk
    with apk.open("rb") as stream:
        with ZipFile(stream) as archive:
            for entry, (relative, digest, mode) in ASSETS.items():
                if archive.getinfo(entry).file_size > 40 * 1024 * 1024:
                    parser.error("Oversize runtime asset: " + entry)
                data = archive.read(entry)
                if hashlib.sha256(data).hexdigest() != digest:
                    parser.error("Unexpected runtime asset: " + entry)
                destination = ROOT / relative
                destination.parent.mkdir(parents=True, exist_ok=True)
                with NamedTemporaryFile(dir=destination.parent, delete=False) as temp:
                    temp.write(data)
                path = Path(temp.name)
                try:
                    path.chmod(mode)
                    path.replace(destination)
                finally:
                    path.unlink(missing_ok=True)
                print("Verified", relative)


if __name__ == "__main__":
    main()
