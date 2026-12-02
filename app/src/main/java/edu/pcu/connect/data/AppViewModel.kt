package edu.pcu.connect.data

import android.app.Application
import android.database.sqlite.SQLiteException
import android.util.Patterns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import edu.pcu.connect.model.AnnouncementCategory
import edu.pcu.connect.model.AppNotification
import edu.pcu.connect.model.ChatMessage
import edu.pcu.connect.model.CourseTeam
import edu.pcu.connect.model.CreatedTeam
import edu.pcu.connect.model.DeadlineItem
import edu.pcu.connect.model.NotificationLevel
import edu.pcu.connect.model.RequestStatus
import edu.pcu.connect.model.Role
import edu.pcu.connect.model.ScheduleItem
import edu.pcu.connect.model.ServiceOffice
import edu.pcu.connect.model.ServiceRequest
import edu.pcu.connect.model.User
import edu.pcu.connect.model.hasAcademicSchedule
import edu.pcu.connect.model.isStaff
import java.util.UUID
import edu.pcu.connect.ui.feed.CampusFeedPost
import edu.pcu.connect.ui.feed.FeedComment
import edu.pcu.connect.ui.feed.addComment
import edu.pcu.connect.ui.feed.incrementShare
import edu.pcu.connect.ui.feed.sampleCampusFeedPosts
import edu.pcu.connect.ui.feed.toggleLike
import edu.pcu.connect.ui.feed.vote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Result of a sign-in attempt, mirroring the brief's verification step. */
sealed class SignInResult {
    data object NoMatch : SignInResult()
    data class Verified(val user: User) : SignInResult()
    data class StorageError(val message: String) : SignInResult()
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val database = AppDatabase(application)

    // ----- Session -----
    var currentUser by mutableStateOf<User?>(null)
        private set

    var onboardingComplete by mutableStateOf(false)
        private set

    suspend fun signIn(email: String, password: String, chosenRole: Role): SignInResult {
        val normalizedEmail = email.trim().lowercase()
        val validEmail = Patterns.EMAIL_ADDRESS.matcher(normalizedEmail).matches() &&
            normalizedEmail.substringAfterLast('@') == "pcu.edu.ph"
        if (!validEmail || password.length < 6) {
            return SignInResult.NoMatch
        }

        return try {
            val account = withContext(Dispatchers.IO) {
                database.authenticateOrCreate(normalizedEmail, password, chosenRole)
            }
            if (account == null) {
                SignInResult.NoMatch
            } else {
                currentUser = account.user
                onboardingComplete = account.onboardingComplete &&
                    (!chosenRole.hasAcademicSchedule() || account.user.academicYear != null)
                SignInResult.Verified(account.user)
            }
        } catch (error: SQLiteException) {
            SignInResult.StorageError(error.localizedMessage ?: "The local database is unavailable.")
        }
    }

    suspend fun completeOnboarding(
        program: String,
        academicYear: Int?,
        emergencyContactName: String,
        emergencyContactPhone: String,
    ): Boolean {
        val user = currentUser ?: return false
        if (user.role.hasAcademicSchedule() && (academicYear == null || academicYear !in 1..4)) return false
        val saved = try {
            withContext(Dispatchers.IO) {
                database.saveProfile(user.email, program, academicYear, emergencyContactName, emergencyContactPhone)
            }
        } catch (_: SQLiteException) {
            false
        }
        if (!saved) return false
        currentUser = user.copy(
            program = program,
            academicYear = academicYear,
            yearOrPosition = if (user.role == Role.STUDENT) "Year $academicYear" else user.role.label,
            emergencyContactName = emergencyContactName,
            emergencyContactPhone = emergencyContactPhone,
        )
        onboardingComplete = true
        return true
    }

    fun signOut() {
        currentUser = null
        onboardingComplete = false
    }

    // ----- Campus Feed -----
    val feedPosts = mutableStateListOf<CampusFeedPost>()
    val serviceRequests = mutableStateListOf<ServiceRequest>()

