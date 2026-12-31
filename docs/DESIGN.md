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

## Scan

Only ever reads. Each stage saves as it goes, so a scan that was stopped carries on where it was.

1. **List.** Name, size and date of every file, without hidden ones. If the folder itself cannot be read the scan
   fails, so a lost permission never looks like an empty folder. The rules that need no reading answer now.
2. **Exact copies.** Only files of the same size are read. Large ones are first compared by their start and end.
3. **Installers and zips.** Android's own reader says which app an APK is. For a zip, only the list of contents at its
   end is read, with limits on its size and on names that try to leave the folder. It counts as unpacked when every
   file beside it has the size and checksum the zip gives. That is worked out again when one of those files changes.
4. **Easy wins** (`EasyWins.kt`). Every rule is there, with its limits.

Choices worth knowing:

- One copy always stays. In order: one in a folder, one without "(1)", the oldest.
- The same file in two folders is only pointed out. So are neighbours in one folder with different names.
- An installer with the same version number but another version name is left alone: test builds are like that.
- Installers are recognised only for DownloadSort, PhotoSort and their Updater. The first build could see every app with
  an icon on the home screen, and Google Play Protect blocked it on a real phone as fake. The foundations build, with the
  same name and key, was let through. Whether seeing other apps was the reason is being tested, and is not yet known.
- Small pictures come from Android's media store, which makes them in its own process.
- Nothing is worked out inside a database transaction. A change to a table needs an upgrade step (`Db.kt`).

## Banned libraries

ML Kit, Play Services, Firebase and MediaPipe Tasks bring in internet access. ONNX Runtime does from
1.29.0, and the app does not need it, so every version is banned. A library is never made to fit by
hiding its permission: the library goes.

## Android versions

The oldest supported is Android 15 (API 35), the first with reading PDF text built in.
