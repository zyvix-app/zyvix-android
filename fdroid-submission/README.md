# F-Droid preparation — not yet a submission

## License
The project owner selected GPL-3.0-only. The full license is in root LICENSE and packaged in the app. Source files carry SPDX notices. Before public release verify rights in all graphics and other contributions, including permission to redistribute and modify the logo artwork under suitable free terms. See NOTICE.md; no trademark registration is asserted. Never upload secrets, signing keys, hidden credentials or real private-network screenshots.

## Build & repository
1. Use the complete source at https://github.com/zyvix-app/zyvix-android.
2. Clone the tagged source and inspect the build files, including the .github directory.
3. Enable Actions, run Android APK build. Download ZYVIX-test artifact for private device testing. The debug certificate is not a permanent update identity. Do not publish it as the final release.
4. Review lint and build output, physically test actual devices and Wi-Fi behaviour. Fix any issues, then tag a tested release; maintain increasing versionCode.
5. For F-Droid, publish the complete matching source + license and open the packaging request or metadata merge request following the official guide. Current policy generally expects at least 3 months of public development unless one of the documented exceptions applies. Public releases and contribution / issue history can help; acceptance is not automatic.
6. If publishing through multiple distribution channels, decide on signing first. Prefer reproducible builds if feasible and preserve the developer signing key privately; otherwise F-Droid typically signs its own builds and distributions cannot update one another when certificates differ.
7. Replace mockups with actual app screenshots before submission.

## F-Droid metadata
Store text/icon are prepared under fastlane/metadata/android. A draft recipe is in net.zyvix.network.yml. The recipe points to the public source repository; verify the tag, SPDX license, build and acceptance timing before submission. See https://f-droid.org/docs/Submitting_to_F-Droid_Quick_Start_Guide/ and https://f-droid.org/docs/Inclusion_Policy/. No assertion of acceptance or Anti-Feature classification is made. The optional speed service uses select LibreSpeed servers by default but can be replaced by a compatible HTTPS domain, including the included open implementation (after deployment by an operator).
