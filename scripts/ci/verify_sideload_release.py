#!/usr/bin/env python3
"""US-81 sideload release check.

Reads the published certificate SHA-256 and APK SHA-256. When both values
are real hashes, runs ``apksigner verify --print-certs`` and requires v2,
v3, and both hashes. While either published value is unpublished, the
check states that no signed release has been verified. It never reports
an unsigned APK or a test-signed APK as the verified sideload release.
"""

from __future__ import annotations

import argparse
import hashlib
import os
import re
import subprocess
import sys
import tempfile
from pathlib import Path

UNPUBLISHED = "unpublished"
UNVERIFIED = "No signed release has been verified."
NOT_THE_RELEASE = "This APK is not the verified sideload release."
HEX64 = re.compile(r"^[0-9a-f]{64}$")
CERT_LINE = re.compile(
    r"certificate SHA-256 digest:\s*([0-9a-fA-F:]+)",
    re.IGNORECASE,
)
V2_TRUE = re.compile(
    r"Verified using v2 scheme.*:\s*true",
    re.IGNORECASE,
)
V3_TRUE = re.compile(
    r"Verified using v3 scheme.*:\s*true",
    re.IGNORECASE,
)
RECORD_CERT = re.compile(
    r"^\|\s*Certificate SHA-256\s*\|\s*([^|]+?)\s*\|",
    re.MULTILINE,
)
RECORD_APK = re.compile(
    r"^\|\s*APK SHA-256\s*\|\s*([^|]+?)\s*\|",
    re.MULTILINE,
)


class CheckError(Exception):
    """The sideload release check cannot treat the APK as verified."""


def repo_root() -> Path:
    return Path(__file__).resolve().parents[2]


def normalize_hash(value: str) -> str:
    return value.strip().lower().replace(":", "")


def read_record(path: Path) -> tuple[str, str]:
    text = path.read_text(encoding="utf-8")
    cert = RECORD_CERT.search(text)
    apk = RECORD_APK.search(text)
    if cert is None or apk is None:
        raise CheckError(f"published record is missing a hash row: {path}")
    return normalize_hash(cert.group(1)), normalize_hash(apk.group(1))


def record_is_published(cert: str, apk: str) -> bool:
    return bool(HEX64.fullmatch(cert) and HEX64.fullmatch(apk))


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def find_release_apk(directory: Path) -> Path:
    if not directory.is_dir():
        raise CheckError(f"release APK directory is missing: {directory}")
    apks = sorted(
        path for path in directory.iterdir() if path.is_file() and path.suffix == ".apk"
    )
    if not apks:
        raise CheckError(f"no APK in {directory}")
    return apks[0]


def sdk_dir(root: Path) -> Path | None:
    for key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        value = os.environ.get(key)
        if value:
            return Path(value)
    local = root / "local.properties"
    if local.is_file():
        for line in local.read_text(encoding="utf-8").splitlines():
            if line.startswith("sdk.dir="):
                return Path(line.split("=", 1)[1].strip())
    return None


def find_apksigner(root: Path) -> Path:
    sdk = sdk_dir(root)
    if sdk is None:
        for candidate in (
            Path("/usr/local/lib/android/sdk"),
            Path.home() / "android-sdk",
        ):
            if (candidate / "build-tools").is_dir():
                sdk = candidate
                break
    if sdk is None:
        raise CheckError("Android SDK path is missing")
    tools = sdk / "build-tools"
    if not tools.is_dir():
        raise CheckError(f"build-tools missing under {sdk}")
    versions = sorted(path for path in tools.iterdir() if path.is_dir())
    if not versions:
        raise CheckError(f"no build-tools versions under {tools}")
    exe = versions[-1] / "apksigner"
    if not exe.is_file():
        raise CheckError(f"apksigner missing at {exe}")
    return exe


def run_apksigner(apksigner: Path, apk: Path) -> subprocess.CompletedProcess[str]:
    return subprocess.run(
        [str(apksigner), "verify", "--print-certs", "--verbose", str(apk)],
        check=False,
        capture_output=True,
        text=True,
    )


def parse_certs(output: str) -> str:
    match = CERT_LINE.search(output)
    if match is None:
        raise CheckError("apksigner did not print a certificate SHA-256")
    digest = normalize_hash(match.group(1))
    if not HEX64.fullmatch(digest):
        raise CheckError("printed certificate SHA-256 is not 64 hex characters")
    return digest