    init {
        feedPosts.addAll(sampleCampusFeedPosts())
        val savedRequests = database.loadServiceRequests()
        if (savedRequests.isEmpty()) {
            val sampleRequest = ServiceRequest(
                trackingNumber = "REQ-10021",
                office = "Registrar",
                subject = "Correction of records",
                details = "My middle name is misspelled on my COR.",
                requestedBy = "Student",
                status = RequestStatus.UNDER_REVIEW,
                submittedAt = "Sept 3",
            )
            database.saveServiceRequest(sampleRequest)
            serviceRequests.add(sampleRequest)
        } else {
            serviceRequests.addAll(savedRequests)
        }
    }

    fun onLikePost(postId: String) {
        val index = feedPosts.indexOfFirst { it.id == postId }
        if (index >= 0) {
            feedPosts[index] = listOf(feedPosts[index]).toggleLike(postId).first()
        }
    }

    fun onSharePost(postId: String) {
        val index = feedPosts.indexOfFirst { it.id == postId }
        if (index >= 0) {
            feedPosts[index] = listOf(feedPosts[index]).incrementShare(postId).first()
        }
    }

    fun onVotePoll(postId: String, optionId: String) {
        val index = feedPosts.indexOfFirst { it.id == postId }
        if (index >= 0) {
            feedPosts[index] = listOf(feedPosts[index]).vote(postId, optionId).first()
        }
    }

    fun onAddComment(postId: String, text: String) {
        val index = feedPosts.indexOfFirst { it.id == postId }
        if (index >= 0) {
            val comment = FeedComment(
                id = "c-${System.currentTimeMillis()}",
                authorName = currentUser?.fullName ?: "PCU User",
                text = text,
                postedAt = "just now"
            )
            feedPosts[index] = listOf(feedPosts[index]).addComment(postId, comment).first()
        }
    }

    fun postAnnouncement(
        office: String,
        title: String,
        body: String,
        category: AnnouncementCategory,
        audience: String,
    ) {
        val newPost = CampusFeedPost.Announcement(
            id = "ann-${System.currentTimeMillis()}",
            authorName = office,
            authorRole = "Admin",
            postedAt = "Just now",
            title = title,
            body = body
        )
        feedPosts.add(0, newPost)

        pushNotification(
            title = if (category == AnnouncementCategory.EMERGENCY) "Emergency: $title" else title,
            body = "Posted by $office",
            level = when (category) {
                AnnouncementCategory.EMERGENCY -> NotificationLevel.EMERGENCY
                else -> NotificationLevel.IMPORTANT
            },
        )
    }

    // ----- Chat & Teams -----
    private val currentClasses: List<DemoClass>
        get() = currentUser?.let(::demoClassesFor).orEmpty()

    private val createdTeams = mutableStateListOf<CreatedTeam>().apply { addAll(database.loadTeams()) }

    val teams: List<CourseTeam>
        get() {
            val user = currentUser ?: return emptyList()
            val visibleTeams = createdTeams.filter { entry ->
                user.role == Role.ADMIN || user.role == Role.MODERATOR ||
                    (user.role == Role.FACULTY && entry.creatorNumber == user.universityNumber) ||
                    (entry.year == user.academicYear && programKey(entry.program) == programKey(user.program))
            }
            return visibleTeams.map { it.team } + currentClasses.map { it.team }
        }

    suspend fun createTeam(title: String, program: String, year: Int): String? {
        val creator = currentUser ?: return null
        val cleanTitle = title.trim()
        val cleanProgram = program.trim()
        if (!creator.role.isStaff() || cleanTitle.isEmpty() || cleanProgram.isEmpty() || year !in 1..4) return null

        val team = CourseTeam(
            id = UUID.randomUUID().toString(),
            code = "$cleanProgram · Year $year",
            title = cleanTitle,
            instructor = creator.fullName,
        )
        val entry = CreatedTeam(team, cleanProgram, year, creator.universityNumber)
        try {
            withContext(Dispatchers.IO) { database.saveTeam(entry) }
        } catch (_: SQLiteException) {
            return null
        }
        createdTeams.add(0, entry)
        return team.id
    }

