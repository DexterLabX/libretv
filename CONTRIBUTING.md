# Contributing to LibreTV

## Development

- Use JDK 17.
- Keep changes focused and preserve existing player behavior.
- Run unit tests and the debug build before submitting changes.

```sh
./gradlew test
./gradlew clean assembleDebug
```

## Reporting issues

Describe the device, Android version, LibreTV version, playlist type and exact
steps to reproduce the issue. Do not include playlist URLs, credentials or
personal data.

## Releases

Releases are built by GitHub Actions when a tag such as `v1.0.0` is pushed.
The release workflow signs the APK with the project keystore, so the
repository needs these secrets:

- `KEYSTORE_BASE64`: the keystore file, base64-encoded without line breaks.
- `KEYSTORE_PASSWORD`: the keystore password.
- `KEY_ALIAS`: the key alias inside the keystore.
- `KEY_PASSWORD`: the key password.

Create a release keystore once and keep it out of the repository:

```sh
keytool -genkeypair -v -keystore release.jks -alias libretv \
  -keyalg RSA -keysize 4096 -validity 10000
```

Encode it for the `KEYSTORE_BASE64` secret:

```sh
base64 -w0 release.jks
```

For a local signed build, create a git-ignored `keystore.properties` in the
repository root with the same names the Gradle build reads:

```properties
storeFile=release.jks
storePassword=...
keyAlias=libretv
keyPassword=...
```

The workflow reconstructs both files from the secrets before running
`assembleRelease`, verifies the APK signature and publishes a GitHub Release
with notes taken from `CHANGELOG.md`. It fails instead of publishing an
unsigned APK when a secret is missing.

## License

Contributions remain under GPL-3.0.
