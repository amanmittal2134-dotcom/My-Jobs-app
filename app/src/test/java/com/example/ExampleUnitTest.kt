package com.example

import com.example.data.ZohoRegion
import com.example.engine.ZohoMailService
import com.example.ui.theme.AppFontStyle
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.buildRelayDeskTypography
import org.junit.Assert.*
import org.junit.Test

/**
 * Local JVM unit tests for theme initialization, security validation, scraping normalizers, and Zoho OAuth2 handling.
 */
class ExampleUnitTest {
  @Test
  fun typographyAndFontsInitializeCleanly() {
    assertEquals(10, AppFontStyle.entries.size)
    AppFontStyle.entries.forEach { style ->
      assertNotNull(style.fontFamily)
      assertNotNull(buildRelayDeskTypography(style, 1.0f))
    }
    assertNotNull(MonoFontFamily)
  }

  @Test
  fun zohoServerBasedAuthUrlUsesConfiguredRedirectUriAndOfflineConsent() {
    val service = ZohoMailService()
    val url = service.buildOAuthAuthorizeUrl(
      region = ZohoRegion.IN,
      clientId = " \"1000.TESTCLIENTID\" ",
      redirectUri = "https://localhost/zoho-callback",
    )
    assertTrue(url.startsWith("https://accounts.zoho.in/oauth/v2/auth?"))
    assertTrue(url.contains("client_id=1000.TESTCLIENTID"))
    assertTrue(url.contains("response_type=code"))
    assertTrue(url.contains("access_type=offline"))
    assertTrue(url.contains("prompt=consent"))
    assertTrue(url.contains("redirect_uri=https%3A%2F%2Flocalhost%2Fzoho-callback"))
    assertTrue(url.contains("ZohoMail.messages.ALL"))
    assertTrue(url.contains("ZohoMail.accounts.READ"))
    assertTrue(url.contains("ZohoMail.folders.READ"))
  }

  @Test
  fun zohoCallbackParserExtractsCodeRegionAndRedirectFromServerCallbackUrl() {
    val callback = "https://localhost/zoho-callback?code=1000.abc123.xyz789&location=in&accounts-server=https%3A%2F%2Faccounts.zoho.in"
    val parsed = ZohoMailService.parseOAuthCallbackInput(callback)
    assertEquals("1000.abc123.xyz789", parsed.code)
    assertEquals(ZohoRegion.IN, parsed.detectedRegion)
    assertEquals("https://localhost/zoho-callback", parsed.callbackRedirectUri)
    assertEquals("", parsed.oauthError)
  }

  @Test
  fun zohoCallbackParserHandlesUsAndAuLocationCodesAndDeepLinks() {
    val usCallback = "https://myapp.example.com/oauth/zoho?code=1000.uscode&location=us&accounts-server=https%3A%2F%2Faccounts.zoho.com"
    val usParsed = ZohoMailService.parseOAuthCallbackInput(usCallback)
    assertEquals("1000.uscode", usParsed.code)
    assertEquals(ZohoRegion.COM, usParsed.detectedRegion)
    assertEquals("https://myapp.example.com/oauth/zoho", usParsed.callbackRedirectUri)

    val auDeepLink = "relaydesk://zoho-callback?code=1000.aucode&location=au"
    val auParsed = ZohoMailService.parseOAuthCallbackInput(auDeepLink)
    assertEquals("1000.aucode", auParsed.code)
    assertEquals(ZohoRegion.COM_AU, auParsed.detectedRegion)
    assertEquals("relaydesk://zoho-callback", auParsed.callbackRedirectUri)
  }

  @Test
  fun zohoCallbackParserAcceptsRawCodeAndReportsOAuthErrors() {
    val raw = ZohoMailService.parseOAuthCallbackInput("  \"1000.rawcode.999\"  ")
    assertEquals("1000.rawcode.999", raw.code)
    assertNull(raw.detectedRegion)
    assertNull(raw.callbackRedirectUri)

    val denied = ZohoMailService.parseOAuthCallbackInput("https://localhost/zoho-callback?error=access_denied")
    assertEquals("access_denied", denied.oauthError)
    assertEquals("", denied.code)
  }

  @Test
  fun zohoAccountsServerAllowlistRejectsNonZohoOrInsecureHosts() {
    assertEquals(ZohoRegion.EU, ZohoMailService.resolveOfficialZohoRegionFromAccountsServer("https://accounts.zoho.eu"))
    assertNull(ZohoMailService.resolveOfficialZohoRegionFromAccountsServer("http://accounts.zoho.in"))
    assertNull(ZohoMailService.resolveOfficialZohoRegionFromAccountsServer("https://accounts.zoho.in.evil.example"))
    assertNull(ZohoMailService.resolveOfficialZohoRegionFromAccountsServer("https://evil.example/accounts.zoho.in"))
    assertNull(ZohoMailService.resolveOfficialZohoRegionFromAccountsServer("https://user@accounts.zoho.in"))
    assertNull(ZohoMailService.resolveOfficialZohoRegionFromAccountsServer("https://accounts.zoho.in:8443"))
  }

  @Test
  fun securityValidatorBlocksSsrfUnsafeIntentsCrlfAndPathTraversal() {
    // SSRF & cleartext blocking
    assertTrue(com.example.security.NetworkSecurityValidator.validatePublicHttpsUrl("http://127.0.0.1/admin").isFailure)
    assertTrue(com.example.security.NetworkSecurityValidator.validatePublicHttpsUrl("https://169.254.169.254/latest/meta-data").isFailure)
    assertTrue(com.example.security.NetworkSecurityValidator.validatePublicHttpsUrl("https://10.0.0.1/internal").isFailure)
    assertTrue(com.example.security.NetworkSecurityValidator.validatePublicHttpsUrl("https://localhost:8080/hook").isFailure)
    assertTrue(com.example.security.NetworkSecurityValidator.validatePublicHost("192.168.1.1").isFailure)
    assertTrue(com.example.security.NetworkSecurityValidator.validatePublicHost("127.0.0.1").isFailure)

    // Unsafe Intent URI scheme & local target blocking
    assertFalse(com.example.security.NetworkSecurityValidator.isSafeBrowserUrl("intent://scan/#Intent;scheme=zxing;end"))
    assertFalse(com.example.security.NetworkSecurityValidator.isSafeBrowserUrl("javascript:alert(1)"))
    assertFalse(com.example.security.NetworkSecurityValidator.isSafeBrowserUrl("file:///data/data/com.example/files"))
    assertFalse(com.example.security.NetworkSecurityValidator.isSafeBrowserUrl("http://127.0.0.1:8080/internal"))
    assertTrue(com.example.security.NetworkSecurityValidator.isSafeBrowserUrl("https://www.naukri.com/ui-ux-designer-jobs"))

    // SMTP/IMAP CRLF injection sanitization
    val sanitized = com.example.security.NetworkSecurityValidator.sanitizeHeaderOrProtocolValue("Hello\r\nBcc: attacker@evil.com\nSubject: Pwned")
    assertFalse(sanitized.contains("\r"))
    assertFalse(sanitized.contains("\n"))

    // AI model path traversal validation
    assertTrue(com.example.security.NetworkSecurityValidator.validateModelIdentifier("../../v1/files").isFailure)
    assertTrue(com.example.security.NetworkSecurityValidator.validateModelIdentifier("gemini-2.5-flash?key=leak").isFailure)
    assertTrue(com.example.security.NetworkSecurityValidator.validateModelIdentifier("gemini-2.5-flash").isSuccess)

    // Secret redaction
    val redacted = com.example.security.NetworkSecurityValidator.redactSecrets("Auth failed for Bearer apify_api_1234567890abcdef and key=AIzaSySecretKey12345")
    assertFalse(redacted.contains("apify_api_1234567890abcdef"))
    assertFalse(redacted.contains("AIzaSySecretKey12345"))
  }

