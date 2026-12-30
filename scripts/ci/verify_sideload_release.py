#!/usr/bin/env python3
"""US-81 sideload release check.

A fully unpublished record reports that no signed release has been verified.
A fully published record downloads the named GitHub Release asset from
mjbvilhena/lagoon over HTTPS and checks v2, v3, the certificate SHA-256,
and the APK SHA-256. A half-filled or malformed record fails. The unsigned
APK that CI builds is never the sideload release. The downloaded file is
not run or installed.
"""

from __future__ import annotations

import argparse
import hashlib
import os
import re
import subprocess
import sys
import tempfile
import urllib.error
import urllib.request
from pathlib import Path

UNPUBLISHED = "unpublished"
PUBLISHED = "published"
UNVERIFIED = "No signed release has been verified."
NOT_THE_RELEASE = "The unsigned APK that CI builds is not the sideload release."
REPOSITORY = "mjbvilhena/lagoon"
MAX_DOWNLOAD_BYTES = 256 * 1024 * 1024
HEX64 = re.compile(r"^[0-9a-f]{64}$")
TAG_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]{0,99}$")
ASSET_RE = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._-]{0,120}\.apk$")
CERT_LINE = re.compile(
    r"certificate SHA-256 digest:\s*([0-9a-fA-F:]+)",
    re.IGNORECASE,
)
SIGNER_LINE = re.compile(r"^Signer #\d+\b", re.IGNORECASE | re.MULTILINE)
V2_TRUE = re.compile(
    r"Verified using v2 scheme.*:\s*true",
    re.IGNORECASE,
)
V3_TRUE = re.compile(
    r"Verified using v3 scheme.*:\s*true",
    re.IGNORECASE,
)
RECORD_FIELDS = (
    "Status",
    "Release tag",
    "Asset file name",
    "Certificate SHA-256",
    "APK SHA-256",
)


class CheckError(Exception):
    """The sideload release check cannot treat a file as verified."""


class HttpsOnlyRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        if not str(newurl).lower().startswith("https://"):
            raise CheckError("download redirected away from HTTPS")
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def repo_root() -> Path:
    return Path(__file__).resolve().parents[2]


def normalize_hash(value: str) -> str:
    return value.strip().lower().replace(":", "")


def record_row(text: str, field: str) -> str:
    pattern = re.compile(
        rf"^\|\s*{re.escape(field)}\s*\|\s*([^|]+?)\s*\|",
        re.MULTILINE,
    )
    match = pattern.search(text)
    if match is None:
        raise CheckError(f"published record is missing the {field} row")
    return match.group(1).strip()


def read_record(path: Path) -> dict[str, str]:
    text = path.read_text(encoding="utf-8")
    values = {field: record_row(text, field) for field in RECORD_FIELDS}
    values["Certificate SHA-256"] = normalize_hash(values["Certificate SHA-256"])
    values["APK SHA-256"] = normalize_hash(values["APK SHA-256"])
    return values


def classify_record(values: dict[str, str]) -> str:
    status = values["Status"]
    tag = values["Release tag"]
    asset = values["Asset file name"]
    cert = values["Certificate SHA-256"]
    apk_hash = values["APK SHA-256"]
    parts = (tag, asset, cert, apk_hash)
    if status == UNPUBLISHED and all(part == UNPUBLISHED for part in parts):
        return UNPUBLISHED
    if status != PUBLISHED:
        raise CheckError("sideload release record is half-filled or malformed")
    if any(part == UNPUBLISHED for part in parts):
        raise CheckError("sideload release record is half-filled or malformed")
    if TAG_RE.fullmatch(tag) is None or ".." in tag:
        raise CheckError("release tag is malformed")
    if ASSET_RE.fullmatch(asset) is None or ".." in asset:
        raise CheckError("asset file name is malformed")
    if HEX64.fullmatch(cert) is None or HEX64.fullmatch(apk_hash) is None:
        raise CheckError("published hash is malformed")
    return PUBLISHED


def release_url(tag: str, asset: str) -> str:
    if TAG_RE.fullmatch(tag) is None or ASSET_RE.fullmatch(asset) is None:
        raise CheckError("release tag or asset file name is malformed")
    return f"https://github.com/{REPOSITORY}/releases/download/{tag}/{asset}"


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
    digests = CERT_LINE.findall(output)
    signers = SIGNER_LINE.findall(output)
    if len(digests) > 1 or len(signers) > 1:
        raise CheckError("apksigner printed more than one signer certificate")
    if len(digests) != 1:
        raise CheckError("apksigner did not print a certificate SHA-256")
    digest = normalize_hash(digests[0])
    if HEX64.fullmatch(digest) is None:
        raise CheckError("printed certificate SHA-256 is not 64 hex characters")
    return digest


