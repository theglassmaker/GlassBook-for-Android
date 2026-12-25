# R8 is on for release (and fast) builds: shrinking and optimization, for speed.

# Names stay readable. Crash reports come as text from the app's own crash log,
# and an obfuscated trace would need the mapping file of that exact build to
# mean anything. The speed comes from optimization, not from renaming.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# The on-device engine (1.4, fast builds): GlassBook finds its glue by name,
# and the library's native code reads its config classes' fields by name.
-keep class com.glassbook.app.lab.** { *; }
-keep class com.k2fsa.sherpa.onnx.** { *; }

# Everything else is covered: the activity, the playback service and the two
# content providers are kept through the manifest; Media3, Coil and Haze ship
# their own rules; and GlassBook reads and writes JSON by hand with org.json,
# so nothing is found by reflection.
