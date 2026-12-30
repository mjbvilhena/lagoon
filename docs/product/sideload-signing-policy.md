# Sideload signing policy

This is the written sideload policy for US-81. The approved criteria stay in `docs/product/stories/US-81-sideload-policy.md`. That story is not a design spec. This page does not change those criteria, and it does not mark US-81 Done.

Application id for a release build: `com.mjbvilhena.lagoon`.

A later install keeps the vault only when it uses that same application id, the same release key, and a higher `versionCode`.

No release keystore is in this repository. No GitHub Release asset, certificate SHA-256, or release APK SHA-256 is published. The record is `docs/product/sideload-release-record.md`. The tag, the asset file name, and both hashes there are `unpublished`.

The Gradle release build has no signing config. `assembleRelease` produces an unsigned APK. That file is not the sideload release. US-91 still states that in `releaseManifestMatchesTheAllowlist`. Signing was not added in this policy.

## The release key

The release signing key stays offline. It is not committed, not uploaded, and not stored as a GitHub secret.

Two encrypted backups of that key exist outside the repository. The backups are not the repository, and they are not a CI secret.

The published record is the GitHub Release tag, the asset file name, the SHA-256 of the certificate, and the SHA-256 of the release APK. Until those values are published from a real signing, no signed release has been verified.

This scenario is unmet. The key has not been created, the two backups do not exist, and the hashes are unpublished.

## The APK signatures

CI runs `scripts/ci/verify_sideload_release.py` inside the existing `Build and test` job. No required check was added, renamed, or removed. The workflow keeps `contents: read`. No new secret is used.

A fully unpublished record states that no signed release has been verified. A half-filled or malformed record fails. The unsigned APK that CI builds is never the sideload release.

When the record is published, the check downloads the named asset from a GitHub Release of `mjbvilhena/lagoon`. The URL is built from that fixed repository, the release tag, and the asset file name. Both names are validated. The download uses HTTPS and stops at 256 MiB. The file is not run or installed. A missing release or asset, a failed download, or any mismatch fails closed.

That downloaded file must meet all of the following:

- `apksigner verify` reports v2 and v3 signatures.
- `apksigner verify --print-certs` prints one signer certificate.
- The certificate SHA-256 matches the published certificate SHA-256.
- The SHA-256 of the APK file matches the published APK SHA-256.

No v3 rotation proof exists today, because no release key and no rotation exist. If no rotation has happened, the published certificate is the certificate `apksigner verify --print-certs` prints. If the key is ever rotated, the v3 rotation proof is kept with the offline key.

This scenario is unmet. The published record is unpublished. No signed release has been verified.

## An upgrade keeps the vault

An installed release build with a vault is replaced only by a newer APK with the same application id, the same signing key, and a higher `versionCode`. After that upgrade the vault is still there.

A signing-key mismatch makes Android refuse the update. The refusal does not remove the key.

Only uninstall or clear storage removes that phone's key copy.

The Drive copy stays readable with the passphrase, or from another phone that still holds the key.

Each zip opens with the passphrase it was made under.

Uninstall is not a way to fix or upgrade.

This scenario is unmet. There is no signed release install to upgrade. US-35 is not Done. Draft US-18 and Draft US-21 are not implemented, so the Drive copy and the zip are not in this build.

## Uninstall and the passphrase

The vault key is derived from the passphrase.

When Lagoon is uninstalled, or storage is cleared, that phone's key copy is removed.

The Drive copy stays readable with the passphrase, or from another phone that still holds the key.

Each zip opens with the passphrase it was made under.

This scenario is unmet as a demonstrated install. The same Draft US-18 and Draft US-21 gaps apply to the Drive copy and the zip. Uninstall is not an upgrade path.

## Debug builds

A debug build can be installed beside a release build. Its application id ends in `.debug`. The debug id is `com.mjbvilhena.lagoon.debug`.

`debugApplicationIdEndsWithDebug` checks that id. This scenario is met.

## Developer verification

The approved story names these two pages:

- [Register for limited distribution](https://developer.android.com/developer-verification/guides/limited-distribution), which the story records as last updated 2026-09-30 UTC
- [Android developer verification](https://developer.android.com/developer-verification/guides), which the story records as last updated 2026-08-18 UTC

The story's Then clauses are: the account is free, it does not ask for a government ID, and it shares with up to 20 devices. Enforcement named on the overview starts on 2026-09-30 in Brazil, Indonesia, Singapore, and Thailand, and then those protections expand globally to all certified Android devices in 2027, which covers a device in Ireland. The ADB workflow stays the same. Before 2027 the package `com.mjbvilhena.lagoon` is registered with the release key under a limited-distribution account. ADB stays the fallback. The story also says two-step verification and a payments profile are optional on that account, and that they are not required by the scenarios above.

Those approved sentences were not edited.

The pages were read again on 2026-12-30. They differ from the story:

- The limited-distribution page says last updated 2026-12-01 UTC. It still says the account is free and that a government ID is not required. It says a limited distribution account can share apps with up to 50 devices, not 20. It says 2-Step verification must be turned on, and that a Google payments profile must be linked. The story says those two items are optional.
- The overview says last updated 2026-11-30 UTC. It still says protections go live on September 30, 2026 in Brazil, Indonesia, Singapore, and Thailand, and that they expand globally for all apps on certified Android devices in 2027. It still says the ADB workflow and experience stays the same. It also says limited distribution shares to up to 50 devices, and that identity verification is not required for limited distribution.

The package is not registered. No release key exists to register. ADB remains the fallback named by the story.

This scenario is unmet. The live pages differ from the approved story, the package is not registered, and reconciling the story with the current pages needs a decision. The story file was not changed.

## No self-updater

The app does not download or install its own update. There is no update control.

The merged release manifest does not request `REQUEST_INSTALL_PACKAGES`. The app sources do not start an install intent, `PackageInstaller`, or `ACTION_INSTALL_PACKAGE`.

`ReleaseManifestAllowlistTest` already fails an extra permission, because the allowlist is an exact set. `theAppHasNoSelfUpdater` checks the install permission and the install intents.

This scenario is met.

## Steps Miguel follows himself

These steps create no key in this change. Placeholders are in angle brackets. They are not passwords and not key material.

### Create the key

On a machine that is not this repository, and not a CI runner:

```bash
keytool -genkeypair \
  -keystore <offline-keystore-path> \
  -alias <release-alias> \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000 \
  -storetype PKCS12
```

`keytool` asks for the store password and the key password. Type those yourself. Do not put them in the repository, in a commit, or in a GitHub secret.

Keep the keystore offline after it exists.

### Back the key up

Make two encrypted copies of the keystore. Store those copies in two places outside the repository. One example, with placeholders only:

```bash
openssl enc -aes-256-cbc -pbkdf2 -salt \
  -in <offline-keystore-path> \
  -out <encrypted-backup-1>
openssl enc -aes-256-cbc -pbkdf2 -salt \
  -in <offline-keystore-path> \
  -out <encrypted-backup-2>
```

`openssl` asks for the encryption passphrase. Use a passphrase you choose. Do not write it here.

Confirm both encrypted files decrypt back to the same keystore before you rely on them. Keep the two copies in different places.

### Sign a release

Build the unsigned release APK:

```bash
./gradlew assembleRelease
```

The Gradle output is unsigned. Sign a copy with the offline key. Enable v2 and v3:

```bash
apksigner sign \
  --ks <offline-keystore-path> \
  --ks-key-alias <release-alias> \
  --v1-signing-enabled false \
  --v2-signing-enabled true \
  --v3-signing-enabled true \
  --out <signed-release-apk> \
  app/build/outputs/apk/release/app-release-unsigned.apk
```

`apksigner` asks for the keystore password. Do not put that password on the command line in a saved script.

### Verify locally

Print the certificate and the file hash:

```bash
apksigner verify --print-certs --verbose <signed-release-apk>
sha256sum <signed-release-apk>
```

Confirm the verify output reports v2 and v3, and that it prints one signer certificate. Copy the certificate SHA-256 that command prints, and the APK SHA-256 from `sha256sum`. Do not invent those values.

### Create the GitHub Release

Create a GitHub Release on `mjbvilhena/lagoon` and attach the signed APK. Use a tag and an asset file name that match the record rules: letters, digits, `.`, `_`, or `-`, and an asset name that ends in `.apk`.

Creating that release makes the signed APK publicly downloadable. The release key stays offline. The keystore and the passwords are not attached.

### Open the pull request

After the release exists, put the tag, the asset file name, and the two real SHA-256 values in `docs/product/sideload-release-record.md`. Set Status to `published`. Open a pull request for that record change. After that record is on the branch CI builds, `scripts/ci/verify_sideload_release.py` downloads that release asset and checks v2, v3, the certificate hash, and the APK hash.

Do not publish a hash from a test key. Do not publish a hash of the unsigned APK as the sideload release. Do not open the record pull request before the GitHub Release asset exists.

### Register the package

Register `com.mjbvilhena.lagoon` with the release key under a limited-distribution account before 2027. That registration is your step. ADB stays the fallback.

Re-read the two Android developer pages before you register. They differed from the approved story on 2026-12-30, as the developer-verification section records.

## What this policy does not do

- It does not create, request, or store a release key.
- It does not add a Gradle signing config.
- It does not add a self-updater.
- It does not implement Draft US-24, Draft US-18, or Draft US-21.
- It does not change the approved US-81 story.
