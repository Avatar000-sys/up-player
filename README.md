# P.U Player (v6.0)

A simple, private, completely offline Android video and music player built with Kotlin, Jetpack Compose, Material 3 (full-screen artwork-reactive frosted glassmorphism inspired by GNOME libadwaita), and AndroidX Media3.

> Inspired by GNOME Showtime. P.U Player uses an original name and icon, includes zero ads, analytics, accounts, or internet permissions. The entire screen smoothly reflects the active song banner or video poster with dynamic color-tinted glass surfaces.

## Installation

1. Open the project in Android Studio (or build from the command line).
2. Run `./gradlew :app:assembleDebug` to build the debug APK (`minSdk 26`).
3. Install onto an Android device or emulator (`app/build/outputs/apk/debug/app-debug.apk`).

## Opening a Video

- Switch to the **Video** tab and tap **Open…** to pick any local video via Android's Storage Access Framework (SAF). P.U Player persists read permission automatically so videos remain playable in your **Recent** list.
- Use the stats strip, **All / Favorites / Watch Later / In Progress / Watched** filter pills, **Sort** menu (`Recent`, `Name`, `Duration`, `Progress`, `Most Played`), **Video tab menu** (`Open…`, `Continue watching`, quick filters, `Clear watched videos`, `Reset filters & sort`), and live search bar to organize your recent videos.
- Every video row includes a **Favorite** heart toggle and a **⋮ menu** with **Play / Resume**, **Play from start**, **Add/Remove Favorite**, **Add/Remove Watch Later**, **Mark as watched / Reset progress**, **Video details**, and **Remove**. Unfinished items show a **Left at X:XX** resume indicator.
- Tap a video in **Recent** to resume watching. Long-press a recent item to remove it (the original file on disk is never deleted).
- You can also open videos directly from another file manager or app using **Open with → P.U Player** (`ACTION_VIEW` for `video/*`).

## Music Tab (Audio Only)

- Switch to the **Music** tab and tap **Add Songs…** to import one or more local audio files (MP3, FLAC, AAC/M4A, Opus, Ogg, WAV, etc.). Non-audio files are automatically skipped.
- View offline **Library Insights** (total songs, combined duration, favorites count, and total plays) right beneath the hero banner.
- Filter between **All**, **Favorites**, **Most Played**, **Recently Played**, or any custom offline **Playlist** using the scrollable glass pills, or open the **Music tab menu** for quick actions (`Add Songs…`, `Play All`, `Shuffle`, smart filters, `New Playlist`, `Reset filters & sort`). Tap **+ New Playlist** to create one, rename or delete active playlists, and view the active playlist's total song count and duration.
- Use each song row's **⋮ menu** to **Play now**, **Play next**, **Add to queue**, **Add/Remove Favorite**, **Add to playlist…**, view **Song info**, or **Remove**.
- Search by title/artist/album and **Sort** by **Recent**, **Title**, **Artist**, **Duration**, or **Most Played**.
- Tap the heart icon on any song row or on **Now Playing** to save favorites.
- On **Now Playing**, swipe the album artwork left/right to skip Next or Previous, tap the top **theme pill** (or **Settings → Songs player theme**) to choose from 7 themes (**Artwork Glass**, **Vinyl Noir** with spinning disc, **Aurora**, **Sunset Velvet**, **Oceanic**, **Midnight Neon**, and **Pure Obsidian**), view the audio **format badge** (e.g. `FLAC · 96 kHz` or `MP3 · 320 kbps`), use **Shuffle**, **Repeat** (`Off`, `All`, `One`), **Playback Speed**, **Sleep Timer** (`15–60m` or `End of current song`), **Mute**, **Equalizer & Bass Boost** (`Flat`, `Bass`, `Vocal`, `Acoustic`, `Electronic`, custom band sliders, and bass boost strength — hardware-backed via Android `AudioEffect`, with preferences saved across launches), and manage the **Up Next Queue** (jump to items, reorder with up/down arrows, or remove entries with `×`).
- Check **Song Info** for codec, bitrate, sample rate, file size, duration, and total **Plays**.
- Leaving P.U Player keeps audio playing via the media notification and mini now-playing bar.
- Open audio files directly from other apps using **Open with → P.U Player** (`ACTION_VIEW` for `audio/*`).

## Controls

These descriptions match the in-app **Help** screen:

