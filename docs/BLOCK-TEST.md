# Read zips with Android's own reader

The whole scan from pull request 3, with two parts written another way: zips are read with Android's own zip reader in
place of this app's own, and the start and end of large files are read as a plain stream. If this build installs, the
change goes into pull request 3.
