"""Prepare SmartTube Touch GitHub Release assets locally. Never publish or upload files."""
import argparse
import json
from pathlib import Path
import re
import shutil
import subprocess

ROOT = Path(__file__).resolve().parents[1]
APK = ROOT / "smarttubetv/build/outputs/apk/stfdroid/release"


def prepare(repository, changes, signer):
    if not re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9-]{0,38}/[a-zA-Z0-9_-][a-zA-Z0-9_.-]{0,99}", repository):
        raise ValueError("Expected owner/repository")
    metadata = json.loads((APK / "output-metadata.json").read_text())
    if metadata["applicationId"] != "app.smarttube.fdroid" or metadata["variantName"] != "stfdroidRelease":
        raise ValueError("Expected a SmartTube Touch release")
    items = metadata["elements"]
    version = items[0]["versionName"]
    code = items[0]["versionCode"]
    if not re.fullmatch(r"[a-zA-Z0-9_.-]+", version) or not code:
        raise ValueError("Invalid version")
    tag = "touch-" + str(code)
    base = f"https://github.com/{repository}/releases/download/{tag}/"
    target = ROOT / "smarttubetv/build/touch-releases" / tag
    target.mkdir(parents=True, exist_ok=True)
    package = {}
    certificates = set()
    for item in items:
        if (item["versionCode"], item["versionName"]) != (code, version):
            raise ValueError("APK versions differ")
        path = APK / item["outputFile"]
        result = subprocess.check_output([signer, "verify", "--print-certs", path], text=True)
        certificates.add(next(line for line in result.splitlines() if "certificate SHA-256 digest:" in line))
        abi = next((f["value"] for f in item["filters"] if f["filterType"] == "ABI"), None)
        package["downloadUrlList" + ("_" + abi if abi else "")] = [base + path.name]
        shutil.copy2(path, target / path.name)
    if len(certificates) != 1 or "downloadUrlList" not in package:
        raise ValueError("Expected a universal APK and matching signing certificates")
    manifest = {"package": package, version: {"versionCode": code, "changelog": changes}}
    (target / "smarttube-touch.json").write_text(json.dumps(manifest, indent=2) + "\n")
    print(target)
    print("Release tag", tag)
    print(certificates.pop())


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("repository")
    parser.add_argument("--signer", default="apksigner")
    parser.add_argument("--change", action="append", required=True)
    args = parser.parse_args()
    prepare(args.repository, args.change, args.signer)
