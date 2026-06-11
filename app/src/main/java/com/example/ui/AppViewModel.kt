package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = AppRepository(application)

    init {
        viewModelScope.launch {
            try {
                // Seed a default ChatGPT Systems session if database has no sessions
                val sessions = repository.allSessions.first()
                if (sessions.isEmpty()) {
                    createChatSession("ChatGPT System Architecture", "CHATGPT_RECIPE")
                }
            } catch (e: Exception) {
                // Ignore seed errors quietly
            }
        }
    }

    // UI state flows
    val chatSessions = repository.allSessions.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val syncedRepositories = repository.allSyncedRepositories.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    private val _isDarkTheme = MutableStateFlow(true) // Dark-by-default cohesive styling
    val isDarkTheme: StateFlow<Boolean> = _isDarkTheme.asStateFlow()

    private val _activeSession = MutableStateFlow<ChatSession?>(null)
    val activeSession: StateFlow<ChatSession?> = _activeSession.asStateFlow()

    private val _sessionMessages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val sessionMessages: StateFlow<List<ChatMessage>> = _sessionMessages.asStateFlow()

    private val _activeRepository = MutableStateFlow<SyncedRepository?>(null)
    val activeRepository: StateFlow<SyncedRepository?> = _activeRepository.asStateFlow()

    private val _activeRepoFiles = MutableStateFlow<List<SyncedFile>>(emptyList())
    val activeRepoFiles: StateFlow<List<SyncedFile>> = _activeRepoFiles.asStateFlow()

    private val _activeFile = MutableStateFlow<SyncedFile?>(null)
    val activeFile: StateFlow<SyncedFile?> = _activeFile.asStateFlow()

    private val _localFileContentLoading = MutableStateFlow(false)
    val localFileContentLoading: StateFlow<Boolean> = _localFileContentLoading.asStateFlow()

    private val _activeFileContent = MutableStateFlow<String?>(null)
    val activeFileContent: StateFlow<String?> = _activeFileContent.asStateFlow()

    private val _activeFileDocs = MutableStateFlow<String?>(null)
    val activeFileDocs: StateFlow<String?> = _activeFileDocs.asStateFlow()

    private val _activeFileRefact = MutableStateFlow<String?>(null)
    val activeFileRefact: StateFlow<String?> = _activeFileRefact.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var messageObserverJob: kotlinx.coroutines.Job? = null

    fun toggleTheme() {
        _isDarkTheme.value = !_isDarkTheme.value
    }

    fun clearError() {
        _errorMessage.value = null
    }

    // Chat Actions
    fun createChatSession(title: String, mode: String, repoOwner: String? = null, repoName: String? = null) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val sessionId = repository.createSession(title, mode, repoOwner, repoName)
                val session = ChatSession(id = sessionId.toInt(), title = title, mode = mode, repoOwner = repoOwner, repoName = repoName)
                
                if (mode == "CHATGPT_RECIPE") {
                    repository.addMessage(
                        sessionId = sessionId.toInt(),
                        role = "model",
                        content = """
**ChatGPT** is a conversational artificial intelligence (AI) application developed by OpenAI. It functions as a highly capable digital assistant that can understand, respond to, and generate human-like text, code, images, and audio based on the prompts you give it.

To build an application as complex as ChatGPT, developers don't just write standard code; they combine massive data engineering, advanced machine learning architecture, and a huge amount of computing power.

## The Recipe Behind ChatGPT

Developing ChatGPT requires a unique blend of core technologies, specialized training phases, and modern software infrastructure.

### 1. The Core Architecture (The Brain)
* **Transformer Model:** ChatGPT is built on a specific type of deep learning architecture called a **Transformer** (the "T" in GPT). It is incredibly efficient at processing language because it uses an "attention mechanism" to look at a whole sentence at once and understand the context of words based on what comes before and after them.
* **Large Language Models (LLMs):** It relies on underlying models (like GPT-4o or reasoning models like o1/o3) which consist of billions of mathematical variables called **parameters**. Think of parameters as the AI's internal "dials" that are tuned to recognize patterns.

### 2. The Training Process (How It Learns)
Developing the AI happens in distinct, heavy-duty stages:
* **Pre-training (Massive Data Processing):** The model is fed vast amounts of publicly available internet data—books, articles, websites, and code. It analyzes millions of sentences to learn how words typically fit together. At this stage, its only job is to guess the next word in a sentence over and over until it gets highly accurate at predicting language patterns.
* **Fine-Tuning (RLHF):** Raw internet text can make an AI unpredictable or rude. To fix this, developers use **Reinforcement Learning from Human Feedback (RLHF)**. Human trainers grade the AI’s responses, teaching it to be helpful, polite, and safe, while training it to follow a back-and-forth dialogue structure.

### 3. The Tech Stack (How It Runs)
To turn that AI model into a smooth app you can use on your phone or browser, the developers use a standard but massive tech stack:
* **Supercomputing Infrastructure:** Training these models requires thousands of specialized computer chips called **GPUs** (Graphics Processing Units), heavily supported by Microsoft’s Azure cloud infrastructure.
* **Backend & APIs:** The core application logic is usually built using powerful, scalable programming languages like **Python** and **C++** to handle the heavy mathematical processing, wrapped in APIs (Application Programming Interfaces) so data can travel smoothly between the AI model and the user interface.
* **Frontend Interfaces:** The user-facing chat screen, mobile apps (iOS/Android), and interactive workspaces like "Canvas" are built using modern web development frameworks (like React or Next.js) to keep the chatting experience fluid and instant.

> **Summary Takeaway:** In short, ChatGPT is developed by taking a **Transformer network**, feeding it a massive chunk of the **public internet**, refining its behavior using **human teachers**, and hosting it on **global supercomputers** so it can generate answers, one word at a time, in milliseconds.
                        """.trimIndent()
                    )
                }

                selectSession(session)
            } catch (e: Exception) {
                _errorMessage.value = "Failed to create session: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun selectSession(session: ChatSession?) {
        _activeSession.value = session
        messageObserverJob?.cancel()
        _sessionMessages.value = emptyList()

        if (session != null) {
            messageObserverJob = viewModelScope.launch {
                repository.getMessagesForSession(session.id).collect { msgs ->
                    _sessionMessages.value = msgs
                }
            }
        }
    }

    fun deleteSession(session: ChatSession) {
        viewModelScope.launch {
            if (_activeSession.value?.id == session.id) {
                selectSession(null)
            }
            repository.deleteSession(session)
        }
    }

    fun sendMessage(content: String, useSearch: Boolean) {
        val session = _activeSession.value ?: return
        if (content.isBlank()) return

        viewModelScope.launch {
            _isLoading.value = true
            try {
                // 1. Save user message to database
                repository.addMessage(session.id, "user", content)

                // 2. Fetch full conversation from DB to provide to Gemini
                val currentMessages = _sessionMessages.value.toMutableList()
                // Append the user message manually if DB Flow hasn't fully updated yet, to avoid latency gaps
                if (currentMessages.isEmpty() || currentMessages.last().content != content) {
                    currentMessages.add(ChatMessage(sessionId = session.id, role = "user", content = content))
                }

                val systemPrompt = when (session.mode) {
                    "REPO_ANALYSIS" -> "You are an expert repository analysis AI. You describe file structures, code behaviors, architectural elements, and logic flows. Reference files accurately."
                    "REFACTORING" -> "You are an expert refactoring analyzer. Recommend specific modern practices, Kotlin idomatic patterns, performance optimizations, and readability improvements side-by-side."
                    "CHATGPT_RECIPE" -> "You are an expert AI Systems Architect specializing in Large Language Models and building ChatGPT-like applications. Explain pre-training, fine-tuning (RLHF/RLA), compute infrastructure (GPUs/TPUs), high-performance inference, vector search, embeddings, and chat user interfaces clearly."
                    else -> "You are a highly capable AI Coding Assistant. When answering inquiries, do your best to combine technical correctness with precise code explanations."
                }

                // 3. Call Gemini API
                val responseResult = repository.generateGeminiResponse(
                    messages = currentMessages,
                    mode = session.mode,
                    systemInstruction = systemPrompt,
                    useSearch = useSearch
                )

                if (responseResult.isSuccess) {
                    val response = responseResult.getOrNull()
                    val replyText = response?.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                        ?: "No translation or answer generated."

                    // 4. Extract search grounding metadata
                    val grounding = response?.candidates?.firstOrNull()?.groundingMetadata
                    val searchQueries = grounding?.webSearchQueries?.joinToString(";;;")
                    val citations = grounding?.groundingChunks?.mapNotNull { chunk ->
                        val title = chunk.web?.title?.replace("|||", " ")?.replace(";;;", " ") ?: "Web Source"
                        val uri = chunk.web?.uri ?: ""
                        if (uri.isNotBlank()) "$title|||$uri" else null
                    }?.joinToString(";;;")

                    // 5. Save model response to database
                    repository.addMessage(
                        sessionId = session.id,
                        role = "model",
                        content = replyText,
                        searchQueries = searchQueries,
                        citations = citations
                    )
                } else {
                    val error = responseResult.exceptionOrNull()
                    _errorMessage.value = error?.localizedMessage ?: "Gemini communication failed."
                    repository.addMessage(
                        sessionId = session.id,
                        role = "model",
                        content = "Sorry, I encountered an error answering your inquiry: ${error?.localizedMessage}. Please verify your API Key config."
                    )
                }
            } catch (e: Exception) {
                _errorMessage.value = "Failed to process message: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    // Repository Sync and Control Actions
    fun syncRepository(owner: String, repo: String) {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                // Ensure valid inputs
                val cleanOwner = owner.trim().replace(" ", "")
                val cleanRepo = repo.trim().replace(" ", "")

                if (cleanOwner.isBlank() || cleanRepo.isBlank()) {
                    _errorMessage.value = "Please center both GitHub Owner and Repository Name."
                    return@launch
                }

                val result = repository.syncGitHubRepository(cleanOwner, cleanRepo)
                if (result.isSuccess) {
                    val repoDb = result.getOrNull()
                    selectRepository(repoDb)
                } else {
                    _errorMessage.value = "Failed to sync repository. Ensure it is public and names are correct: ${result.exceptionOrNull()?.localizedMessage}"
                }
            } catch (e: Exception) {
                _errorMessage.value = "Sync error: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun selectRepository(repo: SyncedRepository?) {
        _activeRepository.value = repo
        _activeFile.value = null
        _activeFileContent.value = null
        _activeFileDocs.value = null
        _activeFileRefact.value = null

        if (repo != null) {
            viewModelScope.launch {
                repository.getFilesForRepository(repo.id).collect { files ->
                    _activeRepoFiles.value = files
                }
            }
        } else {
            _activeRepoFiles.value = emptyList()
        }
    }

    fun deleteRepository(repo: SyncedRepository) {
        viewModelScope.launch {
            if (_activeRepository.value?.id == repo.id) {
                selectRepository(null)
            }
            repository.deleteRepository(repo)
        }
    }

    // File Selection & Analysis
    fun selectFile(file: SyncedFile) {
        _activeFile.value = file
        _activeFileContent.value = file.content
        _activeFileDocs.value = file.documentation
        _activeFileRefact.value = file.refactoringSuggestion

        val repo = _activeRepository.value ?: return

        // If file content isn't cached locally yet, load it from GitHub Raw on-demand!
        if (file.content.isNullOrBlank()) {
            _localFileContentLoading.value = true
            viewModelScope.launch {
                val fetchRes = repository.getFileContent(
                    repo.owner, repo.name, repo.defaultBranch, file.path
                )
                if (fetchRes.isSuccess) {
                    val content = fetchRes.getOrNull()
                    _activeFileContent.value = content
                    // Reload file object from db to contain updated state
                    val reloadedFile = repository.loadLocalFile(repo.id, file.path)
                    if (reloadedFile != null) {
                        _activeFile.value = reloadedFile
                    }
                } else {
                    _errorMessage.value = "Failed to retrieve file contents: ${fetchRes.exceptionOrNull()?.localizedMessage}"
                }
                _localFileContentLoading.value = false
            }
        }
    }

    fun generateDocsForActiveFile() {
        val file = _activeFile.value ?: return
        val repo = _activeRepository.value ?: return

        viewModelScope.launch {
            _isLoading.value = true
            try {
                val result = repository.generateDocumentationForFile(
                    repo.id, file, repo.owner, repo.name, repo.defaultBranch
                )
                if (result.isSuccess) {
                    _activeFileDocs.value = result.getOrNull()
                    // Refresh file state to represent newly generated docs saved locally
                    val reloaded = repository.loadLocalFile(repo.id, file.path)
                    if (reloaded != null) {
                        _activeFile.value = reloaded
                    }
                } else {
                    _errorMessage.value = "Failing to build docs: ${result.exceptionOrNull()?.localizedMessage}"
                }
            } catch (e: Exception) {
                _errorMessage.value = "Generation failing: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun generateRefactorForActiveFile() {
        val file = _activeFile.value ?: return
        val repo = _activeRepository.value ?: return

        viewModelScope.launch {
            _isLoading.value = true
            try {
                val result = repository.generateRefactoringForFile(
                    repo.id, file, repo.owner, repo.name, repo.defaultBranch
                )
                if (result.isSuccess) {
                    _activeFileRefact.value = result.getOrNull()
                    // Refresh file
                    val reloaded = repository.loadLocalFile(repo.id, file.path)
                    if (reloaded != null) {
                        _activeFile.value = reloaded
                    }
                } else {
                    _errorMessage.value = "Failed legacy refactor suggest: ${result.exceptionOrNull()?.localizedMessage}"
                }
            } catch (e: Exception) {
                _errorMessage.value = "Generation failing: ${e.localizedMessage}"
            } finally {
                _isLoading.value = false
            }
        }
    }
}
