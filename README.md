# Phantom Browser

An aggressive, privacy-first Android web browser built to annihilate popup ads, trackers, redirects, and all the garbage that makes browsing unwatchable streaming sites impossible.

## Features

### Shield Modes
- **AGGRESSIVE** (default) — Blocks everything: ads, trackers, popups, redirects, crypto miners, notification spam, anti-adblock detection bypass
- **RELAXED** — Allows bare minimum ads for sites that require them to function, while still blocking the worst offenders (popups, redirects, miners)

### Ad Blocking
- 300+ blocked ad/tracker domains hardcoded (no network fetch needed)
- URL path pattern blocking (`/ads/`, `/popup/`, `/tracker/`, etc.)
- Third-party tracker detection
- Dynamic ad removal via MutationObserver (catches ads injected after page load)
- CSS-based ad element hiding

### Anti-Popup
- `window.open()` completely neutralized
- Click-hijack listeners on body/document blocked
- Overlay/modal popups auto-removed (z-index > 9999 fullscreen elements)
- JavaScript alerts, confirms, and prompts silenced
- Notification permission requests auto-denied

### Anti-Redirect
- Non-gesture cross-domain navigations blocked
- `intent://` and `market://` scheme redirects blocked
- `history.pushState` abuse throttled (back-button hijacking prevention)
- Location hijacking protection

### Anti-Tracking
- Third-party cookies disabled
- Fingerprinting scripts blocked
- Analytics/telemetry intercepted
- Crypto miners blocked (Coinhive, CryptoLoot, etc.)

### Privacy
- No browsing history saved
- All data cleared on app exit (cookies, cache, form data)
- Screenshot protection (FLAG_SECURE)
- Safe browsing enabled
- Mixed content blocked

### UI
- Dark theme
- Swipe to refresh
- Desktop mode toggle
- Fullscreen video support
- Real-time blocked request counter (badge on shield icon)
- Session blocking stats

## Building

Open in Android Studio and build, or:

```bash
./gradlew assembleDebug
```

APK will be at `app/build/outputs/apk/debug/app-debug.apk`

## Usage

1. Install the APK
2. The shield icon (top-left) shows blocking status:
   - **Green** = AGGRESSIVE mode (maximum protection)
   - **Orange** = RELAXED mode (bare minimum ads allowed)
3. Tap the shield to toggle between modes
4. The red badge shows how many requests were blocked on the current page
5. Three-dot menu → Stats shows full session blocking stats