def require_v2_v3(output: str) -> None:
    if V2_TRUE.search(output) is None:
        raise CheckError("APK is not signed with v2")
    if V3_TRUE.search(output) is None:
        raise CheckError("APK is not signed with v3")


def unverified_message(apk: Path, reason: str) -> str:
    return (
        f"{UNVERIFIED}\n"
        f"{NOT_THE_RELEASE}\n"
        f"APK: {apk}\n"
        f"{reason}"
    )


def check_release(
    *,
    root: Path,
    record: Path,
    apk: Path,
    apksigner: Path | None = None,
) -> tuple[int, str]:
    cert_published, apk_published = read_record(record)
    if not record_is_published(cert_published, apk_published):
        reason = (
            "Published certificate SHA-256 and APK SHA-256 are unpublished. "
            "The unsigned CI release APK and any test-signed APK are not the sideload release."
        )
        return 0, unverified_message(apk, reason)

    signer = apksigner or find_apksigner(root)
    result = run_apksigner(signer, apk)
    output = (result.stdout or "") + (result.stderr or "")
    if result.returncode != 0:
        raise CheckError(
            "apksigner verify failed for the published sideload release\n" + output
        )
    require_v2_v3(output)
    printed = parse_certs(output)
    if printed != cert_published:
        raise CheckError("printed certificate SHA-256 does not match the published certificate")
    file_hash = sha256_file(apk)
    if file_hash != apk_published:
        raise CheckError("APK SHA-256 does not match the published APK hash")
    message = (
        "The release APK matches the published certificate SHA-256 and APK SHA-256, "
        "with v2 and v3 signatures.\n"
        f"APK: {apk}\n"
        f"Certificate SHA-256: {printed}\n"
        f"APK SHA-256: {file_hash}"
    )
    return 0, message


def write_record(path: Path, cert: str, apk_hash: str) -> None:
    path.write_text(
        "\n".join(
            [
                "# Sideload release record",
                "",
                "| Field | Value |",
                "| --- | --- |",
                "| Status | test |",
                f"| Certificate SHA-256 | {cert} |",
                f"| APK SHA-256 | {apk_hash} |",
                "",
            ]
        ),
        encoding="utf-8",
    )


def sign_apk(
    *,
    apksigner: Path,
    source: Path,
    dest: Path,
    keystore: Path,
    alias: str,
    password: str,
    v2: bool,
    v3: bool,
) -> None:
    command = [
        str(apksigner),
        "sign",
        "--ks",
        str(keystore),
        "--ks-key-alias",
        alias,
        "--ks-pass",
        f"pass:{password}",
        "--key-pass",
        f"pass:{password}",
        "--v1-signing-enabled",
        "false",
        "--v2-signing-enabled",
        "true" if v2 else "false",
        "--v3-signing-enabled",
        "true" if v3 else "false",
        "--out",
        str(dest),
        str(source),
    ]
    result = subprocess.run(command, check=False, capture_output=True, text=True)
    if result.returncode != 0:
        raise CheckError(
            "throwaway apksigner sign failed\n" + (result.stdout or "") + (result.stderr or "")
        )


def make_throwaway_keystore(directory: Path, password: str) -> tuple[Path, str]:
    keystore = directory / "throwaway.p12"
    alias = "throwaway"
    result = subprocess.run(
        [
            "keytool",
            "-genkeypair",
            "-keystore",
            str(keystore),
            "-alias",
            alias,
            "-keyalg",
            "RSA",
            "-keysize",
            "2048",
            "-validity",
            "1",
            "-storetype",
            "PKCS12",
            "-storepass",
            password,
            "-keypass",
            password,
            "-dname",
            "CN=Lagoon throwaway test key",
        ],
        check=False,
        capture_output=True,
        text=True,
    )
    if result.returncode != 0:
        raise CheckError(
            "throwaway keytool failed\n" + (result.stdout or "") + (result.stderr or "")
        )
    return keystore, alias


def expect_fail(action, fragment: str) -> None:
    try:
        action()
    except CheckError as exc:
        if fragment not in str(exc):
            raise AssertionError(f"expected {fragment!r} in {exc}") from exc
        return
    raise AssertionError(f"expected failure containing {fragment!r}")


