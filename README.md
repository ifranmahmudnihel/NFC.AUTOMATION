# NFC.AUTOMATION (Automation Hub)

Android automation hub app (dark UI) with a floating popup command button and command box.

## Features (v2 MVP)
- Floating popup bubble button -> opens command box overlay
- In-app command box
- Command alternatives for play/call/WhatsApp/search/media/settings
- Wireless Debugging / ADB pairing screen (pair/connect/adb command)
- Action log, macro storage, auto-reply rule storage, permissions/setup screens

## Build
Built on-device with `aapt2`, `javac`, `dx`, `apksigner` (see project history). Debug APK output: `build/apk/AutomationHub-v2-debug.apk`.

## Notes
Advanced features (Notification Listener auto-reply, Accessibility macro recorder, Shizuku/ADB automation flows) are planned next.
