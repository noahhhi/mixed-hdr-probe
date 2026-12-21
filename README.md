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
- Show uniform black, 50% gray, or white SDR fields for external optical capture.
- Show a black burn-in-conscious field with a 96 dp SDR gray target and a small HDR10 surface;
  optionally remove only the HDR layer after a fixed delay while the SDR target stays unchanged.
- Record the device light/color sensors across a controlled PiP exit without adding a visible
  instrumentation surface.

The `MixedHdrProbe` logcat tag records decoder, surface, playback, PiP, and A/B state.

## Build

Requirements: JDK 17 and Android SDK 36.

```sh
./gradlew --no-daemon assembleDebug assembleDebugAndroidTest
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`; the optional sensor
recorder is written to `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`.
GitHub Actions builds and uploads both.

## Run

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -S -n org.lineageos.mixedhdrprobe/.MainActivity --es mode image
adb shell am start -S -n org.lineageos.mixedhdrprobe/.MainActivity --es mode video
adb shell am start -S -n org.lineageos.mixedhdrprobe/.MainActivity --es mode video --ez auto_pip true
adb shell am start -S -n org.lineageos.mixedhdrprobe/.MainActivity --es mode visual_ab
adb shell am start -S -n org.lineageos.mixedhdrprobe/.MainActivity --es mode headroom_pulse
adb shell am start -S -n org.lineageos.mixedhdrprobe/.MainActivity --es mode optical_gray
adb shell am start -S -n org.lineageos.mixedhdrprobe/.MainActivity \
  --es mode optical_patch --ei optical_exit_ms 5000
```

`optical_patch` is intended for an external sensor or high-speed camera aimed at the centered gray
square. The rest of the window is black, and the HDR video occupies only 144 × 81 dp in the upper
left. The optional timer removes the HDR surface without replacing the SDR target, so an optical
trace can compare the same pixels on both sides of the display-HBM transition while minimizing
OLED exposure.

To collect the built-in light/color sensor stream without an extra visible test window:

```sh
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb logcat -c
adb shell am instrument -w \
  -e scenario pip_exit -e pre_exit_ms 7000 -e post_exit_ms 2500 \
  org.lineageos.mixedhdrprobe.test/org.lineageos.mixedhdrprobe.OpticalSensorInstrumentation
adb logcat -d -s MixedHdrOptical:I '*:S'
```

The built-in sensors primarily observe ambient light and are not positioned or sampled as a panel
photometer. Their readings are useful for timing and environment diagnostics, but cannot prove
that a display transition is optically seamless. Such a claim still requires visual confirmation
or an external high-speed photodiode/colorimeter aimed at the panel.

## Reference screenshot

![Mixed HDR PiP over the launcher](docs/coral-mixed-hdr-pip.png)

This Pixel 4 XL screenshot documents the mixed HDR/SDR layout used during bring-up. PNG capture
does not preserve the panel's emitted luminance and is therefore not optical evidence.

## Test assets

The included files are deterministic test media rather than screenshots from commercial apps.
Their origin, encoding, HDR metadata, and hashes are documented in
[`ASSET_PROVENANCE.md`](ASSET_PROVENANCE.md) and [`SHA256SUMS`](SHA256SUMS).

## License

Independently owned original source and documentation are licensed under [MITNC-1.0](LICENSE). The Gradle wrapper retains [Apache-2.0](LICENSES/Apache-2.0.txt); test assets retain the provenance and terms of their documented upstream inputs. Earlier Apache-licensed copies are unaffected.
