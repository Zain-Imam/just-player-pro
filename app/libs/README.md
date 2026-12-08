The FFmpeg extension includes these decoders.

```
ENABLED_DECODERS=(vorbis opus flac alac pcm_mulaw pcm_alaw mp3 amrnb amrwb aac ac3 eac3 dca mlp truehd)
```

Complete [build instructions](https://github.com/androidx/media/blob/release/libraries/decoder_ffmpeg/README.md).

Run this task to build the AAR.

```
./gradlew :extension-ffmpeg:bundleReleaseAar
```

The patched ExoPlayer and decoder AARs come from Just Player's Media3 1.11.1 build
(moneytoo/Player commit aa85148). The patched UI AAR is carried over from the 1.10.0-rc01
update and is covered by the linkage test. HLS and the other Maven modules use the
`media3_version` in `app/build.gradle`.
