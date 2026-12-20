# PIXELCAM

Native Android camera project (Kotlin + CameraX), separate from the existing web/music project files.

## Build
GitHub Actions builds the APK on pushes that touch this folder or by manual workflow dispatch. Download the `PIXELCAM-debug-apk` artifact from the completed workflow run.

## Current implementation
- CameraX live preview
- Still capture saved to Pictures/PIXELCAM
- FHD video recording saved to Movies/PIXELCAM
- Front/back camera switch
- Device-reported zoom range (up to 10x in the UI where supported)
- Flash toggle
- Exposure compensation where supported
- Gallery shortcut

## Notes
Zoom range is hardware-dependent. A 0.5x view is only available when the camera reports an ultra-wide range. Digital zoom does not create optical detail.

AI super-resolution is not claimed in this first build. A real enhancement model and a stable no-cost inference route must be integrated and tested before enabling automatic AI processing. Original captures are preserved.
