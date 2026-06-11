package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class AppRepository(private val context: Context) {
    private val db = AppDatabase.getDatabase(context)
    private val chatDao = db.chatDao()
    private val repositoryDao = db.repositoryDao()

    private val geminiService = NetworkManager.geminiService
    private val githubService = NetworkManager.githubService

    // Chat Session flow
    val allSessions: Flow<List<ChatSession>> = chatDao.getAllSessions()

    fun getMessagesForSession(sessionId: Int): Flow<List<ChatMessage>> {
        return chatDao.getMessagesForSession(sessionId)
    }

    suspend fun createSession(title: String, mode: String, owner: String? = null, name: String? = null): Long =
        withContext(Dispatchers.IO) {
            chatDao.insertSession(ChatSession(title = title, mode = mode, repoOwner = owner, repoName = name))
        }

    suspend fun deleteSession(session: ChatSession) = withContext(Dispatchers.IO) {
        chatDao.deleteSession(session)
    }

    suspend fun addMessage(
        sessionId: Int,
        role: String,
        content: String,
        searchQueries: String? = null,
        citations: String? = null
    ): Long = withContext(Dispatchers.IO) {
        chatDao.insertMessage(
            ChatMessage(
                sessionId = sessionId,
                role = role,
                content = content,
                searchQueries = searchQueries,
                citations = citations
            )
        )
    }

    // Repositories
    val allSyncedRepositories: Flow<List<SyncedRepository>> = repositoryDao.getAllRepositories()

    fun getFilesForRepository(repoId: Int): Flow<List<SyncedFile>> {
        return repositoryDao.getFilesForRepository(repoId)
    }

    suspend fun getRepositoryById(repoId: Int): SyncedRepository? = withContext(Dispatchers.IO) {
        repositoryDao.getRepositoryById(repoId)
    }

    suspend fun getRepositoryLocal(owner: String, name: String): SyncedRepository? = withContext(Dispatchers.IO) {
        repositoryDao.getRepository(owner, name)
    }

    suspend fun syncGitHubRepository(owner: String, repo: String): Result<SyncedRepository> =
        withContext(Dispatchers.IO) {
            try {
                // 1. Fetch details
                val repoDetails = githubService.getRepository(owner, repo)
                val defaultBranch = repoDetails.default_branch

                // Insert or Retrieve DB entry
                var dbRepo = repositoryDao.getRepository(owner, repo)
                val repoId = if (dbRepo != null) {
                    dbRepo.id
                } else {
                    val newId = repositoryDao.insertRepository(
                        SyncedRepository(
                            owner = owner,
                            name = repo,
                            defaultBranch = defaultBranch,
                            description = repoDetails.description
                        )
                    )
                    newId.toInt()
                }

                // 2. Fetch repo tree
                val treeResponse = githubService.getTree(owner, repo, defaultBranch)

                // 3. Keep database updated with file tree (only blobs/files)
                val existingFiles = repositoryDao.getFileByPath(repoId, "") // stub to verify

                treeResponse.tree.forEach { entry ->
                    if (entry.type == "blob") {
                        val fileLocal = repositoryDao.getFileByPath(repoId, entry.path)
                        if (fileLocal == null) {
                            repositoryDao.insertFile(
                                SyncedFile(
                                    repoId = repoId,
                                    path = entry.path,
                                    size = entry.size ?: 0
                                )
                            )
                        }
                    }
                }

                val finalRepo = repositoryDao.getRepositoryById(repoId) ?: SyncedRepository(
                    id = repoId,
                    owner = owner,
                    name = repo,
                    defaultBranch = defaultBranch,
                    description = repoDetails.description
                )

                Result.success(finalRepo)
            } catch (e: Exception) {
                Log.e("AppRepository", "Error syncing GitHub repo: ${e.message}", e)
                Result.failure(e)
            }
        }

    suspend fun deleteRepository(repo: SyncedRepository) = withContext(Dispatchers.IO) {
        repositoryDao.deleteRepository(repo)
    }

    // File content operations
    suspend fun getFileContent(repoOwner: String, repoName: String, branch: String, path: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                // Build raw GitHubusercontent URL
                val rawUrl = "https://raw.githubusercontent.com/$repoOwner/$repoName/$branch/$path"
                val responseBody = githubService.getRawContent(rawUrl)
                val content = responseBody.string()

                // Save inside Database
                val dbRepo = repositoryDao.getRepository(repoOwner, repoName)
                if (dbRepo != null) {
                    val dbFile = repositoryDao.getFileByPath(dbRepo.id, path)
                    if (dbFile != null) {
                        repositoryDao.updateFileContent(dbFile.id, content)
                    }
                }

                Result.success(content)
            } catch (e: Exception) {
                Log.e("AppRepository", "Error fetching file content from GitHub: ${e.message}", e)
                Result.failure(e)
            }
        }

    suspend fun loadLocalFile(repoId: Int, path: String): SyncedFile? = withContext(Dispatchers.IO) {
        repositoryDao.getFileByPath(repoId, path)
    }

    // --- Gemini Calls ---

    suspend fun generateGeminiResponse(
        messages: List<ChatMessage>,
        mode: String,
        systemInstruction: String? = null,
        useSearch: Boolean = false
    ): Result<GenerateContentResponse> = withContext(Dispatchers.IO) {
        try {
            val apiKey = BuildConfig.GEMINI_API_KEY
            if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
                return@withContext Result.failure(Exception("Gemini API key is unconfigured. Please configure it in your Secrets panel in Google AI Studio."))
            }

            // Convert local messages representation to Gemini API Content payload
            val contentsPayload = messages.map { message ->
                Content(
                    parts = listOf(Part(text = message.content)),
                    role = if (message.role == "user") "user" else "model"
                )
            }

            val request = GenerateContentRequest(
                contents = contentsPayload,
                tools = if (useSearch) listOf(SearchTool()) else null,
                systemInstruction = systemInstruction?.let {
                    Content(parts = listOf(Part(text = it)))
                }
            )

            // For complex text tasks/code, use Pro, for simple use flash! Wait, let's use Flash for general or quick search grounding and Pro if needed, or stick to flash as default for speedy and low latency. Let's make a choice: if the mode is Repo Analysis, Pro is excellent; if not, Flash is incredibly fast. Let's let both call go through flash-3.5 or fallback to 3.1-pro-preview based on configuration.
            val modelResponse = if (mode == "REFACTORING" || mode == "REPO_ANALYSIS") {
                geminiService.generateContentPro(apiKey, request)
            } else {
                geminiService.generateContent(apiKey, request)
            }

            Result.success(modelResponse)
        } catch (e: Exception) {
            Log.e("AppRepository", "Gemini API error: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Generate documentation for a specific file
    suspend fun generateDocumentationForFile(repoId: Int, file: SyncedFile, repoOwner: String, repoName: String, branch: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                // Ensure file content is fetched first
                val content = if (file.content.isNullOrBlank()) {
                    val fetchRes = getFileContent(repoOwner, repoName, branch, file.path)
                    if (fetchRes.isFailure) {
                        return@withContext Result.failure(fetchRes.exceptionOrNull() ?: Exception("Failed to fetch file contents"))
                    }
                    fetchRes.getOrNull()!!
                } else {
                    file.content
                }

                val prompt = """
                    You are an expert software engineer and technical writer. Provide extremely detailed, comprehensive natural language documentation for the following source code file: `${file.path}`.
                    include:
                    1. Summary and purpose of the file.
                    2. Description of core classes, functions, variables, and parameters.
                    3. Architectural insights (how this file fits in the overall system, potential patterns used).
                    4. Clear explanation of logic flows.
                    
                    Here is the complete source code:
                    ```
                    $content
                    ```
                """.trimIndent()

                val messages = listOf(ChatMessage(sessionId = 0, role = "user", content = prompt))
                val responseResult = generateGeminiResponse(messages, "REPO_ANALYSIS", "You are an expert technical documentator.", useSearch = false)

                if (responseResult.isSuccess) {
                    val docText = responseResult.getOrNull()?.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                        ?: "No documentation generated."
                    repositoryDao.updateFileDocs(file.id, docText)
                    Result.success(docText)
                } else {
                    Result.failure(responseResult.exceptionOrNull() ?: Exception("Gemini doc generation failed"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    // Generate refactoring suggestion for a specific file
    suspend fun generateRefactoringForFile(repoId: Int, file: SyncedFile, repoOwner: String, repoName: String, branch: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                // Ensure file content is fetched first
                val content = if (file.content.isNullOrBlank()) {
                    val fetchRes = getFileContent(repoOwner, repoName, branch, file.path)
                    if (fetchRes.isFailure) {
                        return@withContext Result.failure(fetchRes.exceptionOrNull() ?: Exception("Failed to fetch file contents"))
                    }
                    fetchRes.getOrNull()!!
                } else {
                    file.content
                }

                val prompt = """
                    You are an elite code reviewer and performance engineer. Analyze the following legacy code file: `${file.path}`.
                    Recommend specific refactoring actions to enhance:
                    1. Execution performance & compute efficiency.
                    2. Readability, clean-coding best practices, and maintainability.
                    3. Idiomatic updates (e.g. Kotlin standard scopes, modern flow patterns, null-safety).
                    
                    Structure your response with:
                    - **Overall Assessment**: A score out of 10 and summary of tech debt.
                    - **Detailed Refactoring Recommendations**: Direct line-item analysis mapping changes.
                    - **Optimized & Refactored Code Block**: Provide the fully refactored, production-ready replacement code that preserves original business logic flawlessly. Add comments explaining modifications.
                    
                    Code to analyze:
                    ```
                    $content
                    ```
                """.trimIndent()

                val messages = listOf(ChatMessage(sessionId = 0, role = "user", content = prompt))
                val responseResult = generateGeminiResponse(messages, "REFACTORING", "You are an elite code optimization assistant.", useSearch = false)

                if (responseResult.isSuccess) {
                    val refactText = responseResult.getOrNull()?.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                        ?: "No refactoring suggested."
                    repositoryDao.updateFileRefactoring(file.id, refactText)
                    Result.success(refactText)
                } else {
                    Result.failure(responseResult.exceptionOrNull() ?: Exception("Gemini refactoring call failed"))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
