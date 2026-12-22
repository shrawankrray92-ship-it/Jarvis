JARVIS Voice Fix

Replace only this file in your GitHub repository:
.github/workflows/build.yml

Do not upload this file at the repository root. Keep the exact .github/workflows path.

What changed:
- Removed the service's repeated music mute/unmute workaround.
- Added a single-session guard so SpeechRecognizer sessions are not started on top of each other.
- Added calmer retry delays and more specific error handling.
- Removed the extra onEndOfSpeech mute/restart behavior.

Important:
- This cannot guarantee that Android's speech recognition provider will never play its own start tone.
- Microphone permission and the Android speech recognition service must be available.
- A successful GitHub build is not a guarantee that every phone/Android version behaves identically. Install and test on the device.
