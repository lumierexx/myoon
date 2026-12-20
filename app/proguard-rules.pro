# SPDX-License-Identifier: GPL-3.0-or-later
# Rhino (org.mozilla.javascript) is pulled in by NewPipe Extractor for
# signature deobfuscation. It loads classes reflectively, so keep it whole.
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**
# Optional desktop-only APIs referenced by Rhino.
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn java.beans.**

# NewPipe Extractor: "time ago" patterns are loaded by class name per locale.
-keep class org.schabi.newpipe.extractor.timeago.patterns.** { *; }
# protobuf-lite (YouTube request/response messages) reads message fields reflectively.
-keep class * extends com.google.protobuf.GeneratedMessageLite { <fields>; }
-dontwarn com.google.protobuf.**

# Volume normalization reads the loudness the YouTube player response already carries.
-keepclassmembers class org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor {
    com.grack.nanojson.JsonObject playerResponse;
}
