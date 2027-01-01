# Line numbers help when a sideloaded build misbehaves.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# The manifest and AndroidX consumer rules keep the entry points.
-dontwarn com.millerfamily.bible.**
