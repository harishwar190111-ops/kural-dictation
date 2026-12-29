# Changelog

All notable changes to Kural Dictation will be documented here.
Format follows Keep a Changelog; versions follow Semantic Versioning.

## [0.1.1] - 2026-12-29

### Fixed
- Spoken words no longer vanish: the latest partial result is kept and used when the final
  result comes back blank, and the bubble stays open until the final result arrives
- Recognizer language is checked before listening (API 33+); ta-IN is logged, a missing
  offline Tamil pack is reported in the bubble, and the session falls back to en-IN when the
  language is not usable. The saved language preference is never changed silently
- Listening restarts by itself on recoverable errors (no match, timeout, recognizer busy),
  capped at two restarts with a delay so the start beep cannot loop; the beep is muted while
  listening starts and the media volume is restored immediately after
- Text insertion is verified by re-reading the focused field; clipboard + paste is used when
  set-text is refused, and the bubble reports Typed or Copied
- Bubble tap / triple press again finishes the session and keeps what was heard instead of
  throwing it away

## [Unreleased]

### Planned
- Signed APK release on GitHub Releases
- Screenshots and demo video in README
- F-Droid metadata

## [0.1.0] - 2026-12-17

### Added
- Triple volume-press activation from any app
- Floating liquid-glass bubble with live waveform and live text
- Tamil and English (India) dictation via on-device Android SpeechRecognizer
- Accessibility text insertion with clipboard fallback
- Foreground service that runs only while dictation is ON; full stop when OFF
- Adaptive waveform launcher icon