def require_v2_v3(output: str) -> None:
    if V2_TRUE.search(output) is None:
        raise CheckError("APK is not signed with v2")
    if V3_TRUE.search(output) is None:
        raise CheckError("APK is not signed with v3")


def copy_capped(source, dest: Path, max_bytes: int) -> None:
    written = 0
    with dest.open("wb") as handle:
        while True:
            chunk = source.read(1024 * 1024)
            if not chunk:
                break
            written += len(chunk)
            if written > max_bytes:
                raise CheckError(
                    f"download exceeds the {max_bytes} byte size cap"
                )
            handle.write(chunk)
    if written == 0:
        raise CheckError("download was empty")


def download_release_asset(tag: str, asset: str, dest: Path) -> None:
    url = release_url(tag, asset)
    request = urllib.request.Request(url, method="GET")
    opener = urllib.request.build_opener(HttpsOnlyRedirect)
    try:
        with opener.open(request, timeout=60) as response:
            final = response.geturl()
            if not str(final).lower().startswith("https://"):
                raise CheckError("download left HTTPS")
            length = response.headers.get("Content-Length")
            if length is not None:
                try:
                    declared = int(length)
                except ValueError as exc:
                    raise CheckError("download Content-Length is malformed") from exc
                if declared > MAX_DOWNLOAD_BYTES:
                    raise CheckError(
                        f"download exceeds the {MAX_DOWNLOAD_BYTES} byte size cap"
                    )
            copy_capped(response, dest, MAX_DOWNLOAD_BYTES)
    except CheckError:
        raise
    except urllib.error.HTTPError as exc:
        raise CheckError(
            f"missing release or asset for {tag} {asset}: HTTP {exc.code}"
        ) from exc
    except urllib.error.URLError as exc:
        raise CheckError(f"download failed for {tag} {asset}: {exc.reason}") from exc
    except OSError as exc:
        raise CheckError(f"download failed for {tag} {asset}: {exc}") from exc


def copy_stand_in(source: Path, dest: Path, max_bytes: int = MAX_DOWNLOAD_BYTES) -> None:
    if not source.is_file():
        raise CheckError(f"missing release or asset: {source.name}")
    size = source.stat().st_size
    if size > max_bytes:
        raise CheckError(f"download exceeds the {max_bytes} byte size cap")
    with source.open("rb") as handle:
        copy_capped(handle, dest, max_bytes)


def verify_apk_file(
    *,
    root: Path,
    apk: Path,
    cert_published: str,
    apk_published: str,
    apksigner: Path | None = None,
) -> str:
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
    return (
        "The GitHub Release APK matches the published certificate SHA-256 and "
        "APK SHA-256, with v2 and v3 signatures.\n"
        f"Release asset: {apk.name}\n"
        f"Certificate SHA-256: {printed}\n"
        f"APK SHA-256: {file_hash}"
    )


def unverified_message() -> str:
    return (
        f"{UNVERIFIED}\n"
        f"{NOT_THE_RELEASE}\n"
        "Published certificate SHA-256 and APK SHA-256 are unpublished."
    )


def check_release(
    *,
    root: Path,
    record: Path,
    apksigner: Path | None = None,
    stand_in: Path | None = None,
) -> tuple[int, str]:
    values = read_record(record)
    state = classify_record(values)
    if state == UNPUBLISHED:
        return 0, unverified_message()

    tag = values["Release tag"]
    asset = values["Asset file name"]
    with tempfile.TemporaryDirectory(prefix="lagoon-sideload-dl-") as raw:
        downloaded = Path(raw) / asset
        if stand_in is not None:
            copy_stand_in(stand_in, downloaded)
        else:
            download_release_asset(tag, asset, downloaded)
        message = verify_apk_file(
            root=root,
            apk=downloaded,
            cert_published=values["Certificate SHA-256"],
            apk_published=values["APK SHA-256"],
            apksigner=apksigner,
        )
    return 0, message


