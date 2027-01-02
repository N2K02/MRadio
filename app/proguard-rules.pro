# MRadio uses no reflection; R8's defaults plus the rules bundled with
# AndroidX/Compose are enough. Keep line numbers so crash stack traces stay readable.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Original Rust PCM engine ABI.
-keep class com.mradio.app.NativePcm { *; }

-keep class com.mradio.app.NativePlaylist { *; }
-keep class com.mradio.app.DirectoryRecords { *; }
-keep class com.mradio.app.DirectoryRecords$Companion { *; }

-keep class com.mradio.app.NativeListeningModel { *; }
-keep class com.mradio.app.NativeStationIndex { *; }
