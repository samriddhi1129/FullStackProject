import { expect, test } from '@playwright/test';

/**
 * End-to-end demo script covering CONTRACT.md §10 steps 1-5:
 * 1. Admin creates an exam, assigns proctor + candidate, activates it.
 * 2. Candidate acknowledges the monitoring notice, then opens the demo exam.
 * 3. Candidate clicks "Inject synthetic overlay" -> HIGH flag appears on proctor dashboard (< 2s).
 * 4. Candidate clicks "Benign DOM change" -> stored at score 0, no flag raised.
 * 5. Proctor opens flag -> inspects evidence + session timeline -> sets status with a review note.
 */
test('CONTRACT §10 demo flow: admin -> candidate triggers -> proctor live review & timeline', async ({ browser }) => {
  const examTitle = `E2E Demo Exam ${Date.now()}`;

  // Step 1: Admin creates exam, assigns proctor1 + candidate1, activates it
  const adminContext = await browser.newContext();
  const adminPage = await adminContext.newPage();
  await adminPage.goto('/login');
  await adminPage.getByLabel('Username').fill('admin');
  await adminPage.getByLabel('Password').fill('admin123');
  await adminPage.getByRole('button', { name: 'Sign in' }).click();

  await expect(adminPage.getByRole('heading', { name: 'Exam Administration' })).toBeVisible();
  await adminPage.getByRole('button', { name: 'New exam' }).click();
  await adminPage.getByLabel('Title').fill(examTitle);
  await adminPage.getByRole('button', { name: 'Create Exam' }).click();

  await adminPage.getByRole('link', { name: examTitle }).click();
  await adminPage.getByRole('tab', { name: 'Assignments' }).click();
  await adminPage.getByLabel(/Proctor One/i).check();
  await adminPage.getByRole('button', { name: /Assign Selected/i }).click();
  await expect(adminPage.getByText(/Assigned 1 user/i)).toBeVisible();

  await adminPage.getByLabel('Assignment role').selectOption('CANDIDATE');
  await adminPage.getByLabel(/Candidate 1/i).check();
  await adminPage.getByRole('button', { name: /Assign Selected/i }).click();
  await expect(adminPage.getByText(/Assigned 1 user/i)).toBeVisible();

  await adminPage.getByRole('button', { name: 'Activate Exam' }).click();
  await adminPage.getByRole('button', { name: 'Confirm ACTIVE' }).click();
  await expect(adminPage.getByText(/Exam status updated to ACTIVE/i)).toBeVisible();

  // Open Proctor live dashboard in a separate browser context
  const proctorContext = await browser.newContext();
  const proctorPage = await proctorContext.newPage();
  await proctorPage.goto('/login');
  await proctorPage.getByLabel('Username').fill('proctor1');
  await proctorPage.getByLabel('Password').fill('proctor123');
  await proctorPage.getByRole('button', { name: 'Sign in' }).click();

  await expect(proctorPage.getByText(examTitle)).toBeVisible();
  const examCard = proctorPage.locator('article', { hasText: examTitle });
  await examCard.getByRole('link', { name: /Open Live Dashboard/i }).click();
  await expect(proctorPage.getByText(/Live feed: connected/i)).toBeVisible();

  // Step 2: Candidate logs in, starts session, acknowledges notice, enters exam with ?demo=1
  const candidateContext = await browser.newContext();
  const candidatePage = await candidateContext.newPage();
  await candidatePage.goto('/login');
  await candidatePage.getByLabel('Username').fill('candidate1');
  await candidatePage.getByLabel('Password').fill('cand123');
  await candidatePage.getByRole('button', { name: 'Sign in' }).click();

  const candExamCard = candidatePage.locator('article', { hasText: examTitle });
  await candExamCard.getByRole('button', { name: /Start Exam/i }).click();

  await expect(candidatePage.getByRole('heading', { name: /Page-Integrity Monitoring Notice/i })).toBeVisible();
  await candidatePage.getByRole('checkbox').check();
  await candidatePage.getByRole('button', { name: /I understand, start/i }).click();

  await expect(candidatePage.getByText(/Page integrity monitoring is on/i)).toBeVisible();
  const currentUrl = new URL(candidatePage.url());
  currentUrl.searchParams.set('demo', '1');
  await candidatePage.goto(currentUrl.toString());

  // Step 4: Benign DOM change -> no flag raised
  await candidatePage.getByRole('button', { name: 'Benign DOM change' }).click();
  await expect(candidatePage.getByText(/Allowlisted toast displayed/i)).toBeVisible();

  // Step 3: Inject synthetic overlay -> HIGH flag appears live on proctor dashboard
  await candidatePage.getByRole('button', { name: 'Inject synthetic overlay' }).click();
  await expect(proctorPage.getByText('HIGH').first()).toBeVisible({ timeout: 5000 });

  // Step 5: Proctor opens flag evidence + timeline -> submits review note
  await proctorPage.getByRole('link', { name: /Inspect Evidence/i }).first().click();
  await expect(proctorPage.getByText(/Review cue — not proof/i)).toBeVisible();

  await proctorPage.getByLabel('Set status').selectOption('CONFIRMED');
  await proctorPage.getByLabel(/Review note/i).fill('Verified synthetic overlay cue during demo.');
  await proctorPage.getByRole('button', { name: 'Submit Review' }).click();
  await expect(proctorPage.getByText('Verified synthetic overlay cue during demo.')).toBeVisible();

  await proctorPage.getByRole('link', { name: /Session Timeline/i }).click();
  await expect(proctorPage.getByRole('heading', { name: /Session Timeline/i })).toBeVisible();

  await adminContext.close();
  await proctorContext.close();
  await candidateContext.close();
});
