# Sideload release record

This file is the published record named by US-81. It holds hashes only. It does not hold a key, a keystore, or a password.

No release key exists in this repository. No certificate SHA-256 and no release APK SHA-256 have been published. The values below are the unpublished markers. They are not hashes.

| Field | Value |
| --- | --- |
| Status | unpublished |
| Certificate SHA-256 | unpublished |
| APK SHA-256 | unpublished |

`scripts/ci/verify_sideload_release.py` reads this table. While either hash is `unpublished`, that check states that no signed release has been verified. It does not treat the unsigned release APK, or an APK signed with a test key, as the verified sideload release.

When a real release has been signed, replace both `unpublished` markers with the lowercase hex SHA-256 values from that signing. Do not invent those values. An example of the shape, which is not a real hash, is 64 hex characters.

The approved story remains `docs/product/stories/US-81-sideload-policy.md`. The policy is `docs/product/sideload-signing-policy.md`.
