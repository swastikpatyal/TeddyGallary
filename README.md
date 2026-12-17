# TeddyGallary

A simple Android photo and video gallery with photo and video editors (Android 7.0 and newer).

## Build
- Android Studio: open this folder, let it sync, then Build > Build APK.
  (These Gradle files have not been test-built.)
- Ubuntu/Debian command line: run `sh build.sh` (tool list is at the top of the script).

## Signing key
`release.keystore` (password `android`) signs the app. Updates install over the old app
only when signed with the same key. Keep it private, and use a new key with a strong
password before publishing to any app store.
