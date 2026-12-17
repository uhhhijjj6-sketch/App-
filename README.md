# PadLink Android Project

This is an Android Gradle project reconstructed from the supplied text file.

## Build APK on GitHub
1. Create a GitHub repository.
2. Upload the contents of this folder to the repository root.
3. Push to `main` (or `master`), or open Actions and run **Build PadLink APK** manually.
4. Download the `PadLink-APKs` workflow artifact from the completed run.

## Important status
The supplied source did not include the app UI, ViewModel, or screen implementation. A minimal launcher activity was added so the project has a manifest entry point. This is a starter scaffold, not a complete functional controller app. The workflow also creates a temporary release signing key for each run; do not use that temporary key for publishing updates to an installed release.
