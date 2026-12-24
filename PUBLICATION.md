# Release process

Public repository: https://github.com/zyvix-app/zyvix-android

The 1.2.1-beta tag (versionCode 5) identifies this source snapshot. It uses the GPL-3.0-only license.

1. Run the core tests and Android build. Review lint output and test the app on actual devices.
2. Build the unsigned release and sign locally with the existing developer key (see SIGNING.md). Verify the signature and record the APK SHA-256 digest.
3. Publish the corresponding source tag and attach only the verified signed APK to a GitHub Release. Label beta builds as prereleases. Do not publish private signing material or use debug builds as production releases.
4. Keep source and APK versions in sync. Use the same developer key and increase versionCode for direct updates.
5. For F-Droid, see fdroid-submission/README.md. The included recipe is a draft and has not been submitted or accepted. Distribution channels may use different signing certificates; installations with different certificates cannot directly update each other.
