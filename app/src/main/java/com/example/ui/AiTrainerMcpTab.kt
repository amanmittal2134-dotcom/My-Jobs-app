package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.McpToolInfo
import com.example.ui.theme.RelayCard
import com.example.ui.theme.RelayPrimaryButton
import com.example.ui.theme.SemanticSuccess
import com.example.ui.theme.SemanticWarning

private data class McpPreset(
    val label: String,
    val toolsQuery: String,
)

private val APIFY_MCP_PRESETS = listOf(
    McpPreset("Default Store Tools", ""),
    McpPreset("LI Posts Scraper", "apimaestro/linkedin-posts-search-scraper-no-cookies"),
    McpPreset("LI Jobs + Indeed", "curious_coder/linkedin-jobs-scraper,misceres/indeed-scraper"),
    McpPreset("Google Search", "apify/google-search-scraper"),
)

private val MCP_AGENT_QUICK_GOALS = listOf(
    "Search Apify Store for top LinkedIn hiring posts & startup job scrapers",
    "Fetch details & input schema for apimaestro/linkedin-posts-search-scraper-no-cookies",
    "Run Google Search scraper for design agency hiring emails in India",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TrainerApifyMcpTab(
    endpointUrl: String,
    toolsFilter: String,
    sessionId: String?,
    accountLabel: String,
    activeApifyCount: Int,
    mcpTools: List<McpToolInfo>,
    isMcpBusy: Boolean,
    mcpOutput: String,
    mcpLastToolName: String,
    onConnectMcp: (endpointUrl: String, toolsFilter: String) -> Unit,
    onRunMcpTool: (toolName: String, argumentsJson: String) -> Unit,
    onAskAiRunMcp: (goal: String) -> Unit,
    onImportLeadsFromOutput: () -> Unit,
    onClearOutput: () -> Unit,
    onOpenApiKeys: () -> Unit,
) {
    val context = LocalContext.current
    var endpointDraft by rememberSaveable(endpointUrl) { mutableStateOf(endpointUrl) }
    var toolsDraft by rememberSaveable(toolsFilter) { mutableStateOf(toolsFilter) }
    var aiGoalDraft by rememberSaveable { mutableStateOf("") }
    var selectedToolName by rememberSaveable { mutableStateOf("") }
    var toolArgsDraft by rememberSaveable { mutableStateOf("{}") }
    var showSchemaPreview by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(mcpTools) {
        if (mcpTools.isNotEmpty() && mcpTools.none { it.name == selectedToolName }) {
            selectedToolName = mcpTools.first().name
        }
    }

    val selectedTool = remember(mcpTools, selectedToolName) {
        mcpTools.firstOrNull { it.name == selectedToolName }
    }

    val outputLooksStructured = remember(mcpOutput) {
        val trimmed = mcpOutput.trim()
        trimmed.contains("{") && (trimmed.contains("\"title\"") || trimmed.contains("\"post_url\"") ||
            trimmed.contains("\"url\"") || trimmed.contains("\"items\"") || trimmed.contains("["))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // 1. CONNECTION CARD
        item {
            RelayCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Extension,
                            contentDescription = "Apify MCP",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Column {
                            Text(
                                text = "Apify MCP Server",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                text = if (mcpTools.isNotEmpty()) {
                                    "${mcpTools.size} MCP tools ready · ${accountLabel.ifBlank { "Apify Pool" }}"
                                } else {
                                    "Remote Streamable HTTP · uses your Apify token"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    BadgePill(
                        text = if (mcpTools.isNotEmpty()) "Connected" else if (activeApifyCount > 0) "Ready" else "No Token",
                        containerColor = if (mcpTools.isNotEmpty()) {
                            SemanticSuccess.copy(alpha = 0.14f)
                        } else if (activeApifyCount > 0) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            SemanticWarning.copy(alpha = 0.16f)
                        },
                        contentColor = if (mcpTools.isNotEmpty()) {
                            SemanticSuccess
                        } else if (activeApifyCount > 0) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            SemanticWarning
                        },
                    )
                }

                if (activeApifyCount == 0) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = SemanticWarning.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, SemanticWarning.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Add an active Apify API token first — Apify MCP reuses your encrypted Apify Pool automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = onOpenApiKeys,
                                modifier = Modifier.testTag("mcp_open_api_keys_button"),
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Add Key")
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = endpointDraft,
                    onValueChange = { endpointDraft = it },
                    label = { Text("MCP Server URL (HTTPS)") },
                    placeholder = { Text("https://mcp.apify.com") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mcp_endpoint_input"),
                )

                OutlinedTextField(
                    value = toolsDraft,
                    onValueChange = { toolsDraft = it },
                    label = { Text("Preload Actors / Tools (?tools=, optional)") },
                    placeholder = { Text("Leave blank for default store tools, or enter actor IDs") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mcp_tools_filter_input"),
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    APIFY_MCP_PRESETS.forEach { preset ->
                        FilterChip(
                            selected = toolsDraft.trim() == preset.toolsQuery,
                            onClick = { toolsDraft = preset.toolsQuery },
                            label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("mcp_preset_${preset.label.lowercase().replace(" ", "_")}"),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RelayPrimaryButton(
                        enabled = !isMcpBusy && activeApifyCount > 0,
                        onClick = { onConnectMcp(endpointDraft, toolsDraft) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mcp_connect_button"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (isMcpBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(
                                    imageVector = if (mcpTools.isEmpty()) Icons.Default.CloudDone else Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                            Text(if (mcpTools.isEmpty()) "Connect & Load Tools" else "Refresh MCP Tools")
                        }
                    }
                }

                if (!sessionId.isNullOrBlank()) {
                    Text(
                        text = "Session active · ID ${sessionId.take(14)}...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // 2. AI AGENT -> APIFY MCP AUTO-RUNNER
        item {
            RelayCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column {
                        Text(
                            text = "Ask AI to Run Apify MCP",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "Describe what you want — your selected AI engine picks the right MCP tool, builds JSON arguments, and calls Apify MCP.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    MCP_AGENT_QUICK_GOALS.forEachIndexed { idx, prompt ->
                        AssistChip(
                            onClick = { aiGoalDraft = prompt },
                            label = {
                                Text(
                                    text = prompt.take(44) + if (prompt.length > 44) "…" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            modifier = Modifier.testTag("mcp_quick_goal_$idx"),
                        )
                    }
                }

                OutlinedTextField(
                    value = aiGoalDraft,
                    onValueChange = { aiGoalDraft = it },
                    label = { Text("What should AI run via Apify MCP?") },
                    placeholder = { Text("e.g. Find Apify actors for scraping founder emails or run LinkedIn posts search") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mcp_ai_goal_input"),
                )

                Button(
                    onClick = { onAskAiRunMcp(aiGoalDraft) },
                    enabled = !isMcpBusy && aiGoalDraft.isNotBlank() && activeApifyCount > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mcp_ai_run_button"),
                ) {
                    if (isMcpBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("AI Auto-Plan & Call MCP")
                }
            }
        }

        // 3. DISCOVERED TOOLS & MANUAL JSON TOOL RUNNER
        if (mcpTools.isNotEmpty()) {
            item {
                RelayCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Manual Tool Runner (${mcpTools.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        TextButton(
                            onClick = { showSchemaPreview = !showSchemaPreview },
                            modifier = Modifier.testTag("mcp_toggle_schema_button"),
                        ) {
                            Text(if (showSchemaPreview) "Hide Schema" else "View Schema")
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        mcpTools.forEach { tool ->
                            FilterChip(
                                selected = tool.name == selectedToolName,
                                onClick = { selectedToolName = tool.name },
                                label = {
                                    Text(
                                        text = tool.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                    )
                                },
                                modifier = Modifier.testTag("mcp_tool_chip_${tool.name}"),
                            )
                        }
                    }

                    if (selectedTool != null) {
                        if (selectedTool.description.isNotBlank()) {
                            Text(
                                text = selectedTool.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        AnimatedVisibility(visible = showSchemaPreview) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = selectedTool.inputSchemaJson,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = toolArgsDraft,
                            onValueChange = { toolArgsDraft = it },
                            label = { Text("Tool Arguments (JSON)") },
                            placeholder = { Text("{\"search\": \"linkedin\"}") },
                            minLines = 3,
                            maxLines = 7,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mcp_manual_args_input"),
                        )

                        FilledTonalButton(
                            onClick = { onRunMcpTool(selectedTool.name, toolArgsDraft) },
                            enabled = !isMcpBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mcp_run_manual_tool_button"),
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Run ${selectedTool.name}")
                        }
                    }
                }
            }
        }

        // 4. OUTPUT VIEWER + IMPORT TO LEADS
        if (mcpOutput.isNotBlank()) {
            item {
                RelayCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "MCP Response",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            if (mcpLastToolName.isNotBlank()) {
                                Text(
                                    text = "Tool: $mcpLastToolName",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Apify MCP Output", mcpOutput))
                                },
                                modifier = Modifier.testTag("mcp_copy_output_button"),
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy MCP response")
                            }
                            IconButton(
                                onClick = onClearOutput,
                                modifier = Modifier.testTag("mcp_clear_output_button"),
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear MCP output")
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        SelectionContainer {
                            Text(
                                text = mcpOutput,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }

                    if (outputLooksStructured) {
                        OutlinedButton(
                            onClick = onImportLeadsFromOutput,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mcp_import_leads_button"),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Import Scraped Items to Leads Tab")
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}
