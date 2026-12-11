# Build the Android APK without installing Android Studio

This project includes a GitHub Actions workflow that builds the Android debug APK on a GitHub-hosted machine. Android Studio is not needed on your computer.

## Steps

1. Extract this project ZIP on your computer.
2. On GitHub, create a new repository. **Private** is recommended so the source code is not publicly visible.
3. Upload the contents of the `ESP32-CAM-Monitor-main` folder to the repository root. The `.github/workflows/build-apk.yml` file must be included. The `ESP32-CAM_App` folder must also be directly inside the repository root.
4. Open the repository's **Actions** tab.
5. Select **Build Android APK** from the workflow list. Press **Run workflow** if it has not started automatically.
6. Wait for the run to finish successfully. Open the completed run and download the artifact named `esp32-cam-monitor-debug-apk`.
7. Extract the downloaded artifact ZIP. It contains `app-debug.apk`.
8. Transfer `app-debug.apk` to your Android phone and install it. Android may ask you to allow installation from the browser or file manager you used.

## Notes

- This produces a **debug APK** for sideloading and testing. It is not a Play Store release build.
- GitHub provides the cloud build machine. Your laptop does not need Android Studio, the Android SDK, or a local build server.
- The project source is uploaded to GitHub. Use a private repository if you do not want to publish it.
- GitHub Free includes a monthly Actions quota for private repositories. Standard GitHub-hosted runner usage is free for public repositories. Check your account's current Actions usage before repeated builds.
- The workflow requests Android SDK platform 37 because the app currently declares `compileSdk = 37`.
- A successful cloud build only confirms that the Android app compiles. It does not confirm that the new app and firmware work with the physical ESP32-CAM until you test them together.
