package app.practicepal.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        KvEntity::class, TopicStateEntity::class, SeenItemEntity::class, AttemptEntity::class,
        AnswerEntity::class, OutboxEntity::class, QuizEntity::class, ResultEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class PracticeDb : RoomDatabase() {
    abstract fun dao(): PracticeDao

    companion object {
        private var libraryLoaded = false

        /** Opens (creating if needed) an SQLCipher-encrypted database file. */
        fun open(context: Context, name: String, passphrase: ByteArray): PracticeDb {
            if (!libraryLoaded) {
                System.loadLibrary("sqlcipher")
                libraryLoaded = true
            }
            return Room.databaseBuilder(context.applicationContext, PracticeDb::class.java, "$name.db")
                .openHelperFactory(SupportOpenHelperFactory(passphrase))
                .build()
        }

        /** Unencrypted, in memory: only for JVM screenshot tests, where SQLCipher's native library is absent. */
        fun inMemory(context: Context): PracticeDb =
            Room.inMemoryDatabaseBuilder(context.applicationContext, PracticeDb::class.java)
                .allowMainThreadQueries()
                .build()
    }
}
