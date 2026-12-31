# Design

What the app must never break, and where each rule is enforced. The plan is in [PLAN.md](PLAN.md).

| Rule | How it is kept |
| --- | --- |
| No internet | The build reads the final merged manifest and fails on any permission that is not on the list in `app/build.gradle.kts`. `scripts/check-apk.sh` reads the finished APK again. A test on the emulator tries to open a connection and must be refused |
| No banned library | The build fails if ML Kit, Play Services, Firebase, MediaPipe, ONNX Runtime or a network library arrives, even through another library |
| Private | Fingerprint or PIN each time the app comes to the front, screenshots and the recent apps picture blocked, no backup |
| Never keep the screen on | `scripts/check-source.sh` |
| Problems can be reported without file names | `Problems.kt` keeps kinds of error and places in the code, not messages. For library crashes it keeps Android's short reason, with anything that looks like a path, name or quotation removed |
| Test builds can be told apart | The version name holds the pull request and commit, such as `0.1.0-pr-1.24d616f`. `versionCode` stays the same, or Android would refuse to go back |

## Banned libraries

ML Kit, Play Services, Firebase and MediaPipe Tasks bring in internet access. ONNX Runtime does from
1.29.0, and the app does not need it, so every version is banned. A library is never made to fit by
hiding its permission: the library goes.

## Android versions

The oldest supported is Android 15 (API 35), the first with reading PDF text built in.