  @Test
  fun apifyNormalizerExtractsPhoneFormsForumsAndBuildsNaukriIndeedLinks() {
    val postText = "Hiring UI/UX Designer in Bengaluru! WhatsApp HR at +91 98765-43210 or fill https://forms.gle/abc123XYZ today."
    assertEquals("+919876543210", com.example.engine.ApifyNormalizer.extractBestPhoneNumber(postText))
    assertEquals("https://forms.gle/abc123XYZ", com.example.engine.ApifyNormalizer.extractApplicationOrForumUrl(postText))
    assertEquals("Apply Form", com.example.engine.ApifyNormalizer.classifyLinkKind("https://forms.gle/abc123XYZ"))
    assertEquals("Forum / Group", com.example.engine.ApifyNormalizer.classifyLinkKind("https://www.reddit.com/r/developersIndia/comments/xyz"))
    assertEquals("Career Website", com.example.engine.ApifyNormalizer.classifyLinkKind("https://boards.greenhouse.io/razorpay/jobs/123"))

    val naukriUrl = com.example.engine.ApifyNormalizer.buildNaukriSearchUrl(
      jobProfile = "UI/UX Designer",
      location = "Bengaluru",
      experience = "1-2 years",
      sortBy = com.example.data.SortOption.DATE,
    )
    assertEquals("https://www.naukri.com/ui-ux-designer-jobs-in-bengaluru?experience=1&sort=date", naukriUrl)

    val indeedUrl = com.example.engine.ApifyNormalizer.buildIndeedSearchUrl(
      jobProfile = "Product Designer",
      location = "India",
      sortBy = com.example.data.SortOption.DATE,
    )
    assertTrue(indeedUrl.startsWith("https://in.indeed.com/jobs?q=Product+Designer&l=India&sort=date"))
  }

  @Test
  fun multiLocationAndLinkedInPostsSortPayloadsWork() {
    val query = com.example.engine.ApifyNormalizer.buildExpandedLinkedInPostsQuery(
      jobTitles = "UI/UX Designer, Product Designer",
      location = "India, Meerut, Uttar Pradesh",
      experience = "1-2 years",
    )
    assertTrue(query.contains("(\"UI/UX Designer\" OR \"Product Designer\")"))
    assertTrue(query.contains("(\"Meerut\" OR \"Uttar Pradesh\" OR \"India\")"))

    assertEquals(
      "Meerut, Uttar Pradesh",
      com.example.engine.ApifyNormalizer.primarySearchLocation("India, Meerut, Uttar Pradesh")
    )
    assertTrue(com.example.engine.ApifyNormalizer.isIndianLocation("Meerut, Uttar Pradesh"))

    val meerutNaukri = com.example.engine.ApifyNormalizer.buildNaukriSearchUrl(
      jobProfile = "Android Developer",
      location = "India, Meerut, Uttar Pradesh",
      experience = "1-2 years",
      sortBy = com.example.data.SortOption.DATE,
    )
    assertEquals("https://www.naukri.com/android-developer-jobs-in-meerut?experience=1&sort=date", meerutNaukri)

    val meerutIndeed = com.example.engine.ApifyNormalizer.buildIndeedSearchUrl(
      jobProfile = "Android Developer",
      location = "Meerut, Uttar Pradesh",
      sortBy = com.example.data.SortOption.DATE,
    )
    assertTrue(meerutIndeed.startsWith("https://in.indeed.com/jobs?"))
    assertTrue(meerutIndeed.contains("Meerut"))
  }

  @Test
  fun apifyMcpEndpointNormalizationAndValidation() {
    val mcp = com.example.engine.ApifyMcpClient()
    val defaultUrl = mcp.normalizeAndValidateEndpoint("", "", resolveDns = false).getOrThrow()
    assertEquals("https://mcp.apify.com", defaultUrl)

    val withTools = mcp.normalizeAndValidateEndpoint(
      rawEndpoint = "https://mcp.apify.com",
      toolsFilter = "apimaestro/linkedin-posts-search-scraper-no-cookies",
      resolveDns = false,
    ).getOrThrow()
    assertTrue(withTools.startsWith("https://mcp.apify.com?tools="))
    assertTrue(withTools.contains("linkedin-posts-search-scraper-no-cookies"))

    assertTrue(mcp.normalizeAndValidateEndpoint("http://mcp.apify.com", "", resolveDns = false).isFailure)
    assertTrue(mcp.normalizeAndValidateEndpoint("https://127.0.0.1/mcp", "", resolveDns = false).isFailure)
  }

  @Test
  fun emailContentSanitizerFixesCssEntitiesSpacingAndPlaceholders() {
    val cssOnlyTruncatedSummary = """
      <style>
      div.zm_7844452204769392636_parse_4841542089881145194 { margin: 0; padding: 0; width: 100%!important }
      div.zm_7844452204769392636_parse_4841542089881145194 table { border-collapse: collapse }
      div.zm_7844452204769392636_parse_4841542089881145194 img { border: 0; outline: none; text-decoration: none }
    """.trimIndent()
    assertEquals("", com.example.engine.EmailContentSanitizer.cleanHtmlToReadableText(cssOnlyTruncatedSummary))

    val spacedHtmlEmail = """
      <html><head><style>.zm_1 { margin: 0; }</style></head>
      <body>
        <table>
          <tr>
            <td>
              <p>Hey Aman,</p>
            </td>
          </tr>
          <tr><td>&nbsp;</td></tr>
          <tr><td>&nbsp;</td></tr>
          <tr><td>&nbsp;</td></tr>
          <tr>
            <td>
              <p>Most recruiters don&rsquo;t go beyond page 2.</p>
            </td>
          </tr>
        </table>
      </body></html>
    """.trimIndent()
    val cleanedBody = com.example.engine.EmailContentSanitizer.cleanHtmlToReadableText(spacedHtmlEmail)
    assertEquals("Hey Aman,\n\nMost recruiters don\u2019t go beyond page 2.", cleanedBody)

    // Entity-encoded Zoho addresses & "Not Provided" placeholders
    assertEquals("harish@cyborn.in", com.example.engine.EmailContentSanitizer.cleanAddressField("&lt;harish@cyborn.in&gt;"))
    assertEquals("Harish", com.example.engine.EmailContentSanitizer.senderDisplayName("&lt;harish@cyborn.in&gt;"))
    assertEquals("HA", com.example.engine.EmailContentSanitizer.senderInitials("&lt;harish@cyborn.in&gt;"))
    assertEquals("harish@cyborn.in", com.example.engine.EmailContentSanitizer.extractRawEmail("&lt;harish@cyborn.in&gt;"))
    assertEquals("", com.example.engine.EmailContentSanitizer.cleanAddressField("Not Provided"))
  }

  @Test
  fun modelIdentifierNormalizationAndPresetsWorkCleanly() {
    val validator = com.example.security.NetworkSecurityValidator
    assertEquals(
      "gemini-3.5-flash-lite",
      validator.normalizeModelIdentifier("Gemini 3.5 Flash Lite", "GEMINI_API")
    )
    assertEquals(
      "gemini-2.5-flash",
      validator.normalizeModelIdentifier("models/gemini-2.5-flash", "GEMINI_API")
    )
    assertEquals(
      "google/gemini-2.0-flash-exp:free",
      validator.normalizeModelIdentifier("google/gemini-2.0-flash-exp:free", "OPENROUTER")
    )
    assertEquals(
      "gemini-3.5-flash-lite",
      validator.validateModelIdentifier("Gemini 3.5 Flash Lite").getOrThrow()
    )
    assertTrue(validator.validateModelIdentifier("../../v1/files").isFailure)

    com.example.data.AiProviderType.entries.forEach { provider ->
      assertTrue(provider.suggestedModels.isNotEmpty())
      assertTrue(validator.validateModelIdentifier(provider.defaultModel).isSuccess)
    }
  }

  @Test
  fun kanbanStageMappingCoversAllLeadStatuses() {
    assertEquals(com.example.data.KanbanStage.PROSPECTS, com.example.data.KanbanStage.fromLeadStatus(com.example.data.LeadStatus.READY))
    assertEquals(com.example.data.KanbanStage.PROSPECTS, com.example.data.KanbanStage.fromLeadStatus(com.example.data.LeadStatus.CAREER_PAGE))
    assertEquals(com.example.data.KanbanStage.APPLIED, com.example.data.KanbanStage.fromLeadStatus(com.example.data.LeadStatus.SENT))
    assertEquals(com.example.data.KanbanStage.APPLIED, com.example.data.KanbanStage.fromLeadStatus(com.example.data.LeadStatus.APPLIED_MANUAL))
    assertEquals(com.example.data.KanbanStage.INTERVIEWING, com.example.data.KanbanStage.fromLeadStatus(com.example.data.LeadStatus.REPLIED))
    assertEquals(com.example.data.KanbanStage.INTERVIEWING, com.example.data.KanbanStage.fromLeadStatus(com.example.data.LeadStatus.INTERVIEWING))
    assertEquals(com.example.data.KanbanStage.OFFER, com.example.data.KanbanStage.fromLeadStatus(com.example.data.LeadStatus.OFFER))
    assertEquals(com.example.data.KanbanStage.CLOSED, com.example.data.KanbanStage.fromLeadStatus(com.example.data.LeadStatus.REJECTED))
    assertEquals(com.example.data.KanbanStage.CLOSED, com.example.data.KanbanStage.fromLeadStatus(com.example.data.LeadStatus.SKIPPED))
    assertEquals(com.example.data.KanbanStage.CLOSED, com.example.data.KanbanStage.fromLeadStatus(com.example.data.LeadStatus.BOUNCED))
  }

