package edu.pcu.connect.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import edu.pcu.connect.model.AnnouncementCategory
import edu.pcu.connect.model.AcademicProgram
import edu.pcu.connect.model.AnnouncementComment
import edu.pcu.connect.model.AnnouncementPoll
import edu.pcu.connect.model.AppNotification
import edu.pcu.connect.model.ChatMessage
import edu.pcu.connect.model.CourseTeam
import edu.pcu.connect.model.DeadlineItem
import edu.pcu.connect.model.NotificationLevel
import edu.pcu.connect.model.PollOption
import edu.pcu.connect.model.RequestStatus
import edu.pcu.connect.model.Role
import edu.pcu.connect.model.ScheduleItem
import edu.pcu.connect.model.ServiceOffice
import edu.pcu.connect.model.ServiceRequest
import edu.pcu.connect.model.StudentYearLevel
import edu.pcu.connect.model.User
import edu.pcu.connect.ui.feed.CampusFeedPost
import edu.pcu.connect.ui.feed.FeedComment
import edu.pcu.connect.ui.feed.addComment
import edu.pcu.connect.ui.feed.incrementShare
import edu.pcu.connect.ui.feed.sampleCampusFeedPosts
import edu.pcu.connect.ui.feed.toggleLike
import edu.pcu.connect.ui.feed.vote
import kotlin.random.Random

/** Result of a sign-in attempt, mirroring the brief's verification step. */
sealed class SignInResult {
    data object NoMatch : SignInResult()
    data class Verified(val user: User) : SignInResult()
}

private data class CourseTemplate(
    val number: String,
    val title: String,
    val instructor: String,
)

class AppViewModel(private val database: AppDatabase) : ViewModel() {

    // ----- Session -----
    var currentUser by mutableStateOf<User?>(null)
        private set

    var onboardingComplete by mutableStateOf(false)
        private set

    fun signIn(
        email: String,
        password: String,
        chosenRole: Role,
        academicProgram: AcademicProgram = AcademicProgram.BSIT,
        studentYearLevel: StudentYearLevel = StudentYearLevel.THIRD,
    ): SignInResult {
        val normalizedEmail = email.trim()
        val validDomain = normalizedEmail.substringBefore("@", "").isNotBlank() &&
            normalizedEmail.endsWith("@pcu.edu.ph", ignoreCase = true)
        val validPassword = password.length >= 6
        if (!validDomain || !validPassword) return SignInResult.NoMatch

        val handle = normalizedEmail.substringBefore("@").replace(".", " ").trim()
        val displayName = if (handle.isNotBlank()) {
            handle.split(" ").joinToString(" ") { part ->
                part.replaceFirstChar { it.uppercaseChar() }
            }
        } else "PCU User"

        val selectedYear = studentYearLevel.takeIf { chosenRole == Role.STUDENT }
        val selectedProgram = academicProgram.takeIf {
            chosenRole == Role.STUDENT || chosenRole == Role.FACULTY
        }
        val user = User(
            fullName = displayName,
            email = normalizedEmail,
            universityNumber = "PCU-" + (100000 + Random.nextInt(899999)),
            role = chosenRole,
            program = when (chosenRole) {
                Role.STUDENT -> "${selectedProgram?.label} - ${selectedYear?.label}"
                Role.FACULTY -> "College of ${selectedProgram?.label}"
                Role.ADMIN -> "Office of the Registrar"
                Role.MODERATOR -> "Office of Student Affairs"
            },
            yearOrPosition = selectedYear?.label ?: chosenRole.label,
            validity = "S.Y. 2026-2027",
            studentYearLevel = selectedYear,
            academicProgram = selectedProgram,
        )
        currentUser = user
        refreshStoredMessages()
        loadTeamsFor(selectedProgram, selectedYear, chosenRole)
        return SignInResult.Verified(user)
    }

    fun completeOnboarding() {
        onboardingComplete = true
    }

    fun signOut() {
        currentUser = null
        onboardingComplete = false
    }

    // ----- Campus Feed -----
    val feedPosts = mutableStateListOf<CampusFeedPost>()

