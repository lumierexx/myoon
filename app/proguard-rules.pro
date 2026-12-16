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
