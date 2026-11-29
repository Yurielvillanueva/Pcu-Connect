package edu.pcu.connect.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import edu.pcu.connect.model.AcademicProgram
import edu.pcu.connect.model.AppNotification
import edu.pcu.connect.model.ChatMessage
import edu.pcu.connect.model.CourseTeam
import edu.pcu.connect.model.NotificationLevel
import edu.pcu.connect.model.RequestStatus
import edu.pcu.connect.model.ServiceRequest
import edu.pcu.connect.model.StudentYearLevel
/** Stores user-created data locally so it remains available after app restarts. */
class AppDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(database: SQLiteDatabase) {
        database.execSQL(
            """
            CREATE TABLE custom_teams (
                id TEXT PRIMARY KEY,
                code TEXT NOT NULL,
                title TEXT NOT NULL,
                instructor TEXT NOT NULL,
                program TEXT NOT NULL,
                year_level TEXT NOT NULL
            )
            """.trimIndent(),
        )
        database.execSQL(
            """
            CREATE TABLE chat_messages (
                id TEXT PRIMARY KEY,
                team_id TEXT NOT NULL,
                sender TEXT NOT NULL,
                sender_is_staff INTEGER NOT NULL,
                body TEXT NOT NULL,
                message_time TEXT NOT NULL,
                pinned INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        database.execSQL(
            """
            CREATE TABLE service_requests (
                tracking_number TEXT PRIMARY KEY,
                office TEXT NOT NULL,
                subject TEXT NOT NULL,
                details TEXT NOT NULL,
                requested_by TEXT NOT NULL,
                status TEXT NOT NULL,
                submitted_at TEXT NOT NULL
            )
            """.trimIndent(),
        )
        database.execSQL(
            """
            CREATE TABLE notifications (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                body TEXT NOT NULL,
                level TEXT NOT NULL,
                notification_time TEXT NOT NULL,
                is_read INTEGER NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun saveTeam(team: CourseTeam) {
        writableDatabase.insertWithOnConflict(
            "custom_teams",
            null,
            ContentValues().apply {
                put("id", team.id)
                put("code", team.code)
                put("title", team.title)
                put("instructor", team.instructor)
                put("program", team.academicProgram.name)
                put("year_level", team.yearLevel.name)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun loadTeams(): List<CourseTeam> = readableDatabase.query(
        "custom_teams", null, null, null, null, null, null,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    CourseTeam(
                        id = cursor.string("id"),
                        code = cursor.string("code"),
                        title = cursor.string("title"),
                        instructor = cursor.string("instructor"),
                        academicProgram = AcademicProgram.valueOf(cursor.string("program")),
                        yearLevel = StudentYearLevel.valueOf(cursor.string("year_level")),
                    ),
                )
            }
        }
    }

    fun saveMessage(message: ChatMessage) {
        writableDatabase.insertWithOnConflict(
            "chat_messages",
            null,
            ContentValues().apply {
                put("id", message.id)
                put("team_id", message.teamId)
                put("sender", message.sender)
                put("sender_is_staff", message.senderIsStaff.asInt())
                put("body", message.body)
                put("message_time", message.time)
                put("pinned", message.pinned.asInt())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun deleteMessage(messageId: String) {
        writableDatabase.delete("chat_messages", "id = ?", arrayOf(messageId))
    }

    fun loadMessages(): List<ChatMessage> = readableDatabase.query(
        "chat_messages", null, null, null, null, null, null,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    ChatMessage(
                        id = cursor.string("id"),
                        teamId = cursor.string("team_id"),
                        sender = cursor.string("sender"),
                        senderIsStaff = cursor.int("sender_is_staff") == 1,
                        body = cursor.string("body"),
                        time = cursor.string("message_time"),
                        pinned = cursor.int("pinned") == 1,
                    ),
                )
            }
        }
    }

    fun saveRequest(request: ServiceRequest) {
        writableDatabase.insertWithOnConflict(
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
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun loadRequests(): List<ServiceRequest> = readableDatabase.query(
        "service_requests", null, null, null, null, null, null,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    ServiceRequest(
                        trackingNumber = cursor.string("tracking_number"),
                        office = cursor.string("office"),
                        subject = cursor.string("subject"),
                        details = cursor.string("details"),
                        requestedBy = cursor.string("requested_by"),
                        status = RequestStatus.valueOf(cursor.string("status")),
                        submittedAt = cursor.string("submitted_at"),
                    ),
                )
            }
        }
    }

    fun saveNotification(notification: AppNotification) {
        writableDatabase.insertWithOnConflict(
            "notifications",
            null,
            ContentValues().apply {
                put("id", notification.id)
                put("title", notification.title)
                put("body", notification.body)
                put("level", notification.level.name)
                put("notification_time", notification.time)
                put("is_read", notification.read.asInt())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
    }

    fun loadNotifications(): List<AppNotification> = readableDatabase.query(
        "notifications", null, null, null, null, null, null,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    AppNotification(
                        id = cursor.string("id"),
                        title = cursor.string("title"),
                        body = cursor.string("body"),
                        level = NotificationLevel.valueOf(cursor.string("level")),
                        time = cursor.string("notification_time"),
                        read = cursor.int("is_read") == 1,
                    ),
                )
            }
        }
    }

    private fun android.database.Cursor.string(columnName: String): String =
        getString(getColumnIndexOrThrow(columnName))

    private fun android.database.Cursor.int(columnName: String): Int =
        getInt(getColumnIndexOrThrow(columnName))

    private fun Boolean.asInt() = if (this) 1 else 0

    private companion object {
        const val DATABASE_NAME = "pcu_connect.db"
        const val DATABASE_VERSION = 1
    }
}
