# Test asset provenance

## `res/raw/ultrahdr_sample.jpg`

- Generator: Android Open Source Project `platform/external/libultrahdr`, Android 16 release commit `8ca5f9daff887eb2fd412bb66e00f850f582a3f5` (`libuhdr` 1.4.0).
- HDR input: the upstream 1280×720 BT.2100 HLG P010 test frame, SHA-256 `59446d3d27bae7a70419750f0324968d30f4eaf6e7bde33e746f717e924b2c2d`.
- SDR input: the upstream 1280×720 BT.709 YUV420 test frame, SHA-256 `00fec7bf43c6724ab12470daad455596a8c65dd76266211bba6897c30361e98f`.
- Encoding: multichannel ISO 21496-1 gain map, 4× downsample, base and gain-map quality 95.
- SHA-256: `ff7592dac6a8ac66ed4c082bec858e6919a5dab802d7b95b565e64c3f809a11a`.
- Verification: decoded successfully with the same upstream `ultrahdr_app`; the Android probe additionally requires `Bitmap.hasGainmap()` to be true at runtime.

## `res/raw/hdr10_sample.mp4`

- Generator: FFmpeg 9.0.1_1 and libx265 4.3 from Homebrew.
- Video: six seconds, 1280×720 at 30 fps, HEVC Main 10, `hvc1`, YUV 4:2:0 10-bit limited range.
- HDR signalling: BT.2020 primaries, BT.2020 non-constant-luminance matrix, SMPTE ST 2084 (PQ), 1000-nit mastering display, MaxCLL 1000, MaxFALL 400.
- SHA-256: `008af9ac4023e0ec78391cbc5c0b8965ad0b0a437143c3c58d402efde77362bb`.
- Verification: `ffprobe` reports `profile=Main 10`, `pix_fmt=yuv420p10le`, `color_primaries=bt2020`, `color_transfer=smpte2084`, `color_space=bt2020nc`, mastering-display metadata, and content-light-level metadata.
