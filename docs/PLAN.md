# Plan

Waiting for the maintainer's answers. No code yet.

## Shape

Three parts inside the main app, so that a bad file or a stuck model cannot take the rest down:

| Part | Can see files | Job |
| --- | --- | --- |
| Main | Yes (all files access) | Screens, scan, database, moves |
| Reader (Android isolated process) | Only the one file it is handed, read only | Opens PDF, docx, zip and pictures. No permissions. A crash loses one file's details, not the scan |
| AI | Only text and small pictures it is handed (by design, not enforced by Android) | Models. Restarted if stuck |

A separate Updater has internet and no file access. No part of the main app can go online.

Kotlin 2.4 rather than 2.5: CodeQL's support page lists Kotlin 1.8.0 to 2.4.2x. The exact version is settled by the first build.

## Reused from PhotoSort

Privacy build checks, Updater with version switching, provider and hash checks, move log with undo and bin,
graphics chip trials, scan progress and pace, last problem report, lock, publish job, emulator set-up.
Newest versions are in its open pull requests 5 to 9.

## Pull requests

| Stage | Pull request | Contents |
| --- | --- | --- |
| 1 | Foundations | Two apps, build checks that fail on internet access, lock, screenshot block, Last problem panel, GitHub checks, CodeQL |
| 1 | Updater | Test builds: list, switch, update. Model downloads |
| 1 | Scan and easy wins | Facts, hashes, duplicates, unfinished, installers, unpacked zips, empty, large, old. Tested with 10,000 made-up files. Nothing moves |
| 2 | Moves, bin and undo | Log first, rename only, crash recovery |
| 2 | Swipe cards and lists | Swipes, buttons, multi-select, full screen preview |
| 3 | Reading files | PDF, Office files, zip, search by name and content |
| 3 | Scans and screenshots | OCR |
| 3 | Folder groups | Similarity, learning from folders and corrections, name, merge, split, reject |
| 3 | Summaries | Most useful first, resumes, rests when warm |

## Choices made unless the maintainer objects

- Same signing key as PhotoSort.
- Licence GPL-3.0, because code is reused from PhotoSort.
- New folders go inside Downloads. Files in a named folder there count as sorted: used for learning, not suggested again.
- The bin is a hidden folder inside Downloads. It never empties itself.
- Notifications show numbers only, never file names.
- To spot installers for apps already on the phone, the app must be allowed to see the list of installed apps.
