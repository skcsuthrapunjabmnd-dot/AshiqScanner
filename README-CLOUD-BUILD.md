# Build Ashiq Scanner APK in the cloud (no Android Studio)

This project includes a GitHub Actions workflow at `.github/workflows/android-build.yml`.

1. Sign in to GitHub and create a **new private repository** named `AshiqScanner`.
2. Upload the contents of this project folder to the repository (the `.github` folder must also be uploaded).
3. Open the repository's **Actions** tab and select **Build Ashiq Scanner APK**.
4. Press **Run workflow**. Wait for the workflow to finish successfully.
5. Open the completed workflow run. Under **Artifacts**, download `AshiqScanner-debug-apk`.
6. Extract the downloaded artifact ZIP. It contains `app-debug.apk`.
7. Transfer `app-debug.apk` to the Android phone and install it. Android may ask you to allow installation from that file manager/browser.

The cloud build needs internet access to download Gradle and Android dependencies. The APK itself is a debug build, not a Play Store release. Keep the repository private because it contains your project source.

If the workflow fails, open the failed run and share the error log so the build configuration can be fixed.
