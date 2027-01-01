# Progress log

Newest first. Read this, [docs/PLAN.md](docs/PLAN.md) and [docs/DESIGN.md](docs/DESIGN.md) before starting work.

## Status

| Part | State |
| --- | --- |
| Plan and model research | Done, except the choice of a small summary model |
| Foundations | Pull request 1. All checks pass. Installs on the phone |
| Updater for both apps | [PhotoSort pull request 10](https://github.com/MCRDavid/PhotoSort/pull/10) |
| Scan and easy wins | Pull request 3, on top of 1. No longer opens zips, to get past Play Protect. To be tried on the phone |
| Everything else | Not started |

## Log

### 1 January 2027, found what Play Protect blocks
- The build without installer code, `93cadd9`, was blocked too, so that was not the reason, or not the only one.
- Twelve small test builds (pull requests 4 to 15, never to be merged) were tried on the phone. Looking inside zips is blocked
  as soon as the app also looks for exact copies or shows small pictures. Any one of the three alone installs. The table is in docs/DESIGN.md.
- Using Android's own zip reader (pull request 12) did not help.
- So the app no longer opens zips. It points out a zip with a folder of the same name beside it, as "worth a look" only.
- The columns for zips stay in the database, unused, so that test builds can still be swapped.
- Open question for stage 3: Word and Excel files are zips inside. Try that on the phone first.

### 31 December 2026, Play Protect blocked the first scan build
- On the phone, Play Protect scanned the pull request 3 build `66772dc` and blocked it: "This app is fake. It tries to take
  over your device or steal your data". Rebuilt from source here, that build is the same apart from the signature and the
  note of its commit, so it was not tampered with.
- The pull request 1 build, same name and key, installed. PhotoSort has more permissions and installs, but cannot see other apps.
- So this build can no longer see other apps, and nothing else changed, to test that one difference. The cause is not known yet.
- That build, `df6aee0`, was blocked too, at once. The file on the phone had the published SHA-256.
- Comparing the finished apps: only the blocked ones open installers (`getPackageArchiveInfo`) and look up installed apps.
  The last build could no longer see other apps but still held that code. It is now gone, and installers are told by name.
- The maintainer does not want to appeal to Google.

### 31 December 2026, scan and easy wins
- The maintainer said yes to one branch and one pull request per topic. Merging still needs their yes.
- Written: the rules, the scan with its background service, the home screen, a list for each easy win, and all files with search.
- The tests found that "Photocopy.pdf" was taken for a copy of "Photo". Fixed.
- The emulator found that no exact copies were ever shown: the check that a file had not changed while it was read compared
  two clocks that disagree. File times are now read in one way only, and the source check guards it. The emulator's own
  record confirms it: File said 1798297712684, the listing said 1798297712000.
- All emulator tests pass with the fix. 10,000 files on the emulator: 5.8 seconds for the rest of a stopped first scan,
  0.7 for a scan with nothing new, 43 ms to open the whole list. A phone may differ.
- The maintainer turned off the default CodeQL setup, made `main` the default branch and added the signing key.
- Foundations: all emulator tests pass, and CodeQL read 8 of our 8 Kotlin files.
- PhotoSort pull request 10: its screen test failed by tapping a moving list, not because of the Updater. Took over the
  same fix that its pull requests 6 to 8 have.

### 31 December 2026, foundations
- The maintainer answered the four questions. See the top of docs/PLAN.md.
- Made `main` with the README, licence and ignored files.
- Written: build and privacy checks, the lock, screenshot block, Last problem panel, workflows, CodeQL and emulator tests.
- Broke the privacy rules on purpose, by adding INTERNET and then a Play Services library. The build stopped both times.
- Why the default CodeQL setup misses Kotlin, from its own log: it "could not process any of it using the 'none' build mode".
  Our workflow builds the code itself. Its results are refused until the default setup is turned off (docs/SECURING.md).
- Waiting for the maintainer: the default CodeQL setup, the default branch, and the signing secrets.

### 31 December 2026, research
- Read PhotoSort's documents, its privacy checks, Updater, workflows, mover, and open pull requests 5 to 9 (list of changes, and the parts to be reused).
- Checked models and libraries at their sources. Tried two summary models and one similarity model on seven invented documents on a computer.
- Not tested: anything on a phone.
