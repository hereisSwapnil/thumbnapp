# Android release build

Use the [Android prerequisites](../README.md) and run these commands from the Android project directory. The debug application retains `local.thumbnapp.harness` and its existing permissions. Release uses `local.thumbnapp` and needs separate grants. Enable only one Kip accessibility service during device checks to avoid overlapping controls.

## Unsigned review build

Leave all four signing variables unset. Run `./gradlew :app:assembleRelease`. The unsigned APK appears at `app/build/outputs/apk/release/app-release-unsigned.apk`. Android requires a signature for installation.

## Signed build

Have the local or CI secret manager supply all four environment variables. A partial or blank configuration fails Gradle configuration. Keep the signing key outside the checkout, maintain a secure backup, and reuse the certificate for future updates.

| Variable | Value |
| --- | --- |
| THUMBNAPP_KEYSTORE | Absolute path to the readable keystore |
| THUMBNAPP_STORE_PASSWORD | Keystore password |
| THUMBNAPP_KEY_ALIAS | Signing alias |
| THUMBNAPP_KEY_PASSWORD | Private key password |

```sh
./gradlew --no-daemon --no-configuration-cache :app:assembleRelease :app:bundleRelease
apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
```

Use the Android SDK build-tools copy of `apksigner`. Compare the printed certificate fingerprint with the intended signer. The bundle is at `app/build/outputs/bundle/release/app-release.aab`. Increase the version code for each published update.

Release currently targets arm64 devices with Android 13 or newer. Shrinking stays disabled to preserve the JNI entry points. Before distribution complete the [release gates](../docs/verification.md#release-evidence), including testing the signed artifact on the physical device.
