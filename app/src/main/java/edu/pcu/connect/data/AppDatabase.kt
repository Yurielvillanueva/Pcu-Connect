package edu.pcu.connect.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import edu.pcu.connect.model.RequestStatus
import edu.pcu.connect.model.Role
import edu.pcu.connect.model.ServiceRequest
import edu.pcu.connect.model.User
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class SavedAccount(
    val user: User,
    val onboardingComplete: Boolean,
)
class AppDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE accounts (
                email TEXT PRIMARY KEY NOT NULL,
                full_name TEXT NOT NULL,
                password_salt BLOB NOT NULL,
                password_hash BLOB NOT NULL,
                university_number TEXT NOT NULL UNIQUE,
                role TEXT NOT NULL,
                program TEXT NOT NULL DEFAULT '',
                emergency_contact TEXT NOT NULL DEFAULT '',
                emergency_contact_name TEXT NOT NULL DEFAULT '',
                emergency_contact_phone TEXT NOT NULL DEFAULT '',
                onboarding_complete INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE service_requests (
                tracking_number TEXT PRIMARY KEY NOT NULL,
                office TEXT NOT NULL,
                subject TEXT NOT NULL,
                details TEXT NOT NULL,
                requested_by TEXT NOT NULL,
                status TEXT NOT NULL,
                submitted_at TEXT NOT NULL
            )
            """.trimIndent(),
        )
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE accounts ADD COLUMN emergency_contact_name TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE accounts ADD COLUMN emergency_contact_phone TEXT NOT NULL DEFAULT ''")
            db.execSQL(
                "UPDATE accounts SET emergency_contact_phone = emergency_contact WHERE emergency_contact <> ''",
            )
        }
    }
    fun authenticateOrCreate(email: String, password: String, role: Role): SavedAccount? {
        val normalizedEmail = email.lowercase()
        val db = writableDatabase
        var savedAccount: SavedAccount? = null
        db.beginTransaction()
        try {
            val existingAccount = db.query(
                "accounts",
                arrayOf(
                    "full_name",
                    "password_salt",
                    "password_hash",
                    "university_number",
                    "program",
                    "emergency_contact_name",
                    "emergency_contact_phone",
                    "onboarding_complete",
                ),
                "email = ?",
                arrayOf(normalizedEmail),
                null,
                null,
                null,
            ).use { cursor ->
                if (!cursor.moveToFirst()) {
                    null
                } else {
                    ExistingAccount(
                        fullName = cursor.getString(0),
                        passwordSalt = cursor.getBlob(1),
                        passwordHash = cursor.getBlob(2),
                        universityNumber = cursor.getString(3),
                        program = cursor.getString(4),
                        emergencyContactName = cursor.getString(5),
                        emergencyContactPhone = cursor.getString(6),
                        onboardingComplete = cursor.getInt(7) == 1,
                    )
                }
            }

            if (existingAccount == null) {
                val fullName = displayNameFromEmail(normalizedEmail)
                val salt = ByteArray(SALT_LENGTH).also(SecureRandom()::nextBytes)
                val newUser = User(
                    fullName = fullName,
                    email = normalizedEmail,
                    universityNumber = "PCU-${SecureRandom().nextInt(900_000) + 100_000}",
                    role = role,
                    program = "",
                    yearOrPosition = role.label,
                    validity = "S.Y. 2026-2027",
                )
                val values = ContentValues().apply {
                    put("email", normalizedEmail)
                    put("full_name", fullName)
                    put("password_salt", salt)
                    put("password_hash", derivePasswordHash(password, salt))
                    put("university_number", newUser.universityNumber)
                    put("role", role.name)
                }
                db.insertOrThrow("accounts", null, values)
                savedAccount = SavedAccount(newUser, onboardingComplete = false)
            } else if (MessageDigest.isEqual(
                    existingAccount.passwordHash,
                    derivePasswordHash(password, existingAccount.passwordSalt),
                )
            ) {
                db.update(
                    "accounts",
                    ContentValues().apply { put("role", role.name) },
                    "email = ?",
                    arrayOf(normalizedEmail),
                )
                savedAccount = SavedAccount(
                    user = User(
                        fullName = existingAccount.fullName,
                        email = normalizedEmail,
                        universityNumber = existingAccount.universityNumber,
                        role = role,
                        program = existingAccount.program,
                        yearOrPosition = role.label,
                        validity = "S.Y. 2026-2027",
                        emergencyContactName = existingAccount.emergencyContactName,
                        emergencyContactPhone = existingAccount.emergencyContactPhone,
                    ),
                    onboardingComplete = existingAccount.onboardingComplete,
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return savedAccount
    }

    fun saveProfile(
        email: String,
        program: String,
        emergencyContactName: String,
        emergencyContactPhone: String,
    ): Boolean {
        return writableDatabase.update(
            "accounts",
            ContentValues().apply {
                put("program", program)
                put("emergency_contact_name", emergencyContactName)
                put("emergency_contact_phone", emergencyContactPhone)
                put("onboarding_complete", 1)
            },
            "email = ?",
            arrayOf(email.lowercase()),
        ) == 1
    }

    fun loadServiceRequests(): List<ServiceRequest> =
        readableDatabase.query(
            "service_requests",
            arrayOf("tracking_number", "office", "subject", "details", "requested_by", "status", "submitted_at"),
            null,
            null,
            null,
            null,
            "rowid DESC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        ServiceRequest(
                            trackingNumber = cursor.getString(0),
                            office = cursor.getString(1),
                            subject = cursor.getString(2),
                            details = cursor.getString(3),
                            requestedBy = cursor.getString(4),
                            status = RequestStatus.valueOf(cursor.getString(5)),
                            submittedAt = cursor.getString(6),
                        ),
                    )
                }
            }
        }

    fun saveServiceRequest(request: ServiceRequest) {
        writableDatabase.insertOrThrow(
            "service_requests",
            null,
            ContentValues().apply {
                put("tracking_number", request.trackingNumber)
                put("office", request.office)
                put("subject", request.subject)
                put("details", request.details)
                put("requested_by", request.requestedBy)
                put("status", request.status.name)
                put("submitted_at", request.submittedAt)
            },
        )
    }

    fun updateServiceRequest(request: ServiceRequest) {
        writableDatabase.update(
            "service_requests",
            ContentValues().apply { put("status", request.status.name) },
            "tracking_number = ?",
            arrayOf(request.trackingNumber),
        )
    }

    private data class ExistingAccount(
        val fullName: String,
        val passwordSalt: ByteArray,
        val passwordHash: ByteArray,
        val universityNumber: String,
        val program: String,
        val emergencyContactName: String,
        val emergencyContactPhone: String,
        val onboardingComplete: Boolean,
    )

    private fun displayNameFromEmail(email: String): String =
        email.substringBefore("@")
            .replace('.', ' ')
            .split(' ')
            .filter(String::isNotBlank)
            .joinToString(" ") { part -> part.replaceFirstChar(Char::uppercaseChar) }
            .ifBlank { "PCU User" }

    private fun derivePasswordHash(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, HASH_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private companion object {
        const val DATABASE_NAME = "pcu_connect.db"
        const val DATABASE_VERSION = 2
        const val SALT_LENGTH = 16
        const val PBKDF2_ITERATIONS = 120_000
        const val HASH_LENGTH_BITS = 256
    }
}
