package com.example

import com.example.data.ZohoRegion
import com.example.engine.ZohoMailService
import com.example.ui.theme.AppFontStyle
import com.example.ui.theme.BodyFontFamily
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RelayDeskTypography
import com.example.ui.theme.buildRelayDeskTypography
import org.junit.Assert.*
import org.junit.Test

/**
 * Local JVM unit tests for theme initialization and Zoho Server-based OAuth2 handling.
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun typographyAndFontsInitializeCleanly() {
    assertEquals(10, AppFontStyle.entries.size)
    AppFontStyle.entries.forEach { style ->
      assertNotNull(style.fontFamily)
      assertNotNull(buildRelayDeskTypography(style, 1.0f))
    }
    assertNotNull(DisplayFontFamily)
    assertNotNull(BodyFontFamily)
    assertNotNull(MonoFontFamily)
    assertNotNull(RelayDeskTypography)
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
}
