#!/usr/bin/env python3
"""Check a built client JAR contains the exact approved resource roster (stdlib only)."""
import argparse
import hashlib
import json
import pathlib
import sys
import zipfile

CLIENT = pathlib.Path(__file__).resolve().parents[1]

def check(jar_path, asset_root):
    def sha(data):
        return hashlib.sha256(data).hexdigest()
    def normalized(data):
        return data.replace(b"\r\n", b"\n")
    manifest_file = asset_root / "asset-manifest.json"
    manifest_bytes = normalized(manifest_file.read_bytes())
    manifest = json.loads(manifest_bytes)
    version = (asset_root / "asset-manifest.version").read_text(encoding="utf-8").strip()
    if manifest.get("schemaVersion") != 3 or manifest.get("profile") != "OFFICIAL" or version != "LOK-ASSET-" + sha(manifest_bytes):
        raise ValueError("Source manifest is not an intact OFFICIAL manifest")
    expected = {"assets/" + r["path"]: r["sha256"] for r in manifest["entries"] if r["status"] == "PRESENT"}
    expected.update({r["path"]: r["sha256"] for r in manifest["supplemental"]})
    if len(expected) != 354:
        raise ValueError(f"Stage12A approved release requires 354 resources; got {len(expected)}")
    meta = {"assets/asset-manifest.json", "assets/asset-manifest.version"}
    with zipfile.ZipFile(jar_path) as jar:
        files = [x.filename for x in jar.infolist() if not x.is_dir()]
        if len(files) != len(set(files)):
            raise ValueError("Duplicate entries in client JAR")
        runtime = {n for n in files if n.startswith(("assets/", "audio/", "ui/art/"))}
        missing = (set(expected) | meta) - runtime
        extras = runtime - (set(expected) | meta)
        if missing or extras:
            raise ValueError(f"Resource roster mismatch: missing={sorted(missing)}, extra={sorted(extras)}")
        if normalized(jar.read("assets/asset-manifest.json")) != manifest_bytes:
            raise ValueError("Packaged manifest differs from reviewed source")
        if jar.read("assets/asset-manifest.version").decode("utf-8").strip() != version:
            raise ValueError("Packaged manifest version differs from reviewed source")
        for path, digest in expected.items():
            if sha(jar.read(path)) != digest:
                raise ValueError("Packaged asset SHA-256 mismatch: " + path)
    return version, len(expected)

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--jar", type=pathlib.Path, default=CLIENT / "target/twinfront-client-1.0.0-SNAPSHOT.jar")
    parser.add_argument("--assets", type=pathlib.Path, default=CLIENT / "src/main/resources/assets")
    args = parser.parse_args()
    try:
        version, count = check(args.jar, args.assets)
        print(f"OFFICIAL PACKAGE PASS | {count}/{count} reviewed resources | {version}")
    except (OSError, ValueError, KeyError, zipfile.BadZipFile) as e:
        print(f"OFFICIAL PACKAGE FAIL: {e}", file=sys.stderr)
        return 1
    return 0

if __name__ == "__main__":
    sys.exit(main())
