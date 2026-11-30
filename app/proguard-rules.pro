# Moviyan — R8 rules for the GitHub release build.
# Keep the file/line info so crash reports from the release APK stay readable.

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ------------------------------------------------------------------ #
# kotlinx.serialization                                              #
# ------------------------------------------------------------------ #
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-dontnote kotlinx.serialization.**

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Our @Serializable models and their generated serializers.
-keep,includedescriptorclasses class com.aliedu.app.moviyan.**$$serializer { *; }
-keepclassmembers class com.aliedu.app.moviyan.** {
    *** Companion;
}
-keepclasseswithmembers class com.aliedu.app.moviyan.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ------------------------------------------------------------------ #
# Room                                                               #
# ------------------------------------------------------------------ #
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# ------------------------------------------------------------------ #
# Networking                                                         #
# ------------------------------------------------------------------ #
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn org.chromium.net.**
-dontwarn org.jsoup.**

# ------------------------------------------------------------------ #
# Media3 / ExoPlayer                                                 #
# ------------------------------------------------------------------ #
-dontwarn androidx.media3.**

# Coil decodes through reflection on a couple of helpers.
-dontwarn coil3.**
