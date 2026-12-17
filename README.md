# B+ GPS Camera: zoom review

This Android review snapshot is based on the B+ GPS Camera 1.0.44 candidate. It keeps the camera and zoom logic but is not an official production update. The review APK installs next to the normal app under `com.bplus.gpscamera.review` and saves files to separate review folders. The build does not request network, location, or app-install permissions. It has no automatic updater, packaged maps, branded watermark, fonts, or production signing keys. Some UI and features therefore differ from the production app.

## Build

For a Linux shell, install JDK 17 plus Android SDK Platform 35 and Build Tools 35.0.0. `zip` is needed to package the APK. With Android command-line tools installed:

```sh
sdkmanager 'platforms;android-35' 'build-tools;35.0.0' 'platform-tools'
export ANDROID_SDK_ROOT=/path/to/android-sdk
./build.sh
adb install -r build/gps-camera-zoom-review.apk
```

`build.sh` generates a local signing key and signs the review APK. Keep the generated `build/` directory if you need to install subsequent review builds over your own previous one. Never commit anything from `build/` or share its local signing material. The official app is untouched by the install above because the package ID is different. Android 10 or newer is required.

## Run tests

With JDK 17, Maven 3.9+, `curl`, `unzip`, and `sha256sum` installed:

```sh
./test.sh
```

The wrapper retrieves two pinned Google Maven test artifacts and verifies their SHA-256 checksums. Maven and Robolectric fetch their pinned dependencies on a first run. These are synthetic host tests: they check the app logic, not a handset's camera hardware, optical field of view, or audio.

## Review the zoom code

- `MainActivity.java`: `supportedZoomStops`, `startExperimentalWide`, `toggleZoomBar`, `returnFromWide` and regular zoom reapplication. Open the menu at 0.5× and select a higher supported stop directly. The full menu should still be there; unsupported stops must not appear.
- `ExperimentalWideStill.java`: scoped Camera2 still route and capture-result checks. On that route the live preview requests 1× and the still requests 0.5×. A successful request or a reported ratio does not prove an optically wider image.
- `Camera2Info.java` and `WidePhotoOrientation.java`: camera capability display and still orientation.
- `tests/com/bplus/gpscamera/ZoomReviewTest.java`: synthetic tests for the Camera2 profile and result matching, menu retention while wide is active, and switching directly to a regular stop on both routes.

For a handset test, note the model, Android version, route, orientation, the zoom options available at 1× and 0.5×, and the result of tapping a supported stop such as 3× or 5×. To compare optical framing, use a fixed camera position and a neutral target. Do not include geotagged photos, identifying scenes or private EXIF data in a public issue.

## License and official builds

The code and documentation in this review snapshot are available under the MIT License. See [LICENSE](LICENSE) and [THIRD_PARTY.md](THIRD_PARTY.md).

For the official Android app, see [GitHub Releases](https://github.com/Bplus-Software/Bplus-GPS-Camera/releases). APK release tags predating this source commit describe the original distribution history, not this review build or its source tree. Clone the default branch for the review source.
