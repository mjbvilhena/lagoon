# Epic E8: Encryption and sensitive items

> **Approval status: Approved.**
> Approved by mjbvilhena on 2026-10-17.
> Amendment approved by mjbvilhena on 2026-10-17.
> Epic amendments approved by mjbvilhena on 2026-10-17.
> Amendment approved by mjbvilhena on 2026-10-18.
> Amendment approved by mjbvilhena on 2026-10-20.

## Background & Value Proposition

App-private storage is not enough. The database and the attachment files are encrypted at rest, with keys in Android Keystore. Drive receives only ciphertext that this app encrypted. An item he marks sensitive does not open until a biometric succeeds.

No success metric was given.

## Target Audience

Miguel, including on a second device that should see the same vault and not a plaintext copy in Drive.

## Scope & Phasing

- **In Scope (MVP):**
  - Encrypted database and encrypted attachment files on the device.
  - Keys held in Android Keystore.
  - Client-side end-to-end encryption of everything synced to Drive. Drive stores ciphertext only.
  - Fingerprint or biometric lock on items marked sensitive, tied to this encryption work.
  - Amendment approved by mjbvilhena on 2026-10-20. A forgotten-passphrase reset, after the US-37 unlock on a phone that still holds the key, re-keys the phone vault and leaves the Drive copy on the old passphrase for 24 hours. During those 24 hours every other phone that holds the key shows a notice and can cancel the reset. A normal passphrase change, where he enters the current passphrase, re-encrypts the phone and the Drive copy without that wait. The phone vault and the Drive copy each stay readable under exactly one passphrase.
  - Amendment approved by mjbvilhena on 2026-10-20. A character is one Unicode code point after NFC. A passphrase shorter than 12 or longer than 128 is refused, and a passphrase on the bundled common-password list is refused. There is no strength meter. Setup still gives strong-passphrase guidance. A phone that cannot meet the Argon2id memory floor refuses to set up a vault and does not lower the parameters.
  - Amendment approved by mjbvilhena on 2026-10-20. There is no passphrase recall check. Settings has no "Check my passphrase" control, and there is no periodic reminder to re-enter the passphrase. A forgotten passphrase, together with losing every phone that holds the key, means the content is lost. There is no in-app aid to remember it. Amendment approved by mjbvilhena on 2026-10-22.
  - Amendment approved by mjbvilhena on 2026-10-20. A phone whose key is not hardware-backed can still set up a vault. Before setup it shows: "This phone cannot keep the vault key in secure hardware. Someone with this phone could extract the key." He has to accept that warning, or no vault is created. The same warning stays in Settings on that phone for as long as the key is not hardware-backed. Settings does not ask him to accept it again. It is not shown as a gate on later opens. A phone whose key is hardware-backed does not show it.
  - App lock is optional. The device PIN is the fallback when there are no biometrics.
  - Before unlock, a list, a search result, a screenshot, and a cache do not show a sensitive item's title, body, note, OCR text, or thumbnail (A-E8-1, US-75). A sensitive notification's public version and private version show only "Lagoon reminder", with no title and no code, even when the phone is unlocked or set to show all content. Tapping it opens Lagoon. The item's details appear after the US-37 unlock. Export of a sensitive item waits for the US-37 unlock. The rest of the handling is the criteria on US-75. Sensitive items are excluded from the topic call (E11). There is no per-item topics opt-out switch in v1. Sensitive items are always excluded, the Settings switch covers everything else, and "Get topics" lets him send one ordinary item saved while the switch was off.
- **Future Scope (v2+):** Nothing named.
- **Out of Scope / Non-Goals:** Choosing algorithms, modes, or key lengths here. A cloud key service. App lock is optional. Encrypting the zip with a scheme this draft invents. The zip must not become a plaintext hole if the rest of the vault is encrypted; how the zip is protected follows the same at-rest outcome and is not a second design. Treating Drive sync as the only way content can leave the phone. Topic extraction (E11) sends readable content to a cloud AI. Drive still receives only ciphertext. This epic does not design that call.

## Core Workflows

1. **The phone holds ciphertext keys apart from the files**
   - He saves items as usual.
   - The database and attachments are encrypted. He can still open ordinary items in the app.
2. **Drive cannot read the vault**
   - Sync runs (E4).
   - What arrives in `appDataFolder` is ciphertext.
3. **A sensitive item**
   - He marks an item sensitive.
   - Opening it asks for a biometric. Cancelling or failing leaves the contents hidden.

## Risks & Dependencies