  @Test
  fun kanbanCsvExporterBuildsReportWithStageHistoryAndEscaping() {
    val utc = java.util.TimeZone.getTimeZone("UTC")
    val exporter = com.example.engine.KanbanCsvExporter

    // 1. History entry formatting + 50-entry cap
    var history = emptyList<String>()
    repeat(55) { idx ->
      history = exporter.appendHistory(
        existing = history,
        stage = com.example.data.KanbanStage.INTERVIEWING,
        status = com.example.data.LeadStatus.INTERVIEWING,
        detail = "Round $idx | Technical\nReview",
        timestampMs = 1_700_000_000_000L + (idx * 60_000L),
      )
    }
    assertEquals(50, history.size)
    assertFalse(history.last().contains("\n"))
    assertTrue(history.last().contains("Round 54 / Technical Review"))

    // 2. Build CSV across stages + formula safety + phone preservation + legacy fallback
    val offerLead = com.example.data.JobLead(
      id = "lead_offer",
      jobTitle = "Senior Designer, \"Core\"",
      companyName = "=EVIL()",
      location = "Bengaluru, India",
      experience = "3-5 yrs",
      sourcePlatform = com.example.data.JobSourcePlatform.LINKEDIN_JOBS.name,
      aiMatchScore = 92,
      contactEmail = "@hr@acme.com",
      contactPhone = "+919876543210",
      applicationLink = "https://acme.example.com/jobs/1",
      status = com.example.data.LeadStatus.OFFER.name,
      stageNotes = "18 LPA offered, review Friday",
      stageHistory = listOf(
        exporter.formatHistoryEntry(
          stage = com.example.data.KanbanStage.APPLIED,
          status = com.example.data.LeadStatus.SENT,
          detail = "Email sent to hr@acme.com",
          timestampMs = 1_700_000_000_000L,
        ),
        exporter.formatHistoryEntry(
          stage = com.example.data.KanbanStage.OFFER,
          status = com.example.data.LeadStatus.OFFER,
          detail = "Moved stage — 18 LPA offered",
          timestampMs = 1_700_086_400_000L,
        ),
      ),
    )
    val closedLegacyLead = com.example.data.JobLead(
      id = "lead_closed",
      jobTitle = "Product Intern",
      companyName = "Beta Labs",
      sourcePlatform = com.example.data.JobSourcePlatform.NAUKRI_JOBS.name,
      status = com.example.data.LeadStatus.REJECTED.name,
      stageNotes = "Position filled",
      stageHistory = emptyList(),
    )

    val fullCsv = exporter.buildCsvReport(
      leads = listOf(closedLegacyLead, offerLead),
      includeClosed = true,
      timeZone = utc,
    )
    val fullLines = fullCsv.trim().lines()
    assertEquals(3, fullLines.size)
    assertTrue(fullLines[0].startsWith("Lead ID,Kanban Stage,Status,Job Title"))
    // Offer lead appears before Closed lead when sorted by KanbanStage
    assertTrue(fullLines[1].startsWith("lead_offer,Offer,Offer,"))
    assertTrue(fullLines[1].contains("\"Senior Designer, \"\"Core\"\"\""))
    assertTrue(fullLines[1].contains("'=EVIL()"))
    assertTrue(fullLines[1].contains("'@hr@acme.com"))
    assertTrue(fullLines[1].contains("+919876543210"))
    assertTrue(fullLines[1].contains("Applied (Sent) — Email sent to hr@acme.com"))
    assertTrue(fullLines[1].contains("Offer (Offer) — Moved stage — 18 LPA offered"))
    // Closed legacy fallback renders readable timeline even with empty stageHistory
    assertTrue(fullLines[2].startsWith("lead_closed,Closed,Rejected,"))
    assertTrue(fullLines[2].contains("Captured via Naukri Jobs ; Closed (Rejected) — Position filled"))

    // 3. Respect includeClosed = false
    val activeOnlyCsv = exporter.buildCsvReport(
      leads = listOf(closedLegacyLead, offerLead),
      includeClosed = false,
      timeZone = utc,
    )
    assertEquals(2, activeOnlyCsv.trim().lines().size)
    assertFalse(activeOnlyCsv.contains("lead_closed"))
  }

  @Test
  fun unreadRecruiterReplyDetectionMatchesLeadsAndExcludesBouncesAndReadMail() {
    val service = ZohoMailService()
    val leads = listOf(
      com.example.data.JobLead(
        id = "lead_1",
        jobTitle = "Product Designer",
        companyName = "Razorpay",
        contactEmail = "ananya@razorpay.com",
        status = com.example.data.LeadStatus.SENT.name,
      ),
      com.example.data.JobLead(
        id = "lead_2",
        jobTitle = "UI Engineer",
        companyName = "Swiggy",
        contactEmail = "careers@swiggy.in",
        status = com.example.data.LeadStatus.SENT.name,
      ),
    )

    val inbox = listOf(
      // Unread direct match via domain & sender
      com.example.data.MailMessage(
        messageId = "msg_domain_match",
        fromAddress = "Meera <meera@razorpay.com>",
        toAddress = "amanmittal2134@gmail.com",
        subject = "Re: Product Designer interview round",
        snippet = "<p>Hi Aman, can we schedule a call tomorrow?</p>",
        receivedTimeMs = 2_000L,
        unread = true,
      ),
      // Unread recruiter keyword match without saved lead
      com.example.data.MailMessage(
        messageId = "msg_keyword_match",
        fromAddress = "Talent Acquisition <talent@cred.club>",
        toAddress = "amanmittal2134@gmail.com",
        subject = "Shortlisted for Design Assessment",
        snippet = "Congrats, you are shortlisted for next round.",
        receivedTimeMs = 3_000L,
        unread = true,
      ),
      // Bounce should be ignored
      com.example.data.MailMessage(
        messageId = "msg_bounce",
        fromAddress = "MAILER-DAEMON@zoho.in",
        toAddress = "amanmittal2134@gmail.com",
        subject = "Undelivered Mail Returned to Sender",
        snippet = "Address not found for careers@swiggy.in",
        receivedTimeMs = 4_000L,
        unread = true,
      ),
      // Already read message should not appear in unread replies
      com.example.data.MailMessage(
        messageId = "msg_already_read",
        fromAddress = "ananya@razorpay.com",
        toAddress = "amanmittal2134@gmail.com",
        subject = "Earlier reply",
        snippet = "Thanks for sending your portfolio.",
        receivedTimeMs = 5_000L,
        unread = false,
      ),
      // Unread unrelated newsletter should be ignored
      com.example.data.MailMessage(
        messageId = "msg_newsletter",
        fromAddress = "digest@medium.com",
        toAddress = "amanmittal2134@gmail.com",
        subject = "Weekly design stories",
        snippet = "Top 5 articles this week",
        receivedTimeMs = 6_000L,
        unread = true,
      ),
    )

    val unreadReplies = service.findUnreadRecruiterReplies(inbox, leads)
    assertEquals(2, unreadReplies.size)
    // Sorted newest first
    assertEquals("msg_keyword_match", unreadReplies[0].messageId)
    assertFalse(unreadReplies[0].directLeadMatch)
    assertEquals("Cred", unreadReplies[0].companyName)

    assertEquals("msg_domain_match", unreadReplies[1].messageId)
    assertTrue(unreadReplies[1].directLeadMatch)
    assertEquals("Razorpay", unreadReplies[1].companyName)
    assertEquals("Product Designer", unreadReplies[1].jobTitle)
    assertEquals("Hi Aman, can we schedule a call tomorrow?", unreadReplies[1].snippet)
  }

