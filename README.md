# Mixed HDR Probe

Mixed HDR Probe is a small, offline Android app for reproducible display bring-up and regression
testing. It combines known SDR patches with bundled Ultra HDR JPEG/R and HDR10 video content,
including picture-in-picture transitions, without depending on a browser, network, or streaming
service.

This is an independent engineering probe and is not an official LineageOS application.

## Checks

- Decode JPEG/R through `ImageDecoder` and report `Bitmap.hasGainmap()`.
- Render an Ultra HDR image beside SDR UI.
- Loop a deterministic BT.2020 PQ / HEVC Main 10 video beside an SDR white patch.
- Enter HDR picture-in-picture above an SDR launcher.
- Switch between uniform 50% SDR gray and the Ultra HDR image for visual A/B testing.
- Pulse desired HDR headroom for transition diagnostics.

The `MixedHdrProbe` logcat tag records decoder, surface, playback, PiP, and A/B state.

## Build

Requirements: JDK 17 and Android SDK 36.

```sh
./gradlew --no-daemon assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions performs
the same build and uploads the APK as a workflow artifact.

## Run

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -S -n org.lineageos.mixedhdrprobe/.MainActivity --es mode image
adb shell am start -S -n org.lineageos.mixedhdrprobe/.MainActivity --es mode video
adb shell am start -S -n org.lineageos.mixedhdrprobe/.MainActivity --es mode video --ez auto_pip true
adb shell am start -S -n org.lineageos.mixedhdrprobe/.MainActivity --es mode visual_ab
adb shell am start -S -n org.lineageos.mixedhdrprobe/.MainActivity --es mode headroom_pulse
```

This app reports Android and compositor state; it is not a photometer. Claims about optical
flicker still require visual confirmation or a high-speed light sensor.

## Test assets

The included files are deterministic test media rather than screenshots from commercial apps.
Their origin, encoding, HDR metadata, and hashes are documented in
[`ASSET_PROVENANCE.md`](ASSET_PROVENANCE.md) and [`SHA256SUMS`](SHA256SUMS).

## License

Source code is licensed under Apache-2.0. Test assets retain the provenance and terms of their
documented upstream inputs.
