package edu.pcu.connect.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import edu.pcu.connect.data.philippinePrograms
import edu.pcu.connect.model.Role
import edu.pcu.connect.model.User
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    user: User,
    onComplete: suspend (program: String, emergencyContactName: String, emergencyContactPhone: String) -> Boolean,
) {
    var program by remember { mutableStateOf(user.program) }
    var emergencyContactName by remember { mutableStateOf(user.emergencyContactName) }
    var emergencyContactPhone by remember { mutableStateOf(user.emergencyContactPhone) }
    var acceptedTerms by remember { mutableStateOf(false) }
    var acceptedConduct by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf(false) }
    var programMenuExpanded by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Set up your profile") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
        ) {
            Text(
                "Welcome, ${user.fullName}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                "Signed in as ${user.role.label} - confirm the details below before we take you in.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 20.dp),
            )

            Text("Course / program / department", style = MaterialTheme.typography.labelLarge)
            ExposedDropdownMenuBox(
                expanded = programMenuExpanded,
                onExpandedChange = { programMenuExpanded = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp),
            ) {
                OutlinedTextField(
                    value = program,
                    onValueChange = {
                        program = it
                        programMenuExpanded = true
                        saveError = false
                    },
                    label = { Text("Search or enter your program") },
                    placeholder = { Text("e.g. Information Technology") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = programMenuExpanded)
                    },
                    singleLine = true,
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth(),
                )
                val matchingPrograms = philippinePrograms.filter {
                    program.isBlank() || it.contains(program, ignoreCase = true)
                }
                ExposedDropdownMenu(
                    expanded = programMenuExpanded,
                    onDismissRequest = { programMenuExpanded = false },
                    modifier = Modifier.heightIn(max = 320.dp),
                ) {
                    matchingPrograms.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option) },
                            onClick = {
                                program = option
                                programMenuExpanded = false
                            },
                        )
                    }
                }
            }
            Text(
                "Choose from a broad list of Philippine degree programs or enter your PCU department.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 16.dp),
            )

            Text("Emergency contact name", style = MaterialTheme.typography.labelLarge)
            OutlinedTextField(
                value = emergencyContactName,
                onValueChange = { emergencyContactName = it },
                placeholder = { Text("Name of your emergency contact") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 12.dp),
            )

            Text("Emergency contact number", style = MaterialTheme.typography.labelLarge)
            OutlinedTextField(
                value = emergencyContactPhone,
                onValueChange = { emergencyContactPhone = it },
                placeholder = { Text("e.g. 09XX XXX XXXX") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 20.dp),
            )

            AgreementRow(
                checked = acceptedTerms,
                onCheckedChange = { acceptedTerms = it },
                text = "I accept the Terms and Conditions and Privacy Policy.",
            )
            AgreementRow(
                checked = acceptedConduct,
                onCheckedChange = { acceptedConduct = it },
                text = "I accept the Campus Digital Code of Conduct.",
            )

            if (user.role != Role.STUDENT) {
                Text(
                    "Because you're signed in as ${user.role.label}, you'll also get access to the " +
                        "Admin Portal for publishing announcements, moderating chats, and reviewing " +
                        "Student Services requests.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                )
            }

            if (saveError) {
                Text(
                    "We couldn't save your profile. Please try again.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            Button(
                onClick = {
                    if (isSaving) return@Button
                    scope.launch {
                        isSaving = true
                        saveError = !onComplete(
                            program.trim(),
                            emergencyContactName.trim(),
                            emergencyContactPhone.trim(),
                        )
                        isSaving = false
                    }
                },
                enabled = acceptedTerms && acceptedConduct && program.isNotBlank() && !isSaving,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .height(50.dp)
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text("Continue to PCU-Connect")
                }
            }
        }
    }
}

@Composable
private fun AgreementRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit, text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
