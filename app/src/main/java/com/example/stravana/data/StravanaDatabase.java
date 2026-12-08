package com.example.stravana.data;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverter;
import androidx.room.TypeConverters;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.example.stravana.model.Activity;
import com.example.stravana.model.ActivityType;
import com.example.stravana.model.FollowEdge;
import com.example.stravana.model.LeaderboardEntry;
import com.example.stravana.model.Segment;
import com.example.stravana.model.TrackPoint;

/**
 * Room database: the single source of truth for activities, track points,
 * segments, follow edges, and leaderboard results.
 */
@Database(
        entities = {
                Activity.class,
                TrackPoint.class,
                Segment.class,
                LeaderboardEntry.class,
                FollowEdge.class
        },
        version = 5,
        exportSchema = false
)
@TypeConverters(StravanaDatabase.Converters.class)
public abstract class StravanaDatabase extends RoomDatabase {

    private static volatile StravanaDatabase INSTANCE;

    public static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS `follow_edges` ("
                    + "`followerId` TEXT NOT NULL, "
                    + "`followeeId` TEXT NOT NULL, "
                    + "`createdAt` INTEGER NOT NULL, "
                    + "PRIMARY KEY(`followerId`, `followeeId`))");
            database.execSQL("ALTER TABLE `segments` ADD COLUMN `waypointsJson` TEXT");
        }
    };

    public abstract ActivityDao activityDao();

    public abstract TrackPointDao trackPointDao();

    public abstract SegmentDao segmentDao();

    public abstract LeaderboardDao leaderboardDao();

    public abstract FollowDao followDao();

    /** Process-wide singleton; the service and the UI share one instance. */
    public static StravanaDatabase get(Context context) {
        if (INSTANCE == null) {
            synchronized (StravanaDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    StravanaDatabase.class,
                                    "stravana.db")
                            .addMigrations(MIGRATION_4_5)
                            .fallbackToDestructiveMigration()
                            .build();
                }
            }
        }
        return INSTANCE;
    }

    /** Room converter for the {@link ActivityType} enum. */
    public static class Converters {

        @TypeConverter
        public static String fromActivityType(ActivityType type) {
            return type == null ? null : type.name();
        }

        @TypeConverter
        public static ActivityType toActivityType(@NonNull String value) {
            return ActivityType.fromName(value);
        }
    }
}
