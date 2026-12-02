package edu.pcu.connect.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import edu.pcu.connect.data.philippinePrograms

@Composable
internal fun ProgramYearFields(
    program: String,
    onProgramChange: (String) -> Unit,
    academicYear: Int?,
    onYearChange: (Int) -> Unit,
    yearLabel: String? = "Year level",
) {
    var programMenuExpanded by remember { mutableStateOf(false) }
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
                onProgramChange(it)
                programMenuExpanded = true
            },
            label = { Text("Search or enter your program") },
            placeholder = { Text("e.g. Information Technology") },
            trailingIcon = {
                ExposedDropdownMenuDefaults.TrailingIcon(expanded = programMenuExpanded)
            },
            singleLine = true,
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryEditable)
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
                        onProgramChange(option)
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

    if (yearLabel != null) {
        Text(
            yearLabel,
            style = MaterialTheme.typography.labelLarge,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (year in 1..4) {
                FilterChip(
                    selected = academicYear == year,
                    onClick = { onYearChange(year) },
                    label = { Text("Year $year", maxLines = 1) },
                )
            }
        }
    }
}
