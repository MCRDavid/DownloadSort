# Security policy

## Reporting a vulnerability

Please report security problems privately, not in a public issue.

Use GitHub's private vulnerability reporting: open the repository's **Security** tab and choose **Report a vulnerability**. Only the maintainer can see the report.

Please include:

- what the problem is and what an attacker could do with it,
- steps to reproduce it,
- the DownloadSort version, phone model and Android version.

## What to expect

DownloadSort is a hobby project maintained by one person in their spare time, with no support and no warranty. There is no guaranteed response time. Reports may not be read or acted on for a long time, and some may never be fixed.

If a report is confirmed, the aim is to fix it and then publish an advisory that credits you, unless you would rather not be named. Please give a reasonable amount of time for a fix before disclosing the problem publicly.

## Scope

The Updater lives in the [PhotoSort repository](https://github.com/MCRDavid/PhotoSort). Report problems with it there.

These are especially in scope:

- DownloadSort gaining network access, or file information leaving the phone.
- Another app reading DownloadSort's data.
- A file in Downloads that makes the app do something nobody asked for, when it is scanned or read.
- A file being lost, changed or overwritten.
- Files showing without unlocking.

Problems in Android, One UI or the models belong with those projects.

## Known and accepted

**The lock is not tied to an encryption key** (CodeQL: "Insecure local authentication"). The lock is for someone who
picks up the unlocked phone. Getting round it needs a rooted phone or a tampered copy of the app, and either could read
the Downloads folder directly, because Android does not keep that folder private. A key would protect only the app's own
list, and scans could then not save anything while the app is locked. The maintainer accepted this on 31 December 2026.
Look at it again before the app keeps summaries of what is inside files.

## Supported versions

Only the latest release is supported.