    val messagesByTeam = androidx.compose.runtime.mutableStateMapOf(
        "t1" to mutableStateListOf(
            ChatMessage("m1", "t1", "Prof. R. Santos", true, "Reminder: normalization seatwork is due Friday.", "9:02 AM", pinned = true),
            ChatMessage("m2", "t1", "Angela T.", false, "Is the seatwork individual or by group?", "9:05 AM"),
            ChatMessage("m3", "t1", "Prof. R. Santos", true, "Individual, please.", "9:06 AM"),
        ),
        "t2" to mutableStateListOf(
            ChatMessage("m4", "t2", "Prof. L. Cruz", true, "Moved Thursday's session to the lab.", "8:00 AM"),
        ),
        "t3" to mutableStateListOf(
            ChatMessage("m5", "t3", "Prof. M. Reyes", true, "Reflection paper guide is in the shared drive.", "Yesterday"),
        ),
    )

    fun sendMessage(teamId: String, sender: String, isStaff: Boolean, body: String) {
        if (teams.none { it.id == teamId } || body.isBlank()) return
        val list = messagesByTeam.getOrPut(teamId) { mutableStateListOf() }
        list.add(
            ChatMessage(
                id = "m${System.currentTimeMillis()}", teamId = teamId,
                sender = sender, senderIsStaff = isStaff, body = body, time = "Just now",
            ),
        )
    }

    fun deleteMessage(teamId: String, messageId: String) {
        messagesByTeam[teamId]?.removeAll { it.id == messageId }
    }

    fun togglePin(teamId: String, messageId: String) {
        val list = messagesByTeam[teamId] ?: return
        val idx = list.indexOfFirst { it.id == messageId }
        if (idx >= 0) list[idx] = list[idx].copy(pinned = !list[idx].pinned)
    }

    // ----- Academic Dashboard -----
    val schedule: List<ScheduleItem>
        get() = currentClasses.map { it.schedule }

    val deadlines: List<DeadlineItem>
        get() = currentClasses.mapNotNull { it.deadline }

    // ----- Student Services Hub -----
    val offices = listOf(
        ServiceOffice("registrar", "Registrar", "Enrollment concerns, document requests, correction of records"),
        ServiceOffice("library", "Library", "Borrowing status, research assistance, book requests"),
        ServiceOffice("discipline", "Discipline Office", "Incident reports, appointment requests"),
        ServiceOffice("guidance", "Guidance and Counseling", "Consultations and referrals"),
        ServiceOffice("it", "IT Support", "Password resets, account concerns, technical issues"),
        ServiceOffice("finance", "Finance Office", "Billing, payment plans, receipts"),
    )

    fun submitServiceRequest(office: String, subject: String, details: String, requestedBy: String): String {
        val request = ServiceRequest(
            trackingNumber = "REQ-${System.currentTimeMillis()}",
            office = office,
            subject = subject,
            details = details,
            requestedBy = requestedBy,
            status = RequestStatus.RECEIVED,
            submittedAt = "Just now",
        )
        database.saveServiceRequest(request)
        serviceRequests.add(0, request)
        pushNotification(
            title = "Request ${request.trackingNumber} received",
            body = "$office has received your request.",
            level = NotificationLevel.GENERAL,
        )
        return request.trackingNumber
    }

    fun updateRequestStatus(trackingNumber: String, status: RequestStatus) {
        val idx = serviceRequests.indexOfFirst { it.trackingNumber == trackingNumber }
        if (idx < 0) return
        val updatedRequest = serviceRequests[idx].copy(status = status)
        database.updateServiceRequest(updatedRequest)
        serviceRequests[idx] = updatedRequest
        pushNotification(
            title = "Update on $trackingNumber",
            body = status.label,
            level = NotificationLevel.IMPORTANT,
        )
    }

    // ----- Notifications -----
    val notifications = mutableStateListOf(
        AppNotification("n1", "Welcome to PCU-Connect", "Your digital ID is now active.", NotificationLevel.GENERAL, "Yesterday", read = true),
    )

    private fun pushNotification(title: String, body: String, level: NotificationLevel) {
        notifications.add(0, AppNotification("n${notifications.size + 1}", title, body, level, "Just now"))
    }

    fun markNotificationRead(id: String) {
        val idx = notifications.indexOfFirst { it.id == id }
        if (idx >= 0) notifications[idx] = notifications[idx].copy(read = true)
    }

    override fun onCleared() {
        database.close()
        super.onCleared()
    }
}
