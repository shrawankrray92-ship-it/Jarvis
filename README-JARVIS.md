# JARVIS Android Voice Assistant

This repository builds a debug APK with GitHub Actions. The workflow is `.github/workflows/build.yml`.

## Voice commands currently supported or routed

- Open installed apps: `Jarvis open WhatsApp`, `open YouTube`, `Chrome kholo`.
- Search YouTube: `play Arijit Singh on YouTube`, `YouTube par ...`.
- Calls: `call Mom`, `मम्मी को कॉल करो` (uses the dialer/call permission and Android confirmation behavior).
- WhatsApp/SMS: `send WhatsApp message to Rahul saying I am late`, `राहुल को WhatsApp पर मैसेज भेजो कि मैं लेट हूँ`.
- Messages are opened pre-filled for review. The user must press Send; the app does not silently send WhatsApp messages.
- Alarms, timers, camera, torch, volume, media controls, Maps, settings shortcuts, dictionary lookup, math, and web search are handled by the command parser where Android allows them.
- `install <app>` opens the Play Store search page. Android/Play Store requires the user to approve installation.

## Important Android limitations

- There is no safe public Android API for silently installing arbitrary apps or sending WhatsApp messages without user confirmation.
- Android does not let ordinary apps silently toggle every protected setting (for example Wi-Fi on newer Android versions); JARVIS opens the relevant Settings screen instead.
- Screen-off listening can continue only while the user starts the microphone foreground service and grants permissions. Android/OEM battery policies can still stop it. After a reboot, start JARVIS from its app icon if the device blocks microphone service auto-start.
- Hindi/English language detection depends on the installed speech recognition provider and its supported language packs. Offline recognition is used when an on-device provider is available; otherwise the platform recognizer may require network access.
- Offline dictionary lookup is available when the dictionary asset is successfully built into the APK. It is not a full offline generative AI model. Gemini responses require a user-supplied API key and internet access.
- This is not literally an "all phone features" controller: protected system actions, third-party app internals, and actions without public intents remain unavailable.

## Build

Push to GitHub or run the `Build APK` workflow manually from the Actions tab. The workflow publishes a debug APK as a GitHub Release asset.
