# Room creates each database by reflection on its generated *_Impl class. The app uses
# Room 3 (androidx.room3); WorkManager, pulled in by Glance, still uses Room 2
# (androidx.room). R8 drops the Room 2 generated class's constructor, and the app
# crashes at start in WorkManager's initializer. Keep both.
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * extends androidx.room3.RoomDatabase { <init>(); }
