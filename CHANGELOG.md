# Dynamic Island Upgrade Changelog

## Implemented
- Added notification-backed delivery status pills for Zomato, Swiggy, Blinkit, Uber, and Rapido with basic ETA/stage parsing; OTP notifications display only a masked code with an explicit one-tap copy action and five-second expiry; sports score notifications from sports/cricket packages are surfaced briefly. Parsing is local and notification-derived; it does not access SMS directly.
- Added adaptive launcher icon resources and legacy raster launcher icons for mdpi through xxxhdpi densities, using the existing midnight/navy and cyan island branding.
- Added a persisted auto-collapse timer setting (0–30 seconds) with a default of six seconds. The accessibility service owns a monotonic elapsed-realtime deadline check, so expanded state returns to the normal pill even if Compose timers are interrupted. Temporary notifications/system alerts use the configured timeout; setting Off leaves short safe defaults.
- Fixed media/notification ordering so actively playing media remains the main activity and a notification is exposed as a temporary secondary pill. Notification banners expire without removing the media session.
- Changed AnimatedContent size clipping and applied the capsule's rounded clip at the content boundary to avoid rectangular crossfade/size-transform artifacts over the glass background.
- Added a lightweight foreground-app icon indicator, including launcher/home identification, driven by accessibility window-state events and with a persisted setting to turn it off. Idle state now shows a live monospaced pixel-style HH:mm clock.
- Added animated battery glyph feedback on charger connect/disconnect and retained battery percent display. Duplicate battery broadcasts do not retrigger connect/disconnect effects because only state transitions create alerts.
- Added master and per-category toggles for notification, charging, and share sound effects; effects use Android system sound playback rather than taking audio focus.
- Added a neutral audio indicator when a MediaSession reports PLAYING without metadata, plus an Android AudioPlaybackCallback fallback gated by active music-stream state and a short debounce. It shows no invented title or artwork and ignores brief UI sounds.
- Added a drag-receiving visual state and MIME-aware Android Sharesheet handoff for dropped URI/text ClipData where the source app exposes compatible drag content.

## Platform limitations / verification
- Cross-app drag is not universal: source apps must expose Android drag ClipData and compatible MIME types. URI access remains subject to the source app's grant/permission behavior and system policy.
- Foreground app detection depends on the user enabling the app's Accessibility service. Media-session fallback depends on supported playback state being exposed by the player and notification-listener access.
- This sandbox has no Java, Android SDK, or Gradle executable, so an APK build, runtime device tests, and the requested Samsung Galaxy A14/One UI verification could not be performed here.
