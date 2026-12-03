# Room creates each database by reflection on its generated *_Impl class. The app uses
# Room 3 (androidx.room3); WorkManager, pulled in by Glance, still uses Room 2
# (androidx.room). R8 drops the Room 2 generated class's constructor, and the app
# crashes at start in WorkManager's initializer. Keep both.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.room3.RoomDatabase { <init>(); }

# WorkManager also creates its InputMerger (OverwritingInputMerger) and each worker by
# reflection. Glance renders the home screen widget in a WorkManager worker; without these
# constructors the job fails and the widget stays on its loading view. WorkManager's own
# consumer rules don't keep them in this R8 setup, so keep them here.
-keep class * extends androidx.work.InputMerger { public <init>(); }
-keep class * extends androidx.work.ListenableWorker { public <init>(android.content.Context, androidx.work.WorkerParameters); }
