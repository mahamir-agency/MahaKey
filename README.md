<div align="center">

<img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="80" alt="MahaKey">

# MahaKey

**Offline voice typing in Persian and English**

English · [فارسی](README.fa.md) &nbsp; | &nbsp; [Downloads](https://github.com/mahamir-agency/MahaKey/releases/tag/preview-1) · [Build](docs/BUILD.md) · [Contribute](CONTRIBUTING.md)

</div>

Dictate a message from your Android keyboard or review a transcript in a floating Windows widget. Both apps run TinyASR on your device. The preview includes the speech models, so you can start in airplane mode.

<p align="center">
  <img width="46%" src="docs/windows-en.png" alt="MahaKey Windows in English with Record, Copy and Insert">
  <img width="46%" src="docs/windows-fa.png" alt="Persian right-to-left interface with the speech language set to English">
</p>

## Try the preview

| Platform | Download | Requirements | Signing |
| --- | --- | --- | --- |
| Android keyboard | [2.1.0 · APK](https://github.com/mahamir-agency/MahaKey/releases/download/preview-1/MAHAKEY-v2.1.0-release.apk) | Android 8+ · ARM64 or x86-64 | Test certificate |
| Windows widget | [0.1.3 · EXE](https://github.com/mahamir-agency/MahaKey/releases/download/preview-1/MahaKey-Setup-0.1.3-x64.exe) | Windows 10 or 11 · x64 | Unsigned |

These are evaluation builds. [Compare SHA-256 checksums](SHA256SUMS.txt) before installing. A matching digest verifies the file against this repository. It does not establish publisher identity.

### Android

1. Open MahaKey, tap **Open keyboard settings**, enable MahaKey and select it under **Choose keyboard**.
2. Grant microphone permission for dictation. Open a note and choose English or Persian.
3. Tap the turquoise microphone, speak a sentence and stop to review the text. The first use unpacks the models locally.

Type with eight layouts including Arabic, English, French, Hindi, Persian, Portuguese, Russian and Spanish. Voice input is available for English and Persian.

### Windows

1. Run the installer. Select a speech language in the dropdown. **FA / EN** changes the interface independently.
2. Click **Record**, speak, then stop. Review the result. **Insert** sends a single line to the target field. **Copy** preserves paragraphs.
3. Use the tray icon to reopen the widget, change startup at sign-in or exit. Save your text before exiting. Run the installer again to uninstall.

**Known issue** · The global shortcut can fail to bring the widget back. Use the tray icon or desktop shortcut. Test insertion in a blank note before using it in another app.

## What happens to the audio?

The microphone starts on request. The app processes speech locally without an account or a cloud transcription service. Android can download optional language packs over HTTPS when you request them. Android clipboard history can retain text locally. Windows **Copy** uses the system clipboard. Review [privacy and reporting](SECURITY.md) before testing with sensitive text.

## Inside the project

| Layer | Implementation |
| --- | --- |
| [Android](app/src/main/java/com/mahamir/mahakey) | Kotlin input method, keyboard layouts, Persian normalization and language packs |
| [Native bridge](native/tinyasr-jni) | JNI bindings between Android and the Rust recognizer |
| [Windows](windows) | C# WinForms, WinMM capture, local inference and a single-file installer |
| [Speech](windows/tinyasr) | [TinyASR](https://github.com/dkaraush/tinyasr), [model manifest](app/src/main/assets/models/MANIFEST.json) and Silero VAD |

Next priorities are reliable Windows shortcuts, production signing and more device coverage. [Report a reproducible issue](https://github.com/mahamir-agency/MahaKey/issues/new) with the platform, version and speech language.

MahaKey is released under [Apache 2.0](LICENSE). See [NOTICE](NOTICE) for third-party credits, including Telegram TinyASR, Silero and YODAS v3.
