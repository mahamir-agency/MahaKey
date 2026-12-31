"""Restore only known model and JNI files from the pinned preview APK."""
import argparse
import hashlib
import json
from pathlib import Path
import tempfile
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[1] / "app/src/main"
APK = "MAHAKEY-v2.1.0-release.apk"
URL = "https://github.com/mahamir-agency/MahaKey/releases/download/preview-1/" + APK
SHA = "8746021063786859607107e21b0ddd19a2206b698509ff0ae09f77f79c05dde0"
NATIVE = {
    "arm64-v8a": "f470400b43288941b23f3a3b2b20905754926be32ef643b38647f691772266c7",
    "x86_64": "09106279289f5a50fa6dadc1492e128129a38409d7165a074f100e363fa81036",
}


def restore(data):
    if hashlib.sha256(data).hexdigest() != SHA:
        raise ValueError("Unexpected APK digest")
    models = ROOT / "assets/models"
    files = json.loads((models / "MANIFEST.json").read_text(encoding="utf-8"))["files"]
    entries = []
    for item in files:
        name = item["asset"]
        if Path(name).name != name or name in ("", ".", ".."):
            raise ValueError("Invalid model name")
        entries.append(("assets/models/" + name, models / name, item["sha256"]))
    for abi, digest in NATIVE.items():
        name = abi + "/libmahakey_asr.so"
        entries.append(("lib/" + name, ROOT / "jniLibs" / name, digest))
    import io
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        for src, dest, digest in entries:
            blob = archive.read(src)
            if hashlib.sha256(blob).hexdigest() != digest:
                raise ValueError("Digest mismatch for " + src)
            dest.parent.mkdir(parents=True, exist_ok=True)
            with tempfile.NamedTemporaryFile(dir=dest.parent, delete=False) as tmp:
                tmp.write(blob)
            Path(tmp.name).replace(dest)
            print("Verified", src)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", type=Path, nargs="?", help="Use a local preview APK")
    args = parser.parse_args()
    if args.apk:
        restore(args.apk.read_bytes())
    else:
        with urllib.request.urlopen(URL, timeout=120) as response:
            restore(response.read(86953468))
