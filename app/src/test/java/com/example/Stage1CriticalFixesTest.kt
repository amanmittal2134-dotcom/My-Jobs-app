package com.example

import com.example.engine.ApprovalStatus
import com.example.engine.BillableBudgetTracker
import com.example.engine.CompanyIdentityLevel
import com.example.engine.ContextualEmailClassifier
import com.example.engine.EmailExtractorAndRanker
import com.example.engine.EmailValidationStatus
import com.example.engine.SearchOrganicResult
import com.example.engine.SendApprovalGate
import com.example.engine.SendGateInput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class Stage1CriticalFixesTest {

    // 1. Contextual Email Extraction (recruiter vs. job-seeker comments & non-recruitment mailboxes)

    @Test
    fun `rejects job seeker email in LinkedIn comment`() {
        val post = mapOf<String, Any?>(
            "author" to mapOf("name" to "Priya Sharma", "headline" to "Hiring Manager at Acme Design"),
            "text" to "We are hiring a UI/UX Designer in Bengaluru! Check first comment for details.",
            "comments" to listOf(
                mapOf(
                    "author" to mapOf("name" to "Rahul Verma"),
                    "text" to "I am interested! Please consider my profile. Here is my email rahul.designer@gmail.com",
                )
            ),
        )
        val results = EmailExtractorAndRanker.extractRankedEmailsFromMap(post, companyName = "Acme Design")
        assertTrue("Expected job seeker comment email to be rejected, got: $results", results.isEmpty())
    }

    @Test
    fun `accepts recruitment email posted in first comment by original post author`() {
        val post = mapOf<String, Any?>(
            "author" to mapOf("name" to "Priya Sharma"),
            "text" to "We are hiring a Product Designer! Email details in first comment.",
            "comments" to listOf(
                mapOf(
                    "author" to mapOf("name" to "Priya Sharma"),
                    "text" to "Interested candidates please send your resume and portfolio to careers@acmedesign.com",
                )
            ),
        )
        val results = EmailExtractorAndRanker.extractRankedEmailsFromMap(post, companyName = "Acme Design")
        assertEquals(1, results.size)
        assertEquals("careers@acmedesign.com", results.first().email)
        assertFalse(results.first().needsManualReview)
    }

    @Test
    fun `rejects marketing sales billing privacy support and tracking emails`() {
        listOf(
            "marketing@acme.com",
            "sales@acme.com",
            "billing@acme.com",
            "privacy@acme.com",
            "support@acme.com",
            "tracking@acme.com",
            "noreply@acme.com",
        ).forEach { bad ->
            val verdict = ContextualEmailClassifier.evaluateContext(
                email = bad,
                surroundingText = "We are hiring! Send your resume to $bad",
                sourceField = "description",
            )
            assertFalse("Expected $bad to be rejected", verdict.accept)
        }
    }

    @Test
    fun `rejects comment email leaked into unrelated metadata or recursive fallback`() {
        val post = mapOf<String, Any?>(
            "text" to "Hiring Senior UX Designer in Mumbai",
            "tracking" to mapOf("contact" to "tracker@acmedesign.com"),
            "comments" to listOf(
                mapOf("text" to "Please refer me! My email is seeker123@yahoo.com"),
            ),
        )
        val results = EmailExtractorAndRanker.extractRankedEmailsFromMap(post, companyName = "Acme Design")
        assertTrue("Expected neither tracking nor applicant comment email to leak, got: $results", results.isEmpty())
    }

    @Test
    fun `accepts explicit post recruitment instructions and flags personal emails without hiring cues`() {
        val hiringVerdict = ContextualEmailClassifier.evaluateContext(
            email = "jobs@razorpay.com",
            surroundingText = "We are hiring a UX Designer. Interested candidates share your portfolio at jobs@razorpay.com",
            sourceField = "description",
        )
        assertTrue(hiringVerdict.accept)
        assertTrue(hiringVerdict.isRecruiterContext)
        assertFalse(hiringVerdict.needsManualReview)

        val personalVerdict = ContextualEmailClassifier.evaluateContext(
            email = "founder.name@gmail.com",
            surroundingText = "Studio update: founder.name@gmail.com",
            sourceField = "description",
        )
        assertTrue(personalVerdict.accept)
        assertTrue(personalVerdict.needsManualReview)
    }

    // 2. Strict Company / Agency Domain Matching

    @Test
    fun `rejects unrelated company hr email from isolated search result`() {
        val unrelated = SearchOrganicResult(
            title = "OtherCorp Careers",
            snippet = "Send your resume to hr@othercorp.com",
            url = "https://othercorp.com/careers",
        )
        val verdict = ContextualEmailClassifier.evaluateCompanyIdentityMatch(
            result = unrelated,
            candidateEmail = "hr@othercorp.com",
            companyName = "Razorpay",
            knownDomain = "razorpay.com",
        )
        assertEquals(CompanyIdentityLevel.MISMATCH_REJECTED, verdict.level)
        assertFalse(verdict.accepted)
    }

    @Test
    fun `accepts exact company domain match without manual review`() {
        val official = SearchOrganicResult(
            title = "Razorpay Careers",
            snippet = "Interested candidates email careers@razorpay.com",
            url = "https://razorpay.com/careers",
        )
        val verdict = ContextualEmailClassifier.evaluateCompanyIdentityMatch(
            result = official,
            candidateEmail = "careers@razorpay.com",
            companyName = "Razorpay",
            knownDomain = "razorpay.com",
        )
        assertEquals(CompanyIdentityLevel.EXACT_COMPANY, verdict.level)
        assertTrue(verdict.accepted)
        assertFalse(verdict.needsManualReview)
    }

    @Test
    fun `allows recruitment agency explicitly associated with vacancy and flags for review`() {
        val agency = SearchOrganicResult(
            title = "UI/UX Designer - Razorpay via Apex Talent Partner",
            snippet = "Apex Staffing is hiring on behalf of Razorpay. Send CV to apply@apexstaffing.in",
            url = "https://apexstaffing.in/jobs/razorpay-ux",
        )
        val verdict = ContextualEmailClassifier.evaluateCompanyIdentityMatch(
            result = agency,
            candidateEmail = "apply@apexstaffing.in",
            companyName = "Razorpay",
            knownDomain = "razorpay.com",
        )
        assertEquals(CompanyIdentityLevel.AGENCY_ASSOCIATED, verdict.level)
        assertTrue(verdict.accepted)
        assertTrue(verdict.needsManualReview)
    }

    @Test
    fun `flags personal or third party email on official company page for manual review`() {
        val officialPageWithGmail = SearchOrganicResult(
            title = "DesignStudio Careers",
            snippet = "Send portfolio to hiring.designstudio@gmail.com",
            url = "https://designstudio.in/careers",
        )
        val verdict = ContextualEmailClassifier.evaluateCompanyIdentityMatch(
            result = officialPageWithGmail,
            candidateEmail = "hiring.designstudio@gmail.com",
            companyName = "DesignStudio",
            knownDomain = "designstudio.in",
        )
        assertEquals(CompanyIdentityLevel.UNCERTAIN_REVIEW, verdict.level)
        assertTrue(verdict.accepted)
        assertTrue(verdict.needsManualReview)
    }

    // 3. Thread-Safe API Credit Budget Enforcement

    @Test
    fun `zero budget completely disables paid discovery`() {
        val tracker = BillableBudgetTracker(0)
        assertTrue(tracker.isPaidDiscoveryDisabled())
        assertFalse(tracker.tryReserve(1))
        assertEquals(0, tracker.usedCount())
        assertEquals(0, tracker.remaining())
    }

    @Test
    fun `concurrent budget reservations never exceed configured limit`() = runBlocking {
        val limit = 10
        val tracker = BillableBudgetTracker(limit)
        val successes = AtomicInteger(0)

        (1..60).map {
            async(Dispatchers.Default) {
                if (tracker.tryReserve(1)) {
                    successes.incrementAndGet()
                }
            }
        }.awaitAll()

        assertEquals(limit, successes.get())
        assertEquals(limit, tracker.usedCount())
        assertEquals(0, tracker.remaining())
        assertTrue(tracker.isExhausted())
        assertFalse(tracker.tryReserve(1))
    }

    // 4. Mandatory 10-Gate Send Approval Checks

    private fun validSendInput(): SendGateInput = SendGateInput(
        recipientEmail = "careers@razorpay.com",
        emailSyntaxValid = true,
        emailDomainValid = true,
        emailDisposable = false,
        emailValidationStatus = EmailValidationStatus.DOMAIN_VALID,
        contactApprovalStatus = ApprovalStatus.APPROVED,
        applicationApprovalStatus = ApprovalStatus.APPROVED,
        contactNeedsReview = false,
        isRecipientRelevant = true,
        jobAvailable = true,
        isDuplicateApplication = false,
        hasResumeAttached = true,
        resumeRequired = true,
        subject = "Application for Senior UI/UX Designer",
        body = "Hello Hiring Team, I am applying for the Senior UI/UX Designer role with my attached resume.",
        hasPreviousBounceOrRejection = false,
        jobTitle = "Senior UI/UX Designer",
        companyName = "Razorpay",
    )

    @Test
    fun `send gate allows only when all 10 mandatory checks pass`() {
        val res = SendApprovalGate.evaluate(validSendInput())
        assertTrue("Expected allowed, got blockers: ${res.blockingReasons}", res.allowed)
        assertTrue(res.blockingReasons.isEmpty())
    }

    @Test
    fun `send gate blocks unapproved contact or application and other violations`() {
        assertFalse(SendApprovalGate.evaluate(validSendInput().copy(contactApprovalStatus = ApprovalStatus.PENDING)).allowed)
        assertFalse(SendApprovalGate.evaluate(validSendInput().copy(applicationApprovalStatus = ApprovalStatus.PENDING)).allowed)
        assertFalse(SendApprovalGate.evaluate(validSendInput().copy(contactNeedsReview = true)).allowed)
        assertFalse(SendApprovalGate.evaluate(validSendInput().copy(isRecipientRelevant = false)).allowed)
        assertFalse(SendApprovalGate.evaluate(validSendInput().copy(recipientEmail = "marketing@razorpay.com")).allowed)
        assertFalse(SendApprovalGate.evaluate(validSendInput().copy(emailDomainValid = false)).allowed)
        assertFalse(SendApprovalGate.evaluate(validSendInput().copy(jobAvailable = false)).allowed)
        assertFalse(SendApprovalGate.evaluate(validSendInput().copy(isDuplicateApplication = true)).allowed)
        assertFalse(SendApprovalGate.evaluate(validSendInput().copy(hasResumeAttached = false)).allowed)
        assertFalse(SendApprovalGate.evaluate(validSendInput().copy(subject = "Hi")).allowed)
        assertFalse(SendApprovalGate.evaluate(validSendInput().copy(body = "Too short")).allowed)
        assertFalse(SendApprovalGate.evaluate(validSendInput().copy(hasPreviousBounceOrRejection = true)).allowed)
    }

    // 5. Validation status honesty

    @Test
    fun `syntax and mx alone never mark email verified by provider`() {
        val res = EmailExtractorAndRanker.validateEmailSyntaxAndDomain(
            rawEmail = "hr@acmedesign.com",
            hasMxRecord = true,
            verifiedByProvider = false,
            isPubliclyListed = false,
        )
        assertEquals(EmailValidationStatus.DOMAIN_VALID, res.status)
        assertFalse(res.status == EmailValidationStatus.VERIFIED_BY_PROVIDER)
    }
}
