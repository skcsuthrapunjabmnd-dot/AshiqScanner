# Ashiq Scanner — Android source project

Offline-first Android document scanner project targeting Android 10 (API 29) and newer.

## Included
- Minimal, modern interface
- Capture from the phone's camera app or import an image
- OpenCV-based automatic quadrilateral detection and perspective correction (best effort; works best when the whole page is visible with clear contrast)
- Original, contrast-enhanced colour, grayscale and black-and-white rendering
- Add multiple pages and export a watermark-free PDF
- 300 / 600 output-size presets
- On-device Latin text recognition through the bundled ML Kit text-recognition dependency
- No app network permission; document processing is local

## Important limitations
- This is a source project, not a prebuilt or device-tested APK. The current environment does not have Gradle/Android SDK installed, so compilation and testing could not be performed here.
- The camera capture opens the phone's installed camera application; it does not yet include a custom in-app camera preview.
- Auto-crop is automatic quadrilateral detection, not a manual corner-adjustment editor. It can fail on low contrast, patterned backgrounds, shadows, or partially visible pages.
- OCR supports Latin-script recognition using the bundled model. Handwriting and other scripts may be inaccurate or unsupported.
- The 300/600 presets affect the PDF raster sizing ceiling; they cannot create detail missing from the original photo. A true physical print-DPI workflow needs page-size calibration.
- PDF files are saved in the app's private external-files directory and can be shared from the export flow.

## Build
1. Install Android Studio with Android SDK Platform 35.
2. Open this project folder in Android Studio.
3. Allow Gradle sync and dependency downloads (OpenCV and ML Kit libraries are required).
4. Select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
5. Install the generated debug APK on an Android 10+ device.

Package: `com.ashiq.scanner`
