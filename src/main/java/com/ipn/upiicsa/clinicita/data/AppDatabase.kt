package com.ipn.upiicsa.clinicita.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PacienteEntity::class,
        DoctorEntity::class,
        ConsultorioEntity::class,
        CitaEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun pacienteDao(): PacienteDao
    abstract fun doctorDao(): DoctorDao
    abstract fun consultorioDao(): ConsultorioDao
    abstract fun citaDao(): CitaDao

    companion object {

        /**
         * Versión 1 -> 2: foto de perfil, check-in con GPS y bandera de sincronización.
         * Se usa una migración (en vez de borrar la base) para no perder los datos del usuario al actualizar la app.
         */
        val MIGRACION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE pacientes ADD COLUMN fotoRuta TEXT")
                db.execSQL("ALTER TABLE pacientes ADD COLUMN sincronizado INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE citas ADD COLUMN llegadaEn INTEGER")
                db.execSQL("ALTER TABLE citas ADD COLUMN llegadaLat REAL")
                db.execSQL("ALTER TABLE citas ADD COLUMN llegadaLng REAL")
                db.execSQL("ALTER TABLE citas ADD COLUMN sincronizado INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "clinicita_database"
                )
                    .addMigrations(MIGRACION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
