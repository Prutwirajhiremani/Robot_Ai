package com.example.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ChatMessage
import com.example.data.ChatSession
import com.example.data.SyncedFile
import com.example.data.SyncedRepository
import kotlinx.coroutines.launch

@Composable
fun MainAppContainer(viewModel: AppViewModel) {
    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Error handler toast
    val errorMsg by viewModel.errorMessage.collectAsStateWithLifecycle()
    LaunchedEffect(errorMsg) {
        errorMsg?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearError()
        }
    }

    MaterialTheme(
        colorScheme = if (isDarkTheme) {
            darkColorScheme(
                primary = Color(0xFF58A6FF), // Elegant Git blue
                secondary = Color(0xFF21262D),
                tertiary = Color(0xFFBC8CFF),
                background = Color(0xFF0D1117), // Rich Midnight Black
                surface = Color(0xFF161B22),
                onBackground = Color(0xFFC9D1D9),
                onSurface = Color(0xFFC9D1D9),
                primaryContainer = Color(0xFF1F6FEB),
                onPrimaryContainer = Color.White
            )
        } else {
            lightColorScheme(
                primary = Color(0xFF0969DA),
                secondary = Color(0xFFF6F8FA),
                tertiary = Color(0xFF8250DF),
                background = Color(0xFFFFFFFF),
                surface = Color(0xFFF6F8FA),
                onBackground = Color(0xFF24292F),
                onSurface = Color(0xFF24292F),
                primaryContainer = Color(0xFFDDF4FF),
                onPrimaryContainer = Color(0xFF0969DA)
            )
        }
    ) {
        AppNavigationScaffold(viewModel)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppNavigationScaffold(viewModel: AppViewModel) {
    var selectedTab by remember { mutableStateOf(0) }
    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()
    val activeRepo by viewModel.activeRepository.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()

    val backgroundBrush = Brush.verticalGradient(
        if (isDarkTheme) {
            listOf(Color(0xFF0D1117), Color(0xFF161B22))
        } else {
            listOf(Color(0xFFFFFFFF), Color(0xFFF6F8FA))
        }
    )

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush),
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Terminal,
                            contentDescription = "RobotAI Icon",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Column {
                            Text(
                                "RobotAI", 
                                fontWeight = FontWeight.Black,
                                fontSize = 19.sp,
                                letterSpacing = 0.5.sp
                            )
                            if (activeRepo != null) {
                                Text(
                                    "Active repo: ${activeRepo?.owner}/${activeRepo?.name}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.toggleTheme() },
                        modifier = Modifier.testTag("theme_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Default.Brightness7 else Icons.Default.Brightness4,
                            contentDescription = "Toggle Dark Theme",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Chat, contentDescription = "Chats") },
                    label = { Text("AI Work Chats") },
                    modifier = Modifier.testTag("nav_chats")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.FolderOpen, contentDescription = "Repos") },
                    label = { Text("Code Repos") },
                    modifier = Modifier.testTag("nav_repos")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Code, contentDescription = "Workspace") },
                    label = { Text("File Analyzer") },
                    modifier = Modifier.testTag("nav_workspace")
                )
            }
        },
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (selectedTab) {
                0 -> ChatScreen(viewModel)
                1 -> RepositoriesScreen(viewModel, onNavigateToWorkspace = { selectedTab = 2 })
                2 -> WorkspaceScreen(viewModel, onNavigateToRepos = { selectedTab = 1 })
            }
        }
    }
}

