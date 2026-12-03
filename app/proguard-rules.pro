# Activities, receivers and workers are kept through the manifest / WorkManager's own rules.
# RemoteViews calls framework methods by name (setBackgroundTintList…), which R8 never renames.
# Keep line numbers readable in crash traces.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
