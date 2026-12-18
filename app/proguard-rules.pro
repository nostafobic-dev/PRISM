# QEFTO release rules. Add keep rules next to the feature that needs them, with a comment.

# NewPipe Extractor (beta37): Rhino runs YouTube's player code and is reflective; time-ago patterns load by name.
-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn javax.script.**
-dontwarn java.beans.**
-dontwarn jdk.dynalink.**

# LiteRT (beta77, photo albums): its Java side is called from native code by name.
-keep class org.tensorflow.lite.** { *; }
-dontwarn org.tensorflow.lite.**

# 2.0.0-rc1 (N-241, owner's item 13): R8 shrinks and optimizes the optimized and release builds. Names stay as they
# are (-dontobfuscate): QEFTO is open source, so renaming hides nothing, crash logs stay readable, and names stored
# on the phone (enum values in settings, WorkManager's worker classes) keep matching after an update.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# TDLib (QEFTO Cloud): its native code builds TdApi objects and reads their fields by class and field name.
-keep class org.drinkless.tdlib.** { *; }

# youtubedl-android and its FFmpeg: its Jackson mapping reads its own model classes by reflection; small, so kept whole.
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**
# It builds a Jackson ObjectMapper when it starts; Jackson looks parts of itself up by name, and this can't be tried
# here without a phone, so Jackson stays whole (about 1 MB).
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
# rc39 (N-313): it unpacks Python and FFmpeg with Apache Commons Compress, whose ExtraFieldUtils makes every zip extra
# field class (AsiExtraField, X5455_ExtendedTimestamp, …) by reflection (Class.newInstance). Without this R8 kept them
# as empty names with no constructor: "AsiExtraField is not a concrete class", and Analyze closed QEFTO whenever an
# archive had to be unpacked (since rc36's slimmer archives, on every phone). Checked on each optimized build
# (`checkEngineKeeps` in build.gradle.kts).
-keep class * implements org.apache.commons.compress.archivers.zip.ZipExtraField { <init>(); }

# NewPipe Extractor's YouTube protos (protobuf-lite): their fields are filled by name through reflection, so R8 must
# not drop or fold them.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }
-keep class org.schabi.newpipe.extractor.services.youtube.protos.** { *; }

# 2.0.1 part 4 (N-320): phone pairing by EC J-PAKE (HubPake.kt) rebuilds the other phone's zero-knowledge proofs with
# Bouncy Castle's package-private ECSchnorrZKP constructor, by reflection.
-keepclassmembers class org.bouncycastle.crypto.agreement.ecjpake.ECSchnorrZKP { <init>(org.bouncycastle.math.ec.ECPoint, java.math.BigInteger); }