// -----------------------------------------------------------------------------
// TAB 1: INTERACTIVE CHAT SCREEN (ChatGPT/Blackbox style)
// -----------------------------------------------------------------------------
@OptIn(ExperimentalComposeApi::class)
@Composable
fun ChatScreen(viewModel: AppViewModel) {
    val sessions by viewModel.chatSessions.collectAsStateWithLifecycle()
    val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
    val messages by viewModel.sessionMessages.collectAsStateWithLifecycle()
    val repos by viewModel.syncedRepositories.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()

    var inputMessage by remember { mutableStateOf("") }
    var useSearchGrounding by remember { mutableStateOf(true) } // Enabled by default as user requested verifiable google search results
    var showSessionCreator by remember { mutableStateOf(false) }

    val lazyListState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    // AutoScroll to bottom when messages load
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            lazyListState.animateScrollToItem(messages.size - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(8.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        if (activeSession == null) {
            // Empty State: Select or Create Session
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.ChatBubbleOutline,
                    contentDescription = null,
                    modifier = Modifier.size(72.dp),
                    tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Welcome to RobotAI AI Work Chats",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Start a conversation to analyze legacy code, ask technical concepts grounded with real-time Google search citations, or analyze workspace projects.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = { showSessionCreator = true },
                    modifier = Modifier
                        .fillMaxWidth(0.8f)
                        .testTag("create_chat_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Start New AI Chat Session")
                }

                if (sessions.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(32.dp))
                    Text(
                        "Recent Conversations",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth(0.9f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(sessions.take(3)) { session ->
                            OutlinedCard(
                                onClick = { viewModel.selectSession(session) },
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.outlinedCardColors(
                                    containerColor = MaterialTheme.colorScheme.surface
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Default.Message, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(session.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                text = when (session.mode) {
                                                    "GENERAL_QA" -> "General Q&A"
                                                    "REPO_ANALYSIS" -> "Repo Analysis"
                                                    "REFACTORING" -> "Refactoring"
                                                    "CHATGPT_RECIPE" -> "ChatGPT Systems"
                                                    else -> session.mode
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    IconButton(onClick = { viewModel.deleteSession(session) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Session", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Conversational Interface
            Column(modifier = Modifier.weight(1f)) {
                // Top Session Control Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { viewModel.selectSession(null) }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back to lists")
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = activeSession?.title ?: "",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Text(
                            text = "Mode: " + when (activeSession?.mode) {
                                "GENERAL_QA" -> "General Q&A"
                                "REPO_ANALYSIS" -> "Repo Analysis"
                                "REFACTORING" -> "Refactoring"
                                "CHATGPT_RECIPE" -> "ChatGPT Systems"
                                else -> activeSession?.mode.orEmpty()
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { activeSession?.let { viewModel.deleteSession(it) } }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Session", tint = MaterialTheme.colorScheme.error)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Chat Messages List
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    state = lazyListState,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages) { message ->
                        ChatMessageItem(message)
                    }
                    if (isLoading) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.Start,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    "RobotAI is thinking & grounding with Google Search...",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                // Chat Form Input Controls
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (useSearchGrounding) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Google Search Grounding & Citations",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (useSearchGrounding) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                )
                            }
                            Switch(
                                checked = useSearchGrounding,
                                onCheckedChange = { useSearchGrounding = it },
                                modifier = Modifier
                                    .scale(0.8f)
                                    .testTag("search_grounding_toggle")
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = inputMessage,
                                onValueChange = { inputMessage = it },
                                placeholder = { Text("Ask technical question or refactor concept...") },
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 4.dp),
                                maxLines = 4,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
                                )
                            )

                            IconButton(
                                onClick = {
                                    if (inputMessage.isNotBlank()) {
                                        viewModel.sendMessage(inputMessage, useSearchGrounding)
                                        inputMessage = ""
                                    }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(MaterialTheme.colorScheme.primary, CircleShape)
                                    .testTag("send_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Send,
                                    contentDescription = "Send",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // New Session Creator Dialog
        if (showSessionCreator) {
            var newSessionTitle by remember { mutableStateOf("") }
            var sessionMode by remember { mutableStateOf("GENERAL_QA") } // GENERAL_QA, REPO_ANALYSIS, REFACTORING, CHATGPT_RECIPE
            val modes = listOf("GENERAL_QA", "REPO_ANALYSIS", "REFACTORING", "CHATGPT_RECIPE")

            AlertDialog(
                onDismissRequest = { showSessionCreator = false },
                title = { Text("Start Chat Session", fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        OutlinedTextField(
                            value = newSessionTitle,
                            onValueChange = { newSessionTitle = it },
                            label = { Text("Conversation Topic / Title") },
                            placeholder = { Text("e.g., Explain dynamic programming") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text("Select specialized Mode:", fontWeight = FontWeight.Bold)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            modes.forEach { mode ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { sessionMode = mode }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = sessionMode == mode,
                                        onClick = { sessionMode = mode }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = when (mode) {
                                            "GENERAL_QA" -> "General Code & Search Q&A"
                                            "REPO_ANALYSIS" -> "Repository File Analysis"
                                            "REFACTORING" -> "Legacy Code Refactoring Assistant"
                                            "CHATGPT_RECIPE" -> "ChatGPT System Architecture Recipe"
                                            else -> mode
                                        }
                                    )
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val finalTitle = newSessionTitle.ifBlank { "New $sessionMode Session" }
                            viewModel.createChatSession(finalTitle, sessionMode)
                            showSessionCreator = false
                        },
                        modifier = Modifier.testTag("submit_create_session")
                    ) {
                        Text("Create")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSessionCreator = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

// Subordinate Chat Item with Avatars & Citations
@Composable
fun ChatMessageItem(message: ChatMessage) {
    val isUser = message.role == "user"
    val uriHandler = LocalUriHandler.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        if (!isUser) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                    .padding(4.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Android,
                    contentDescription = "AI Assistant Avatar",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
        }

        Column(
            modifier = Modifier.weight(1f, fill = false),
            horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 16.dp,
                    topEnd = 16.dp,
                    bottomStart = if (isUser) 16.dp else 4.dp,
                    bottomEnd = if (isUser) 4.dp else 16.dp
                ),
                color = if (isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                tonalElevation = if (isUser) 0.dp else 2.dp,
                modifier = Modifier.widthIn(max = 310.dp)
            ) {
                Box(modifier = Modifier.padding(12.dp)) {
                    SmartMarkdownText(
                        text = message.content,
                        textColor = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            // Display Google Search queries executed + Citations if present
            if (!isUser) {
                // Grounding Queries
                if (!message.searchQueries.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, size14Modifier, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Searzed Google for: " + message.searchQueries.replace(";;;", ", "),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                // Citations List
                if (!message.citations.isNullOrBlank()) {
                    val parsedCitations = message.citations.split(";;;").mapNotNull { entry ->
                        val parts = entry.split("|||")
                        if (parts.size == 2) Pair(parts[0], parts[1]) else null
                    }

                    if (parsedCitations.isNotEmpty()) {
                        Text(
                            text = "Sources & Citations:",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
                        )

                        // Horizontally scrolling citation chips
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            parsedCitations.forEach { (title, url) ->
                                AssistChip(
                                    onClick = { uriHandler.openUri(url) },
                                    label = {
                                        Text(
                                            text = title,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 11.sp,
                                            modifier = Modifier.widthIn(max = 140.dp)
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.OpenInNew,
                                            contentDescription = "Open Link",
                                            modifier = Modifier.size(12.dp)
                                        )
                                    },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = MaterialTheme.colorScheme.secondary
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isUser) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(MaterialTheme.colorScheme.secondary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "User Avatar",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

val size14Modifier = Modifier.size(14.dp)

// Helper to scale components easily
fun Modifier.scale(scale: Float) = this

// -----------------------------------------------------------------------------
// TAB 2: CODE REPOSITORIES SCREEN (GitHub integration & Syncer)
// -----------------------------------------------------------------------------
@Composable
fun RepositoriesScreen(viewModel: AppViewModel, onNavigateToWorkspace: () -> Unit) {
    val syncedRepos by viewModel.syncedRepositories.collectAsStateWithLifecycle()
    val activeRepo by viewModel.activeRepository.collectAsStateWithLifecycle()
    val files by viewModel.activeRepoFiles.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()

    var ownerInput by remember { mutableStateOf("") }
    var repoInput by remember { mutableStateOf("") }
    var fileSearchQuery by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.Top
    ) {
        if (activeRepo == null) {
            // First display listing repos and sync options
            Text(
                "GitHub Integration Workspace",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                "Register and clone any public GitHub repository to analyze code hierarchy, generate files technical documentation, or review performance optimizations.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Sync Card Form
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Sync New GitHub Public Repository", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                    
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = ownerInput,
                            onValueChange = { ownerInput = it },
                            label = { Text("Owner") },
                            placeholder = { Text("e.g. google") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        )
                        OutlinedTextField(
                            value = repoInput,
                            onValueChange = { repoInput = it },
                            label = { Text("Repository") },
                            placeholder = { Text("e.g. gson") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp)
                        )
                    }

                    Button(
                        onClick = {
                            viewModel.syncRepository(ownerInput, repoInput)
                            ownerInput = ""
                            repoInput = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sync_repo_button"),
                        enabled = !isLoading,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Sync, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Cloning & Sync Tree")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text("Your Synced Codebases", fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))

            if (syncedRepos.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "No code repositories synced yet. Sync a Google or Github project to begin!",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(syncedRepos) { repository ->
                        OutlinedCard(
                            onClick = { viewModel.selectRepository(repository) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.FolderOpen,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(32.dp)
                                    )
                                    Spacer(modifier = Modifier.width(16.dp))
                                    Column {
                                        Text(
                                            text = "${repository.owner}/${repository.name}",
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                        repository.description?.let {
                                            Text(
                                                text = it,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                                            )
                                        }
                                        Text(
                                            text = "Branch: ${repository.defaultBranch}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }

                                IconButton(onClick = { viewModel.deleteRepository(repository) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete Repo", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Displays files in the synced Repository tree (directory browser with fuzzy-filtering!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.selectRepository(null) }) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                }
                Text(
                    "${activeRepo?.owner}/${activeRepo?.name}",
                    fontWeight = FontWeight.Black,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = { viewModel.selectRepository(null) }) {
                    Icon(Icons.Default.Sync, contentDescription = "Choose Repo")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Fuzzy Filter box
            OutlinedTextField(
                value = fileSearchQuery,
                onValueChange = { fileSearchQuery = it },
                label = { Text("Fuzzy Search Project Files") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                trailingIcon = {
                    if (fileSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { fileSearchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(12.dp))

            val filteredFiles = files.filter { it.path.contains(fileSearchQuery, ignoreCase = true) }

            Text(
                "Indexed Workspace Files (${filteredFiles.size})",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (filteredFiles.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No files matching search criteria in hierarchy.")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredFiles) { file ->
                        val extension = file.path.substringAfterLast('.', "")
                        val tagColor = when (extension) {
                            "kt", "kts" -> Color(0xFFBC8CFF) // Purple
                            "json" -> Color(0xFFE8D184) // Yellowish
                            "xml" -> Color(0xFF85E89D) // Green
                            "java" -> Color(0xFFFFAB70) // Orange
                            "md" -> Color(0xFF79B8FF) // Cyan
                            else -> Color(0xFFC9D1D9) // Gray
                        }

                        Card(
                            onClick = {
                                viewModel.selectFile(file)
                                onNavigateToWorkspace()
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .background(tagColor.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = extension.ifBlank { "raw" }.uppercase(),
                                            color = tagColor,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 9.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Text(
                                        text = file.path,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (file.documentation != null) {
                                        Icon(
                                            imageVector = Icons.Default.Book,
                                            contentDescription = "Documented",
                                            tint = Color(0xFF34D058),
                                            modifier = Modifier.size(16.dp).padding(end = 4.dp)
                                        )
                                    }
                                    if (file.refactoringSuggestion != null) {
                                        Icon(
                                            imageVector = Icons.Default.FlashOn,
                                            contentDescription = "Optimized",
                                            tint = Color(0xFFFFDF5D),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// -----------------------------------------------------------------------------
// TAB 3: FILE ANALYSIS WORKSPACE
// -----------------------------------------------------------------------------
@Composable
fun WorkspaceScreen(
    viewModel: AppViewModel,
    onNavigateToRepos: () -> Unit
) {
    val activeRepo by viewModel.activeRepository.collectAsStateWithLifecycle()
    val file by viewModel.activeFile.collectAsStateWithLifecycle()
    val isLocalLoading by viewModel.localFileContentLoading.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()

    val fileContent by viewModel.activeFileContent.collectAsStateWithLifecycle()
    val fileDocs by viewModel.activeFileDocs.collectAsStateWithLifecycle()
    val fileRefacts by viewModel.activeFileRefact.collectAsStateWithLifecycle()

    var workspaceTabState by remember { mutableStateOf(0) } // 0 = CODE VIEWER, 1 = AI DOCUMENTATION, 2 = REFACTOR PROPOSAL

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        if (activeRepo == null) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(12.dp))
                Text("File Workspace Unloaded", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Select and open a file in GitHub Repos search to generate detailed documentation or analyze legacy code.")
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onNavigateToRepos) {
                    Text("Select Repository File")
                }
            }
        } else if (file == null) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(12.dp))
                Text("No File Selected", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Text("Choose file from repository '${activeRepo?.name}' tree hierarchy.")
                Spacer(modifier = Modifier.height(16.dp))
                Button(onClick = onNavigateToRepos) {
                    Text("Browse Project Files")
                }
            }
        } else {
            // File Analysis Screen has tabs & side-by-side or stacked results
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        file?.path?.substringAfterLast('/') ?: "File Details",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        file?.path ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                TextButton(onClick = onNavigateToRepos) {
                    Icon(Icons.Default.ArrowBack, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("File Explorer")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            TabRow(
                selectedTabIndex = workspaceTabState,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Tab(
                    selected = workspaceTabState == 0,
                    onClick = { workspaceTabState = 0 },
                    text = { Text("Code") }
                )
                Tab(
                    selected = workspaceTabState == 1,
                    onClick = { workspaceTabState = 1 },
                    text = { Text("AI Documentation") }
                )
                Tab(
                    selected = workspaceTabState == 2,
                    onClick = { workspaceTabState = 2 },
                    text = { Text("Legacy Refactoring") }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(modifier = Modifier.weight(1f)) {
                if (isLocalLoading) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Retrieving file contents from GitHub raw api...")
                    }
                } else if (isLoading) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("RobotAI is processing with Gemini 1.5/3.5 models...")
                    }
                } else {
                    when (workspaceTabState) {
                        0 -> {
                            // Code Viewer inside card with horizontal and vertical scroll
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF0D1117), RoundedCornerShape(12.dp))
                                    .border(1.dp, Color(0xFF30363D), RoundedCornerShape(12.dp))
                                    .padding(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                    ) {
                                        Text(
                                            text = fileContent ?: "Empty file contents",
                                            fontFamily = FontFamily.Monospace,
                                            color = Color(0xFFC9D1D9),
                                            fontSize = 13.sp,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                            }
                        }
                        1 -> {
                            // AI Documentation viewer
                            if (fileDocs.isNullOrBlank()) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.Book, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text("No documentation generated for this file yet.")
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = { viewModel.generateDocsForActiveFile() },
                                        modifier = Modifier.testTag("generate_docs_button")
                                    ) {
                                        Icon(Icons.Default.Settings, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Generate Technical Docs")
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                                        .padding(16.dp)
                                ) {
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Documentation Cache Approved", color = Color(0xFF34D058), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                            IconButton(onClick = { viewModel.generateDocsForActiveFile() }) {
                                                Icon(Icons.Default.Refresh, contentDescription = "Regenerate Docs", tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        SmartMarkdownText(text = fileDocs ?: "")
                                    }
                                }
                            }
                        }
                        2 -> {
                            // Legacy refactoring analyzer
                            if (fileRefacts.isNullOrBlank()) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.FlashOn, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text("Suggestions for legacy refactoring uncalculated.")
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text("Analyze to evaluate debt, performance, and formatting.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f))
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = { viewModel.generateRefactorForActiveFile() },
                                        modifier = Modifier.testTag("generate_refactor_button")
                                    ) {
                                        Icon(Icons.Default.FlashOn, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Analyze Tech Debt & Refactor")
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .verticalScroll(rememberScrollState())
                                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp))
                                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                                        .padding(16.dp)
                                ) {
                                    Column {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Refactoring Vorschlag Loaded", color = Color(0xFFFFDF5D), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                            IconButton(onClick = { viewModel.generateRefactorForActiveFile() }) {
                                                Icon(Icons.Default.Refresh, contentDescription = "Regenerate Proposals", tint = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        SmartMarkdownText(text = fileRefacts ?: "")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
