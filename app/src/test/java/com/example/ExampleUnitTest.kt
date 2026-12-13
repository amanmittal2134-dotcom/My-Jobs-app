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
}
