# Keep attributes required by Kotlin metadata, Room, Media3, and OkHttp.
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations

# Keep app model classes and Room database/entity/DAO types.
-keep class com.example.model.** { *; }
-keep class com.example.data.local.** { *; }

# Suppress missing-class warnings for optional TLS/annotation providers referenced by OkHttp.
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
