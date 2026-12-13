package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.CampaignFormState
import com.example.data.JobSourcePlatform
import com.example.data.SortOption
import com.example.engine.ApifyService
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("RelayDesk", appName)
  }

  @Test
  fun `apify service builds indeed and naukri payloads and merges ai overrides`() {
    val service = ApifyService()
    val indeedForm = CampaignFormState(
      source = JobSourcePlatform.INDEED_JOBS,
      jobTitles = "UI/UX Designer",
      location = "India",
      experienceLevel = "1-2 years",
      sortBy = SortOption.DATE,
      scrapeLimit = 25,
    )
    val basePayload = service.buildCampaignInputPayload(indeedForm, aiRewrittenQuery = "UI UX Product Designer Figma")
    assertEquals("UI UX Product Designer Figma", basePayload.getString("position"))
    assertEquals("IN", basePayload.getString("country"))
    assertEquals(25, basePayload.getInt("maxItems"))
    assertTrue(basePayload.getJSONArray("startUrls").getJSONObject(0).getString("url").contains("in.indeed.com/jobs"))

    val merged = service.mergeCustomPayload(basePayload, JSONObject("""{"maxItems": 30, "customTag": "startup"}"""))
    assertEquals(30, merged.getInt("maxItems"))
    assertEquals("startup", merged.getString("customTag"))
    assertEquals("IN", merged.getString("country"))

    val naukriForm = indeedForm.copy(source = JobSourcePlatform.NAUKRI_JOBS)
    val naukriPayload = service.buildCampaignInputPayload(naukriForm)
    assertTrue(naukriPayload.getJSONArray("startUrls").getJSONObject(0).getString("url").contains("naukri.com"))
  }

  @Test
  fun `apify mcp client normalizes urls validates https and parses sse tools and results`() {
    val mcp = com.example.engine.ApifyMcpClient()

    val validUrl = mcp.normalizeAndValidateEndpoint(
      rawEndpoint = "https://mcp.apify.com",
      toolsFilter = "apimaestro/linkedin-posts-search-scraper-no-cookies",
      resolveDns = false,
    ).getOrThrow()
    assertTrue(validUrl.startsWith("https://mcp.apify.com?tools="))

    val blockedHttp = mcp.normalizeAndValidateEndpoint("http://mcp.apify.com", "", resolveDns = false)
    assertTrue(blockedHttp.isFailure)

    val blockedLocal = mcp.normalizeAndValidateEndpoint("https://localhost/mcp", "", resolveDns = false)
    assertTrue(blockedLocal.isFailure)

    val sseBody = """
      event: message
      data: {"jsonrpc":"2.0","id":2,"result":{"tools":[{"name":"search-actors","description":"Search Apify Store","inputSchema":{"type":"object","properties":{"search":{"type":"string"}}}}]}}
    """.trimIndent()
    val rpc = mcp.extractJsonRpcPayload(sseBody, expectedId = 2)!!
    val tools = mcp.parseToolsList(rpc)
    assertEquals(1, tools.size)
    assertEquals("search-actors", tools.first().name)

    val callRpc = JSONObject("""
      {
        "jsonrpc": "2.0",
        "id": 3,
        "result": {
          "isError": false,
          "content": [
            {"type": "text", "text": "[{\"title\":\"UI/UX Designer\",\"companyName\":\"Acme\",\"post_url\":\"https://linkedin.com/feed/1\",\"contactEmail\":\"hr@acme.com\"}]"}
          ]
        }
      }
    """.trimIndent())
    val callResult = mcp.parseToolCallResult("call-actor", callRpc, "Primary")
    assertEquals(false, callResult.isError)
    val extracted = mcp.extractStructuredItems(callResult.outputText)
    assertEquals(1, extracted.size)
    assertEquals("UI/UX Designer", extracted.first().getString("title"))
  }
}
