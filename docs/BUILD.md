# Building MahaKey

[English overview](../README.md) · [راهنمای فارسی](../README.fa.md)

## Restore the speech assets

Start at the repository root with Python 3.10+. The helper downloads the pinned Android preview, verifies its SHA-256, then restores five models and two JNI libraries. It does not install the APK. To work offline, pass a local copy instead.

```sh
python tools/prepare_assets.py
# Offline alternative
python tools/prepare_assets.py path/to/MAHAKEY-v2.1.0-release.apk
```

This step replaces the two JNI libraries. Run it **before** compiling a custom Android bridge.

## Android

Use JDK 17, Android SDK platform 36 and Build Tools 35.0.0. Set `ANDROID_HOME` to the SDK directory. On Windows replace `./gradlew` with `.\gradlew.bat`.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Find the debug APK under `app/build/outputs/apk/debug/`. The public Gradle configuration leaves release signing to the builder. Keep private keys outside the checkout. A debug build may have a different certificate than the preview. Use a separate test device or emulator to avoid losing local settings.

**Optional native rebuild** · On Linux x86-64 with Rust 2024 edition support and Android NDK r27c, set `ANDROID_NDK_HOME` and run the following before Gradle.

```sh
rustup target add aarch64-linux-android x86_64-linux-android
bash tools/build-native.sh
```

Both targets use the Rust sources under `windows/tinyasr`. The included subset is used for library builds. Upstream development fixtures are omitted.

## Windows x64

Use PowerShell 7, the 64-bit .NET Framework 4.x compiler and WPF assemblies, and a GNU Rust toolchain. The preview build was tested with Rust 1.101.0 GNU. Use a clean checkout and run the commands from its root.

```powershell
rustup toolchain install stable-x86_64-pc-windows-gnu
$rust = rustup which --toolchain stable-x86_64-pc-windows-gnu rustc
./windows/build.ps1 -Rustc $rust
./release/MahaKey-Windows/Check.exe
./windows/installer/Build-Setup.ps1
```

The build pins the freshly compiled DLL digest in the generated widget source and checks each model against the manifest. The installer embeds a file inventory with hashes. Output goes to `release/MahaKey-Setup-0.1.3-x64.exe`. Different toolchains or rebuilds can produce different hashes.

The check executable tests Persian normalization and silence in all three recognition modes. For an optional UI integration test use `./windows/Test-Widget.ps1 -PersianWav sample.wav` after packaging, with a non-sensitive 16 kHz mono PCM16 recording containing «خورشید». Run in an isolated desktop session. For a manual test, disconnect the network and dictate a short sentence into a blank note on each device. Confirm cancel, copy and insertion separately.

## راهنمای ساخت

<div dir="rtl">

از ریشهٔ مخزن، اسکریپت آماده‌سازی مدل‌ها را با پایتون ۳٫۱۰ یا بالاتر اجرا کنید. اگر فایل اندروید را دارید، مسیرش را به اسکریپت بدهید تا بدون دانلود، هش فایل‌ها را بررسی کند. برای ساخت اندروید به جاوای ۱۷ و ابزارهای اندروید و برای ساخت ویندوز به پاورشل ۷، کامپایلر دات‌نت فریم‌ورک و نسخهٔ GNU راست نیاز دارید. دستورهای هر بخش را به ترتیب اجرا کنید. برای آزمون آفلاین، اینترنت را قطع کنید و یک جملهٔ غیرشخصی را در یادداشتی خالی وارد کنید. کلیدهای امضا را خارج از پروژه نگه دارید.

</div>
