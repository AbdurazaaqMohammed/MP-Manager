# Video picture-in-picture

The media player can keep a playing video visible in a small window while you
use another app.

## Entry points

- **PiP button** in the player toolbar. It only appears when the current item is
  a video and the device supports PiP.
- **Home or Recents** while a video is playing. The player enters PiP
  automatically; audio-only playback keeps its normal background behaviour.

## Platform rules

PiP needs API 26 and a device that declares
`android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE`. The activity is
marked `android:supportsPictureInPicture="true"`.

The platform only accepts an aspect ratio between 1/2.39 and 2.39.
`PipSupport.aspectRatio` reduces the decoded video dimensions by their greatest
common divisor and clamps outside that range:

| Source | PiP aspect |
| --- | --- |
| 1920×1080 | 16:9 |
| 1080×1920 | 9:16 |
| 600×1500 (0.40) | 21:50 (0.42) |
| 10000×1000 (10) | 119:50 (2.38) |
| unknown | 16:9 |

Unknown or zero dimensions fall back to 16:9 instead of failing the transition.

## Lifecycle

Entering PiP calls `onPause`; the player skips its usual "pause the video when
the UI goes away" rule while `isInPictureInPictureMode()` is true, so playback
continues. `onPictureInPictureModeChanged` hides the toolbar, controls, queue
and lock button in the small window, and restores the normal UI when the window
is expanded again. Closing the PiP window finishes the activity through the
existing path, which stops the queue and the foreground service.

No changes to audio-only playback, subtitles, A-B repeat or the queue.
