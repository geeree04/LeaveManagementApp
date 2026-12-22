# Leave Management: take-home assessment

[![CI](https://github.com/geeree04/LeaveManagementApp/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/geeree04/LeaveManagementApp/actions/workflows/ci.yml)

A small web app where employees request time off, a manager approves or rejects with a comment, and employees see the outcome. Spring Boot 4 (Java 25), React 19, PostgreSQL 18, all started with one Docker Compose command. All 11 planned tasks are done, and every check in [section 5](#5-qa) passes.

## Quick start
Needs Docker with Compose v2 (Docker Desktop on Windows or macOS, or Docker Engine on Linux) and free ports 8080 and 5432. Nothing else: Java, Node and PostgreSQL run inside the containers.
```bash
git clone https://github.com/geeree04/LeaveManagementApp.git
cd LeaveManagementApp
cp .env.example .env              # Windows PowerShell: Copy-Item .env.example .env
docker compose up --build -d --wait
```
The first build takes a few minutes. Then open **http://localhost:8080** and sign in with a fake test account, password `Password123!`:
- `alice.employee@example.test` or `bob.employee@example.test` (employee)
- `maria.manager@example.test` (manager)

**Where to look:** what works and how it was checked is in [section 8](#8-what-works-and-how-it-was-verified), the QA table in [section 5](#5-qa), the decisions in [section 3](#3-decision-log), and my effort and AI use in [section 10](#10-effort-and-ai-use).

**Contents:** [1. Initial plan](#1-initial-plan-written-15-dec-2026-committed-20-dec-2026-before-any-code) · [2. Plan changes](#2-plan-changes) · [3. Decision log](#3-decision-log) · [4. Defects](#4-defects-found-and-fixed) · [5. QA](#5-qa) · [6. Framework choices](#6-framework-choices) · [7. Setup guide](#7-setup-guide) · [8. What works and how it was verified](#8-what-works-and-how-it-was-verified) · [9. Limitations and next steps](#9-limitations-and-next-steps) · [10. Effort and AI use](#10-effort-and-ai-use)

## 1. Initial plan (written 15 Dec 2026, committed 20 Dec 2026, before any code)

### 1.1 Problem
Employees ask for time off through informal messages, then lose track of what they asked for and what was decided. Managers struggle to review requests and tell people the outcome. The goal is one reliable place where an employee asks for leave, a manager decides, and the employee can always come back and see the outcome.

### 1.2 Journey (minimum end-to-end flow)
1. **Employee** signs in → sees their requests and each one's status.
2. Employee submits a request (dates, type, optional note) → it's saved as **Pending** and confirmed on screen.
3. **Manager** signs in → sees the queue of pending requests (who, dates, number of days, note).
4. Manager **approves**, or **rejects with a required comment** → the decision is saved with who made it and when.
5. Employee signs in later → sees **Approved** or **Rejected**, plus the manager's comment and the decision date.
6. Other path: the employee cancels a request while it's still Pending.

### 1.3 Open questions and my answers
| Question | My answer for this exercise |
|---|---|
| How many managers, and who approves whom? | One manager who sees every request. Reporting lines are a later idea. |
| Track leave balances or allowances? | No. It needs allowance rules, carry-over and so on. Listed as an idea. |
| Are weekends and public holidays counted? | The number of days shown counts Mon–Fri only. Public holidays aren't handled (limitation). |
| Can a decision be changed after it's made? | No. Approved and Rejected are final in this version. |
| Can an employee cancel? | Yes, only while Pending. |
| Can a manager request leave? | Not in this version (there's nobody to approve it). Documented limitation. |
| Half days? | No. Whole days only. |
| How is the employee told about a decision? | On their dashboard when they sign in (status, comment and date). Email notifications are an idea. |
| Can sick leave be entered after the fact? | Yes. Sick leave is usually reported late, so the "no past dates" rule applies to Annual and Other only. Sick leave may start up to 30 days in the past. |
| What if two people act on the same request at once (e.g. the employee cancels while the manager approves, or the manager has two tabs open)? | The first action wins. The second gets a clear "this request was already decided/cancelled" error (HTTP 409) and the screen refreshes. |
| What does "today" mean for date rules? | The server's configured business time zone (Indian/Mauritius, set in the example config), not the browser's. |
| What if a request covers only a weekend? | Rejected: a request must contain at least one working day (Mon–Fri). |

### 1.4 Assumptions
- A single small team, one manager, and all users in one time zone.
- Desktop browser use. A separate mobile experience isn't needed, as the brief says.
- Users are created by seed data. No self-registration or user admin.
- Submission: the brief says to submit "through the channel provided", and the email names none, so I'll reply to the assessment email with the public repo link. Neither gives a time on 22 Dec, so I'm treating the deadline as 21 Dec end of day (Mauritius time), with 22 Dec as a buffer.
- The email invites questions, but the brief says not to contact HR or the hiring team for clarification (§3). I'm following the brief and recording assumptions here instead.
- All seeded users and passwords are fake and labelled as test accounts (e.g. `alice.employee@example.test`).
- Sick leave may also be booked **ahead**, for example a planned operation the doctor has already certified. The app has no file uploads, so the employee mentions the medical certificate in the note, and the manager's approval is the check. _(Added 20 Dec, after the plan was written.)_ _(Changed 22 Dec: the note is now required for it, see section 2.)_

### 1.5 Proposed rules
- An end date can't be before its start date.
- A request can't start in the past, except Sick leave, which may start up to 30 days back.
- A request must contain at least one working day (Mon–Fri).
- The note is optional and at most 500 characters; the rejection comment is required and at most 500 characters. _(Changed 22 Dec: the note is required for sick leave that starts after today, see section 2.)_
- A request can't overlap the employee's own Pending or Approved requests.
- A rejection must include a comment.
- Only Pending requests can be approved, rejected or cancelled. Acting on a request that is no longer Pending returns 409 Conflict with a clear message.
- Every decision stores who decided and when, and is shown to the employee.
- **Access:** an employee creates requests and can see or cancel only their own. Only the manager sees all requests and decides on them. These rules are enforced in the backend: signed out → 401, wrong role or owner → 403.

### 1.5b Screens and states
| Screen | Who | Contents | States to handle |
|---|---|---|---|
| Sign in | Everyone | Email, password, error message | Wrong credentials, server unreachable, session expired |
| My requests | Employee | New request form; list of own requests with status badge, days, manager comment, decision date; Cancel button on Pending | Empty list, saving, validation errors from the API, success confirmation |
| Requests to review | Manager | Pending queue (oldest first) with employee, dates, days, type, note; Approve / Reject (comment box); tab or filter for decided requests | Empty queue, already-decided (409), success confirmation |

_(Changed 22 Dec, see section 2: a Refresh button on both lists, and the employee's list order with a "Past leave" heading.)_

All actions are buttons or links reachable with Tab and usable with Enter/Space, with visible focus and labelled form fields.

### 1.6 Priorities
1. **Must:** sign-in, create request, manager approve/reject, employee sees the outcome, backend access rules, Docker setup, migrations and seed data, README with QA.
2. **Should:** cancel while pending, overlap check, number of days shown, filtering by status.
3. **Ideas (not planned, also added to the task board labelled "idea"):** leave balances, several managers and reporting lines, email notifications, public holidays, half days, audit history.

### 1.7 Risks
| Risk | Mitigation |
|---|---|
| React is new to me | Keep to 3 screens, use a UI library, build the frontend after the API is tested |
| First Docker Compose setup on my own | Get it running on day 2 with empty apps before any features |
| Docker Desktop on Windows 11 Home | Check installation on day 1. If it fails, decide an alternative early |
| Access rules only enforced in the UI | Enforce in Spring Security and services, and test with direct API calls |
| Time (another commitment on Thu evening) | Make Thursday a short day, submit on 21 Dec with 22 Dec as a buffer |
| AI-written code I can't explain | Small tasks, and I read and run each change before committing |
| CSRF handling with a cookie session and a React app | Use Spring Security's documented SPA CSRF setup instead of disabling CSRF; test a POST without the token returns 403 |
| Date and time-zone bugs (off-by-one days) | Store dates as `DATE` (no time), compute "today" in one configured zone, include boundary cases in QA |

### 1.8 How I'll verify
- Direct API checks (Postman or curl) for every endpoint, including 401 and 403 cases.
- A manual run through the whole flow across both roles in the browser.
- A QA table in this README (scenario, steps, expected, actual, pass/fail/not tested), with evidence for the important rows, and a list of defects found, their fixes and retests.
- A running time log (date, hours, what I did, which AI tools helped and how I checked their output), kept from day 1 for the README's effort section.
- Keyboard-only pass through the whole journey (no mouse).
- A restart check: `docker compose down` then `up` keeps the data; `down -v` is documented as the destructive reset.
- A final check that it runs from a fresh clone using only this README.

### 1.9 Planned tasks (tracked on GitHub Projects: [Leave Management board](https://github.com/users/geeree04/projects/1); starting state: [board on 20 Dec 2026](docs/evidence/board-2026-12-20.png))
| # | Task | Outcome / done when | Depends on |
|---|---|---|---|
| 1 | Plan and board | This plan committed, board created and public | – |
| 2 | Docker skeleton | `docker compose up` starts the frontend, backend and Postgres; `.env.example` documents every setting; data survives a restart | 1 |
| 3 | Schema and seed | Migrations create the tables; seed adds 2 employees and 1 manager; re-running doesn't duplicate them | 2 |
| 4 | Authentication | Login and logout work; protected endpoints return 401 when signed out | 3 |
| 5 | Access rules | Wrong role or owner returns 403, checked with direct API calls | 4 |
| 6 | Leave API | Create, list, cancel, approve and reject all work with validation and clear errors | 5 |
| 7 | Frontend: login and employee page | An employee can sign in, submit a request and see statuses | 6 |
| 8 | Frontend: manager page | The manager can approve, or reject with a comment; the employee sees the result | 7 |
| 9 | Feature via pull request | One change merged through a reviewed pull request with validation evidence | 6 |
| 10 | QA | The QA table is filled and defects are fixed and retested | 8, 9 |
| 11 | README and clean-checkout check | It runs from a fresh clone following only this README | 10 |

## 2. Plan changes
_(Add an entry with the date whenever the plan above changes.)_

| Date | Change | Why |
|---|---|---|
| 20 Dec | The day-by-day schedule is compressed: tasks 1–4 on 20 Dec, the rest on 21 Dec, with 22 Dec kept as a buffer. | Work started later than planned; the task order and scope are unchanged. |
| 20 Dec | Stronger testing than section 1.8. Added: (1) automated backend integration tests (JUnit + Testcontainers against a real PostgreSQL 18) for each feature, including the leave rules and access rules; (2) `qa/run-all.sh`, which re-runs every direct API check script as a regression run before each commit; (3) every defect gets a severity (Critical / Major / Minor / Trivial). The manual end-to-end journey stays as planned; an automated browser run of the main path is added only if time allows. Frontend component tests are not planned (listed as a limitation). | Automated tests are optional in the brief, but the rules and access checks are the riskiest part, and repeatable tests show they still hold after every change. Three small screens are covered better by the end-to-end pass than by component tests. |
| 20 Dec | Added work outside the original 11 tasks, each with its own issue and pull request: CI on every pull request (#22), a security and performance pass (#23), and a full-journey browser test with an automatic accessibility scan (#24). Each task now goes through a branch and pull request, merged only when all tests pass, not only task 9 | Reliability is what the brief scores, so the effort goes into proving the app works and is safe rather than into more features. Pull requests per task give a reviewable history |
| 22 Dec | A Refresh button on both lists (section 1.5b). | Without it, an employee had to reload the tab to see a decision, and the manager to see a new request. |
| 22 Dec | The employee's list shows leave that hasn't ended yet first (soonest at the top), then a "Past leave" heading and past leave, most recent first (section 1.5b). | Sorting by first day, latest first, put leave months away above next week's. I noticed it while using the app. |
| 22 Dec | Sick leave that starts after today needs a note, such as the medical certificate or doctor's note; a note of only spaces doesn't count. Sick leave from today or earlier, and other types, keep the note optional (sections 1.4, 1.5). | Defect D18: the app let me send future sick leave with no note, though section 1.4 relies on the note to tell the manager what backs it. |

## 3. Decision log
| Date | Decision | Why | User impact | How it's verified |
|---|---|---|---|---|
| 15 Dec | Spring Boot backend | My strongest stack, so I can explain it at the interview | – | – |
| 15 Dec | React + Vite frontend | Simpler than Next.js for my first React project; the brief allows any framework except PHP | – | – |
| 15 Dec, implemented 20 Dec | Session-cookie auth with BCrypt, using Spring Security's form login at `POST /api/auth/login` | The server keeps the session, so the browser only holds an HttpOnly cookie that scripts can't read (no tokens in browser storage). The frontend and API share one origin through nginx, so no CORS is needed. Using Spring's built-in login gives a new session id on login (against session fixation) and a fresh CSRF token. CSRF protection stays on in Spring's SPA mode (`XSRF-TOKEN` cookie, `X-XSRF-TOKEN` header). | Users sign in once; the session ends on logout or after 30 minutes idle | `qa/auth-check.sh` (12 checks) and `AuthIntegrationTest` (7 tests) |
| 15 Dec | One manager, no balances | Keeps the scope to one reliable flow | Simpler, clearer screens | – |
| 15 Dec | Sick leave may be backdated up to 30 days | Sick leave is usually reported after it starts; blocking it would make the product unusable for that case | Employees can record sickness honestly | QA: backdated Sick accepted, backdated Annual refused |
| 15 Dec | First action wins on a request (409 on conflict) | Prevents a cancelled request being approved, or a double decision | Clear message instead of silent overwrite | QA: decide the same request in two tabs |
| 20 Dec | Future-dated sick leave stays allowed; only backdating is limited (30 days) | A planned operation backed by a medical certificate is a real case; blocking future sick leave would refuse it. Every request already needs the manager's approval, which is where the certificate is checked | The employee can book a known medical absence in advance and says so in the note | Rule unchanged and already tested (`LeaveRulesTest`); decided on 20 Dec, after I raised the planned-surgery case. On 22 Dec the note became required for it (D18) |
| 20 Dec | Access rules are checked twice: the role on each endpoint (`@PreAuthorize`) and ownership and state in the service | A missing annotation alone can't expose another person's request; the service rules hold whatever calls them | Employees only ever see and change their own requests | `LeaveApiIntegrationTest` (access tests) and `qa/leave-check.sh`; removing the ownership check makes a test fail |
| 20 Dec | Another person's request returns 403, not 404 | Matches the plan's rule (wrong owner → 403). With one small team, hiding which ids exist adds little | Clear "not allowed" message | Test `employeeCannotCancelSomeoneElsesRequest` |
| 20 Dec | Input mistakes return 400 with a message per field; an overlap or an already-decided request returns 409; errors use one JSON shape (RFC 9457 problem details) | The screens can show the message next to the right field, and tell "fix your input" apart from "something changed meanwhile" | Clear, specific messages | Integration tests check the status and the field name |
| 20 Dec | "Today" comes from one clock set to `Indian/Mauritius` (`APP_BUSINESS_ZONE`) | Avoids off-by-one-day errors from the server's or browser's time zone; tests can fix the date | Date rules behave the same for everyone | Tests run with a fixed date (Wednesday 5 June 2030) |
| 20 Dec | UI built with Mantine (React component library); no router, the signed-in role picks the page | Accessible inputs, labels, focus handling and dialogs out of the box, so time goes into the flows; two pages do not need routing | Consistent, keyboard-friendly screens with clear error states | Playwright test signs in and works the form with the keyboard only |
| 20 Dec | Browser end-to-end tests with Playwright (`frontend/e2e`, `npm run e2e`) against the real Docker stack, using Playwright's Chromium (or an installed Edge or Chrome via `PW_CHANNEL`) | Proves the screens, the API and the database work together; replaces the "only if time allows" happy path in the plan | Catches broken screens, not just broken endpoints | 5 tests for task 7; screenshots in `docs/evidence/7-*.png` |
| 20 Dec | The form checks dates in the browser for quick feedback, but the server decides | The browser can be bypassed; the server rules are the ones that count | Fast hints, and still correct if the browser check is skipped | E2E test removes the date picker limit and gets the server's field message |
| 20 Dec | The manager page opens on "To review" (pending, oldest first), with filters for Approved, Rejected and All; approve and reject each open a short dialog | The queue is the daily job; filters cover "what did I decide" without a second page. A dialog makes the reason step hard to skip by accident | Fewer clicks for the common case; rejections always carry a reason | E2E tests for approve, reject (reason required) and keyboard use |
| 20 Dec | When a decision gets 409 (the employee cancelled or another tab decided first), the page says so and reloads the list | First action wins on the server; the screen must not pretend the second action worked | No silent overwrite; the manager sees the current state | E2E test: employee cancels while the manager has the page open |
| 20 Dec | CI with GitHub Actions on every pull request and push to main: backend tests, frontend lint and build, then the full Docker stack with the API checks and browser tests. No deployment step | Every change is proven on a clean Linux machine, not only on my laptop; a pull request is merged only when CI is green. Deployment is optional in the brief | Reviewers can trust that main builds and works | The CI badge above, and the checks on each pull request |
| 20 Dec | Security pass (see the checklist in the pull request): parameterised queries only, inputs limited and validated, request bodies mapped to small records (no mass assignment), security headers and CSP, sign-in rate limit in nginx (about 20 a minute per address, burst 100, then 429), session id changed at sign-in, `COOKIE_SECURE` for HTTPS | Shows each common attack is closed and proves it with tests, instead of only saying so | Safe by default; clear message when sign-in is slowed down | `SecurityIntegrationTest`, `qa/security-check.sh`, `e2e/security.spec.js`; 70 fast wrong sign-ins gave 49 × 401 then 21 × 429 (with the earlier burst of 50) |
| 20 Dec | Lists load each request with its employee and decider in one SQL query (`join fetch`, relations lazy by default, open-in-view off); indexes on (employee, start date) and (status, created) | Avoids the N+1 problem, where a list of 100 requests would run 200 extra queries | Lists stay fast as data grows | `QueryCountTest`: 60+ requests listed with at most 2 SQL statements |
| 21 Dec | Task 9 feature: when reviewing, the manager sees who else is off on overlapping dates (other employees' pending or approved requests), in the list and in the decision dialog. Employees never see it | The manager's real question is "can the team cope that week?". The status filter first planned for task 9 was already built in task 8, so this replaces it. It reuses the overlap rule and needs no new tables | Better decisions without opening another screen | `WhoElseIsOffTest` (4), a browser test, and `QueryCountTest` (still at most 3 queries)|
| 22 Dec | Queries in JPQL with Spring Data (`@Query`), not Querydsl | A handful of fixed queries; JPQL keeps them readable in one place, needs no code generation step, and `join fetch` with the query-count test already covers performance. Querydsl would pay off with many dynamic filters | – | `QueryCountTest` |
| 22 Dec | Tests use the real thing instead of mocks: plain JUnit for the rules, MockMvc + Testcontainers (real PostgreSQL) for the API, Playwright for the screens; no Mockito | Nothing external needs faking (no email, payment or other service), and a real database catches what a mock would hide (constraints, queries). Mockito would come in with the first external call | – | 52 backend tests, 21 browser tests |
| 22 Dec | A Refresh button on both lists, rather than automatic polling or live updates | Lets the employee see a decision, and the manager a new request, without reloading the tab, with no new server load or moving parts; the 409 rule already protects against acting on stale data. Live updates are a possible next step | Each person can pick up the other's change on demand | `refresh.spec.js` |
| 22 Dec | The employee's list shows leave that hasn't ended yet first, soonest at the top, then past leave, most recent first. The manager's queue stays oldest submitted first | Sorting only by first day, latest first, put leave months away above next week's. "Today" is the business time zone, like the other date rules | The next leave is always at the top; old leave sinks below a "Past leave" heading (shown only when there is past leave), so the jump from far-future to past dates is explained | `MyRequestsOrderTest` (fails with the old order); `employee.spec.js` checks the heading's place |

## 4. Defects found and fixed
Severity: **Critical** (data loss, security hole, or the core journey can't be done), **Major** (a stated rule or feature doesn't work), **Minor** (wrong behaviour with a workaround or no real impact), **Trivial** (cosmetic or documentation).

| ID | Date | Severity | Found by | Defect | Fix | Retest |
|---|---|---|---|---|---|---|
| D1 | 20 Dec | Major | Manual SQL check of the constraints | A REJECTED request with no comment at all was accepted by the database, breaking the rule "a rejection must include a comment". In SQL a check on a NULL value counts as passed. | The constraint now requires `decision_comment IS NOT NULL` as well as non-blank (fixed before commit 957f8ef). | Inserting a rejection with no comment, and with only spaces, is refused. Pass. |
| D2 | 20 Dec | Minor | `qa/auth-check.sh` | A login with no CSRF token returned 401 instead of 403. It was still refused, so nothing got through, but the status was misleading. Spring forwarded the 403 to its `/error` page, which itself required sign-in. | `/error` is allowed for everyone. | `qa/auth-check.sh` returns 403. Pass. Note: the MockMvc test can't detect this, because MockMvc doesn't forward to `/error`. |
| D3 | 20 Dec | Trivial | Running the check script | Typing `bash` in PowerShell starts the Linux shell inside Docker Desktop, not Git Bash, so the script didn't run. | The setup guide will say to run the `qa/` scripts from Git Bash. | – |
| D4 | 20 Dec | Minor | Code review | On a Windows clone, Git could convert `qa/*.sh`, `mvnw` and the Dockerfiles to Windows line endings, which breaks them in Git Bash and in the Linux containers. | `.gitattributes` keeps Unix line endings for those files. | Confirmed in the fresh-clone check: the scripts and `mvnw` arrive with Unix line endings and run. |
| D5 | 20 Dec | Trivial | `qa/leave-check.sh` | Two bugs in the check script itself, not the app: (a) it read the JSON response wrongly, so a correct REJECTED result was reported as a failure; (b) running it twice in the same minute reused the same dates and hit the overlap rule. | (a) the response is split per request before matching; (b) each run picks a random week and retries if that week is taken. | The API response was checked by hand and was correct. The script was run 4 times in a row: all checks pass. |
| D6 | 20 Dec | Minor | Writing the CI workflow | `backend/mvnw` and the `qa/` scripts were stored in Git without the "executable" flag (committed from Windows), so `./mvnw test` would fail with "permission denied" on a Mac or Linux clone. The Docker build was not affected (it runs `chmod`). | The executable flag is now set in Git. | CI runs `./mvnw verify` on Linux and passes. |
| D7 | 20 Dec | Minor | CI run on `main` after merging #21 | The Docker build failed because Maven Central answered "429 too many requests" to the GitHub runner. The same code had passed on the pull request; nothing was wrong in the app. | Re-run passed. CI now retries the stack build up to 3 times, so one outside hiccup does not turn `main` red. | Re-run green; retry in `ci.yml`. |
| D8 | 20 Dec | Minor | Security pass | The app pages had no browser security headers (Content-Security-Policy, X-Frame-Options, nosniff, Referrer-Policy) and nginx showed its version. The API already had Spring's headers. | Headers added in `nginx.conf`, version hidden. | `qa/security-check.sh` and an E2E test check the headers; the app runs with no CSP errors. |
| D9 | 20 Dec | Trivial | Security pass | A wrong value in the URL (for example `/api/leave-requests/abc/cancel` or an unknown status) got Spring's default error format instead of the app's. No internals leaked, but the shape was inconsistent. | Handled with a clear message in the usual format. | `SecurityIntegrationTest`, `qa/security-check.sh`. |
| D10 | 20 Dec | Trivial | Browser tests | A test could fail when its random dates hit a week used by an earlier run (overlap rule). A test problem, not an app problem. | Tests pick another week if the first one is taken. | Browser tests run 3 times in a row: all pass. |
| D11 | 20 Dec | Major | Automatic accessibility scan (axe) | Several texts were below the WCAG AA contrast ratio of 4.5:1: grey helper text (3.3:1), the green Approve and blue Send buttons, red Reject and Cancel buttons, and the yellow Pending badge (2.7:1). The dialog close buttons had no name for screen readers. Accessibility is part of the brief, so this counts as a rule not met. | Darker shades for grey, red, green and blue, dark text on the status badges, and a "Close" label on the dialog close buttons. | The scan passes on every screen, filter, error state and dialog. |
| D12 | 21 Dec | Minor | QA screenshot tour | When the session had expired and the employee pressed Cancel, the sign-in page showed the correct "session expired" message, plus a second, confusing toast saying "Couldn't cancel: Something went wrong". | No error toast for a 401; the sign-in message is enough. | New browser test `an expired session returns to sign-in with one clear message`. |
| D13 | 21 Dec | Trivial | QA screenshot tour (phone width) | On a phone, the header squeezed the user's name, role and Sign out button into the title's line. | The name and role are hidden below tablet width; Sign out stays. | Screenshots 19 and 29. |
| D14 | 22 Dec | Trivial | Running the app by hand | In the employee's table, a long manager comment squeezed the Status column, and the badge was cut to "APPROV…". | The badge keeps at least its own width. | New browser test `badges.spec.js`: failed before the fix (31 badges cut at 1280 px), passes after. |
| D15 | 22 Dec | Trivial | Running the whole browser suite several times in a row | Two test-script bugs made a browser test fail now and then: a helper could see an older "Request sent" toast still on screen, and one test picked a random week without retrying when it was already taken. The app itself was fine. | The helper waits for a new toast; the test uses the same retry as the others. | 3 full runs in a row, 19/19 each. |
| D16 | 22 Dec | Minor | CI emails | Maven Central answered "429 Too Many Requests" to GitHub's machines, so CI failed before any test ran, in the backend job (which had no retry) and again in the Docker job (whose three 30-second retries were too short). The code was fine; the same commits passed on a re-run. | Both jobs now download Maven and the libraries first, with 4 tries and growing waits (1 to 4 minutes). | CI green on PR #31 and main. |
| D17 | 22 Dec | Minor | Final review of the whole repository | The settings table lists `COOKIE_SECURE`, but `compose.yaml` never passed it to the backend, so setting it in `.env` did nothing. | Compose passes it on; `.env.example` documents it (default `false`). | With `true`, the session cookie carries `Secure`; all suites pass. |
| D18 | 22 Dec | Minor | Using the app by hand | Sick leave booked ahead could be sent without a note, so nothing told the manager what backs it, although the plan says the employee mentions the certificate there. Existing requests were not affected. | The server refuses future sick leave with no note (or only spaces) with a message on the note field; the form marks the note as required for it and says what to write. Sick leave from today or earlier, and other types, keep the note optional. | `LeaveRulesTest`, `LeaveApiIntegrationTest`, `leave-check.sh`, `employee.spec.js`; all suites pass. |
| D19 | 22 Dec | Trivial | My final run through the app by hand | The manager's queue said "Oldest first, so nobody waits longest.", which reads oddly. | It now says "Oldest requests first." | Screenshot tour retaken; all suites pass. |


## 5. QA

Each row says **how it was executed**, so automated runs are never presented as manual ones:
- **Auto**: an automated test, run on every pull request by CI (name in brackets).
- **Claude**: Claude drove a headless browser or curl against the running stack on my laptop and saved the evidence, which I then looked through.
- **Me**: I did it by hand, in my own browser or database tool.

Screenshots of every screen and state are in [`docs/evidence/screens`](docs/evidence/screens) (taken on a freshly reset database on 22 Dec, with the final code). Files ending in `-stubbed` show a state that is hard to reach on purpose (empty lists, server down), produced by replacing the API reply in the browser; the screen itself is real. The older `docs/evidence/7-*`, `8-*` and `9-*` screenshots were taken as each task was merged and are linked from those pull requests; `7-*` and `8-*` show the colours from before the contrast fix (D11).

Unless a row says otherwise, the **precondition** is the stack running on a fresh database with the seed data (Alice and Bob as employees, Maria as manager, password `Password123!`, a few seeded requests), and the **test data** is the dates, notes and comments in the Steps column. Automated tests make their own requests on dates far ahead (2030 to 2065) so they don't collide with each other.

| # | Scenario | Preconditions | Steps and test data | Expected | Actual | Result | How executed | Evidence |
|---|---|---|---|---|---|---|---|---|
| 1 | Start from scratch | Docker running, ports 8080 and 5432 free, no `.env` yet | `cp .env.example .env`, `docker compose up --build -d --wait` | 3 healthy containers, app on port 8080 | db, backend and frontend reported Healthy; the sign-in page loads on 8080 | Pass | Auto (CI job "Docker stack") + Claude | CI runs |
| 2 | Sign in, wrong password | Signed out | Alice's email, password `wrong-password` | "Wrong email or password.", stays on sign-in | API answers 401; the page shows "Wrong email or password." and stays on sign-in | Pass | Auto (`employee.spec.js`, `auth-check.sh`) | screens/03 |
| 3 | Sign in, empty fields | Signed out | Press Sign in with nothing typed | "Enter your email and password." | That message is shown; no request is sent | Pass | Claude | screens/02 |
| 4 | Server unreachable | Signed out; API reply replaced by a network failure | Sign in as Alice | "Can't reach the server…" | "Can't reach the server. Check your connection and try again." | Pass (stubbed) | Claude | screens/04 |
| 5 | Session expired | Signed in as Alice; session cookie then removed | Cancel a request | Back to sign-in with "Your session has expired" and no other error | Sign-in page with "Your session has expired. Please sign in again." and no "Couldn't cancel" message | Pass after fix D12 | Auto (`employee.spec.js`) | screens/05 |
| 6 | Too many sign-ins | Signed out, one IP address | 70 fast sign-ins with a wrong password | 429 after the burst, clear message | 49 × 401, then 21 × 429 | Pass | Claude (curl) | [rate-limit](docs/evidence/rate-limit-2026-12-20.txt) |
| 7 | Employee requests leave | Signed in as Alice | Annual leave, Monday to Sunday, note "E2E trip …" | 201, Pending, "5 working days", toast | "5 working days" hint; "Request sent" toast; new row Pending, "Waiting for a decision" | Pass | Auto (`employee.spec.js`, `LeaveApiIntegrationTest`) | screens/13, 14 |
| 8 | Missing fields | Signed in as Alice | Send with no dates | Message under each date field | "Choose a start date." and "Choose an end date." under the fields | Pass | Auto (`accessibility.spec.js`) + Claude | screens/11 |
| 9 | Date rules | Signed in as Alice; "today" fixed in the backend tests | Annual leave starting yesterday; end before start; Saturday–Sunday only; sick leave 31 days back | 400 with a message on the right field | 400 each time, with the message on `startDate` or `endDate`; the page shows it under that field | Pass | Auto (`LeaveRulesTest`, `LeaveApiIntegrationTest`, `leave-check.sh`, `employee.spec.js`) | screens/15 (overlap), [7-05](docs/evidence/7-05-past-date-refused.png) |
| 10 | Sick leave backdating | Signed in as Alice | Sick leave starting 30 days ago | Accepted; hint shown | 201 Created; "Sick leave can start up to 30 days ago." shown when Sick is picked | Pass | Auto (`LeaveRulesTest`, `LeaveApiIntegrationTest`) | screens/12 |
| 11 | Overlap with own request | Alice has a pending request | Same dates again | 409 "These dates overlap…" | 409; "These dates overlap one of your pending or approved requests." | Pass | Auto (all three levels) | screens/15 |
| 12 | Cancel a pending request | Alice has a pending request | Cancel, confirm in the dialog | Cancelled; no Cancel button after | Row shows Cancelled; its Cancel button is gone | Pass | Auto (`employee.spec.js`) | screens/16 |
| 13 | Empty list | Signed in as Alice; list reply replaced by an empty list | Open the page | Friendly empty message | "You haven't requested any time off yet…" | Pass (stubbed) | Claude | screens/18 |
| 14 | Manager queue | Pending requests from Alice and Bob | Sign in as Maria | Pending only, oldest first, "Also off" where dates overlap | "To review" lists pending requests, oldest sent first; overlapping requests show who else is off | Pass | Auto (`manager.spec.js`, `WhoElseIsOffTest`) | screens/20 |
| 15 | Approve with comment | Alice has a pending request; Maria signed in | Approve with comment "Enjoy your break" | Approved; who and when saved; employee sees it | Approved; Alice sees the comment, "Maria Test (manager)" and the date and time | Pass | Auto (`manager.spec.js`, `journey.spec.js`) | screens/21, 22, 28 |
| 16 | Reject needs a reason | A pending request; Maria signed in | Reject with no reason, then with "Release week, please pick other dates" | Error first; then Rejected and employee sees the reason | Blank reason refused with a message (API 400); with a reason, Rejected and Alice sees it | Pass | Auto (all three levels) | screens/23, 28 |
| 17 | Filters | Decided requests exist; Maria signed in | Approved, Rejected, All | Matching requests with decision details | Each filter shows only matching requests, with comment, decider and date | Pass | Auto (`accessibility.spec.js` opens each) + Claude | screens/24–26 |
| 18 | First action wins | A pending request open on Maria's screen | Alice cancels, then Maria approves | 409 "Already changed", list refreshes | 409; "Already changed" message; the list reloads | Pass | Auto (`manager.spec.js`, `LeaveApiIntegrationTest`) | screens/27 |
| 19 | Empty queue | Maria signed in; queue reply replaced by an empty list | Open "To review" | "Nothing to review" | "Nothing to review. All requests have a decision." | Pass (stubbed) | Claude | screens/30 |
| 20 | Access rules | Seed users | Alice calls manager endpoints; Bob cancels Alice's request; signed-out calls | 403 / 403 / 401 | 403 / 403 / 401 | Pass | Auto (`LeaveApiIntegrationTest`, `leave-check.sh`) | [regression](docs/evidence/regression-security-2026-12-20.txt) |
| 21 | Security | Seed users | Script and SQL text in notes and comments, extra JSON fields, headers, hidden endpoints, session id after sign-in | Nothing changes or leaks | Text shown as text and never run; extra fields ignored; security headers present; hidden endpoints refused; session id changes at sign-in | Pass | Auto (`SecurityIntegrationTest`, `security-check.sh`, `security.spec.js`) | PR #25 |
| 22 | Performance | 60+ requests in the database | Load the manager list and "My requests" | At most 3 SQL statements | Statement count asserted: at most 3 (manager list), at most 2 (my requests) | Pass | Auto (`QueryCountTest`) | PR #25, #27 |
| 23 | Keyboard only | Signed out | Whole journey without a mouse | Every action reachable, focus visible | Every step done with Tab, Enter and Space; focus ring visible | Pass | Auto (`employee.spec.js`, `manager.spec.js`, `refresh.spec.js` use only the keyboard for their key steps) + Claude; not repeated by hand | screens/17 |
| 24 | Accessibility scan | Each screen and dialog open | axe scan, WCAG 2.1 AA | No violations | 0 violations | Pass after fix D11 | Auto (`accessibility.spec.js`) | PR #26 |
| 25 | Phone width | Signed in as Alice, then Maria | Viewport 390 px wide | Usable; tables scroll sideways | Form stacks in one column; tables scroll sideways; Sign out stays visible | Pass after fix D13 | Claude | screens/19, 29 |
| 26 | Data survives restart | Stack running with data | `docker compose down` then `up`; restart backend | Same data; healthy | Same 7 requests and 3 users after down/up; health UP after the backend restart | Pass | Claude | [restart check](docs/evidence/restart-check-2026-12-21.txt) |
| 27 | Using the app by hand | My local stack with seed data | Sign in with the test accounts, send and decide requests, check what is stored | Works; data stored as expected | Worked; found the cut status badge (D14) and the shared seed password hash (section 7) | Pass | Me (browser and DBeaver, 22 Dec); the whole journey is also automated (`journey.spec.js`) | D14, section 7 |
| 28 | Fresh clone | A new empty folder | Clone from GitHub, follow only this README | App runs, tests pass | Stack healthy; all API, backend and browser tests passed | Pass | Claude, in a new folder on my laptop | [fresh-clone check](docs/evidence/fresh-clone-check-2026-12-22.txt) |
| 29 | Refresh | Alice and Maria signed in, in two windows | Alice sends a request; Maria presses Refresh and approves; Alice presses Refresh (keyboard) | Each sees the other's change without reloading the tab | Maria's queue shows the new request after Refresh; Alice's row shows Approved after Refresh | Pass | Auto (`refresh.spec.js`) | screens/10, 20 |
| 30 | Long comments | A request approved with a long comment | Employee table at 1280 and 1024 px | Every status badge shows its whole word | No badge text cut off at either width (before the fix, 31 were cut) | Pass after fix D14 | Auto (`badges.spec.js`) | screens/28 |
| 31 | Sick leave booked ahead | Signed in as Alice | Sick leave in the future with no note, then a note of only spaces; sick leave from today with no note; annual leave with no note | Future sick leave refused with "needs a note" on the note field; the others accepted | Future sick leave: 400 with the message on `note`, also shown under the field; the other three accepted | Pass after fix D18 | Auto (`LeaveRulesTest`, `LeaveApiIntegrationTest`, `leave-check.sh`, `employee.spec.js`) + Me (found it by hand) | [sick-note](docs/evidence/sick-note-required-2026-12-22.png) |
| 32 | List order | Alice has past and upcoming leave | Open "My requests" | Upcoming leave first, soonest at the top; then a "Past leave" heading and past leave, most recent first | That order; the heading sits right after the requests that haven't ended | Pass | Auto (`MyRequestsOrderTest`, `employee.spec.js`) | [past-leave](docs/evidence/past-leave-heading-2026-12-22.png) |
| 33 | Whole flow across both roles, by hand | My local stack, rebuilt from the final code; signed in as Alice, then Maria, then Alice again (signing out in between) | As Alice: annual leave 1–2, 8–9 and 15–16 Feb 2027, cancel 15–16 Feb; sick leave 22 Feb 2027 with no note, then with "Planned surgery". As Maria: approve 1–2 Feb; reject 8–9 Feb with no reason, then with "Team release that week, please pick other dates". As Alice: check the list | Requests Pending with 2 days; cancel works; future sick leave needs a note; reject needs a reason; Alice sees both decisions | Three requests Pending, 2 days each; 15–16 Feb Cancelled with "Request cancelled"; sick leave with no note refused with "Sick leave booked ahead needs a note, for example the medical certificate or doctor's note.", accepted with the note; reject with no reason refused with "Please say why the request is rejected.", then Rejected; Alice sees 1–2 Feb Approved (Maria, 11:51) and 8–9 Feb Rejected with the reason (Maria, 11:52) | Pass | Me (my browser, 22 Dec, about 11:47 to 11:53) | [sick note](docs/evidence/manual-1-sick-note-refused-2026-12-22.png), [reject](docs/evidence/manual-2-reject-needs-reason-2026-12-22.png), [decisions](docs/evidence/manual-3-employee-sees-decisions-2026-12-22.png) |

**Totals on 22 Dec (final code):** backend 52 tests, API checks 59 in 3 scripts, browser tests 21 (including the accessibility scan), all passing; plus the 26 screenshots.

## 6. Framework choices
| Part | Choice | Why |
|---|---|---|
| Backend | Java 25, Spring Boot 4.2 (Web MVC, Security, Data JPA, Validation, Actuator) | I know Java and Spring best, so the time went into rules and tests. Spring Security gives sessions, CSRF and method-level role checks without custom code. |
| Database | PostgreSQL 18 with Flyway migrations | Real constraints (CHECKs, foreign keys) back up the rules in the code; migrations make the schema repeatable; Hibernate only validates it (`ddl-auto=validate`). |
| Frontend | React 19 with Vite, JavaScript, Mantine UI | React was new to me, so a component library with accessible inputs, dialogs and focus handling kept the three screens small and consistent. No router: the role decides the page. |
| Serving | nginx serves the built app and forwards `/api` to the backend | One address for the browser, so no CORS; it's also where the security headers and the sign-in rate limit live. |
| Auth | Form login, HttpOnly session cookie, CSRF tokens (Spring's SPA setup) | No tokens kept in JavaScript, nothing to store in the browser, and logout really ends the session. |
| Tests | JUnit 5 + Testcontainers, MockMvc; curl scripts; Playwright; axe-core | Each level catches a different class of bug (see section 8). Testcontainers runs the backend tests on the same PostgreSQL as production. |
| CI | GitHub Actions | Every pull request is built and tested on a clean Linux machine; nothing is merged red. |
| Not used | Lombok, TypeScript, a state library | Java records cover the DTOs; entities have getters only so state changes go through methods with rules. TypeScript and a state library would add setup without much gain for three screens. |

## 7. Setup guide

### Run the app
**Needs:** Git and Docker with Compose v2 (`docker compose`, not the old `docker-compose`): Docker Desktop on Windows or macOS, or Docker Engine on Linux. It was checked on Windows 11 (Docker 29) and on Linux in CI. It wasn't tested on a Mac, but every image it uses is also published for Apple silicon. Ports 8080 (app) and 5432 (database, on localhost only) must be free; if not, change `APP_PORT` or `DB_PORT` in `.env`. If `.env` is missing, Compose stops with "Copy .env.example to .env first".

```bash
git clone https://github.com/geeree04/LeaveManagementApp.git
cd LeaveManagementApp
cp .env.example .env              # Windows PowerShell: Copy-Item .env.example .env
docker compose up --build -d --wait
```
The first build takes a few minutes (it downloads Java, Node and the libraries). Then open **http://localhost:8080**.

| Test account (fake) | Role | Password |
|---|---|---|
| `alice.employee@example.test` | Employee | `Password123!` |
| `bob.employee@example.test` | Employee | `Password123!` |
| `maria.manager@example.test` | Manager | `Password123!` |

The seed also adds four sample requests (dates relative to the day you first start it), so both pages have something to show.

The three test accounts have the same `password_hash` in the database. That's deliberate: they share one password, so the seed stores one pre-made BCrypt hash. BCrypt adds a random salt to every hash, so real users with the same password would still get different hashes.

| To… | Run |
|---|---|
| Stop, keeping the data | `docker compose down` |
| Start again | `docker compose up -d --wait` |
| Reset everything (**deletes all data**, then re-seeds on the next start) | `docker compose down -v` |
| See the logs | `docker compose logs -f backend` |
| Open the database (DBeaver, psql) | `localhost:5432`, database, user and password from `.env` |

### Run the tests
| What | How | Needs | Runs automatically? |
|---|---|---|---|
| Backend unit and integration tests (52) | `cd backend` then `./mvnw test` (Windows: `mvnw.cmd test`) | JDK 25, Docker running (Testcontainers starts its own PostgreSQL) | Yes, CI on every pull request |
| API checks against the running app (3 scripts) | `bash qa/run-all.sh` with the app running | bash and curl; **on Windows use Git Bash** (in PowerShell, `bash` starts WSL instead, see D3) | Yes, CI |
| Browser tests (21) | `cd frontend`, `npm ci`, `npx playwright install chromium` once, then `npm run e2e` with the app running | Node 24 | Yes, CI |
| Same, with a browser you already have | `PW_CHANNEL=msedge npm run e2e` (or `chrome`) | Edge or Chrome | – |
| Screenshot tour of every screen | `docker compose down -v`, `docker compose up -d --wait`, then `SCREENS_DIR=../docs/evidence/screens npx playwright test e2e/screens.spec.js` | as above | No, run by hand |
| Lint the frontend | `cd frontend` then `npm run lint` | Node 24 | Yes, CI |

The API checks and browser tests add requests on dates years ahead, so they can be re-run; use `docker compose down -v` for a clean database.

**Opening the code in IntelliJ IDEA:** open the repository folder, then right-click `backend/pom.xml` → **Add as Maven Project** so the backend is recognised (JDK 25).

### Settings (`.env`)
| Setting | Default | Meaning |
|---|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | `leave`, `leave`, `change-me-local-only` | Database name and login (local only) |
| `APP_PORT` | `8080` | Where the app is served |
| `DB_PORT` | `5432` | Database port on localhost, for tools like DBeaver |
| `APP_BUSINESS_ZONE` | `Indian/Mauritius` | Time zone that decides what "today" is for the date rules |
| `COOKIE_SECURE` | `false` | Set to `true` when served over HTTPS |

## 8. What works and how it was verified
| Part | Status | Verified by |
|---|---|---|
| Sign in / out, session expiry message | **Working, verified** | `AuthIntegrationTest`, `auth-check.sh`, browser tests, screenshots |
| Employee: request, see status and decision, cancel while pending | **Working, verified** | `LeaveApiIntegrationTest`, `leave-check.sh`, `employee.spec.js`, `journey.spec.js`; by hand across both roles (QA row 33) |
| All date and overlap rules (README 1.5, with the 22 Dec change in section 2) | **Working, verified** | `LeaveRulesTest` (fixed "today"), integration tests, curl checks |
| Manager: queue, filters, approve, reject with reason, "who else is off" | **Working, verified** | `manager.spec.js`, `WhoElseIsOffTest`, `journey.spec.js`; approve and reject by hand (QA row 33) |
| Refresh button on both lists | **Working, verified** | `refresh.spec.js` |
| First action wins (409) | **Working, verified** | Integration test and a two-browser test |
| Access rules (401 / 403) | **Working, verified** | Integration tests, `leave-check.sh`; a mutation check showed the tests catch a missing ownership check |
| Security (injection, headers, rate limit, session) | **Working, verified** | `SecurityIntegrationTest`, `security-check.sh`, `security.spec.js` |
| Performance of lists (no N+1) | **Working, verified** | `QueryCountTest` |
| Accessibility | **Working, verified by automation**; a full manual screen-reader test was **not done** | axe scan on every screen and dialog, keyboard-only tests |
| Docker setup, data kept on restart | **Working, verified** | CI starts the stack from `.env.example`; restart check |
| Fresh clone following only this README | **Working, verified** on 22 Dec with the final code (see below) | QA row 28 |
| Phone-sized screens | **Works, not designed for it**: tables scroll sideways | Screenshots 19 and 29 |
| Server-down and empty states | **Verified with a replaced API reply** (screenshots `-stubbed`) | Screenshot tour |
| Behaviour under heavy load, many users | **Untested** | – |
| Several managers, balances, holidays | **Not built** (out of scope, see section 9) | – |

**Fresh-clone check (22 Dec, final code):** the repository (main, commit f3e8775) was cloned from GitHub into a new, empty folder outside my working copy. Following only this README, `cp .env.example .env` and `docker compose up --build -d --wait` started all three services, built with no cached layers on an empty database. The only change was moving the ports to 8081 and 5433 in `.env`, because my own copy of the app was running on 8080 and 5432. In that copy, all 59 API checks, the 52 backend tests, lint and the 21 browser tests passed. See [docs/evidence/fresh-clone-check-2026-12-22.txt](docs/evidence/fresh-clone-check-2026-12-22.txt).

## 9. Limitations and next steps
**Known limitations** (and what the app does instead)
- **One manager, no teams.** Maria sees every request. Managers can't request leave in the app, because nobody could approve it (she can't approve her own). With teams and reporting lines (#13), a manager's own leave would go to their manager.
- **No leave balance or yearly allowance.** Any number of days can be requested; the manager's approval is the only limit. Balances are the next big feature (#12).
- **Whole days only.** No half days (morning or afternoon) or hours. They would change the day count, the overlap rule (a morning and an afternoon on the same day can both be valid), the database and both screens, so they were left out on purpose (#16).
- **Public holidays are not excluded.** The day count is Monday to Friday; a request over a public holiday counts that day (#15).
- **Approved leave can't be cancelled.** An employee can cancel only while a request is pending; decisions are final, and there is no history beyond who decided and when (#17). Changing approved leave means asking the manager outside the app.
- **No editing.** To change a pending request, the employee cancels it and sends a new one.
- **No cap on length or how far ahead.** A request may run for weeks, or start years ahead (the automated tests use dates decades ahead); the manager decides whether that's reasonable. Only the start date is limited, in the past.
- **Team cover is shown, not enforced.** The manager sees who else is off on the same dates (task 9), but nothing stops several people being off together; that's the manager's call.
- **No email.** Employees see decisions on their page only (#14).
- **Lists are not paginated.** Fine for one small team; hundreds of requests would need paging.
- **Sign-in:** no account lockout. The rate limit is per address, kept in nginx memory, and resets when nginx restarts. No password reset or user admin: users come from the seed.
- **Runs locally only:** no deployment, so HTTPS and HSTS are left to the hosting setup (`COOKIE_SECURE=true` is ready for it).
- The CSP allows inline styles because the UI library sets style attributes; scripts are limited to the app's own.
- Date fields follow the browser's own date format (for example mm/dd/yyyy in a US-English browser).
- On phones the tables scroll sideways; the app was built for desktop, as the brief allows.
- Two requests saved at the same instant could both pass the overlap check (it isn't locked at the database level). Very unlikely for one person; a database exclusion constraint would close it.
- No frontend unit tests: the screens are covered by browser tests instead.
**Next steps, in order:** email on decisions (#14), leave balances (#12), public holidays in the day count (#15), half days (#16), audit history with cancelling approved leave (#17), then teams and several managers (#13). All are on the [board](https://github.com/users/geeree04/projects/1) as ideas.

## 10. Effort and AI use

| Date | Time (approx.) | What I did |
|---|---|---|
| 15 Dec | 2 h | Read the brief, wrote the plan (section 1) and revised it (sick-leave backdating, the 409 rule, the business time zone, weekend-only requests, CSRF) |
| 16 Dec | 2 h | Set up my laptop: JDK 25, Git, WSL, Node, Docker Desktop, Postman, the repository |
| 20 Dec, afternoon to 21 Dec 02:30 | 8 h | Set up the task board; tasks 1–4 step by step, reviewing and approving every commit; then tasks 5–11 built with Claude on separate branches while I asked questions and made the decisions in section 3 |
| 22 Dec, 01:30–03:00 | 1.5 h | Ran the app myself (browser and DBeaver); asked for the Refresh button, the badge fix (D14) and the seed-hash note; had the full regression run before merging |
| 22 Dec, morning | 1.5 h | Final read-through, a run through the whole flow by hand as Alice and Maria (QA row 33), and submission |
| **Total** | **about 15 h** | including learning React and Playwright along the way |

**AI use.** I used **Claude** (Claude Code, by Anthropic) as a coding agent, on my own laptop, from the plan review to the final checks. Claude wrote most of the code, tests, scripts and this README's first drafts. I set the plan, the rules and the priorities, made the product decisions, and reviewed and verified the results.

**How I checked its output.** I didn't accept "it works" as an answer; every change had to come with evidence:
- from task 5 on, one branch and pull request per task, merged only when the backend tests, the API checks and the browser tests all passed locally **and** CI was green on a clean machine;
- tests at three levels (section 8), plus mutation checks: breaking a rule on purpose (the ownership check, the "who else is off" filter) to prove the tests catch it;
- screenshots of every screen and state, which I looked through, and an automatic accessibility scan;
- a defects table (section 4) where every bug found, including the ones Claude caused, is logged with a severity, a fix and a retest.

**What I did or decided myself:**
- I installed and configured the toolchain myself, and when a scaffold was generated for me, I had it reverted so I could build the setup step by step and understand each part.
- I reviewed and approved every commit of tasks 1–4, and set the working rules: from task 5 on, one branch and pull request per task, merge only when everything passes, a severity on every defect.
- I challenged the sick-leave rule with a planned operation backed by a medical certificate, which changed the decision: future sick leave stays allowed and the manager judges the certificate (section 3). Trying it by hand, I then found it could be sent without any note, so the note is now required for it (D18).
- Looking at the database, I noticed the three seed accounts share one password hash, and chose to explain it (section 7) rather than change a migration on submission day.
- I asked for the Refresh button after reasoning that an employee wouldn't see a manager's decision without reloading, and had the cut-off badge (D14) fixed and a full regression run before anything was merged.
- I questioned JPQL against Querydsl (performance, debugging, DTO projections) and the testing approach (no Mockito, since nothing external needs faking), and kept both with the reasons in section 3. I also chose not to use Lombok.
- I kept half days, leave balances and cancelling approved leave out of scope, as listed limitations, so the core stayed reliable.
