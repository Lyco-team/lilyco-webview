#!/usr/bin/env python3
"""Sign an explicit, already published ABI1 package. Never commit the key."""
import argparse
import base64
import hashlib
import json
import pathlib
import subprocess

parser = argparse.ArgumentParser()
parser.add_argument("version", type=int)
parser.add_argument("package", type=pathlib.Path)
parser.add_argument("output", type=pathlib.Path)
parser.add_argument("--key", type=pathlib.Path, default=pathlib.Path.home()/".config/lilyco/yuzu-release-signing/channel.pem")
args = parser.parse_args()
if args.version < 3 or args.package.name != f"yuzu-android-arm64-abi1-r{args.version}.zip":
    parser.error("version/package mismatch")
if not 0 < args.package.stat().st_size <= 32*1024*1024:
    parser.error("invalid package size")
payload = json.dumps({
    "schema": 1, "abi": 1, "arch": "arm64-v8a", "version": args.version,
    "tag": f"android-abi1-preview-r{args.version}",
    "sha256": hashlib.sha256(args.package.read_bytes()).hexdigest(),
}, separators=(",", ":"), sort_keys=True).encode()
signature = subprocess.run(["openssl", "dgst", "-sha256", "-sign", str(args.key)],
                           input=payload, stdout=subprocess.PIPE, check=True).stdout
args.output.write_text(json.dumps({"payload": base64.b64encode(payload).decode(),
                                   "signature": base64.b64encode(signature).decode()},
                                  separators=(",", ":")))