def self_test(root: Path, apk: Path) -> None:
    apksigner = find_apksigner(root)
    password = hashlib.sha256(os.urandom(16)).hexdigest()
    with tempfile.TemporaryDirectory(prefix="lagoon-sideload-") as raw:
        work = Path(raw)
        keystore, alias = make_throwaway_keystore(work, password)
        signed = work / "throwaway-signed.apk"
        sign_apk(
            apksigner=apksigner,
            source=apk,
            dest=signed,
            keystore=keystore,
            alias=alias,
            password=password,
            v2=True,
            v3=True,
        )
        verified = run_apksigner(apksigner, signed)
        output = (verified.stdout or "") + (verified.stderr or "")
        if verified.returncode != 0:
            raise AssertionError("throwaway signed APK did not verify\n" + output)
        require_v2_v3(output)
        cert = parse_certs(output)
        apk_hash = sha256_file(signed)

        unpublished = work / "unpublished.md"
        write_record(unpublished, UNPUBLISHED, UNPUBLISHED)
        code, message = check_release(
            root=root, record=unpublished, apk=apk, apksigner=apksigner
        )
        if code != 0 or UNVERIFIED not in message:
            raise AssertionError("unpublished unsigned APK was not reported unverified")
        if "matches the published" in message:
            raise AssertionError("unsigned APK was reported as the verified sideload release")

        code, message = check_release(
            root=root, record=unpublished, apk=signed, apksigner=apksigner
        )
        if code != 0 or UNVERIFIED not in message:
            raise AssertionError("unpublished test-signed APK was not reported unverified")
        if "matches the published" in message:
            raise AssertionError("test-signed APK was reported as the verified sideload release")

        published = work / "published.md"
        write_record(published, cert, apk_hash)
        code, message = check_release(
            root=root, record=published, apk=signed, apksigner=apksigner
        )
        if code != 0 or "matches the published" not in message:
            raise AssertionError("matching throwaway hashes did not verify\n" + message)

        wrong_cert = work / "wrong-cert.md"
        write_record(wrong_cert, "0" * 64, apk_hash)
        expect_fail(
            lambda: check_release(
                root=root, record=wrong_cert, apk=signed, apksigner=apksigner
            ),
            "certificate SHA-256 does not match",
        )

        wrong_apk = work / "wrong-apk.md"
        write_record(wrong_apk, cert, "1" * 64)
        expect_fail(
            lambda: check_release(
                root=root, record=wrong_apk, apk=signed, apksigner=apksigner
            ),
            "APK SHA-256 does not match",
        )

        expect_fail(
            lambda: check_release(
                root=root, record=published, apk=apk, apksigner=apksigner
            ),
            "apksigner verify failed",
        )

        v2_only = work / "v2-only.apk"
        sign_apk(
            apksigner=apksigner,
            source=apk,
            dest=v2_only,
            keystore=keystore,
            alias=alias,
            password=password,
            v2=True,
            v3=False,
        )
        v2_record = work / "v2-only.md"
        v2_out = run_apksigner(apksigner, v2_only)
        v2_text = (v2_out.stdout or "") + (v2_out.stderr or "")
        write_record(v2_record, parse_certs(v2_text), sha256_file(v2_only))
        expect_fail(
            lambda: check_release(
                root=root, record=v2_record, apk=v2_only, apksigner=apksigner
            ),
            "not signed with v3",
        )


def parse_args(argv: list[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, default=repo_root())
    parser.add_argument(
        "--record",
        type=Path,
        default=None,
        help="Published record. Defaults to docs/product/sideload-release-record.md",
    )
    parser.add_argument("--apk", type=Path, default=None)
    parser.add_argument(
        "--release-dir",
        type=Path,
        default=None,
        help="Directory that holds the release APK",
    )
    parser.add_argument("--self-test", action="store_true")
    return parser.parse_args(argv)


def main(argv: list[str]) -> int:
    args = parse_args(argv)
    root = args.root.resolve()
    record = (
        args.record.resolve()
        if args.record is not None
        else root / "docs/product/sideload-release-record.md"
    )
    if args.apk is not None:
        apk = args.apk.resolve()
    else:
        release_dir = (
            args.release_dir.resolve()
            if args.release_dir is not None
            else root / "app/build/outputs/apk/release"
        )
        try:
            apk = find_release_apk(release_dir)
        except CheckError as exc:
            print(f"sideload release check failed: {exc}", file=sys.stderr)
            return 1
    try:
        if args.self_test:
            self_test(root, apk)
            print("sideload release self-test passed")
            return 0
        code, message = check_release(root=root, record=record, apk=apk)
    except CheckError as exc:
        print(f"sideload release check failed: {exc}", file=sys.stderr)
        return 1
    print(message)
    return code


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
