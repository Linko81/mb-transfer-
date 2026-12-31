# Build MB TRANSFER using only an Android phone

This project includes a GitHub Actions workflow that builds a debug APK in the cloud. You do not need Android Studio on your phone.

## What you need
- An Android phone and a web browser.
- A GitHub account.
- Internet access.

## Upload the project
1. Sign in at https://github.com in your phone browser.
2. Create a new repository named `mb-transfer`. A private repository is fine.
3. Open the repository and choose **Add file → Upload files**.
4. Extract this ZIP on your phone with a ZIP/file-manager app, then upload the project files and folders, including the hidden `.github/workflows/android-debug.yml` file. If your browser's upload picker hides hidden folders, create `.github/workflows/android-debug.yml` using **Add file → Create new file** in GitHub instead, and paste the workflow contents from this ZIP.
5. Commit the files to the `main` branch.

## Run the cloud build
1. Open the repository's **Actions** tab.
2. Select **Build MB TRANSFER Android APK**.
3. If needed, tap **Run workflow**.
4. Wait for the run to finish. A green check means the build completed; a red X means it failed.
5. Open the successful run, scroll to **Artifacts**, and download `mb-transfer-debug-apk`.
6. Extract the downloaded artifact ZIP and install `app-debug.apk`. Android may ask you to allow installation from that browser or file manager.

## Important
- A successful APK build does not prove remote sharing works. Test with two Android phones and a properly configured public WSS relay.
- The current app is a limited HTTPS proxy test, not a full-device VPN. Do not advertise it as full-phone internet sharing yet.
- The current source has not been device-tested. The cloud build may reveal compilation errors; read the failed Actions log and fix those before testing.
- The relay server must be deployed separately with HTTPS/WSS and suitable bandwidth. Do not expose it publicly for real users until authentication, abuse controls, resource limits and security review are added.
- Do not commit passwords, private keys, signing keystores or other secrets to the repository.
