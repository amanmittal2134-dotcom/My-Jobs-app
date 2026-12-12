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
}
