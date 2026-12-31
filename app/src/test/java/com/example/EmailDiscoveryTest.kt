package com.example

import com.example.engine.ApifyNormalizer
import com.example.engine.DiscoveryCachePolicy
import com.example.engine.DiscoveryProgressStats
import com.example.engine.EmailDiscoveryMode
import com.example.engine.EmailExtractorAndRanker
import com.example.engine.EmailValidationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmailDiscoveryTest {
    @Test
    fun repeatedAddressesKeepMailtoPriorityAndFirstSeenOrder() {
        val raw = """info@acme.com <a href="mailto:jobs@acme.com">jobs@acme.com</a> INFO@acme.com"""
        assertEquals(
            listOf("jobs@acme.com", "info@acme.com"),
            EmailExtractorAndRanker.extractAllValidEmails(raw),
        )
    }


    // 1. Normal job description containing plain recruitment email
    @Test
    fun extractsPlainEmailFromJobDescription() {
        val item = mapOf("description" to "We are hiring a UI/UX Designer. Send resume to hr@razorpay.com today!")
        val best = EmailExtractorAndRanker.pickBestCandidate(
            EmailExtractorAndRanker.extractRankedEmailsFromMap(item, companyName = "Razorpay")
        )
        assertNotNull(best)
        assertEquals("hr@razorpay.com", best?.email)
        assertEquals(100, best?.score)
        assertEquals(EmailValidationStatus.PUBLICLY_LISTED, best?.validationStatus)
    }

    // 2. HTML-only job description with script noise and mailto link
    @Test
    fun extractsMailtoEmailFromHtmlOnlyDescription() {
        val item = mapOf(
            "descriptionHTML" to """
                <script>var x = 'noreply@tracker.com';</script>
                <p>Join our design team! <a href="mailto:careers@swiggy.in?subject=UI%20UX">Apply Now</a></p>
            """.trimIndent()
        )
        val best = EmailExtractorAndRanker.pickBestCandidate(
            EmailExtractorAndRanker.extractRankedEmailsFromMap(item, companyName = "Swiggy")
        )
        assertNotNull(best)
        assertEquals("careers@swiggy.in", best?.email)
    }

    // 3. LinkedIn hiring post with call-to-action + comment email
    @Test
    fun extractsRecruiterEmailFromLinkedInPostComments() {
        val item = mapOf(
            "postContent" to "Urgently hiring Product Designer! Details in comments.",
            "comments" to listOf(
                mapOf("text" to "Interested candidates share portfolio at talent@cred.club")
            ),
        )
        val best = EmailExtractorAndRanker.pickBestCandidate(
            EmailExtractorAndRanker.extractRankedEmailsFromMap(item, companyName = "CRED")
        )
        assertEquals("talent@cred.club", best?.email)
    }

    // 4. Nested recruiter / jobPoster / hiringManager email (even when author lacks email)
    @Test
    fun extractsNestedJobPosterAndHiringManagerEmail() {
        val item = mapOf(
            "author" to mapOf("name" to "Recruiter Bot", "email" to null),
            "jobPoster" to mapOf("name" to "Ananya", "email" to "ananya.hr@meesho.com"),
            "hiringManager" to mapOf("email" to "design-lead@meesho.com"),
        )
        val candidates = EmailExtractorAndRanker.extractRankedEmailsFromMap(item, companyName = "Meesho")
        assertTrue(candidates.any { it.email == "ananya.hr@meesho.com" })
        assertTrue(candidates.any { it.email == "design-lead@meesho.com" })
    }

    // 5. Multiple emails ranked (HR prefix beats general info@ and noreply@ rejected)
    @Test
    fun ranksRecruitmentPrefixesAboveGeneralAndRejectsNoReply() {
        val item = mapOf(
            "descriptionText" to "Billing: billing@acme.io, Info: info@acme.io, NoReply: noreply@acme.io, Careers: careers@acme.io",
            "jobDescriptionHtml" to "<p>Also reach us at hello@acme.io</p>",
        )
        val candidates = EmailExtractorAndRanker.extractRankedEmailsFromMap(item, companyName = "Acme")
        assertFalse(candidates.any { it.email.startsWith("noreply@") || it.email.startsWith("billing@") })
        val best = EmailExtractorAndRanker.pickBestCandidate(candidates)
        assertEquals("careers@acme.io", best?.email)
    }

    // 6. Obfuscated email formats
    @Test
    fun extractsObfuscatedEmails() {
        val samples = listOf(
            "careers [at] acme [dot] com" to "careers@acme.com",
            "jobs(at)beta(dot)co(dot)in" to "jobs@beta.co.in",
            "hr at gamma dot io" to "hr@gamma.io",
            "apply {at} delta {dot} org" to "apply@delta.org",
            "talent @ epsilon.com" to "talent@epsilon.com",
        )
        samples.forEach { (raw, expected) ->
            val extracted = EmailExtractorAndRanker.extractAllValidEmails(raw)
            assertTrue("Expected $expected from '$raw' but got $extracted", expected in extracted)
        }
    }

    // 7. URL-encoded and HTML-entity encoded emails
    @Test
    fun extractsUrlEncodedAndHtmlEntityEmails() {
        val raw = "Email: hiring%40zomato%2Ecom or hr&#64;nykaa&#46;com or jobs&commat;groww&period;in"
        val extracted = EmailExtractorAndRanker.extractAllValidEmails(raw)
        assertTrue("hiring@zomato.com" in extracted)
        assertTrue("hr@nykaa.com" in extracted)
        assertTrue("jobs@groww.in" in extracted)
    }

    // 8. Null, undefined, and empty fields safely ignored
    @Test
    fun handlesNullAndEmptyFieldsCleanly() {
        val item = mapOf<String, Any?>(
            "description" to null,
            "contactEmail" to "null",
            "applicationEmail" to "undefined",
            "recruiterEmail" to "   ",
            "emails" to listOf("", null, "null"),
        )
        val candidates = EmailExtractorAndRanker.extractRankedEmailsFromMap(item)
        assertTrue(candidates.isEmpty())
        assertNull(EmailExtractorAndRanker.pickBestCandidate(candidates))
    }

    // 9. Different Apify actor schemas (custom nested payload & email arrays)
    @Test
    fun handlesDiverseApifyActorSchemas() {
        val schemaA = mapOf(
            "emails" to listOf(mapOf("value" to "recruitment@freshworks.com")),
            "jobDescription" to "Great role.",
        )
        val schemaB = mapOf(
            "meta" to mapOf("hiring" to mapOf("contactPoint" to "people@browserstack.com")),
        )
        assertEquals("recruitment@freshworks.com", EmailExtractorAndRanker.pickBestCandidate(EmailExtractorAndRanker.extractRankedEmailsFromMap(schemaA))?.email)
        assertEquals("people@browserstack.com", EmailExtractorAndRanker.pickBestCandidate(EmailExtractorAndRanker.extractRankedEmailsFromMap(schemaB))?.email)
    }

    // 10. Invalid, asset filename, platform, tracking & disposable emails rejected
    @Test
    fun rejectsInvalidAssetTrackingPlatformAndDisposableEmails() {
        val bad = listOf(
            "logo@2x.png",
            "noreply@company.com",
            "privacy@company.com",
            "abuse@company.com",
            "webmaster@company.com",
            "mailer-daemon@company.com",
            "hr@example.com",
            "jobs@linkedin.com",
            "careers@mailinator.com",
            "bad..email@company.com",
            "not-an-email",
        )
        bad.forEach { email ->
            val res = EmailExtractorAndRanker.validateEmailSyntaxAndDomain(email)
            assertEquals("Expected INVALID for $email", EmailValidationStatus.INVALID, res.status)
        }
    }

    // 11. Never marks email as VERIFIED_BY_PROVIDER from syntax/MX alone
    @Test
    fun doesNotMarkVerifiedFromSyntaxOrMxAlone() {
        val mxOnly = EmailExtractorAndRanker.validateEmailSyntaxAndDomain(
            rawEmail = "careers@realcompany.io",
            hasMxRecord = true,
            verifiedByProvider = false,
            isPubliclyListed = false,
        )
        assertEquals(EmailValidationStatus.DOMAIN_VALID, mxOnly.status)

        val provider = EmailExtractorAndRanker.validateEmailSyntaxAndDomain(
            rawEmail = "careers@realcompany.io",
            hasMxRecord = true,
            verifiedByProvider = true,
            isPubliclyListed = true,
        )
        assertEquals(EmailValidationStatus.VERIFIED_BY_PROVIDER, provider.status)
    }

    // 12. Company domain verification rejects mismatched domains and job boards
    @Test
    fun verifiesCompanyDomainMatchingAndRejectsJobBoards() {
        assertTrue(EmailExtractorAndRanker.verifyDomainMatchesCompany("https://www.razorpay.com/careers", "Razorpay Software Pvt Ltd").matchedCompany)
        assertFalse(EmailExtractorAndRanker.verifyDomainMatchesCompany("https://www.linkedin.com/company/razorpay", "Razorpay").matchedCompany)
        assertFalse(EmailExtractorAndRanker.verifyDomainMatchesCompany("https://unrelatedbakery.org", "Razorpay").matchedCompany)
        assertFalse(EmailExtractorAndRanker.verifyDomainMatchesCompany("https://greenhouse.io/razorpay", "Razorpay").matchedCompany)
    }

    // 13. Same-domain careers link discovery ignores external domains
    @Test
    fun extractsSameDomainCareersLinksOnly() {
        val html = """
            <a href="/careers">Careers</a>
            <a href="https://acme.io/join-us">Join</a>
            <a href="https://linkedin.com/jobs">LinkedIn</a>
            <a href="/privacy">Privacy</a>
        """.trimIndent()
        val links = EmailExtractorAndRanker.extractSameDomainCareersLinks(html, "https://acme.io/")
        assertTrue(links.any { it.contains("acme.io/careers") })
        assertTrue(links.any { it.contains("acme.io/join-us") })
        assertFalse(links.any { "linkedin.com" in it })
    }

    // 14. Robots.txt parser enforces Disallow rules properly
    @Test
    fun respectsRobotsTxtDisallowRules() {
        val robots = """
            User-agent: *
            Disallow: /private/
            Allow: /private/careers
            Disallow: /admin
        """.trimIndent()
        assertTrue(EmailExtractorAndRanker.isPathAllowedByRobots(robots, "/careers"))
        assertFalse(EmailExtractorAndRanker.isPathAllowedByRobots(robots, "/private/internal"))
        assertTrue(EmailExtractorAndRanker.isPathAllowedByRobots(robots, "/private/careers"))
        assertFalse(EmailExtractorAndRanker.isPathAllowedByRobots(robots, "/admin/login"))
    }

    // 15. Cache TTL policy: 30 days for success, 7 days for failure
    @Test
    fun enforcesCacheTtlForSuccessAndFailure() {
        val base = 1_700_000_000_000L
        val successExpiry = DiscoveryCachePolicy.computeExpiryMs(foundUsefulContact = true, nowMs = base)
        val failExpiry = DiscoveryCachePolicy.computeExpiryMs(foundUsefulContact = false, nowMs = base)

        assertFalse(DiscoveryCachePolicy.isExpired(successExpiry, base, true, nowMs = base + 29L * DiscoveryCachePolicy.DAY_MS))
        assertTrue(DiscoveryCachePolicy.isExpired(successExpiry, base, true, nowMs = base + 31L * DiscoveryCachePolicy.DAY_MS))

        assertFalse(DiscoveryCachePolicy.isExpired(failExpiry, base, false, nowMs = base + 6L * DiscoveryCachePolicy.DAY_MS))
        assertTrue(DiscoveryCachePolicy.isExpired(failExpiry, base, false, nowMs = base + 8L * DiscoveryCachePolicy.DAY_MS))
    }

    // 16. Discovery modes enforce budget / API restrictions
    @Test
    fun discoveryModesGatePaidAndWebCalls() {
        assertFalse(EmailDiscoveryMode.ECONOMY.allowWebInspection)
        assertFalse(EmailDiscoveryMode.ECONOMY.allowSearchApi)
        assertTrue(EmailDiscoveryMode.BALANCED.allowWebInspection)
        assertEquals(1, EmailDiscoveryMode.BALANCED.maxSearchQueriesPerCompany)
        assertTrue(EmailDiscoveryMode.DEEP.allowHunterVerification)
        assertEquals(2, EmailDiscoveryMode.DEEP.maxSearchQueriesPerCompany)
    }

    // 17. Dynamic LinkedIn post queries & targeted company enrichment queries
    @Test
    fun buildsTargetedLinkedInAndCompanyEnrichmentQueries() {
        val liQueries = ApifyNormalizer.buildTargetedLinkedInPostQueries("UI/UX Designer", "India", "1-2 years")
        assertTrue(liQueries.size >= 4)
        assertTrue(liQueries.any { "send your resume" in it.lowercase() })
        assertTrue(liQueries.any { "share your portfolio" in it.lowercase() })

        val compQueries = ApifyNormalizer.buildCompanyEnrichmentQueries("Razorpay", "razorpay.com", maxQueries = 2)
        assertEquals(2, compQueries.size)
        assertTrue(compQueries.first().startsWith("site:razorpay.com"))
    }

    // 18. Exponential backoff & live discovery progress telemetry math
    @Test
    fun computesExponentialBackoffAndTelemetryPercentages() {
        assertEquals(500L, EmailExtractorAndRanker.computeBackoffMs(0, 500L, 8_000L))
        assertEquals(1_000L, EmailExtractorAndRanker.computeBackoffMs(1, 500L, 8_000L))
        assertEquals(2_000L, EmailExtractorAndRanker.computeBackoffMs(2, 500L, 8_000L))
        assertEquals(8_000L, EmailExtractorAndRanker.computeBackoffMs(10, 500L, 8_000L))

        val stats = DiscoveryProgressStats(
            totalScraped = 100,
            relevantJobs = 80,
            directEmailsFound = 20,
            websiteEmailsFound = 12,
            searchEngineEmailsFound = 8,
            cachedContactsReused = 4,
            searchCallsUsed = 6,
            searchBudgetCap = 10,
        )
        assertEquals(44, stats.totalEmailsDiscovered)
        assertEquals(4, stats.remainingBudget)
        assertEquals(55, stats.discoverySuccessRatePercent)
    }
}
