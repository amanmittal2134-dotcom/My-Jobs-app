const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_aman_uid";
const OTHER_UID = "other_user_uid";
const OWNER_EMAIL = "amanmittal2134@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function ownerDb() {
  return testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();
}

function spoofedUnverifiedOwnerDb() {
  return testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: false,
  }).firestore();
}

function otherVerifiedUserDb() {
  return testEnv.authenticatedContext(OTHER_UID, {
    email: "intruder@gmail.com",
    email_verified: true,
  }).firestore();
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any RelayDesk collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauth.collection("users").doc(OWNER_UID).collection("leads").get());
  await assertFails(unauth.collection("users").doc(OWNER_UID).collection("vault").doc("credentials").get());
  await assertFails(
    unauth.collection("users").doc(OWNER_UID).collection("preferences").doc("workspace").set({
      userId: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      darkTheme: true,
      accentColor: "INDIGO",
      dailyGoal: 20,
      cooldownMinutes: 5,
      zohoRegion: "in",
      zohoAuthMode: "OAUTH",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Red Team Email Spoofing: unverified email matching owner is rejected", async () => {
  const spoofDb = spoofedUnverifiedOwnerDb();
  const past = new Date(Date.now() - 2000);

  await assertFails(spoofDb.collection("users").doc(OWNER_UID).collection("leads").get());
  await assertFails(
    spoofDb.collection("users").doc(OWNER_UID).collection("vault").doc("credentials").set({
      userId: OWNER_UID,
      version: 1,
      iterations: 210000,
      saltB64: "AAAAAAAAAAAAAAAAAAAAAA==",
      ivB64: "AAAAAAAAAAAAAAAA",
      ciphertextB64: "QUJDREVGR0hJSktMTU5PUA==",
      keyCount: 2,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Non-owner authenticated Google account is completely blocked", async () => {
  const intruder = otherVerifiedUserDb();
  const past = new Date(Date.now() - 2000);

  await assertFails(intruder.collection("users").doc(OWNER_UID).collection("leads").get());
  await assertFails(intruder.collection("users").doc(OTHER_UID).collection("leads").get());
  await assertFails(
    intruder.collection("users").doc(OTHER_UID).collection("preferences").doc("workspace").set({
      userId: OTHER_UID,
      ownerEmail: "intruder@gmail.com",
      darkTheme: true,
      accentColor: "INDIGO",
      dailyGoal: 20,
      cooldownMinutes: 5,
      zohoRegion: "in",
      zohoAuthMode: "OAUTH",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Verified owner: preferences & encrypted vault create, partial update, and shadow-field rejection", async () => {
  const db = ownerDb();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  // Preferences create (matches RelayDeskRepository.savePreferences)
  const prefRef = db.collection("users").doc(OWNER_UID).collection("preferences").doc("workspace");
  await assertSucceeds(
    prefRef.set({
      userId: OWNER_UID,
      ownerEmail: OWNER_EMAIL,
      darkTheme: true,
      accentColor: "VIOLET",
      uiStyle: "MATERIAL_EXPRESSIVE",
      dynamicColor: false,
      surfaceStyle: "TINTED",
      fontStyle: "SPACE_GROTESK",
      fontScale: 1.05,
      compactDensity: false,
      dailyGoal: 20,
      cooldownMinutes: 5,
      defaultSortOrder: "TOP_MATCH",
      defaultScrapeLimit: 25,
      defaultGoogleCap: 12,
      defaultEmailsCap: 20,
      autoDraftAi: true,
      strictDuplicateGuard: true,
      confirmBeforeSend: true,
      includeSocialLinks: true,
      strictRelevanceFilter: true,
      linkedinPostsActorId: "apimaestro~linkedin-posts-search-scraper-no-cookies",
      linkedinJobsActorId: "curious_coder~linkedin-jobs-scraper",
      naukriJobsActorId: "easyapi~naukri-jobs-scraper",
      googleSearchActorId: "apify~google-search-scraper",
      zohoRegion: "in",
      zohoClientId: "",
      zohoAccountEmail: "",
      zohoAuthMode: "OAUTH",
      senderFullName: "Aman Mittal",
      senderEmail: OWNER_EMAIL,
      senderPhone: "",
      senderPortfolioUrl: "",
      senderLinkedinUrl: "",
      senderGithubUrl: "",
      senderSignature: "Best,\nAman",
      defaultResumeId: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserves createdAt and updates uiStyle/font/surface/color/outreach settings
  await assertSucceeds(
    prefRef.update({
      accentColor: "TEAL",
      uiStyle: "CUPERTINO_MINIMAL",
      dynamicColor: true,
      surfaceStyle: "AMOLED",
      fontStyle: "MERRIWEATHER",
      fontScale: 1.15,
      compactDensity: true,
      dailyGoal: 30,
      autoDraftAi: false,
      updatedAt: updated,
    })
  );

  // Invalid uiStyle enum must fail
  await assertFails(
    prefRef.update({
      uiStyle: "WINDOWS_95",
      updatedAt: updated,
    })
  );

  // Out-of-range fontScale must fail
  await assertFails(
    prefRef.update({
      fontScale: 2.5,
      updatedAt: updated,
    })
  );

  // Invalid fontStyle enum must fail
  await assertFails(
    prefRef.update({
      fontStyle: "COMIC_SANS",
      updatedAt: updated,
    })
  );

  // Shadow update with ghost field must fail
  await assertFails(
    prefRef.update({
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // Tampering immutable createdAt must fail
  await assertFails(
    prefRef.update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Encrypted Vault create & update
  const vaultRef = db.collection("users").doc(OWNER_UID).collection("vault").doc("credentials");
  await assertSucceeds(
    vaultRef.set({
      userId: OWNER_UID,
      version: 1,
      iterations: 210000,
      saltB64: "AAAAAAAAAAAAAAAAAAAAAA==",
      ivB64: "AAAAAAAAAAAAAAAA",
      ciphertextB64: "QUJDREVGR0hJSktMTU5PUA==",
      keyCount: 3,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Future timestamp tampering must fail
  await assertFails(
    vaultRef.update({
      keyCount: 4,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Verified owner: leads, company_cache, resumes, and campaigns full Kotlin-aligned CRUD & queries", async () => {
  const db = ownerDb();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  // Lead create (NO @DocumentId `id` field)
  const leadRef = db.collection("users").doc(OWNER_UID).collection("leads").doc("lead_abc123");
  await assertSucceeds(
    leadRef.set({
      userId: OWNER_UID,
      jobTitle: "UI/UX Designer",
      companyName: "Acme Design",
      normalizedCompany: "acmedesign",
      location: "Bengaluru, India",
      experience: "1-2 years",
      jobUrl: "https://linkedin.com/posts/123",
      contactName: "Priya HR",
      contactEmail: "careers@acmedesign.com",
      careerUrl: "",
      detectedSkills: ["Figma", "Prototyping"],
      jobDescription: "Looking for a UI/UX designer with Figma experience.",
      sourcePlatform: "LINKEDIN_POSTS",
      emailSource: "TEXT",
      status: "READY",
      draftSubject: "",
      draftBody: "",
      sentMessageId: "",
      apifyRunId: "run_001",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject lead payload containing forbidden `@DocumentId` key `id`
  await assertFails(
    db.collection("users").doc(OWNER_UID).collection("leads").doc("lead_bad_id").set({
      id: "lead_bad_id",
      userId: OWNER_UID,
      jobTitle: "Bad Lead",
      companyName: "Test",
      normalizedCompany: "test",
      sourcePlatform: "LINKEDIN_JOBS",
      emailSource: "NONE",
      status: "NO_EMAIL",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Kotlin repository query: orderBy createdAt desc
  await assertSucceeds(
    db.collection("users").doc(OWNER_UID).collection("leads").orderBy("createdAt", "desc").get()
  );

  // Partial update on lead (status -> SENT)
  await assertSucceeds(
    leadRef.update({
      status: "SENT",
      sentMessageId: "zoho_msg_99",
      updatedAt: updated,
    })
  );

  // Kanban stage transitions, stageNotes, & stageHistory updates
  await assertSucceeds(
    leadRef.update({
      status: "INTERVIEWING",
      stageNotes: "Round 2 design review scheduled Thursday 3 PM",
      stageHistory: [
        "1765615200000|Prospects|READY|Captured",
        "1765618800000|Applied|SENT|Email sent via Zoho",
        "1765622400000|Interviewing|INTERVIEWING|Round 2 design review scheduled Thursday 3 PM",
      ],
      updatedAt: updated,
    })
  );
  await assertSucceeds(
    leadRef.update({
      status: "OFFER",
      stageNotes: "Offer letter received - 18 LPA",
      updatedAt: updated,
    })
  );
  await assertSucceeds(
    leadRef.update({
      status: "REJECTED",
      updatedAt: updated,
    })
  );
  await assertFails(
    leadRef.update({
      status: "HIRED_INVALID",
      updatedAt: updated,
    })
  );

  // Company cache create & update
  const cacheRef = db.collection("users").doc(OWNER_UID).collection("company_cache").doc("acmedesign");
  await assertSucceeds(
    cacheRef.set({
      userId: OWNER_UID,
      companyName: "Acme Design",
      normalizedCompany: "acmedesign",
      contactEmail: "careers@acmedesign.com",
      careerUrl: "",
      emailSource: "TEXT",
      emailedCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    cacheRef.update({
      emailedCount: 1,
      updatedAt: updated,
    })
  );

  // Resume vault create & primary toggle
  const resumeRef = db.collection("users").doc(OWNER_UID).collection("resumes").doc("res_001");
  await assertSucceeds(
    resumeRef.set({
      userId: OWNER_UID,
      fileName: "Aman_Resume.pdf",
      sizeBytes: 145000,
      candidateName: "Aman Mittal",
      candidateSummary: "Product designer focused on mobile interfaces.",
      extractedSkills: ["Figma", "UX Research"],
      extractedText: "Aman Mittal UI UX Designer",
      primaryResume: true,
      pdfBase64: "JVBERi0xLjQK",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(OWNER_UID).collection("resumes").orderBy("createdAt", "desc").get()
  );

  // Campaign run create & list
  const runRef = db.collection("users").doc(OWNER_UID).collection("campaigns").doc("run_001");
  await assertSucceeds(
    runRef.set({
      userId: OWNER_UID,
      sourcePlatform: "LINKEDIN_POSTS",
      jobTitles: "UI/UX Designer",
      location: "India",
      experienceLevel: "1-2 years",
      sortBy: "TOP_MATCH",
      scrapeLimit: 20,
      maxGoogleLookups: 10,
      maxEmailsCap: 15,
      autoSendEnabled: false,
      jobsScraped: 20,
      emailsFoundFree: 9,
      googleLookupsUsed: 6,
      careerPagesFound: 4,
      status: "COMPLETED",
      summaryNote: "Deduplicated 8 unique companies before lookup.",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    db.collection("users").doc(OWNER_UID).collection("campaigns").orderBy("createdAt", "desc").limit(20).get()
  );
});

test("Verified owner: ai_training/brain CRUD, shadow-field rejection, and cross-user denial", async () => {
  const db = ownerDb();
  const intruder = otherVerifiedUserDb();
  const created = new Date(Date.now() - 5000);
  const updated = new Date(Date.now() - 1000);

  const brainRef = db.collection("users").doc(OWNER_UID).collection("ai_training").doc("brain");

  // Create AI training brain
  await assertSucceeds(
    brainRef.set({
      userId: OWNER_UID,
      masterInstructions: "Keep emails under 120 words and emphasize Figma & Kotlin work.",
      writingTone: "Crisp & Human",
      avoidPhrases: "I hope this email finds you well",
      outreachPrompt: "Lead with concrete product metrics.",
      mailReplyPrompt: "Offer Tue-Thu 11am-4pm IST for interviews.",
      jobFilterPrompt: "Focus on 1-2 years UI/UX and Android roles.",
      knowledgeBaseText: "Built RelayDesk native Android app and 3 SaaS design systems.",
      trainedRules: ["Always attach PDF resume", "Never use generic greetings"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserves createdAt
  await assertSucceeds(
    brainRef.update({
      trainedRules: ["Always attach PDF resume", "Never use generic greetings", "Mention portfolio link"],
      updatedAt: updated,
    })
  );

  // Reject ghost field
  await assertFails(
    brainRef.update({
      adminOverride: true,
      updatedAt: updated,
    })
  );

  // Reject cross-user read/write
  await assertFails(
    intruder.collection("users").doc(OWNER_UID).collection("ai_training").doc("brain").get()
  );
});
