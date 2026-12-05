# Nokia 3 Argon2id time

This note is the US-95 record. US-95 stays Draft. Not approved. This note is not an approval marker. It does not amend ADR-0001. It does not change an Argon2id parameter.

## Result

Median: NOT YET MEASURED.

No time is recorded. No sample count is recorded. This note does not state `passed` or `not passed` as a result, because no median exists.

## Build

A measured median in this note is tied to the build that produced it.

| Field | Value |
| --- | --- |
| Commit SHA | not yet recorded |
| APK hash | not yet recorded |

Neither value is invented here. `Argon2FloorBenchmark` is not this record.

## Device

The times in this note come from a Nokia 3 (2017), 2 GB RAM, on the official Android 8.0 update, API 26. They do not come from an emulator. They do not come from a Moto E4.

| Field | Value |
| --- | --- |
| Phone | Nokia 3 (2017) |
| RAM | 2 GB |
| Android | official Android 8.0 update |
| API | 26 |
| Android build fingerprint | not yet recorded |

No fingerprint is invented here. No time is written until that fingerprint is the fingerprint of the phone the times came from.

## Method

Time only the native hash call. Library load time is excluded. That method is line 246 of `docs/technical_design/us-35-vault-key-plan.md`.

The library is `com.lambdapioneer.argon2kt:argon2kt:1.6.0`. The call passes its parameters explicitly, so a library default cannot apply. The parameters are the ADR-0001 floor, unchanged:

- Argon2id, version 0x13
- memory 65536 KiB
- iterations 3
- parallelism 1
- a fixed 16-byte salt
- a 32-byte output
- the 12-code-point fixture `FIXTURE_PASSPHRASE`, not a real person's passphrase

Load the native library first. Start the clock after that load, on the hash call only, and stop it when that call returns. Run the call at least three times. Record each time and the median in this note, with the commit SHA and/or the APK hash of that build.

The instrumented runner is `data/src/androidTest/kotlin/com/mjbvilhena/lagoon/data/crypto/Argon2FloorBenchmark.kt`. CI does not run it. A time from an emulator, or from a Moto E4, is not written here.

## Pass mark

Decision 7, approved by mjbvilhena on 2026-11-28, is the pass mark. When a median is recorded, this note states `passed` if that median is strictly under 1000 ms, and `not passed` otherwise. A median of 1000 ms or more is still recorded. The floor is not lowered. US-95 itself still passes when the recorded word is `not passed`.

US-35 is not Done without this record. What a `not passed` median means for US-35 Done is an open question for mjbvilhena. This note does not settle it.