  @Test
  fun coverLetterPromptBuilderGroundsScrapedJobAndParsesStructuredJson() {
    val lead = com.example.data.JobLead(
      id = "lead_cl_1",
      jobTitle = "Senior Jetpack Compose Engineer",
      companyName = "CRED",
      location = "Bengaluru, India",
      experience = "3-5 years",
      contactName = "Riya Sharma",
      contactEmail = "riya@cred.club",
      applicationLink = "https://careers.cred.club/jobs/compose",
      salaryText = "₹28 - 36 LPA",
      detectedSkills = listOf("Jetpack Compose", "Kotlin Coroutines", "Material 3"),
      jobDescription = "Looking for a mobile engineer to build fluid Material 3 payment flows using Jetpack Compose and Kotlin Coroutines.",
      sourcePlatform = com.example.data.JobSourcePlatform.LINKEDIN_JOBS.name,
    )
    val resume = com.example.data.ResumeRecord(
      id = "res_1",
      fileName = "Aman_Android_Resume.pdf",
      candidateName = "Aman Mittal",
      candidateSummary = "Android & Product Engineer shipping fintech Compose apps.",
      extractedSkills = listOf("Kotlin", "Jetpack Compose", "Firebase"),
      extractedText = "Built real-time UPI checkout and Material 3 design systems.",
    )
    val prefs = com.example.data.WorkspacePreferences(
      senderFullName = "Aman Mittal",
      senderEmail = "amanmittal2134@gmail.com",
      senderPortfolioUrl = "https://aman.design",
      senderSignature = "Best,\nAman Mittal",
      includeSocialLinks = true,
    )

    val prompt = com.example.engine.CoverLetterPromptBuilder.buildPrompt(
      lead = lead,
      tone = com.example.data.CoverLetterTone.TECHNICAL_DEEP_DIVE,
      length = com.example.data.CoverLetterLength.STANDARD,
      customFocusPrompt = "Mention UPI checkout latency optimization",
      includeResumeContext = true,
      includePortfolioLinks = true,
      resume = resume,
      prefs = prefs,
      trainingBlock = "=== USER AI TRAINING BRAIN ===\nKeep paragraphs concise.",
    )
    assertTrue(prompt.contains("Senior Jetpack Compose Engineer"))
    assertTrue(prompt.contains("CRED"))
    assertTrue(prompt.contains("₹28 - 36 LPA"))
    assertTrue(prompt.contains("https://careers.cred.club/jobs/compose"))
    assertTrue(prompt.contains("Material 3 payment flows"))
    assertTrue(prompt.contains("Technical Deep-Dive"))
    assertTrue(prompt.contains("130–185 words"))
    assertTrue(prompt.contains("Mention UPI checkout latency optimization"))
    assertTrue(prompt.contains("Aman_Android_Resume.pdf"))
    assertTrue(prompt.contains("https://aman.design"))

    val json = """
      {
        "subject": "Jetpack Compose Engineer for CRED — Aman Mittal",
        "body": "Hi Riya,\n\nYour note about Material 3 payment flows caught my eye.\n\nBest,\nAman Mittal",
        "matchedHighlights": [
          "Jetpack Compose UI architecture",
          "Material 3 fintech checkout flows"
        ],
        "openingHook": "Led with Material 3 payment flow alignment"
      }
    """.trimIndent()
    val parsed = com.example.engine.CoverLetterPromptBuilder.parseCoverLetterStudioJson(
      jsonStr = json,
      lead = lead,
      prefs = prefs,
      modelUsed = "Firebase AI · gemini-4-hydrogen",
    )
    assertEquals("Jetpack Compose Engineer for CRED — Aman Mittal", parsed.subject)
    assertTrue(parsed.body.contains("Material 3 payment flows"))
    assertEquals(2, parsed.matchedHighlights.size)
    assertEquals("Led with Material 3 payment flow alignment", parsed.openingHook)
    assertEquals("Firebase AI · gemini-4-hydrogen", parsed.modelUsed)

    val partialStream = """{"subject":"Compose Engineer — CRED","body":"Hi Riya,\n\nI built Material 3"""
    val preview = com.example.engine.CoverLetterPromptBuilder.extractLiveStreamingPreview(partialStream)
    assertTrue(preview.contains("Subject: Compose Engineer — CRED"))
    assertTrue(preview.contains("Hi Riya,\n\nI built Material 3"))

    assertTrue(
      com.example.engine.CoverLetterPromptBuilder.isFirebaseSetupOrAppCheckError(
        IllegalStateException("HTTP 403 App Check token is invalid")
      )
    )
    assertFalse(
      com.example.engine.CoverLetterPromptBuilder.isFirebaseSetupOrAppCheckError(
        IllegalStateException("Network connection reset by peer")
      )
    )
  }

  @Test
  fun salaryAnalyticsEngineParsesCurrenciesAndAggregatesByRoleAndExperience() {
    // 1. ApifyNormalizer.extractSalaryText handles LPA, monthly INR, USD, and ignores Not Disclosed
    assertEquals("₹10 - 16 LPA", com.example.engine.ApifyNormalizer.extractSalaryText("Hiring UI/UX Designer, CTC ₹10 - 16 LPA in Bengaluru"))
    assertEquals("₹60,000 - ₹80,000 / month", com.example.engine.ApifyNormalizer.extractSalaryText("Stipend/Salary: ₹60,000 - ₹80,000 / month"))
    assertEquals("$90k - $120k per year", com.example.engine.ApifyNormalizer.extractSalaryText("Remote Android role paying $90k - $120k per year"))
    assertEquals("$90k - $120k", com.example.engine.ApifyNormalizer.extractSalaryText("Remote Android role paying $90k - $120k"))
    assertEquals("", com.example.engine.ApifyNormalizer.extractSalaryText("Salary: Not Disclosed. Location: Meerut, 2026"))

    val engine = com.example.engine.SalaryAnalyticsEngine

    // 2. Monthly INR converts to annual LPA (₹50,000 - ₹70,000/mo -> 6.0 - 8.4 LPA, avg 7.2)
    val monthlyOffer = engine.parseSalaryString("₹50,000 - ₹70,000 / month", preferIndianCurrency = true)
    assertNotNull(monthlyOffer)
    assertEquals(7.2, monthlyOffer!!.midLpa, 0.05)
    assertTrue(monthlyOffer.indianCurrency)

    // 3. USD annual range preserves exact USD K and converts deterministically to INR LPA
    val usdOffer = engine.parseSalaryString("$100k - $140k / yr", preferIndianCurrency = false)
    assertNotNull(usdOffer)
    assertEquals(120.0, usdOffer!!.midUsdK, 0.05)
    assertFalse(usdOffer.indianCurrency)

    // 4. Full Role x Experience aggregation across leads
    val leads = listOf(
      com.example.data.JobLead(
        id = "s1",
        jobTitle = "Product Designer",
        companyName = "Razorpay",
        location = "Bengaluru, India",
        experience = "1-2 years",
        salaryText = "₹12 - 16 LPA",
      ),
      com.example.data.JobLead(
        id = "s2",
        jobTitle = "Senior UI/UX Designer",
        companyName = "CRED",
        location = "Bengaluru, India",
        experience = "5+ years",
        salaryText = "₹28 - 36 LPA",
      ),
      com.example.data.JobLead(
        id = "s3",
        jobTitle = "UI/UX Intern",
        companyName = "Noida Studio",
        location = "Noida, India",
        experience = "Fresher",
        jobDescription = "Monthly pay ₹25,000 - ₹35,000 / month in Noida.",
      ),
      com.example.data.JobLead(
        id = "s4",
        jobTitle = "Android Developer (Kotlin)",
        companyName = "Swiggy",
        location = "Bengaluru, India",
        experience = "3-5 years",
        salaryText = "₹22 - 26 LPA",
      ),
      com.example.data.JobLead(
        id = "s5",
        jobTitle = "Android Intern",
        companyName = "Meerut Tech",
        location = "Meerut, Uttar Pradesh",
        experience = "0-1 yr",
        salaryText = "Not Disclosed",
      ),
    )

    val snapshot = engine.analyze(leads)
    assertEquals(5, snapshot.totalLeadsAnalyzed)
    assertEquals(4, snapshot.leadsWithSalary)
    assertEquals(com.example.engine.SalaryDisplayUnit.INR_LPA, snapshot.recommendedUnit)
    assertEquals(2, snapshot.roleSummaries.size)

    val designRole = snapshot.roleSummaries.first { it.roleCategory == "UI/UX Design" }
    assertEquals(3, designRole.totalCount)
    assertEquals(32.0, designRole.byExperience[com.example.engine.SalaryExperienceTier.SENIOR]!!.avgLpa, 0.05)
    assertEquals(14.0, designRole.byExperience[com.example.engine.SalaryExperienceTier.JUNIOR]!!.avgLpa, 0.05)
    assertEquals(3.6, designRole.byExperience[com.example.engine.SalaryExperienceTier.FRESHER]!!.avgLpa, 0.05)

    val mobileRole = snapshot.roleSummaries.first { it.roleCategory == "Mobile Eng" }
    assertEquals(1, mobileRole.totalCount)
    assertEquals(24.0, mobileRole.byExperience[com.example.engine.SalaryExperienceTier.MID]!!.avgLpa, 0.05)

    assertEquals("CRED", snapshot.highestOfferCompany)
    assertEquals(36.0, snapshot.highestOfferLpa, 0.05)
    assertEquals("₹24L", engine.formatValue(24.0, com.example.engine.SalaryDisplayUnit.INR_LPA))
  }

