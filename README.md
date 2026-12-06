# SwipeClean

Swipe through your photos and videos: **left = delete, right = keep**.

## Run it
1. Open this folder in Android Studio (Koala or newer). Let Gradle sync.
2. Plug in a phone (or start an emulator with some photos) and press Run.
3. Grant media access. Swipe.

Requires Android 11+ (API 30), because deletion uses the MediaStore trash API.

## How it works
- `MediaRepository` reads all images and videos from MediaStore, newest first.
- Swiping left only adds the item to a "to delete" pile. Nothing is removed yet.
- The trash button at the top opens the review grid. You can restore anything there.
- "Move to trash" shows Android's own confirmation dialog, then moves items to the system trash
  (recoverable from the Gallery/Photos trash for about 30 days).
- Items you swipe right on are remembered and not shown again.
- Buttons at the bottom: delete, undo, keep. Tap a video to play it.

## Files
- `MainActivity.kt` – app root, permission and trash-request wiring
- `Screens.kt` – swipe card, review grid, video player
- `SwipeViewModel.kt` – queue, undo history, kept/trash state
- `MediaRepository.kt` – MediaStore query
- `Permissions.kt` – Android 11 to 15 permission handling (incl. "selected photos only")
