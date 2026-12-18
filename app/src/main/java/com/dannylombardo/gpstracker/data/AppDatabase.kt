package com.dannylombardo.gpstracker.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [Trip::class, RoutePoint::class, FuelUp::class, Car::class, OdometerReading::class, CarLease::class, CarExpense::class, Glovebox::class, Charge::class, TireSet::class, TireTread::class, Income::class, HouseholdDriver::class], version = 14, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun tripDao(): TripDao

    abstract fun fuelUpDao(): FuelUpDao

    abstract fun carDao(): CarDao

    abstract fun odometerDao(): OdometerDao

    abstract fun ownershipDao(): OwnershipDao

    abstract fun wave4Dao(): Wave4Dao

    companion object {
        /** Adds top speed and the "who was driving?" answer to trips. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trips ADD COLUMN topSpeedMetersPerSecond REAL")
                db.execSQL("ALTER TABLE trips ADD COLUMN isMine INTEGER")
            }
        }

        /** Adds fill-ups at the pump. Existing drives are untouched. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS fuel_ups (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "time INTEGER NOT NULL, " +
                        "litres REAL NOT NULL, " +
                        "pricePerLitre REAL NOT NULL, " +
                        "isFullTank INTEGER NOT NULL, " +
                        "stationName TEXT, " +
                        "latitude REAL, " +
                        "longitude REAL, " +
                        "tripId INTEGER)",
                )
            }
        }

        /** Adds cars. Every existing drive and fill-up moves into one starting car. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS cars (" +
                        "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "name TEXT NOT NULL)",
                )
                db.execSQL("INSERT INTO cars (id, name) VALUES (1, '${CarRepository.DEFAULT_NAME}')")
                db.execSQL("ALTER TABLE trips ADD COLUMN carId INTEGER")
                db.execSQL("ALTER TABLE fuel_ups ADD COLUMN carId INTEGER")
                db.execSQL("UPDATE trips SET carId = 1")
                db.execSQL("UPDATE fuel_ups SET carId = 1")
            }
        }

        /** Adds Recently deleted: a drive's bin date, null for every drive kept so far. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trips ADD COLUMN deletedAt INTEGER")
            }
        }

        /** Adds Recently deleted for fill-ups, the same way as for drives. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fuel_ups ADD COLUMN deletedAt INTEGER")
            }
        }

        /** Adds trips typed in by hand: where they went between and the route worked out for them. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trips ADD COLUMN isManual INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE trips ADD COLUMN fromPlace TEXT")
                db.execSQL("ALTER TABLE trips ADD COLUMN toPlace TEXT")
                db.execSQL("ALTER TABLE trips ADD COLUMN plannedRoute TEXT")
                db.execSQL("ALTER TABLE trips ADD COLUMN isRoundTrip INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Adds drives that weren't in any of your cars, which count towards nothing. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trips ADD COLUMN notMyCar INTEGER NOT NULL DEFAULT 0")
            }
        }

        /**
         * Before "Not my car" existed, "Someone else" was used for drives that weren't in
         * your car at all. Those older drives become "Not my car" so they stop counting
         * towards the car; "Someone else" drives from [NOT_MY_CAR_CUTOFF] on keep counting.
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "UPDATE trips SET notMyCar = 1 WHERE isMine = 0 AND notMyCar = 0 AND startTime < $NOT_MY_CAR_CUTOFF",
                )
            }
        }

        /** Adds the business logbook: each drive's purpose and the reason for a business drive. */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE trips ADD COLUMN purpose TEXT")
                db.execSQL("ALTER TABLE trips ADD COLUMN purposeNote TEXT")
            }
        }

        /** Adds an optional receipt photo to fill-ups: the name of its file in the app's private storage. */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE fuel_ups ADD COLUMN receiptFile TEXT")
            }
        }

        /**
         * Everything from the second wave in one step: tolls and parking on business drives,
         * the fuel grade on fill-ups, and odometer readings for the logbook. Existing rows
         * get nothing filled in.
         */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (sql in MIGRATION_11_12_SQL) db.execSQL(sql)
            }
        }

        /** The statements of [MIGRATION_11_12], kept apart so a test can check them against the entities. */
        val MIGRATION_11_12_SQL = listOf(
            "ALTER TABLE trips ADD COLUMN tollCost REAL",
            "ALTER TABLE trips ADD COLUMN parkingCost REAL",
            "ALTER TABLE fuel_ups ADD COLUMN grade TEXT",
            "CREATE TABLE IF NOT EXISTS `odometer_readings` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`carId` INTEGER NOT NULL, " +
                "`time` INTEGER NOT NULL, " +
                "`km` REAL NOT NULL)",
        )

        /**
         * The third wave in one step: "missed a fill-up before this" on fill-ups, and the
         * lease, running-cost and glovebox tables. Existing rows are untouched.
         */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (sql in MIGRATION_12_13_SQL) db.execSQL(sql)
            }
        }

        /** The statements of [MIGRATION_12_13], kept apart so a test can check them against the entities. */
        val MIGRATION_12_13_SQL = listOf(
            "ALTER TABLE fuel_ups ADD COLUMN missedBefore INTEGER NOT NULL DEFAULT 0",
            "CREATE TABLE IF NOT EXISTS `car_leases` (" +
                "`carId` INTEGER NOT NULL, `startTime` INTEGER NOT NULL, `endTime` INTEGER NOT NULL, " +
                "`yearlyKm` REAL NOT NULL, `feePerKm` REAL NOT NULL, `kmAtStart` REAL NOT NULL, PRIMARY KEY(`carId`))",
            "CREATE TABLE IF NOT EXISTS `car_expenses` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `carId` INTEGER NOT NULL, `category` TEXT NOT NULL, " +
                "`amount` REAL NOT NULL, `time` INTEGER NOT NULL, `monthly` INTEGER NOT NULL, `endTime` INTEGER, `note` TEXT)",
            "CREATE TABLE IF NOT EXISTS `glovebox` (" +
                "`carId` INTEGER NOT NULL, `insurer` TEXT, `policyNumber` TEXT, `insuranceRenewal` INTEGER, " +
                "`registrationExpiry` INTEGER, `licenceExpiry` INTEGER, `roadsideNumber` TEXT, `photos` TEXT, " +
                "`reminded` TEXT, PRIMARY KEY(`carId`))",
        )

        /**
         * The fourth wave in one step: what powers each car and its home electricity rate,
         * charges, tire sets and tread readings, driving income, and named household drivers.
         * Existing cars stay gas cars and existing drives keep their driver answer.
         */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (sql in MIGRATION_13_14_SQL) db.execSQL(sql)
            }
        }

        /** The statements of [MIGRATION_13_14], kept apart so a test can check them against the entities. */
        val MIGRATION_13_14_SQL = listOf(
            "ALTER TABLE cars ADD COLUMN powertrain TEXT",
            "ALTER TABLE cars ADD COLUMN homeRate REAL",
            "ALTER TABLE trips ADD COLUMN driverId INTEGER",
            "CREATE TABLE IF NOT EXISTS `charges` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `carId` INTEGER NOT NULL, " +
                "`time` INTEGER NOT NULL, `kwh` REAL NOT NULL, `cost` REAL NOT NULL, `atHome` INTEGER NOT NULL, `isFull` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `tire_sets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `carId` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL, `mountedSince` INTEGER, `kmBefore` REAL NOT NULL, `dotDate` TEXT, `storageNote` TEXT)",
            "CREATE TABLE IF NOT EXISTS `tire_treads` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `setId` INTEGER NOT NULL, " +
                "`time` INTEGER NOT NULL, `depthMm` REAL NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `incomes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `time` INTEGER NOT NULL, " +
                "`amount` REAL NOT NULL, `platform` TEXT)",
            "CREATE TABLE IF NOT EXISTS `household_drivers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)",
        )

        /** 8 Dec 2026, 18:47 UTC: when "Someone else" started meaning someone else in your car. */
        const val NOT_MY_CAR_CUTOFF = 1796755620000L

        /** A fresh install starts with one car, ready to rename. */
        private val seedFirstCar = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL("INSERT INTO cars (id, name) VALUES (1, '${CarRepository.DEFAULT_NAME}')")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "gps_tracker.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14)
                    .addCallback(seedFirstCar)
                    .build().also { instance = it }
            }
    }
}
