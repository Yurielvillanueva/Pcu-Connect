package edu.pcu.connect.data

import edu.pcu.connect.model.CourseTeam
import edu.pcu.connect.model.DeadlineItem
import edu.pcu.connect.model.ScheduleItem
import edu.pcu.connect.model.User
import edu.pcu.connect.model.hasAcademicSchedule

internal data class DemoClass(
    val team: CourseTeam,
    val schedule: ScheduleItem,
    val deadline: DeadlineItem? = null,
)

private data class ProgramClasses(
    val code: String,
    val prefix: String,
    val names: Set<String>,
    val subjectsByYear: List<String>,
)

private val programs = listOf(
    ProgramClasses("BSIT", "IT", setOf("Information Technology"), listOf(
        "Introduction to Computing", "Database Systems", "Systems Architecture", "Capstone Project",
    )),
    ProgramClasses("BSMA", "MA", setOf("Management Accounting"), listOf(
        "Fundamentals of Accounting", "Cost Accounting", "Management Accounting", "Financial Management",
    )),
    ProgramClasses("BSA", "ACCT", setOf("Accountancy"), listOf(
        "Financial Accounting", "Intermediate Accounting", "Income Taxation", "Auditing Principles",
    )),
    ProgramClasses("BSBA", "BA", setOf("Business Administration"), listOf(
        "Principles of Management", "Marketing Management", "Operations Management", "Business Strategy",
    )),
    ProgramClasses("BSED", "ED", setOf("Secondary Education"), listOf(
        "Foundations of Education", "Principles of Teaching", "Curriculum Development", "Teaching Internship",
    )),
)

internal fun programKey(name: String): String {
    val normalized = name.trim().lowercase()
    return programs.firstOrNull { entry ->
        entry.code.equals(normalized, ignoreCase = true) ||
            entry.names.any { it.equals(normalized, ignoreCase = true) }
    }?.code?.lowercase() ?: normalized
}

private val itSecondYear = listOf(
    sampleClass("t1", "BSIT", 2, "IT 203", "Database Systems", "Prof. R. Santos",
        "8:00 - 9:30 AM", "Rm 301", DeadlineItem("Normalization seatwork", "IT 203", "Fri, Sept 11"), 3),
    sampleClass("t2", "BSIT", 2, "IT 210", "Systems Integration", "Prof. L. Cruz",
        "10:00 - 11:30 AM", "Lab 2", DeadlineItem("Systems proposal draft", "IT 210", "Mon, Sept 14")),
    sampleClass("t3", "BSIT", 2, "GE 5", "Life and Works of Rizal", "Prof. M. Reyes",
        "1:00 - 2:30 PM", "Rm 214", DeadlineItem("Reflection paper", "GE 5", "Wed, Sept 16"), 1),
)

internal fun demoClassesFor(user: User): List<DemoClass> {
    if (!user.role.hasAcademicSchedule()) return itSecondYear
    val year = user.academicYear ?: return emptyList()
    val selected = user.program.trim().substringBefore(" - ").trim()
    val program = programs.firstOrNull { entry ->
        entry.code.equals(selected, ignoreCase = true) ||
            entry.names.any { it.equals(selected, ignoreCase = true) }
    } ?: return emptyList()
    if (program.code == "BSIT" && year == 2) return itSecondYear

    val subject = program.subjectsByYear.getOrNull(year - 1) ?: return emptyList()
    return listOf(sampleClass(
        id = "${program.code}-$year",
        program = program.code,
        year = year,
        code = "${program.prefix} ${year}03",
        subject = subject,
        instructor = "Staff",
        time = "8:00 - 9:30 AM",
        room = "TBA",
    ))
}

private fun sampleClass(
    id: String,
    program: String,
    year: Int,
    code: String,
    subject: String,
    instructor: String,
    time: String,
    room: String,
    deadline: DeadlineItem? = null,
    unreadCount: Int = 0,
) = DemoClass(
    team = CourseTeam(id, "$program ${year}A - $code", subject, instructor, unreadCount),
    schedule = ScheduleItem(code, subject, time, room, instructor, "Today"),
    deadline = deadline,
)
