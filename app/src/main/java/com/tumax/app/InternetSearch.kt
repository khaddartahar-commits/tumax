package com.tumax.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object InternetSearch {

    suspend fun searchGitHubTools(query: String): String = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext "Usage: search-tools <keyword>"
        return@withContext try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://api.github.com/search/repositories?q=$encoded&sort=stars&per_page=8")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "tumax-android")
            }

            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                return@withContext "GitHub API Error ($code)"
            }

            val items = JSONObject(body).optJSONArray("items")
                ?: return@withContext "No tools found."

            buildString {
                appendLine("=== GitHub Tool Results: $query ===")
                for (i in 0 until items.length()) {
                    val item = items.getJSONObject(i)
                    val name = item.optString("full_name")
                    val stars = item.optInt("stargazers_count")
                    val desc = item.optString("description", "No description").take(120)
                    val htmlUrl = item.optString("html_url")
                    appendLine("${i + 1}. $name (★ $stars)")
                    appendLine("   $desc")
                    appendLine("   $htmlUrl")
                }
            }.trimEnd()
        } catch (e: Exception) {
            "Search failed: ${e.message}"
        }
    }

    suspend fun searchTermuxTopic(query: String = "", page: Int = 1): String = withContext(Dispatchers.IO) {
        return@withContext try {
            val baseQuery = if (query.isBlank()) "topic:termux-tool" else "${query.trim()} topic:termux-tool"
            val encoded = URLEncoder.encode(baseQuery, "UTF-8")
            val safePage = page.coerceAtLeast(1)
            val url = URL("https://api.github.com/search/repositories?q=$encoded&sort=stars&per_page=15&page=$safePage")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "tumax-android")
            }

            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            conn.disconnect()

            if (code !in 200..299) {
                return@withContext "GitHub API Error ($code)"
            }

            val root = JSONObject(body)
            val total = root.optInt("total_count", 0)
            val items = root.optJSONArray("items") ?: return@withContext "No termux-tool repos found."

            buildString {
                appendLine("=== GitHub topic:termux-tool (total: $total, page: $safePage) ===")
                for (i in 0 until items.length()) {
                    val item = items.getJSONObject(i)
                    val fullName = item.optString("full_name")
                    val stars = item.optInt("stargazers_count")
                    val lang = item.optString("language", "N/A")
                    val desc = item.optString("description", "No description").take(110)
                    val urlRepo = item.optString("html_url")
                    appendLine("${i + 1}. $fullName (★ $stars | $lang)")
                    appendLine("   $desc")
                    appendLine("   $urlRepo")
                }
                appendLine("Next page: termux-tools $query ${safePage + 1}".trim())
            }.trimEnd()
        } catch (e: Exception) {
            "termux-tool search failed: ${e.message}"
        }
    }

    suspend fun searchWeb(query: String): String = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext "Usage: search <query>"
        return@withContext try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = URL("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10000
                readTimeout = 10000
                setRequestProperty("User-Agent", "tumax-android")
            }
            val body = conn.inputStream.bufferedReader().readText()
            conn.disconnect()

            val json = JSONObject(body)
            val abstractText = json.optString("AbstractText")
            val abstractUrl = json.optString("AbstractURL")
            val related = json.optJSONArray("RelatedTopics")

            buildString {
                appendLine("=== Web Search: $query ===")
                if (abstractText.isNotBlank()) {
                    appendLine(abstractText)
                    if (abstractUrl.isNotBlank()) appendLine("Source: $abstractUrl")
                }
                if (related != null && related.length() > 0) {
                    appendLine("\n--- Related ---")
                    var count = 0
                    for (i in 0 until related.length()) {
                        val obj = related.optJSONObject(i) ?: continue
                        val text = obj.optString("Text")
                        val firstUrl = obj.optString("FirstURL")
                        if (text.isNotBlank()) {
                            appendLine("* ${text.take(140)}")
                            if (firstUrl.isNotBlank()) appendLine("  $firstUrl")
                            count++
                            if (count >= 5) break
                        }
                    }
                }
                if (abstractText.isBlank() && (related == null || related.length() == 0)) {
                    appendLine("No instant answer found. Try: search-tools $query")
                }
            }.trimEnd()
        } catch (e: Exception) {
            "Web search failed: ${e.message}"
        }
    }
}
