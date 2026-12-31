# Signing and releasing

DownloadSort uses **the same signing key as PhotoSort**. The shared Updater hands models only to apps
signed with its own key. How the key is made and backed up is in
[PhotoSort's RELEASING.md](https://github.com/MCRDavid/PhotoSort/blob/main/docs/RELEASING.md).

## One-off: give this repository the key (maintainer)

GitHub never shows a saved secret again, so take it from your backup of `photosort.p12`. In Termux,
in the private folder where the backup is:

```
base64 photosort.p12 > photosort-key.txt
termux-open --send --content-type text/plain photosort-key.txt
```

The second line lets you open the text in an editor to copy it. `cat photosort-key.txt` also works:
hold a finger on the text and choose Select all.

Then in this repository: Settings, Secrets and variables, Actions, New repository secret:

| Secret | Value |
| --- | --- |
| `SIGNING_KEYSTORE_BASE64` | everything in `photosort-key.txt` |
| `SIGNING_KEYSTORE_PASSWORD` | the password of `photosort.p12` |

Delete `photosort-key.txt` afterwards (`rm photosort-key.txt`) and clear the clipboard. Never commit
the key or paste it into a chat.

## Test builds

Every push to a pull request replaces its `pr-N` pre-release, and every push to `main` replaces
`latest-debug`. Without the secrets, builds still run but publish nothing. Only the publish job sees
the key, and it runs no build tools.

## Releases

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, and merge to `main`.
2. Tag it: `git tag v0.1.0 && git push origin v0.1.0`. The Release workflow refuses a tag that does not match.
