# Securing the repository

Steps for the maintainer, in this order, in the repository's Settings.

1. **CodeQL.** Advanced Security (or Code security), CodeQL analysis, the menu beside it, **Disable CodeQL**
   or **Switch to advanced**. If it offers to create a file, close that page: the file is already here
   (`.github/workflows/codeql.yml`). While the default setup is on, GitHub refuses this one's results.
2. **Default branch.** General, Default branch: it must say `main`.
3. **Secrets.** See [RELEASING.md](RELEASING.md).
4. **Rule for main.** Rules, Rulesets, New branch ruleset. Enforcement: Active. Target: the default branch. Turn on:
   - Restrict deletions
   - Block force pushes
   - Require a pull request before merging, with 0 approvals (you cannot approve your own)
   - Require status checks to pass, and add `build`, `emulator`, `analyse (java-kotlin, manual)` and
     `analyse (actions, none)`. A check can be picked only after it has run once
5. **Actions.** Actions, General: workflow permissions **Read repository contents**, and
   "Require actions to be pinned to a full-length commit SHA" if it is offered.

GitHub moves and renames these pages now and then.
