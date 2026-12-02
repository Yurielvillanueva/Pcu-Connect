package edu.pcu.connect.ui.teams

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import edu.pcu.connect.data.AppViewModel
import edu.pcu.connect.model.isStaff
import edu.pcu.connect.ui.components.ProgramYearFields
import kotlinx.coroutines.launch

@Composable
private fun CreateTeamDialog(
    initialProgram: String,
    initialYear: Int?,
    onDismiss: () -> Unit,
    onCreate: suspend (title: String, program: String, year: Int) -> String?,
    onCreated: (String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var program by rememberSaveable { mutableStateOf(initialProgram) }
    var year by rememberSaveable { mutableStateOf(initialYear) }
    var saving by androidx.compose.runtime.remember { mutableStateOf(false) }
    var saveError by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Create team chat") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Subject or team name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                ProgramYearFields(program, { program = it }, year, { year = it })
                if (saveError) {
                    Text("Could not save the team. Try again.", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && title.isNotBlank() && program.isNotBlank() && year != null,
                onClick = {
                    val selectedYear = year ?: return@TextButton
                    saving = true
                    saveError = false
                    scope.launch {
                        val id = onCreate(title, program, selectedYear)
                        saving = false
                        if (id == null) saveError = true else onCreated(id)
                    }
                },
            ) {
                Text(if (saving) "Creating…" else "Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") }
        },
    )
}

@Composable
fun TeamsListScreen(viewModel: AppViewModel, onOpenTeam: (String) -> Unit) {
    val user = viewModel.currentUser ?: return
    val canCreate = user.role.isStaff()
    var showCreate by rememberSaveable { mutableStateOf(false) }

    if (showCreate && canCreate) {
        CreateTeamDialog(
            initialProgram = user.program,
            initialYear = user.academicYear,
            onDismiss = { showCreate = false },
            onCreate = viewModel::createTeam,
            onCreated = { teamId ->
                showCreate = false
                onOpenTeam(teamId)
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("PCU Chat & Teams") },
                actions = {
                    if (canCreate) {
                        TextButton(onClick = { showCreate = true }) {
                            Text("New team", color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { padding ->
        LazyColumn(modifier = Modifier.padding(padding), contentPadding = PaddingValues(vertical = 8.dp)) {
            if (viewModel.teams.isEmpty()) {
                item {
                    Text("No demo teams for your program and year.", Modifier.padding(16.dp))
                }
            }
            items(viewModel.teams, key = { it.id }) { team ->
                val unread = team.unreadCount
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenTeam(team.id) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                team.code.take(2),
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Text(team.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${team.code} - ${team.instructor}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (unread > 0) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(unread.toString(), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            }
        }
    }
}
