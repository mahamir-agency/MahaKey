# Keep the JNI bridge: method names are looked up by the native library.
-keep class com.mahamir.mahakey.speech.TinyAsrNative { *; }
# Input method service is instantiated by the system.
-keep class com.mahamir.mahakey.ime.MahakeyImeService { *; }
-keep class com.mahamir.mahakey.ui.KeyboardView { *; }
