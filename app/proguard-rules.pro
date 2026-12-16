# Keep crash reports readable without keeping application code unobfuscated.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Android entry points are also kept from the manifest; keep them explicit so a
# future manifest refactor cannot silently break launch or push delivery.
-keep class com.korazol.app.MainActivity { *; }
-keep class com.korazol.app.KoraMessagingService { *; }
