package com.example.teqmed.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

//Base de datos SQLite Room de TeqRuta.
//Soporta operación offline.

@Database(
    entities = [
        RolEntity::class,
        PermisoEntity::class,
        RolPermisoEntity::class,
        UsuarioEntity::class,
        VehiculoEntity::class,
        DestinoEntity::class,
        ParametroSistemaEntity::class,
        TrasladoEntity::class,
        PeajeEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(Conversores::class)
abstract class TeqRutaDatabase : RoomDatabase() {

    abstract fun rolDao(): RolDao
    abstract fun permisoDao(): PermisoDao
    abstract fun rolPermisoDao(): RolPermisoDao
    abstract fun usuarioDao(): UsuarioDao
    abstract fun vehiculoDao(): VehiculoDao
    abstract fun destinoDao(): DestinoDao
    abstract fun parametroSistemaDao(): ParametroSistemaDao
    abstract fun trasladoDao(): TrasladoDao
    abstract fun peajeDao(): PeajeDao

    companion object {
        @Volatile
        private var INSTANCE: TeqRutaDatabase? = null

        /**
         * Version 2: columna pendiente_sync en los maestros, para guardar sin conexion los
         * cambios del administrador y enviarlos despues. Conserva los datos del telefono
         * (incluidos los traslados que aun no se suben).
         */
        val MIGRACION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                for (tabla in listOf("usuarios", "vehiculos", "destinos", "parametros_sistema")) {
                    db.execSQL("ALTER TABLE $tabla ADD COLUMN pendiente_sync INTEGER NOT NULL DEFAULT 0")
                }
            }
        }

        /** Version 4: foto del peaje comprimida, para verla desde otros telefonos. */
        val MIGRACION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE peajes ADD COLUMN foto_base64 TEXT")
            }
        }

        /** Version 3: motivo de rechazo de una cuenta creada sin conexion (RUT o correo repetido). */
        val MIGRACION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE usuarios ADD COLUMN error_sync TEXT")
            }
        }

        fun getDatabase(context: Context): TeqRutaDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    TeqRutaDatabase::class.java,
                    "teqruta_local.db"
                )
                    .addMigrations(MIGRACION_1_2, MIGRACION_2_3, MIGRACION_3_4)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