  @Test
  fun gradientColorSystemResolvesDualTripleAndCustomGradients() {
    // 1. Curated Dual & Triple preset counts and stop counts
    val dualPresets = com.example.ui.theme.GradientPreset.dualPresets
    val triplePresets = com.example.ui.theme.GradientPreset.triplePresets
    assertEquals(6, dualPresets.size)
    assertEquals(6, triplePresets.size)
    dualPresets.forEach { assertEquals(2, it.stops.size) }
    triplePresets.forEach { assertEquals(3, it.stops.size) }

    // 2. Hex parsing, formatting & HSL round-trip
    val parsedIndigo = com.example.ui.theme.parseHexColorOrNull("#4F46E5")
    assertNotNull(parsedIndigo)
    assertEquals("#4F46E5", com.example.ui.theme.colorToHexString(parsedIndigo!!))
    assertNotNull(com.example.ui.theme.parseHexColorOrNull("06b6d4"))
    assertNull(com.example.ui.theme.parseHexColorOrNull("not-hex"))
    assertNull(com.example.ui.theme.parseHexColorOrNull("#12345"))

    val (h, s, l) = com.example.ui.theme.composeColorToHsl(parsedIndigo)
    val roundTripped = com.example.ui.theme.hslToComposeColor(h, s, l)
    assertEquals(parsedIndigo.red, roundTripped.red, 0.02f)
    assertEquals(parsedIndigo.green, roundTripped.green, 0.02f)
    assertEquals(parsedIndigo.blue, roundTripped.blue, 0.02f)

    // 3. Solid (NONE) leaves gradient inactive
    val solidSpec = com.example.ui.theme.resolveGradientSpec(
      com.example.data.WorkspacePreferences(gradientMode = "NONE")
    )
    assertFalse(solidSpec.isActive)
    assertTrue(solidSpec.stops.isEmpty())

    // 4. Dual preset resolution
    val dualSpec = com.example.ui.theme.resolveGradientSpec(
      com.example.data.WorkspacePreferences(
        gradientMode = "DUAL",
        gradientPresetKey = "SUNSET_CORAL",
        gradientDirection = "HORIZONTAL",
        gradientApplyBackdrop = true,
        gradientApplyButtons = false,
      )
    )
    assertTrue(dualSpec.isActive)
    assertTrue(dualSpec.showsBackdrop)
    assertFalse(dualSpec.usesButtonGradient)
    assertEquals(2, dualSpec.stops.size)
    assertEquals(com.example.ui.theme.GradientDirection.HORIZONTAL, dualSpec.direction)
    assertEquals(com.example.ui.theme.GradientPreset.SUNSET_CORAL.stops, dualSpec.stops)

    // 5. Triple preset resolution
    val tripleSpec = com.example.ui.theme.resolveGradientSpec(
      com.example.data.WorkspacePreferences(
        gradientMode = "TRIPLE",
        gradientPresetKey = "NORDIC_AURORA",
        gradientDirection = "RADIAL",
      )
    )
    assertTrue(tripleSpec.isActive)
    assertEquals(3, tripleSpec.stops.size)
    assertEquals(com.example.ui.theme.GradientDirection.RADIAL, tripleSpec.direction)
    assertEquals(com.example.ui.theme.GradientPreset.NORDIC_AURORA.stops, tripleSpec.stops)

    // 6. Custom 2-stop & 3-stop resolution (plus invalid hex graceful fallback)
    val customDual = com.example.ui.theme.resolveGradientSpec(
      com.example.data.WorkspacePreferences(
        gradientMode = "CUSTOM",
        customGradientStop1Hex = "#10B981",
        customGradientStop2Hex = "#F59E0B",
        customGradientStop3Hex = "#EC4899",
        customGradientUseTriple = false,
        gradientDirection = "VERTICAL",
      )
    )
    assertTrue(customDual.isActive)
    assertEquals(2, customDual.stops.size)
    assertEquals("#10B981", com.example.ui.theme.colorToHexString(customDual.stops[0]))
    assertEquals("#F59E0B", com.example.ui.theme.colorToHexString(customDual.stops[1]))

    val customTripleFallback = com.example.ui.theme.resolveGradientSpec(
      com.example.data.WorkspacePreferences(
        gradientMode = "CUSTOM",
        customGradientStop1Hex = "#10B981",
        customGradientStop2Hex = "INVALID",
        customGradientStop3Hex = "#EC4899",
        customGradientUseTriple = true,
      )
    )
    assertTrue(customTripleFallback.isActive)
    assertEquals(3, customTripleFallback.stops.size)
    assertEquals("#EC4899", com.example.ui.theme.colorToHexString(customTripleFallback.stops[2]))
  }

  @Test
  fun waterGlassSpecResolvesFrostBlurAndIntensityClamping() {
    // 1. Default preferences enable frosted water glass cards cleanly
    val defaultSpec = com.example.ui.theme.resolveGlassSpec(com.example.data.WorkspacePreferences())
    assertTrue(defaultSpec.enabled)
    assertFalse(defaultSpec.isFullLiquidStyle)
    assertEquals(18f, defaultSpec.blurRadiusDp.value, 0.01f)

    // 2. Explicit disable removes blur when not in LIQUID_GLASS UI style
    val disabledSpec = com.example.ui.theme.resolveGlassSpec(
      com.example.data.WorkspacePreferences(
        uiStyle = "MATERIAL_EXPRESSIVE",
        frostedGlassWidgets = false,
      )
    )
    assertFalse(disabledSpec.enabled)
    assertEquals(0f, disabledSpec.blurRadiusDp.value, 0.01f)

    // 3. LIQUID_GLASS style keeps full liquid glass active and clamps blur intensity
    val liquidHigh = com.example.ui.theme.resolveGlassSpec(
      com.example.data.WorkspacePreferences(
        uiStyle = "LIQUID_GLASS",
        frostedGlassWidgets = false,
        glassBlurIntensity = 4.0,
      )
    )
    assertTrue(liquidHigh.enabled)
    assertTrue(liquidHigh.isFullLiquidStyle)
    assertEquals(1.5f, liquidHigh.clampedIntensity, 0.01f)
    assertEquals(27f, liquidHigh.blurRadiusDp.value, 0.01f)

    val liquidLow = com.example.ui.theme.resolveGlassSpec(
      com.example.data.WorkspacePreferences(
        frostedGlassWidgets = true,
        glassBlurIntensity = 0.1,
      )
    )
    assertEquals(0.45f, liquidLow.clampedIntensity, 0.01f)
  }

  @Test
  fun coverLetterCustomJobDescriptionBuildsLeadInfersSkillsAndParsesFencedJson() {
    val customLead = com.example.engine.CoverLetterPromptBuilder.buildCustomJobLead(
      jobTitle = "",
      companyName = "Zeta",
      contactName = "Karan Mehta",
      location = "Bengaluru",
      recipientEmail = "karan@zeta.tech",
      jobDescription = """
        Staff Android Developer
        Build high-throughput Material 3 fintech experiences with Kotlin, Jetpack Compose, Coroutines, Firebase, and Hilt.
        Compensation: ₹32 - 42 LPA.
      """.trimIndent(),
    )

    assertEquals("Staff Android Developer", customLead.jobTitle)
    assertEquals("Zeta", customLead.companyName)
    assertEquals("Karan Mehta", customLead.contactName)
    assertEquals("₹32 - 42 LPA", customLead.salaryText)
    assertTrue(customLead.detectedSkills.containsAll(listOf("Kotlin", "Jetpack Compose", "Coroutines", "Material 3", "Firebase", "Hilt")))

    val prefs = com.example.data.WorkspacePreferences(senderFullName = "Aman Mittal")
    val customPrompt = com.example.engine.CoverLetterPromptBuilder.buildPrompt(
      lead = customLead,
      tone = com.example.data.CoverLetterTone.STARTUP_BUILDER,
      length = com.example.data.CoverLetterLength.SHORT_COLD,
      customFocusPrompt = "Highlight Compose rendering speed",
      includeResumeContext = false,
      includePortfolioLinks = false,
      resume = null,
      prefs = prefs,
      trainingBlock = "",
      isCustomJobDescription = true,
    )
    assertTrue(customPrompt.contains("CUSTOM / PASTED") || customPrompt.contains("PASTED BY CANDIDATE"))
    assertTrue(customPrompt.contains("Custom Pasted Job Description"))
    assertTrue(customPrompt.contains("Staff Android Developer"))
    assertTrue(customPrompt.contains("Startup Builder"))

    val fencedJson = """
      ```json
      {
        "subject": "Staff Android Developer — Zeta",
        "body": "Hi Karan,\n\nI noticed Zeta is scaling Material 3 fintech workflows in Compose.\n\nBest,\nAman Mittal",
        "matchedHighlights": ["Jetpack Compose & Material 3", "Kotlin Coroutines"],
        "openingHook": "Focused on Compose fintech throughput"
      }
      ```
    """.trimIndent()
    val parsed = com.example.engine.CoverLetterPromptBuilder.parseCoverLetterStudioJson(
      jsonStr = fencedJson,
      lead = customLead,
      prefs = prefs,
      modelUsed = "Firebase AI · gemini-4-hydrogen",
    )
    assertEquals("Staff Android Developer — Zeta", parsed.subject)
    assertTrue(parsed.body.contains("Material 3 fintech workflows"))
    assertEquals(2, parsed.matchedHighlights.size)
  }

