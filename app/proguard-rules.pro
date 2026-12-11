# PRISM release rules. Add keep rules next to the feature that needs them, with a comment.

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
# are (-dontobfuscate): PRISM is open source, so renaming hides nothing, crash logs stay readable, and names stored
# on the phone (enum values in settings, WorkManager's worker classes) keep matching after an update.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# TDLib (PRISM Cloud): its native code builds TdApi objects and reads their fields by class and field name.
-keep class org.drinkless.tdlib.** { *; }

# youtubedl-android and its FFmpeg: its Jackson mapping reads its own model classes by reflection; small, so kept whole.
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**
# It builds a Jackson ObjectMapper when it starts; Jackson looks parts of itself up by name, and this can't be tried
# here without a phone, so Jackson stays whole (about 1 MB).
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**

# NewPipe Extractor's YouTube protos (protobuf-lite): their fields are filled by name through reflection, so R8 must
# not drop or fold them.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }
-keep class org.schabi.newpipe.extractor.services.youtube.protos.** { *; }