def write_record(
    path: Path,
    *,
    status: str,
    tag: str,
    asset: str,
    cert: str,
    apk_hash: str,
) -> None:
    path.write_text(
        "\n".join(
            [
                "# Sideload release record",
                "",
                "| Field | Value |",
                "| --- | --- |",
                f"| Status | {status} |",
                f"| Release tag | {tag} |",
                f"| Asset file name | {asset} |",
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
        write_record(
            unpublished,
            status=UNPUBLISHED,
            tag=UNPUBLISHED,
            asset=UNPUBLISHED,
            cert=UNPUBLISHED,
            apk_hash=UNPUBLISHED,
        )
        code, message = check_release(root=root, record=unpublished, apksigner=apksigner)
        if code != 0 or UNVERIFIED not in message:
            raise AssertionError("unpublished record was not reported unverified")
        if "matches the published" in message:
            raise AssertionError("unsigned APK was reported as the verified sideload release")
        if NOT_THE_RELEASE not in message:
            raise AssertionError("unpublished check did not say the CI APK is not the release")

        half = work / "half.md"
        write_record(
            half,
            status=PUBLISHED,
            tag="v0-test",
            asset="lagoon-release.apk",
            cert=cert,
            apk_hash=UNPUBLISHED,
        )
        expect_fail(
            lambda: check_release(root=root, record=half, apksigner=apksigner),
            "half-filled or malformed",
        )

        published = work / "published.md"
        write_record(
            published,
            status=PUBLISHED,
            tag="v0-test",
            asset="lagoon-release.apk",
            cert=cert,
            apk_hash=apk_hash,
        )
        code, message = check_release(
            root=root,
            record=published,
            apksigner=apksigner,
            stand_in=signed,
        )
        if code != 0 or "matches the published" not in message:
            raise AssertionError("matching throwaway hashes did not verify\n" + message)
        if "CI builds" in message and "not the sideload release" not in message:
            raise AssertionError("published check treated the CI APK as the release")

        expect_fail(
            lambda: check_release(
                root=root,
                record=published,
                apksigner=apksigner,
                stand_in=work / "missing.apk",
            ),
            "missing release or asset",
        )

        oversized = work / "oversized.apk"
        oversized.write_bytes(b"x" * 64)
        expect_fail(
            lambda: copy_stand_in(oversized, work / "capped.apk", max_bytes=16),
            "size cap",
        )

        wrong_cert = work / "wrong-cert.md"
        write_record(
            wrong_cert,
            status=PUBLISHED,
            tag="v0-test",
            asset="lagoon-release.apk",
            cert="0" * 64,
            apk_hash=apk_hash,
        )
        expect_fail(
            lambda: check_release(
                root=root,
                record=wrong_cert,
                apksigner=apksigner,
                stand_in=signed,
            ),
            "certificate SHA-256 does not match",
        )

        wrong_apk = work / "wrong-apk.md"
        write_record(
            wrong_apk,
            status=PUBLISHED,
            tag="v0-test",
            asset="lagoon-release.apk",
            cert=cert,
            apk_hash="1" * 64,
        )
        expect_fail(
            lambda: check_release(
                root=root,
                record=wrong_apk,
                apksigner=apksigner,
                stand_in=signed,
            ),
            "APK SHA-256 does not match",
        )

        expect_fail(
            lambda: check_release(
                root=root,
                record=published,
                apksigner=apksigner,
                stand_in=apk,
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
        v2_out = run_apksigner(apksigner, v2_only)
        v2_text = (v2_out.stdout or "") + (v2_out.stderr or "")
        v2_record = work / "v2-only.md"
        write_record(
            v2_record,
            status=PUBLISHED,
            tag="v0-test",
            asset="lagoon-release.apk",
            cert=parse_certs(v2_text),
            apk_hash=sha256_file(v2_only),
        )
        expect_fail(
            lambda: check_release(
                root=root,
                record=v2_record,
                apksigner=apksigner,
                stand_in=v2_only,
            ),
            "not signed with v3",
        )

        expect_fail(
            lambda: parse_certs(
                "Signer #1 certificate SHA-256 digest: "
                + ("ab" * 32)
                + "\nSigner #2 certificate SHA-256 digest: "
                + ("cd" * 32)
            ),
            "more than one signer certificate",
        )

        expect_fail(
            lambda: release_url("../evil", "lagoon-release.apk"),
            "malformed",
        )
        expect_fail(
            lambda: release_url("v0-test", "../lagoon-release.apk"),
            "malformed",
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
        help="Directory that holds the CI release APK used only as self-test input",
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
    try:
        if args.self_test:
            if args.apk is not None:
                apk = args.apk.resolve()
            else:
                release_dir = (
                    args.release_dir.resolve()
                    if args.release_dir is not None
                    else root / "app/build/outputs/apk/release"
                )
                apk = find_release_apk(release_dir)
            self_test(root, apk)
            print("sideload release self-test passed")
            return 0
        code, message = check_release(root=root, record=record)
    except CheckError as exc:
        print(f"sideload release check failed: {exc}", file=sys.stderr)
        return 1
    print(message)
    return code


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