  @Test
  fun liveModelCatalogParserClassifiesFreeAndPaidAndFiltersNonChatModels() {
    // 1. OpenRouter: classifies :free & "0" pricing as FREE, sorts FREE ahead of PAID, drops whisper/embedding/image-only
    val openRouterPayload = """
      {
        "data": [
          {
            "id": "openai/gpt-4o",
            "name": "OpenAI: GPT-4o",
            "context_length": 128000,
            "architecture": {"output_modalities": ["text"]},
            "pricing": {"prompt": "0.0000025", "completion": "0.00001"}
          },
          {
            "id": "meta-llama/llama-3.3-70b-instruct:free",
            "name": "Llama 3.3 70B (Free)",
            "context_length": 131072,
            "architecture": {"output_modalities": ["text"]},
            "pricing": {"prompt": "0", "completion": "0"}
          },
          {
            "id": "google/gemini-2.0-flash-exp:free",
            "name": "Gemini 2.0 Flash Free",
            "context_length": 1000000,
            "pricing": {"prompt": "0", "completion": "0"}
          },
          {
            "id": "openai/text-embedding-3-large",
            "name": "Embedding Model",
            "pricing": {"prompt": "0.0000001", "completion": "0"}
          },
          {
            "id": "black-forest-labs/flux-1.1-pro",
            "name": "Flux Image Only",
            "architecture": {"output_modalities": ["image"]},
            "pricing": {"prompt": "0.00001", "completion": "0.00001"}
          }
        ]
      }
    """.trimIndent()

    val openRouterModels = com.example.engine.MultiAiClient.parseLiveModelsPayload(
      com.example.data.AiProviderType.OPENROUTER,
      openRouterPayload,
    )
    assertEquals(3, openRouterModels.size)
    assertEquals(com.example.data.ModelPricingTier.FREE, openRouterModels[0].pricingTier)
    assertEquals(com.example.data.ModelPricingTier.FREE, openRouterModels[1].pricingTier)
    assertEquals(com.example.data.ModelPricingTier.PAID, openRouterModels[2].pricingTier)
    assertEquals("openai/gpt-4o", openRouterModels[2].id)
    assertTrue(openRouterModels.all { it.isLiveVerified })
    assertFalse(openRouterModels.any { it.id.contains("embedding") || it.id.contains("flux") })

    // 2. Gemini API: strips models/ prefix, requires generateContent, skips embedding/imagen/veo/gemini-1.0
    val geminiPayload = """
      {
        "models": [
          {
            "name": "models/gemini-2.5-flash",
            "displayName": "Gemini 2.5 Flash",
            "inputTokenLimit": 1048576,
            "supportedGenerationMethods": ["generateContent", "countTokens"]
          },
          {
            "name": "models/text-embedding-004",
            "displayName": "Text Embedding",
            "supportedGenerationMethods": ["embedContent"]
          },
          {
            "name": "models/imagen-3.0-generate-002",
            "displayName": "Imagen 3",
            "supportedGenerationMethods": ["generateContent"]
          },
          {
            "name": "models/gemini-1.0-pro",
            "displayName": "Gemini 1.0 Pro",
            "supportedGenerationMethods": ["generateContent"]
          }
        ]
      }
    """.trimIndent()

    val geminiModels = com.example.engine.MultiAiClient.parseLiveModelsPayload(
      com.example.data.AiProviderType.GEMINI_API,
      geminiPayload,
    )
    assertEquals(1, geminiModels.size)
    assertEquals("gemini-2.5-flash", geminiModels[0].id)
    assertEquals(com.example.data.ModelPricingTier.FREE, geminiModels[0].pricingTier)

    // 3. Groq: filters out active=false, whisper, and llama-guard
    val groqPayload = """
      {
        "data": [
          {"id": "llama-3.3-70b-versatile", "active": true, "context_window": 131072},
          {"id": "mixtral-8x7b-32768", "active": false, "context_window": 32768},
          {"id": "whisper-large-v3", "active": true},
          {"id": "llama-guard-3-8b", "active": true}
        ]
      }
    """.trimIndent()
    val groqModels = com.example.engine.MultiAiClient.parseLiveModelsPayload(
      com.example.data.AiProviderType.GROQ,
      groqPayload,
    )
    assertEquals(1, groqModels.size)
    assertEquals("llama-3.3-70b-versatile", groqModels[0].id)
    assertEquals(com.example.data.ModelPricingTier.FREE, groqModels[0].pricingTier)

    // 4. GitHub Models: top-level JSONArray filtering chat-completion
    val githubPayload = """
      [
        {"name": "gpt-4o-mini", "friendly_name": "OpenAI GPT-4o mini", "task": "chat-completion"},
        {"name": "text-embedding-3-small", "friendly_name": "Embeddings", "task": "embeddings"}
      ]
    """.trimIndent()
    val githubModels = com.example.engine.MultiAiClient.parseLiveModelsPayload(
      com.example.data.AiProviderType.GITHUB_MODELS,
      githubPayload,
    )
    assertEquals(1, githubModels.size)
    assertEquals("gpt-4o-mini", githubModels[0].id)
    assertEquals("OpenAI GPT-4o mini", githubModels[0].displayName)
  }

  @Test
  fun aiProviderCatalogIncludesFreeProvidersWithValidSetupUrlsAndSteps() {
    val allProviders = com.example.data.AiProviderType.entries
    val freeProviders = allProviders.filter { it.hasFreeTier }
    assertTrue("Expected at least 9 free-tier providers", freeProviders.size >= 9)
    assertTrue(com.example.data.AiProviderType.OPENROUTER.supportsPublicModelCatalog)

    allProviders.forEach { provider ->
      assertTrue("Missing setup steps for ${provider.name}", provider.setupSteps.isNotEmpty())
      assertTrue("Missing suggested models for ${provider.name}", provider.suggestedModels.isNotEmpty())
      if (provider != com.example.data.AiProviderType.CUSTOM_OPENAI) {
        assertTrue(
          "Expected safe HTTPS apiKeyUrl for ${provider.name}: ${provider.apiKeyUrl}",
          com.example.security.NetworkSecurityValidator.isSafeBrowserUrl(provider.apiKeyUrl)
        )
      }
    }
  }

  @Test
  fun localVisualPreferencesOverlayPreservesGradientAndGlassOverrides() {
    val remoteDefaults = com.example.data.WorkspacePreferences(
      gradientMode = "NONE",
      gradientPresetKey = "OCEAN_INDIGO",
      gradientDirection = "DIAGONAL",
      frostedGlassWidgets = true,
      glassBlurIntensity = 1.0,
    )
    val localEdits = com.example.security.LocalVisualPreferences(
      gradientMode = "TRIPLE",
      gradientPresetKey = "NORDIC_AURORA",
      gradientDirection = "RADIAL",
      customGradientStop1Hex = "#10B981",
      customGradientStop2Hex = "#3B82F6",
      customGradientStop3Hex = "#EC4899",
      customGradientUseTriple = true,
      gradientApplyBackdrop = true,
      gradientApplyButtons = true,
      frostedGlassWidgets = false,
      glassBlurIntensity = 1.35,
    )
    val merged = localEdits.applyTo(remoteDefaults)
    assertEquals("TRIPLE", merged.gradientMode)
    assertEquals("NORDIC_AURORA", merged.gradientPresetKey)
    assertEquals("RADIAL", merged.gradientDirection)
    assertFalse(merged.frostedGlassWidgets)
    assertEquals(1.35, merged.glassBlurIntensity, 0.001)
  }

  @Test
  fun documentExtractorParsesUtf16TxtDocxRtfAndHtmlFilesCleanly() {
    val extractor = com.example.engine.PdfResumeExtractor

    // 1. UTF-8 with BOM .txt
    val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) +
      "Aman Mittal - UI/UX Designer\nSkills: Figma, Kotlin".toByteArray(Charsets.UTF_8)
    val parsedUtf8 = extractor.extractDocumentText(utf8Bom, "notes.txt", "text/plain")
    assertEquals("Aman Mittal - UI/UX Designer\nSkills: Figma, Kotlin", parsedUtf8)

