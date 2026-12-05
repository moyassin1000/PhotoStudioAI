# Photo Studio AI
Android commercial photo editing studio — V1.0 Build 1 (development foundation).
Public repository during development. No permission to reuse original project code is granted. Third-party components retain their own licenses.

## Implemented in source
- Animated layered tool cards on entry, guest access, Arabic/English interface.
- Android photo picker, bounded image decode, local crop/rotation/brightness/grayscale, undo, original comparison.
- On-device ML Kit selfie segmentation (people only), transparent PNG output.
- JPEG/PNG export through MediaStore, system sharing, test banner ads in debug only, UMP consent check.
- No paid API or production ad IDs.

## Pending
Actual device verification, advanced AI enhancement/inpainting, precise crop and full project persistence, other ad formats, production privacy documentation, 16 KB native library checks, release signing and store readiness.
Build with JDK 17 and Gradle 8.11.1: gradle :app:assembleDebug :app:bundleRelease.
Release bundle is unsigned and is not yet publishable. Keep keys and secrets outside Git.