| Control | Action |
|---|---|
| **Open…** | Opens the system file picker to choose a local video file. |
| **Play / Pause** | Starts or pauses video playback, or replays after ending. |
| **Skip Back** | Jumps backward by your configured skip duration. |
| **Skip Forward** | Jumps forward by your configured skip duration. |
| **Mute** | Silences or restores the video audio without changing device volume. |
| **Subtitles & Audio** | Switches embedded tracks, disables subtitles, or loads an SRT/VTT file. |
| **Playback Speed** | Selects playback speed from 0.5× up to 2×. |
| **Loop** | Repeats the current video automatically when it reaches the end. |
| **Rotate** | Switches between portrait and landscape orientation. |
| **Picture-in-Picture** | Shrinks the video into a floating corner window. |
| **Fullscreen** | Hides system bars for an unobstructed viewing experience. |
| **Fit / Fill** | Cycles between showing the full frame or filling the screen. |
| **Lock Controls** | Hides buttons and ignores touch gestures until unlocked. |
| **A–B Loop** | Sets A and B markers (shown on the seek bar) to repeat a section continuously. |
| **Frame Step (−1f / +1f)** | Steps backward or forward by one video frame while paused. |
| **Sleep Timer** | Automatically pauses video playback after 15–60 minutes or at the end of the video. |
| **Screenshot** | Saves the current video frame to `Pictures/P.U Player` without controls. |
| **Video Info** | Displays file name, size, duration, resolution, and codec details. |

## Touch Gestures

Drags starting within `24dp` of screen edges are ignored to prevent conflicts with Android system navigation gestures.

| Gesture | Action |
|---|---|
| **Single Tap** | Shows or hides the player controls. |
| **Double Tap Left / Right** | Skips backward or forward by your configured skip duration. |
| **Double Tap Center** | Plays or pauses the video. |
| **Horizontal Drag** | Scrubs through the timeline and previews the time difference. |
| **Vertical Drag (Left)** | Adjusts screen brightness for the current playback window. |
| **Vertical Drag (Right)** | Adjusts device media volume. |
| **Pinch** | Switches between Fit and Fill video scaling. |
| **Long Press** | Temporarily plays at 2× speed until you lift your finger. |

## Keyboard Shortcuts

| Key | Action |
|---|---|
| **Space** | Toggles play and pause. |
| **Left / Right Arrow** | Seeks backward or forward by your configured skip duration. |
| **Up / Down Arrow** | Increases or decreases media volume. |
| **M** | Mutes or unmutes audio. |
| **F** | Enters or exits fullscreen mode. |
| **, / .** | Steps one frame backward or forward when paused. |
| **A / B / C** | Sets A–B loop point A, sets point B, or clears the active loop. |
| **Ctrl + O** | Opens the file picker to choose a video. |
| **Esc** | Exits fullscreen or returns to the previous screen. |

## Subtitles

- Tap the **Subtitles & Audio** button in the bottom player row to view embedded audio and subtitle tracks or choose **Subtitles off**.
- Tap **Load subtitle file (SRT / VTT)…** to attach an external `.srt` or `.vtt` file while keeping your current playback position.
- Customize **Subtitle size** (`12–32 sp`) and **Background opacity** (`0–100%`) in **Settings** with a live preview.

## Settings

- **Appearance Theme** (default: **System**): Choose **System**, **Light**, or **Dark** for Home, Settings, Help, and About. The Video and Music players always stay dark.
- **Resume playback** (default: **On**): Continues videos from where you left off and shows a **Play from start** pill. Videos watched past 95% are treated as finished.
- **Loop by default** (default: **Off**): Automatically restarts videos at the end.
- **Skip duration** (default: **10s**): Choose **5s**, **10s**, or **30s**.
- **Background audio** (default: **Off**): Keeps audio playing via a foreground media notification when leaving P.U Player.
- **Touch gestures** (default: **On**): Enables or disables swipe, double-tap, pinch, and long-press gestures.
- **Controls auto-hide** (default: **3s**): Choose **2s**, **3s**, **5s**, or **8s** before player controls fade out during playback.
- **Subtitle size & background opacity**: Live-previewed appearance controls.
- **Clear recent history**: Removes all recent video items and saved resume positions after confirmation.
- **Clear music library**: Removes all imported audio entries, favorites, and play counts after confirmation.
- **Reset preferences**: Restores playback, gesture, and subtitle settings to their defaults without affecting your libraries.

## Troubleshooting

- **Unsupported format / codec**: Android's built-in hardware/software decoders vary by device. Standard MP4 (H.264/AAC) and WebM (VP9/Opus) files have the widest compatibility.
- **File not found / Access revoked**: If a file was moved, deleted, or had its SAF permission revoked by the system, tap **Open another file** to re-select it. You may optionally remove broken entries from **Recent**.
- **Invalid subtitle file**: Make sure the selected file is readable UTF-8 text formatted as valid `.srt` or `.vtt` cues.
- **Screenshots on Android 9 and below**: Grant storage permission when prompted so P.U Player can save PNG frames to `Pictures/P.U Player`. Android 10+ saves automatically via `MediaStore` with no permission prompt.
- **Background audio notifications (Android 13+)**: Allow notifications when prompted so media controls remain accessible while audio plays in the background.
- **TalkBack accessibility**: Controls stay visible automatically (auto-hide disabled) while TalkBack touch exploration is active, and every interactive element provides a label and `48dp` minimum touch target.
