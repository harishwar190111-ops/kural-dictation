# Kural Dictation

**Speak in Tamil. Get text in any Android app. Free, private, on-device.**

Kural Dictation is an open-source Android dictation app built for Tamil speakers. Press the volume button three times in any app, speak, and your words are typed into the text field — WhatsApp, Notes, Instagram captions, anywhere.

No paid API. No account. No audio saved. Your voice only, only while you dictate.

> **தமிழில்:** எந்த app-லயும் volume button-ஐ மூணு தடவை அழுத்தி பேசுங்க, text தானா type ஆகிடும். இலவசம், உங்க குரல் phone-ஐ விட்டு வெளிய போகாது (on-device recognition உள்ள phone-களில்). Audio save ஆகாது.

## Why Kural?

- **Tamil-first.** Most dictation tools treat Tamil as an afterthought. Kural is built for Tamil and English (India) from day one.
- **Private by design.** Uses Android's on-device speech recognition where available. No cloud account, no API key, no recordings stored.
- **Works everywhere.** An accessibility service inserts text into the focused field of any app, with a clipboard fallback for apps that block insertion (e.g. banking apps).
- **Truly off when off.** The background service runs only while dictation is enabled. Turn it off and nothing runs, nothing listens.
- **Zero cost.** No subscriptions, no credits, no server.

## How it works

1. Open Kural and turn **Dictation ON**. A notification shows it is ready.
2. Tap a text field in any app.
3. **Press volume up or down three times** within 1.4 seconds. A floating bubble with a live waveform appears.
4. Speak. Live text appears in the bubble and is inserted into the field.
5. Tap the bubble or triple-press again to stop.

## Install (build from source)

An APK release is planned; until then, build with Android Studio:

1. Clone this repository and open the folder in Android Studio. Let Gradle sync finish.
2. Connect your phone with USB debugging enabled, or use an emulator.
3. Press **Run**, or **Build > Build APK(s)** and install `app/build/outputs/apk/debug/app-debug.apk`.

### "Restricted setting" on Android 13+

Sideloaded apps that use accessibility are blocked by default on Android 13+. This is an Android security rule, not a bug:

1. Try enabling **Settings > Accessibility > Installed apps > Kural Dictation** once; dismiss the block dialog.
2. Long-press the app icon > **App info** > three-dot menu > **Allow restricted settings** > confirm with PIN/fingerprint.
3. Enable the accessibility service again.

Also set the app's battery usage to **Unrestricted** on Samsung/Xiaomi devices so the background service is not killed. For offline Tamil, download the Tamil offline speech pack in Gboard / system speech settings (~45 MB).

## Honest limitations

- **Tanglish** (mixed Tamil + English) is imperfect: recognition runs in one language at a time. Pure Tamil or pure English works best. An IndicConformer (AI4Bharat) engine is on the roadmap for true code-switching.
- The first two volume presses still change the volume; the third starts dictation. This is an Android constraint.
- Some apps block accessibility text insertion; Kural then copies text to the clipboard for manual paste.
- Play Store distribution of accessibility apps requires strict declaration review; sideloading always works.

## Roadmap

See [docs/roadmap.md](docs/roadmap.md). Highlights: signed APK releases, IndicConformer engine, more Indian languages, punctuation voice commands.

## Contributing

Issues and pull requests welcome — see [CONTRIBUTING.md](CONTRIBUTING.md). Tamil speakers testing on real devices are especially valuable: report phone model, Android version, what you said vs. what was typed.

## Privacy

Kural records only your voice, only while dictating, and stores no audio. See [docs/privacy.md](docs/privacy.md).

## License

MIT — see [LICENSE](LICENSE).
