# Keep Xposed entry points & hooks
-keep class com.md3iconforge.app.xposed.** { *; }
-dontwarn de.robv.android.xposed.**

# Keep exported ContentProvider
-keep class com.md3iconforge.app.provider.IconContentProvider { *; }

# Keep AndroidSVG classes
-keep class com.caverock.androidsvg.** { *; }
