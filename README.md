# PocketCompress
Native Android app, local-only video compression. No INTERNET permission.
Select one or multiple locally stored videos, compare estimated file sizes and savings for three presets or a custom target per video. H.264 / H.265, max short-side resolution, bitrate-based estimates. Actual sizes may vary (encoder rate control, audio passthrough, container overhead). No originals are deleted. Exports are in Movies/PocketCompress. Keep app open until done; cloud-only media must be downloaded first.
Build via GitHub Actions (Android APK workflow): download the PocketCompress-APK artifact after successful build, unzip, and install the APK on your personal Android phone. Debug signed APK. For local builds use Android SDK 35, Java 17, Gradle 8.9, and gradle :app:assembleDebug.