- Depends on E4 for the sync path. Sync of readable data on a second device depends on how keys move.
- Threat model (`sdlc-threat-modeler`) is required before implementation. Not started.
- Key transport is US-74. Criteria follow from the ADR at the design gate. App lock is optional, with a device-PIN fallback. The vault key does not require user authentication.
- Amendment approved by mjbvilhena on 2026-10-18. The vault key is derived from a passphrase he chooses, with a slow memory-hard key derivation and a salt, so entering the passphrase on any device re-creates the same key. No copy of the key, wrapped or otherwise, is stored anywhere off the phone. On the phone the derived key is held in the Android Keystore, or wrapped by a hardware-backed Keystore key, without user authentication, so normal use, sync, and reminders need no passphrase. Changing the passphrase means re-encrypting the vault (US-86). Forgetting the passphrase and losing the device still means the content is lost. Setup gives strong-passphrase guidance. The exact method, parameters, and where the non-secret salt lives are settled in the US-74 ADR at the design gate.
- If he forgets the passphrase while a phone still holds the vault key, that phone can set a new passphrase after the US-37 biometric or device-PIN unlock, without the old passphrase. This re-encrypts as in US-86. Amendment approved by mjbvilhena on 2026-10-18.
- Amendment approved by mjbvilhena on 2026-10-20. On that forgotten-passphrase reset, the Drive copy keeps the old passphrase for 24 hours before it is re-keyed to the new one. During those 24 hours every other phone that holds the key shows a notice and can cancel the reset. A normal passphrase change, where he enters the current passphrase, re-encrypts the phone and the Drive copy without that wait. The phone vault and the Drive copy each stay readable under exactly one passphrase.
- Amendment approved by mjbvilhena on 2026-10-20. A character is one Unicode code point after NFC. A passphrase shorter than 12 or longer than 128 is refused, and a passphrase on the bundled common-password list is refused. There is no strength meter. Setup still gives strong-passphrase guidance. A phone that cannot meet the Argon2id memory floor refuses to set up a vault and does not lower the parameters.
- Amendment approved by mjbvilhena on 2026-10-20. There is no passphrase recall check. Settings has no "Check my passphrase" control, and there is no periodic reminder to re-enter the passphrase. A forgotten passphrase, together with losing every phone that holds the key, means the content is lost. There is no in-app aid to remember it. Amendment approved by mjbvilhena on 2026-10-22.
- Amendment approved by mjbvilhena on 2026-10-20. A phone whose key is not hardware-backed can still set up a vault. Before setup it shows: "This phone cannot keep the vault key in secure hardware. Someone with this phone could extract the key." He has to accept that warning, or no vault is created. The same warning stays in Settings on that phone for as long as the key is not hardware-backed. Settings does not ask him to accept it again. It is not shown as a gate on later opens. A phone whose key is hardware-backed does not show it.

## Open Questions

- [ ] How keys reach a new or second device. US-74. Criteria follow from the ADR at the design gate. Amendment approved by mjbvilhena on 2026-10-18. A second device re-creates the same key from the passphrase. No copy of the key is stored anywhere off the phone.
- App lock is optional. The device PIN is the fallback when there are no biometrics.

## Stories

- US-35 Encrypt the vault at rest. Approved on 2026-10-18 by Scout, Mikey's Dev Bot, Mikey's Assistant, Mikey's Household Assistant and Mikey's Leisure Assistant on behalf of mjbvilhena. Security criteria approved by mjbvilhena on 2026-10-18.
- US-36 Sync only ciphertext
- US-37 Lock sensitive items with a biometric
- US-74 Decide how the vault key reaches another device. Placeholder. Not ready for review. Criteria follow from the ADR at the design gate. Amendment approved by mjbvilhena on 2026-10-18. A second device re-creates the key from the passphrase.
- US-75 Limit what a sensitive item reveals. Approved on 2026-10-18 by Scout, Mikey's Dev Bot, Mikey's Assistant, Mikey's Household Assistant and Mikey's Leisure Assistant on behalf of mjbvilhena.
- US-86 Change the passphrase. Should. Approved on 2026-10-18 by Scout, Mikey's Dev Bot, Mikey's Assistant, Mikey's Household Assistant and Mikey's Leisure Assistant on behalf of mjbvilhena. Security criteria approved by mjbvilhena on 2026-10-18. Amendment approved by mjbvilhena on 2026-10-18.
- US-95 Record the Galaxy S23 Argon2id time. Approved. Approved on 2026-12-05 by Scout, Mikey's Dev Bot, Mikey's Assistant, Mikey's Household Assistant and Mikey's Leisure Assistant under Miguel's delegation of 2026-10-17. This is an artefact approval. Implementation is not Done. The record is `docs/technical_design/benchmarks/galaxy-s23-argon2id.md`. The Samsung Galaxy S23 is a high-end phone, so the measurement shows unlock time on real hardware and is not a low-end bound. The median is NOT YET MEASURED. No time is in that note. Recording the median is enough for US-35 Done, whatever the result, even if it is 1 second or more. Approved by mjbvilhena on 2026-12-05.