    init {
        feedPosts.addAll(sampleCampusFeedPosts())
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
    val teams = mutableStateListOf<CourseTeam>()
    private val customTeams = mutableStateListOf<CourseTeam>()

    private fun loadTeamsFor(
        program: AcademicProgram?,
        yearLevel: StudentYearLevel?,
        role: Role,
    ) {
        teams.clear()
        if (role == Role.STUDENT && program != null && yearLevel != null) {
            // A student sees only the teams for their selected program and section.
            teams.addAll(defaultTeamsFor(program, yearLevel))
            teams.addAll(customTeams.filter { it.academicProgram == program && it.yearLevel == yearLevel })
        } else if (role == Role.FACULTY && program != null) {
            // Faculty belong to one selected program, but can work with that
            // program's classes from first through fourth year.
            StudentYearLevel.entries.forEach { facultyYear ->
                teams.addAll(defaultTeamsFor(program, facultyYear))
            }
            teams.addAll(customTeams.filter { it.academicProgram == program })
        } else {
            // Admins and moderators manage teams across programs.
            AcademicProgram.entries.forEach { staffProgram ->
                StudentYearLevel.entries.forEach { staffYear ->
                    teams.addAll(defaultTeamsFor(staffProgram, staffYear))
                }
            }
            teams.addAll(customTeams)
        }
        // A chat can be opened from any generated team.  Make its backing list
        // available before the screen is composed so students can both see the
        // welcome posts and send their own message for their selected year.
        teams.forEach(::ensureMessageList)
    }

    private fun defaultTeamsFor(program: AcademicProgram, yearLevel: StudentYearLevel): List<CourseTeam> {
        val courseYear = yearLevel.ordinal + 1
        val courses = when (program) {
            AcademicProgram.BSIT -> listOf(
                CourseTemplate("03", "Database Systems", "Prof. R. Santos"),
                CourseTemplate("10", "Systems Integration", "Prof. L. Cruz"),
                CourseTemplate("15", "Web Development", "Prof. M. Reyes"),
            )
            AcademicProgram.BSMA -> listOf(
                CourseTemplate("03", "Cost Accounting", "Prof. A. Reyes"),
                CourseTemplate("10", "Management Accounting", "Prof. C. Santos"),
                CourseTemplate("15", "Financial Management", "Prof. M. Cruz"),
            )
            AcademicProgram.BSA -> listOf(
                CourseTemplate("03", "Intermediate Accounting", "Prof. D. Santos"),
                CourseTemplate("10", "Auditing Principles", "Prof. L. Reyes"),
                CourseTemplate("15", "Income Taxation", "Prof. J. Cruz"),
            )
            AcademicProgram.BSBA -> listOf(
                CourseTemplate("03", "Marketing Management", "Prof. E. Santos"),
                CourseTemplate("10", "Operations Management", "Prof. N. Reyes"),
                CourseTemplate("15", "Human Resource Management", "Prof. V. Cruz"),
            )
            AcademicProgram.BSED -> listOf(
                CourseTemplate("03", "Principles of Teaching", "Prof. G. Santos"),
                CourseTemplate("10", "Curriculum Development", "Prof. P. Reyes"),
                CourseTemplate("15", "Assessment of Learning", "Prof. H. Cruz"),
            )
        }
        return courses.mapIndexed { index, course ->
            CourseTeam(
                id = "default-${program.name.lowercase()}-${yearLevel.name.lowercase()}-${index + 1}",
                code = "${program.label} ${yearLevel.teamSection} - ${program.subjectPrefix} $courseYear${course.number}",
                title = course.title,
                instructor = course.instructor,
                academicProgram = program,
                yearLevel = yearLevel,
                unreadCount = if (index == 0) 3 else if (index == 2) 1 else 0,
            )
        }
    }

    fun createTeam(program: AcademicProgram, yearLevel: StudentYearLevel, title: String) {
        val creator = currentUser ?: return
        if (creator.role == Role.STUDENT || title.isBlank()) return
        // Faculty may create and manage teams only for the program selected at sign-in.
        if (creator.role == Role.FACULTY && creator.academicProgram != program) return

        val courseYear = yearLevel.ordinal + 1
        val existingForProgram = customTeams.count {
            it.academicProgram == program && it.yearLevel == yearLevel
        }
        val team = CourseTeam(
            id = "custom-${System.currentTimeMillis()}",
            code = "${program.label} ${yearLevel.teamSection} - ${program.subjectPrefix} $courseYear${90 + existingForProgram}",
            title = title.trim(),
            instructor = creator.fullName,
            academicProgram = program,
            yearLevel = yearLevel,
        )
        customTeams.add(team)
        messagesByTeam[team.id] = mutableStateListOf()
        database.saveTeam(team)
        teams.add(0, team)
    }

    val messagesByTeam = mutableStateMapOf(
        "default-bsit-second-1" to mutableStateListOf(
            ChatMessage("m1", "default-bsit-second-1", "Prof. R. Santos", true, "Reminder: normalization seatwork is due Friday.", "9:02 AM", pinned = true),
            ChatMessage("m2", "default-bsit-second-1", "Angela T.", false, "Is the seatwork individual or by group?", "9:05 AM"),
            ChatMessage("m3", "default-bsit-second-1", "Prof. R. Santos", true, "Individual, please.", "9:06 AM"),
        ),
        "default-bsit-second-2" to mutableStateListOf(
            ChatMessage("m4", "default-bsit-second-2", "Prof. L. Cruz", true, "Moved Thursday's session to the lab.", "8:00 AM"),
        ),
        "default-bsit-second-3" to mutableStateListOf(
            ChatMessage("m5", "default-bsit-second-3", "Prof. M. Reyes", true, "Reflection paper guide is in the shared drive.", "Yesterday"),
        ),
    )

    private fun ensureMessageList(team: CourseTeam) {
        if (messagesByTeam.containsKey(team.id)) return

        val welcomeMessages = when (team.unreadCount) {
            3 -> listOf(
                "Welcome to ${team.title}. Class announcements will be posted here.",
                "Please check the course materials before our next meeting.",
                "Use this chat for questions related to ${team.title}.",
            )
            1 -> listOf("Course updates for ${team.title} will be posted here.")
            else -> emptyList()
        }
        val seededMessages = welcomeMessages.mapIndexed { index, body ->
            ChatMessage(
                id = "seed-${team.id}-${index + 1}",
                teamId = team.id,
                sender = team.instructor,
                senderIsStaff = true,
                body = body,
                time = if (index == 0) "9:00 AM" else "9:0${index} AM",
                pinned = index == 0 && team.unreadCount == 3,
            )
        }
        messagesByTeam[team.id] = mutableStateListOf<ChatMessage>().also { it.addAll(seededMessages) }
    }

    private fun refreshStoredMessages() {
        database.loadMessages().forEach { message ->
            val messages = messagesByTeam.getOrPut(message.teamId) { mutableStateListOf() }
            val existingIndex = messages.indexOfFirst { it.id == message.id }
            if (existingIndex >= 0) messages[existingIndex] = message else messages.add(message)
        }
    }

    /** Returns a live list so an opened chat always observes newly loaded messages. */
    fun messagesForTeam(teamId: String) =
        messagesByTeam.getOrPut(teamId) { mutableStateListOf() }

    init {
        customTeams.addAll(database.loadTeams())
        refreshStoredMessages()
    }

    fun sendMessage(teamId: String, sender: String, isStaff: Boolean, body: String) {
        // Default teams are generated from the student's program and year, so
        // they may not have a stored list yet.  Creating it here prevents a
        // student's first message from being silently discarded.
        val list = messagesForTeam(teamId)
        val message = ChatMessage(
            id = "m${System.currentTimeMillis()}", teamId = teamId,
            sender = sender, senderIsStaff = isStaff, body = body, time = "Just now",
        )
        list.add(message)
        database.saveMessage(message)
    }

    fun deleteMessage(teamId: String, messageId: String) {
        messagesByTeam[teamId]?.removeAll { it.id == messageId }
        database.deleteMessage(messageId)
    }

    fun togglePin(teamId: String, messageId: String) {
        val list = messagesByTeam[teamId] ?: return
        val idx = list.indexOfFirst { it.id == messageId }
        if (idx >= 0) {
            list[idx] = list[idx].copy(pinned = !list[idx].pinned)
            database.saveMessage(list[idx])
        }
    }

    // ----- Academic Dashboard -----
    val schedule = listOf(
        ScheduleItem("IT 203", "Database Systems", "8:00 - 9:30 AM", "Rm 301", "Prof. R. Santos", "Today"),
        ScheduleItem("IT 210", "Systems Integration", "10:00 - 11:30 AM", "Lab 2", "Prof. L. Cruz", "Today"),
        ScheduleItem("GE 5", "Life and Works of Rizal", "1:00 - 2:30 PM", "Rm 214", "Prof. M. Reyes", "Today"),
    )

    val deadlines = listOf(
        DeadlineItem("Normalization seatwork", "IT 203", "Fri, Sept 11"),
        DeadlineItem("Systems proposal draft", "IT 210", "Mon, Sept 14"),
        DeadlineItem("Reflection paper", "GE 5", "Wed, Sept 16"),
    )

    // ----- Student Services Hub -----
    val offices = listOf(
        ServiceOffice("registrar", "Registrar", "Enrollment concerns, document requests, correction of records"),
        ServiceOffice("library", "Library", "Borrowing status, research assistance, book requests"),
        ServiceOffice("discipline", "Discipline Office", "Incident reports, appointment requests"),
        ServiceOffice("guidance", "Guidance and Counseling", "Consultations and referrals"),
        ServiceOffice("it", "IT Support", "Password resets, account concerns, technical issues"),
        ServiceOffice("finance", "Finance Office", "Billing, payment plans, receipts"),
    )

    val serviceRequests = mutableStateListOf(
        ServiceRequest(
            trackingNumber = "REQ-10021", office = "Registrar", subject = "Correction of records",
            details = "My middle name is misspelled on my COR.", requestedBy = "Student",
            status = RequestStatus.UNDER_REVIEW, submittedAt = "Sept 3",
        ),
    )

    init {
        database.loadRequests().forEach { request ->
            val existingIndex = serviceRequests.indexOfFirst { it.trackingNumber == request.trackingNumber }
            if (existingIndex >= 0) serviceRequests[existingIndex] = request else serviceRequests.add(0, request)
        }
    }

    fun submitServiceRequest(office: String, subject: String, details: String, requestedBy: String): String {
        val tracking = "REQ-${10022 + serviceRequests.size}"
        val request = ServiceRequest(
            tracking, office, subject, details, requestedBy, RequestStatus.RECEIVED, "Just now",
        )
        serviceRequests.add(0, request)
        database.saveRequest(request)
        pushNotification(
            title = "Request $tracking received",
            body = "$office has received your request.",
            level = NotificationLevel.GENERAL,
        )
        return tracking
    }

    fun updateRequestStatus(trackingNumber: String, status: RequestStatus) {
        val idx = serviceRequests.indexOfFirst { it.trackingNumber == trackingNumber }
        if (idx < 0) return
        serviceRequests[idx] = serviceRequests[idx].copy(status = status)
        database.saveRequest(serviceRequests[idx])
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

    init {
        database.loadNotifications().forEach { notification ->
            val existingIndex = notifications.indexOfFirst { it.id == notification.id }
            if (existingIndex >= 0) notifications[existingIndex] = notification else notifications.add(0, notification)
        }
    }

    private fun pushNotification(title: String, body: String, level: NotificationLevel) {
        val notification = AppNotification("n${notifications.size + 1}", title, body, level, "Just now")
        notifications.add(0, notification)
        database.saveNotification(notification)
    }

    fun markNotificationRead(id: String) {
        val idx = notifications.indexOfFirst { it.id == id }
        if (idx >= 0) {
            notifications[idx] = notifications[idx].copy(read = true)
            database.saveNotification(notifications[idx])
        }
    }

    override fun onCleared() {
        database.close()
        super.onCleared()
    }
}
