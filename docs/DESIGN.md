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
3. **Easy wins** (`EasyWins.kt`). Every rule is there, with its limits.

Choices worth knowing:

- One copy always stays. In order: one in a folder, one without "(1)", the oldest.
- The same file in two folders is only pointed out. So are neighbours in one folder with different names.
- Installers are told by the name alone, and are only "worth a look". The app never opens one and never asks which apps are
  on the phone, so it cannot say that the app is installed.
- Zips are never opened. One with a folder of the same name beside it may have been unpacked, and is only "worth a look".
  See the next section.
- Small pictures come from Android's media store, which makes them in its own process.
- Nothing is worked out inside a database transaction. A change to a table needs an upgrade step (`Db.kt`).

## What Google Play Protect blocks

It blocked the first scan builds on the phone as a fake app. Small test builds, all with the same name and key, showed why:

| What the build does | Pull request | On the phone |
| --- | --- | --- |
| No scan, without and with the scan's permissions | 1, 4, 5 | Installs |
| Lists files only, without and with the table of file kinds | 6, 7 | Installs |
| Exact copies only, zips only, or small pictures only | 9, 10, 11 | Installs |
| Exact copies and small pictures | 14 | Installs |
| Exact copies and zips | 13 | Blocked |
| Zips and small pictures | 15 | Blocked |
| All three, with our own zip reader | 3, 8 | Blocked |
| All three, with Android's zip reader | 12 | Blocked |

So every blocked build looked inside zips and did at least one of the other two jobs. What exactly Google's check reacts to
is not known, only what sets it off. For that reason nothing in the app opens a zip, and `scripts/check-source.sh` guards it.

Word, Excel and similar files are zips too. Reading them in stage 3 may set it off again, so that must be tried on the
phone with a small test build first, before anything is built on it.

## Banned libraries

ML Kit, Play Services, Firebase and MediaPipe Tasks bring in internet access. ONNX Runtime does from
1.29.0, and the app does not need it, so every version is banned. A library is never made to fit by
hiding its permission: the library goes.

## Android versions

The oldest supported is Android 15 (API 35), the first with reading PDF text built in.
