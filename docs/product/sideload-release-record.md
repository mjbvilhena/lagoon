# Sideload release record

This file is the published record named by US-81. It holds a release tag, an asset file name, and hashes. It does not hold a key, a keystore, or a password.

No release key exists in this repository. No GitHub Release asset, certificate SHA-256, or release APK SHA-256 has been published. The values below are the unpublished markers. They are not hashes, and they are not a release.

| Field | Value |
| --- | --- |
| Status | unpublished |
| Release tag | unpublished |
| Asset file name | unpublished |
| Certificate SHA-256 | unpublished |
| APK SHA-256 | unpublished |

`scripts/ci/verify_sideload_release.py` reads this table. A fully unpublished record states that no signed release has been verified. A half-filled or malformed record fails. The unsigned APK that CI builds is not the sideload release.

When a real release has been signed, set Status to `published`, name the GitHub Release tag and the asset file name, and replace both hash markers with the lowercase hex SHA-256 values from that signing. Do not invent those values. An example of a hash shape, which is not a real hash, is 64 hex characters. CI then downloads `https://github.com/mjbvilhena/lagoon/releases/download/<tag>/<asset>` over HTTPS, with a 256 MiB size cap, and checks that file. The download is not run or installed.

The approved story remains `docs/product/stories/US-81-sideload-policy.md`. The policy is `docs/product/sideload-signing-policy.md`.
