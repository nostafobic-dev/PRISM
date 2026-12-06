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