    // 2. UTF-16LE with BOM (Windows Notepad default)
    val utf16LeBom = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) +
      "Senior Android Engineer\nBengaluru".toByteArray(Charsets.UTF_16LE)
    val parsedUtf16Le = extractor.extractDocumentText(utf16LeBom, "resume.txt", "text/plain")
    assertEquals("Senior Android Engineer\nBengaluru", parsedUtf16Le)

    // 3. BOM-less UTF-16LE .txt
    val utf16NoBom = "Product Designer 2026\nPortfolio: aman.design".toByteArray(Charsets.UTF_16LE)
    val parsedNoBom = extractor.extractDocumentText(utf16NoBom, "profile.txt", "text/plain")
    assertEquals("Product Designer 2026\nPortfolio: aman.design", parsedNoBom)

    // 4. Synthetic .docx ZIP archive (word/document.xml)
    val docxBaos = java.io.ByteArrayOutputStream()
    java.util.zip.ZipOutputStream(docxBaos).use { zos ->
      zos.putNextEntry(java.util.zip.ZipEntry("word/document.xml"))
      val xml = """
        <?xml version="1.0" encoding="UTF-8"?>
        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
          <w:body>
            <w:p><w:r><w:t>Aman Mittal</w:t></w:r></w:p>
            <w:p><w:r><w:t>Skills: Figma &amp; Jetpack Compose</w:t></w:r></w:p>
          </w:body>
        </w:document>
      """.trimIndent()
      zos.write(xml.toByteArray(Charsets.UTF_8))
      zos.closeEntry()
    }
    val parsedDocx = extractor.extractDocumentText(
      bytes = docxBaos.toByteArray(),
      fileName = "Aman_Resume.docx",
      mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    )
    assertTrue(parsedDocx.contains("Aman Mittal"))
    assertTrue(parsedDocx.contains("Skills: Figma & Jetpack Compose"))

    // 5. RTF document
    val rtfBytes = """{\rtf1\ansi {\fonttbl\f0 Arial;} Aman Mittal\par Kotlin & Compose Engineer}""".toByteArray(Charsets.US_ASCII)
    val parsedRtf = extractor.extractDocumentText(rtfBytes, "bio.rtf", "application/rtf")
    assertTrue(parsedRtf.contains("Aman Mittal"))
    assertTrue(parsedRtf.contains("Kotlin & Compose Engineer"))
  }

  @Test
  fun pdfExtractorDecodesFlateCmapHexTextAndRejectsCorruptedGlyphGibberish() {
    val extractor = com.example.engine.PdfResumeExtractor

    fun deflateBytes(raw: ByteArray): ByteArray {
      val deflater = java.util.zip.Deflater()
      deflater.setInput(raw)
      deflater.finish()
      val out = java.io.ByteArrayOutputStream()
      val buf = ByteArray(1024)
      while (!deflater.finished()) {
        val n = deflater.deflate(buf)
        if (n > 0) out.write(buf, 0, n)
      }
      deflater.end()
      return out.toByteArray()
    }

    // Build a synthetic PDF with a FlateDecode ToUnicode CMap + FlateDecode BT..ET hex TJ content stream
    // Glyph codes: 0001='A', 0002='m', 0003='a', 0004='n', 0005=' ', 0010..0015='D','e','s','i','g','n' (via bfrange + bfchar)
    val cmapStream = """
      /CIDInit /ProcSet findresource begin
      begincmap
      6 beginbfchar
      <0001> <0041>
      <0002> <006D>
      <0003> <0061>
      <0004> <006E>
      <0005> <0020>
      <0006> <0044>
      endbfchar
      1 beginbfrange
      <0010> <0014> <0061>
      endbfrange
      endcmap
    """.trimIndent().toByteArray(Charsets.US_ASCII)

    // Content stream prints "Aman Dabcde" via hex TJ and literal Tj "UI UX Designer Kotlin"
    val contentStream = """
      BT
      /F1 12 Tf
      [<0001000200030004> -250 <000600100011001200130014>] TJ
      T*
      (UI/UX Designer - Figma, Kotlin, Jetpack Compose) Tj
      ET
    """.trimIndent().toByteArray(Charsets.US_ASCII)

    val pdfBaos = java.io.ByteArrayOutputStream()
    pdfBaos.write("%PDF-1.4\n1 0 obj\n<< /Filter /FlateDecode >>\nstream\n".toByteArray(Charsets.US_ASCII))
    pdfBaos.write(deflateBytes(cmapStream))
    pdfBaos.write("\nendstream\nendobj\n2 0 obj\n<< /Filter /FlateDecode >>\nstream\n".toByteArray(Charsets.US_ASCII))
    pdfBaos.write(deflateBytes(contentStream))
    pdfBaos.write("\nendstream\nendobj\n%%EOF".toByteArray(Charsets.US_ASCII))

    val extracted = extractor.extractReadableTextFromPdf(pdfBaos.toByteArray())
    assertTrue("Expected decoded CMap name in: $extracted", extracted.contains("Aman"))
    assertTrue("Expected literal text in: $extracted", extracted.contains("UI/UX Designer - Figma, Kotlin, Jetpack Compose"))

    // Corrupted unmapped custom-font glyph gibberish must be rejected (returns "") so native PDF/vision AI handles it
    val gibberishPdf = """
      %PDF-1.7
      1 0 obj
      << /Length 90 >>
      stream
      BT
      /F1 10 Tf
      (!@#${'$'}%^&*~`|{}[]^%#@!~`!@#${'$'}%^&*(){}|~`!@#${'$'}%^&*~`!@#${'$'}%) Tj
      ET
      endstream
      endobj
      %%EOF
    """.trimIndent().toByteArray(Charsets.ISO_8859_1)
    assertEquals("", extractor.extractReadableTextFromPdf(gibberishPdf))
  }

  @Test
  fun multiAiClientHandlesOpenRouterNullContentAndReasoningFallback() {
    // Reproduces OpenRouter nvidia/nemotron-3.5-lightning:free returning "content": null
    val nemotronNullContent = """
      {
        "choices": [
          {
            "message": {
              "role": "assistant",
              "content": null,
              "reasoning": "Here is your resume summary and skills breakdown."
            }
          }
        ]
      }
    """.trimIndent()
    assertEquals(
      "Here is your resume summary and skills breakdown.",
      com.example.engine.MultiAiClient.extractOpenAiReplyFromPayload(nemotronNullContent)
    )

    // Literal "null" string should be treated as empty
    assertEquals("", com.example.engine.MultiAiClient.sanitizeModelReplyText("null"))
    assertEquals("", com.example.engine.MultiAiClient.sanitizeModelReplyText("  NULL "))

    // Array-typed content blocks
    val arrayContent = """
      {
        "choices": [
          {
            "message": {
              "role": "assistant",
              "content": [
                {"type": "text", "text": "Line 1"},
                {"type": "text", "text": "Line 2"}
              ]
            }
          }
        ]
      }
    """.trimIndent()
    assertEquals(
      "Line 1\nLine 2",
      com.example.engine.MultiAiClient.extractOpenAiReplyFromPayload(arrayContent)
    )
  }

  @Test
  fun apifyLocationFirstSearchAndCursorContinuationWork() {
    // 1. Location-first clean post search queries (high recall, zero forced "resume"/"1-2 years" noise)
    assertEquals(
      "India UI/UX Jobs",
      com.example.engine.ApifyNormalizer.buildApifyPostSearchQuery("UI/UX Jobs", "India")
    )
    assertEquals(
      "Bengaluru Android Developer hiring",
      com.example.engine.ApifyNormalizer.buildApifyPostSearchQuery("Android Developer", "India, Bengaluru")
    )
    val multiRoleQuery = com.example.engine.ApifyNormalizer.buildApifyPostSearchQuery(
      "UI/UX Designer, Product Designer",
      "India, Bengaluru"
    )
    assertTrue(multiRoleQuery.startsWith("Bengaluru UI/UX Designer OR Product Designer"))
    assertFalse(multiRoleQuery.contains("resume"))
    assertFalse(multiRoleQuery.contains("1-2 years"))

    // 2. Paginated search URLs for LinkedIn Jobs, Naukri, and Indeed
    val liJobsPage2 = com.example.engine.ApifyNormalizer.buildLinkedInJobsSearchUrl(
      jobProfile = "UI/UX Jobs",
      location = "India",
      sortBy = com.example.data.SortOption.TOP_MATCH,
      startOffset = 25,
    )
    assertTrue(liJobsPage2.contains("sortBy=R"))
    assertTrue(liJobsPage2.contains("start=25"))

    val naukriPage2 = com.example.engine.ApifyNormalizer.buildNaukriSearchUrl(
      jobProfile = "UI/UX Jobs",
      location = "India",
      experience = "1-2 years",
      sortBy = com.example.data.SortOption.DATE,
      page = 2,
    )
    assertTrue(naukriPage2.contains("pageNo=2"))
    assertTrue(naukriPage2.contains("sort=date"))

    val indeedOffset20 = com.example.engine.ApifyNormalizer.buildIndeedSearchUrl(
      jobProfile = "UI/UX Jobs",
      location = "India",
      sortBy = com.example.data.SortOption.DATE,
      startOffset = 20,
    )
    assertTrue(indeedOffset20.contains("&start=20"))

    // 3. ScrapeCursorStore canonical signature, tracking-stripped URL fingerprint, and page progression
    val form1 = com.example.data.CampaignFormState(
      source = com.example.data.JobSourcePlatform.LINKEDIN_POSTS,
      location = "  India  ",
      jobTitles = "UI/UX  Jobs",
      sortBy = com.example.data.SortOption.TOP_MATCH,
    )
    val form1Repeated = form1.copy(location = "india", jobTitles = "ui/ux jobs")
    val formLatest = form1.copy(sortBy = com.example.data.SortOption.DATE)
    val sig1 = com.example.engine.ScrapeCursorStore.buildSignature(form1, "apimaestro/linkedin-posts-search-scraper-no-cookies")
    val sig1Repeat = com.example.engine.ScrapeCursorStore.buildSignature(form1Repeated, "apimaestro~linkedin-posts-search-scraper-no-cookies")
    val sigLatest = com.example.engine.ScrapeCursorStore.buildSignature(formLatest, "apimaestro~linkedin-posts-search-scraper-no-cookies")
    assertEquals(sig1, sig1Repeat)
    assertNotEquals(sig1, sigLatest)

    // Tracking query stripping keeps critical job ID params
    assertEquals(
      "https://www.linkedin.com/feed/update/urn:li:activity:123",
      com.example.engine.ScrapeCursorStore.normalizeUrlOrId("https://www.linkedin.com/feed/update/urn:li:activity:123/?utm_source=share&trk=public_post")
    )
    assertEquals(
      "https://in.indeed.com/viewjob?jk=abc987",
      com.example.engine.ScrapeCursorStore.normalizeUrlOrId("https://in.indeed.com/viewjob?jk=abc987&from=serp&vjs=3")
    )

    // Multi-run continuation: Page 1 (0) -> Page 2 (20) -> Page 3 (40)
    val afterRun1 = com.example.engine.ScrapeCursorStore.advanceCursor(
      previous = null,
      signature = sig1,
      newFingerprints = (1..20).map { "https://www.linkedin.com/feed/update/$it" },
      requestedBatchSize = 20,
      freshReturnedCount = 20,
    )
    assertEquals(2, afterRun1.nextPage)
    assertEquals(20, afterRun1.nextOffset)
    assertEquals(20, afterRun1.seenKeys.size)

    val afterRun2 = com.example.engine.ScrapeCursorStore.advanceCursor(
      previous = afterRun1,
      signature = sig1,
      newFingerprints = (19..40).map { "https://www.linkedin.com/feed/update/$it" },
      requestedBatchSize = 20,
      freshReturnedCount = 20,
    )
    assertEquals(3, afterRun2.nextPage)
    assertEquals(40, afterRun2.nextOffset)
    assertEquals(40, afterRun2.seenKeys.size)
  }

  @Test
  fun emailExtractionRecoversObfuscatedMailtoEntitiesAndRejectsFalsePositives() {
    val norm = com.example.engine.ApifyNormalizer

    assertEquals("careers@razorpay.com", norm.extractBestEmail("Send CV to careers [at] razorpay [dot] com today"))
    assertEquals("hr@cred.club", norm.extractBestEmail("Mail hr(at)cred(dot)club with portfolio"))
    assertEquals("talent@swiggy.co.in", norm.extractBestEmail("Reach out to talent at swiggy dot co dot in"))
    assertEquals("jobs@acme.io", norm.extractBestEmail("Click mailto:jobs%40acme%2Eio?subject=Designer"))
    assertEquals("hiring@meesho.com", norm.extractBestEmail("Email hiring&#64;meesho&#46;com"))
    assertEquals("people@zeta.tech", norm.extractBestEmail("Ping people @ zeta.tech for details"))
    assertEquals("hr@acme.com", norm.extractBestEmail("Contact john@acme.com or hr@acme.com"))

    // Must NOT synthesize fake emails from plain English "apply at acme.com"
    assertEquals("", norm.extractBestEmail("Apply at acme.com/careers today"))
    // Must ignore placeholder/noreply addresses and images
    assertEquals("", norm.extractBestEmail("null noreply@acme.com logo@2x.png"))

    // Post-text company fallback for missing structured companyName
    assertEquals("Razorpay", norm.extractCompanyFromPostText("Razorpay is actively hiring a UI/UX Designer in Bengaluru!"))
    assertEquals("Swiggy", norm.extractCompanyFromPostText("Urgent opening at Swiggy for Product Designer."))
    assertEquals("", norm.extractCompanyFromPostText("We are hiring a UI/UX Designer in India!"))
  }

  @Test
  fun zohoFolderMatchingStatusChecksAndImapParsingWorkCleanly() {
    // 1. Zoho JSON status.code error detection
    assertTrue(ZohoMailService.isZohoStatusCodeError(400))
    assertTrue(ZohoMailService.isZohoStatusCodeError(401))
    assertTrue(ZohoMailService.isZohoStatusCodeError(500))
    assertFalse(ZohoMailService.isZohoStatusCodeError(200))

    // 2. Folder matching across name, type, and path variants
    assertTrue(ZohoMailService.matchZohoFolder("Inbox", "Inbox", "/Inbox", sent = false))
    assertTrue(ZohoMailService.matchZohoFolder("My Mail", "inbox", "/", sent = false))
    assertTrue(ZohoMailService.matchZohoFolder("Sent Mail", "Sent", "/Sent", sent = true))
    assertTrue(ZohoMailService.matchZohoFolder("Sent Items", "", "/Sent Items", sent = true))
    assertFalse(ZohoMailService.matchZohoFolder("Inbox", "Inbox", "/Inbox", sent = true))

    // 3. RFC 2047 MIME header decoding & RFC 2822 date parsing
    val b64Subject = "=?UTF-8?B?SW50ZXJ2aWV3IEludml0ZQ==?="
    assertEquals("Interview Invite", ZohoMailService.decodeMimeHeaderWord(b64Subject))
    val qpSubject = "=?UTF-8?Q?Design_Role=3A_Next_Round?="
    assertEquals("Design Role: Next Round", ZohoMailService.decodeMimeHeaderWord(qpSubject))
    val dateMs = ZohoMailService.parseRfc2822DateMs("Mon, 15 Dec 2025 10:30:00 +0530")
    assertTrue("Expected positive epoch millis, got $dateMs", dateMs > 1_700_000_000_000L)

    // 4. IMAP FETCH block parsing with UID, FLAGS (\Seen absent = unread), folded headers & real Date
    val fetchLines = listOf(
      "* 12 FETCH (UID 5001 FLAGS (\\Flagged) BODY[HEADER.FIELDS (FROM TO SUBJECT DATE)] {142}",
      "From: Ananya Sharma",
      " <ananya@razorpay.com>",
      "To: aman@example.org",
      "Subject: =?UTF-8?Q?Interview_Round_1?=",
      "Date: Mon, 15 Dec 2025 10:30:00 +0530",
      ")",
      "* 13 FETCH (UID 5002 FLAGS (\\Seen) BODY[HEADER.FIELDS (FROM TO SUBJECT DATE)] {90}",
      "From: digest@medium.com",
      "To: aman@example.org",
      "Subject: Weekly digest",
      "Date: Tue, 16 Dec 2025 08:00:00 +0000",
      ")",
      "A3 OK FETCH completed",
    )
    val parsed = ZohoMailService.parseImapFetchBlocks(
      fetchLines = fetchLines,
      folder = "INBOX",
      sentFolder = false,
      fallbackAccountEmail = "aman@example.org",
    )
    assertEquals(2, parsed.size)
    assertEquals("INBOX_5001", parsed[0].messageId)
    assertTrue(parsed[0].unread)
    assertEquals("Ananya Sharma <ananya@razorpay.com>", parsed[0].fromAddress)
    assertEquals("Interview Round 1", parsed[0].subject)
    assertEquals(dateMs, parsed[0].receivedTimeMs)

    assertEquals("INBOX_5002", parsed[1].messageId)
    assertFalse(parsed[1].unread)
    assertEquals("Weekly digest", parsed[1].subject)
  }
}
