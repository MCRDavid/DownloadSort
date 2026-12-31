# Progress log

Newest first. Read this, [docs/PLAN.md](docs/PLAN.md) and [docs/DESIGN.md](docs/DESIGN.md) before starting work.

## Status

| Part | State |
| --- | --- |
| Plan and model research | Done, except the choice of a small summary model |
| Foundations | Pull request 1. Builds, unit tests pass. Not yet tried on a phone |
| Updater for both apps | [PhotoSort pull request 10](https://github.com/MCRDavid/PhotoSort/pull/10) |
| Everything else | Not started |

## Log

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
