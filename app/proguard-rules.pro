# PRISM release rules. Add keep rules next to the feature that needs them, with a comment.

# NewPipe Extractor (beta37): Rhino runs YouTube's player code and is reflective; time-ago patterns load by name.
-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn javax.script.**
-dontwarn java.beans.**
-dontwarn jdk.dynalink.**

# JSch (beta74, the SSH tunnel): it creates its ciphers, key exchanges and signatures from class names in its config.
-keep class com.jcraft.jsch.** { *; }
# Optional libraries JSch uses only when they're there (logging, Unix sockets, Kerberos, JNA).
-dontwarn org.apache.logging.log4j.**
-dontwarn org.slf4j.**
-dontwarn org.newsclub.net.unix.**
-dontwarn com.sun.jna.**
-dontwarn org.ietf.jgss.**
-dontwarn java.lang.System$Logger**
