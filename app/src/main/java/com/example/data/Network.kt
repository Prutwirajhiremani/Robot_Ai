package com.example.data

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.*
import java.util.concurrent.TimeUnit

// --- Gemini API Models ---

data class Content(
    val parts: List<Part>,
    val role: String? = null
)

data class Part(
    val text: String? = null
)

data class SearchTool(
    val googleSearch: Map<String, Any> = mapOf()
)

data class GenerateContentRequest(
    val contents: List<Content>,
    val generationConfig: GenerationConfig? = null,
    val tools: List<SearchTool>? = null,
    val systemInstruction: Content? = null
)

data class GenerationConfig(
    val temperature: Float? = null,
    val topP: Float? = null,
    val topK: Int? = null,
    val candidateCount: Int? = null
)

data class GenerateContentResponse(
    val candidates: List<Candidate>?
)

data class Candidate(
    val content: Content?,
    val groundingMetadata: GroundingMetadata?
)

data class GroundingMetadata(
    val webSearchQueries: List<String>?,
    val groundingChunks: List<GroundingChunk>?
)

data class GroundingChunk(
    val web: WebSource?
)

data class WebSource(
    val uri: String?,
    val title: String?
)


// --- GitHub API Models ---

data class GitHubRepoResponse(
    val name: String,
    val description: String?,
    val default_branch: String,
    val stargazers_count: Int,
    val forks_count: Int,
    val language: String?
)

data class GitHubTreeResponse(
    val sha: String,
    val url: String,
    val tree: List<GitHubTreeEntry>,
    val truncated: Boolean
)

data class GitHubTreeEntry(
    val path: String,
    val mode: String,
    val type: String, // "blob" (file) or "tree" (dir)
    val sha: String,
    val size: Int?
)

// --- Retrofit API Interfaces ---

interface GeminiApiService {
    @POST("v1beta/models/gemini-3.5-flash:generateContent")
    suspend fun generateContent(
        @Query("key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse

    @POST("v1beta/models/gemini-3.1-pro-preview:generateContent")
    suspend fun generateContentPro(
        @Query("key") apiKey: String,
        @Body request: GenerateContentRequest
    ): GenerateContentResponse
}

interface GitHubApiService {
    @GET("repos/{owner}/{repo}")
    suspend fun getRepository(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Header("User-Agent") userAgent: String = "RobotAI-App"
    ): GitHubRepoResponse

    @GET("repos/{owner}/{repo}/git/trees/{branch}")
    suspend fun getTree(
        @Path("owner") owner: String,
        @Path("repo") repo: String,
        @Path("branch") branch: String,
        @Query("recursive") recursive: Int = 1,
        @Header("User-Agent") userAgent: String = "RobotAI-App"
    ): GitHubTreeResponse

    @GET
    suspend fun getRawContent(
        @Url url: String,
        @Header("User-Agent") userAgent: String = "RobotAI-App"
    ): ResponseBody
}

// --- Retrofit Clients ---

object NetworkManager {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val geminiService: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://generativelanguage.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GeminiApiService::class.java)
    }

    val githubService: GitHubApiService by lazy {
        Retrofit.Builder()
            .baseUrl("https://api.github.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GitHubApiService::class.java)
    }
}
