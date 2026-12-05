# US-95 Record the Galaxy S23 Argon2id time

> **Approval status: Approved.**
> Approved on 2026-12-05 by Scout, Mikey's Dev Bot, Mikey's Assistant, Mikey's Household Assistant and Mikey's Leisure Assistant under Miguel's delegation of 2026-10-17.

Recording the median is enough for US-35 Done, whatever the result, even if it is 1 second or more. Approved by mjbvilhena on 2026-12-05. He typed "Approved: use my Galaxy S23 instead of the Nokia 3 for the ADR-0001 and US-95 unlock-time measurement. Recording the median is enough for US-35 Done, even if it's 1 second or more." at 15:55 GMT.

**Epic:** E8.

**MoSCoW:** Must. Split from the unmet unlock-time record on US-35. Decision 7 of the accepted vault key plan. This file is not approval of that decision again.

## Title

Record the Galaxy S23 Argon2id time.

## User story

**As a** person named Miguel
**I want** the native Argon2id call at the accepted floor timed on his Samsung Galaxy S23
**So that** US-35 is not called Done without that record, and the floor is not lowered to suit the phone

## Background

- Amendment approved by mjbvilhena on 2026-12-05. Accepted ADR-0001 says unlock time at the floor is measured on his Samsung Galaxy S23, and the measurement is recorded with the build. The S23 is a high-end phone, so the measurement shows unlock time on real hardware and is not a low-end bound. That record sets no pass or fail number of seconds. A slow result is not a reason to lower the floor without a new ADR.
- The named record is `docs/technical_design/benchmarks/galaxy-s23-argon2id.md`. Times in that note are tied to the build by both the commit SHA and the APK hash. The median there is NOT YET MEASURED. No time is in that note.
- Decision 7 of `docs/technical_design/us-35-vault-key-plan.md` states `passed` only when the median is strictly under 1 second. Approved by mjbvilhena on 2026-11-28. He typed "Approve 4, 5 and 7" at 10:13 GMT. The result is recorded either way. The floor is never lowered. Recording the median is enough for US-35 Done, whatever the result, even if it is 1 second or more. Approved by mjbvilhena on 2026-12-05. The Test method section of that plan is the method: load the native library first, then time only the hash call.
- The library is `com.lambdapioneer.argon2kt:argon2kt:1.6.0`. Every timed call passes memory 65536 KiB, iterations 3, parallelism 1, a fixed 16-byte salt, a 32-byte output, and version 0x13. Those are the ADR-0001 parameters. Library defaults do not apply. This story does not change them.
- Slice 1 wires that library and adds `Argon2FloorBenchmark`. That benchmark is not a Samsung Galaxy S23 run. An emulator is not that phone.
- Domain constraints: `docs/domain/vault/DOMAIN.md` is approved. Approved by mjbvilhena on 2026-10-20. Its MUST rules apply, including deriving the vault key with a slow memory-hard KDF and a salt, and never storing the passphrase or the vault key. Do not invent further rules. The data-layer note already requires those explicit parameters. This story does not add a layer rule.
- Out of scope: lowering memory, iterations, or parallelism. SQLCipher and Tink. Calling US-35 Done.

## Acceptance criteria

- **Scenario: the Galaxy S23 time is recorded** — Must
  - Given his Samsung Galaxy S23 and that phone's Android build fingerprint
  - And the S23 is a high-end phone, so the measurement shows unlock time on real hardware and is not a low-end bound
  - And the times come from that phone, not an emulator
  - And `com.lambdapioneer.argon2kt:argon2kt:1.6.0` is loaded before the clock starts
  - And the call passes explicit parameters, so a library default cannot apply: memory 65536 KiB, iterations 3, parallelism 1, a fixed 16-byte salt, a 32-byte output, and version 0x13
  - And the passphrase is the 12-code-point fixture `FIXTURE_PASSPHRASE`, not a real person's passphrase
  - And the call runs at least three times
  - When only the native Argon2id hash call is timed, excluding library load time (the Test method section of `docs/technical_design/us-35-vault-key-plan.md`)
  - Then each time and the median are written in `docs/technical_design/benchmarks/galaxy-s23-argon2id.md`, tied to the build by both the commit SHA and the APK hash
  - And that note names the Samsung Galaxy S23 and the Android build fingerprint
  - And that note states that the S23 is a high-end phone, so the measurement shows unlock time on real hardware and is not a low-end bound
  - And that note states that the times come from that phone, not an emulator
  - And that note states `passed` when the median is strictly under 1000 ms, and `not passed` otherwise
  - And a median of 1000 ms or more is still recorded
  - And US-95 itself still passes
  - And the floor is not lowered
- **Scenario: no phone yet** — Must
  - Given no Samsung Galaxy S23 run is in the tree
  - When `docs/technical_design/benchmarks/galaxy-s23-argon2id.md` is read
  - Then it says the median is NOT YET MEASURED
  - And it states no time

## Analytics and observability (optional)

Not applicable. No analytics.

## Design and a11y notes

No screen. The fixture passphrase is not shown as guidance.

## Dependencies and risks

- The instrumented benchmark is `data/src/androidTest/kotlin/com/mjbvilhena/lagoon/data/crypto/Argon2FloorBenchmark.kt`. CI does not run it. An emulator time from that class is not this record.
- US-35 is not Done without this record. Recording the median is enough for US-35 Done, whatever the result, even if it is 1 second or more. Approved by mjbvilhena on 2026-12-05.

## Implementation notes

Do not claim a median. No hardware run exists. The record says the median is NOT YET MEASURED. Do not invent a time, a commit SHA, an APK hash, or an Android build fingerprint.
