# ABI1 update channel
The app trusts an embedded RSA-3072 public key and verifies SHA256withRSA over the exact base64-decoded payload. The version, ABI, architecture, release tag and package SHA256 are signed. Download addresses are derived from the signed version and constrained to HTTPS GitHub release hosts. Never reuse a release version for different bytes.

The separate release signing key is held outside the repository, under the maintainer's private configuration directory. Back up that key securely offline; losing it requires an APK update to rotate the trust anchor. Never upload it or put it in logs.

For a new version N:
1. Publish and verify the package on the yuzu-engine release android-abi1-preview-rN.
2. Download the exact published ZIP, verify its digest and provenance.
3. Run python3 scripts/sign-yuzu-channel.py N yuzu-android-arm64-abi1-rN.zip yuzu-abi1-channel.json.
4. Upload only the signed envelope to the android-abi1-channel release of lilyco-42/yuzu-engine (gh release upload ... --clobber).
5. Verify the envelope and published package. Do not sign an unreviewed binary.

The client rejects invalid signatures, incompatible ABI/architecture, lower versions and changed digests for the same accepted version. It stages and verifies a package before replacing the existing kernel and keeps the previous kernel until HTTP startup succeeds. This validates server startup only, not game rendering. Game files are separate. Local rollback is allowed after failed startup, while the remote channel cannot downgrade the recorded high-water mark. No key rotation protocol yet.
