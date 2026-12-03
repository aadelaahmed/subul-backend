---
name: spring-api-qa
description: Run and extend the subul-backend (Spring Boot) test suite for a QA cycle. Use when fixing or verifying backend tasks from docs/qa-contract-audit.md, adding API/integration tests, or checking auth roles, problem+json errors, null fallbacks, or video/bab/submission edge cases.
---

# Spring API QA (subul-backend)

Source of truth: `docs/qa-contract-audit.md` (IDs like P1-1, P2-8). The Flutter app is the sibling repo `../subul-app`; its models must agree with every JSON shape you touch.

## Rules

- Do not change application logic unless the task asks for it, or a test command cannot run without it. Tests, test helpers and scripts are fine.
- Never weaken an assertion or delete a test to get green. If an existing test is wrong, say why in the report.
- Every fix gets a test that fails without it.
- Report with the template at the end, every time.

## 1. Run the tests

Integration tests use an **embedded PostgreSQL** on this laptop (`SUBUL_TEST_DB=embedded`), so no Docker is needed. Use Docker (`SUBUL_TEST_DB` unset) only where Docker runs, e.g. CI.

**Full suite (preferred, Windows):** from `subul-backend`:

```bash
cmd //c run-tests.bat
```

It finds a JDK 17+ in `~/.jdks` and IntelliJ's Maven, runs `mvn clean verify`, and writes:

- `run-tests.log`: look for `mvn verify finished ... with exit code 0`.
- `test-summary.log`: one block per test class (surefire = unit, failsafe = `*IT`).
- `mvn-verify.log`: full output. The `Tests run:` totals are near the `Results:` lines: first unit, then IT.
- `ERROR: ... violates foreign key constraint` / `duplicate key` lines are **expected**: tests check that these become 409s. Only `[ERROR]` lines from Maven and `FAIL` markers matter.

**One class or method (faster loop):**

```bash
export JAVA_HOME="$(ls -d "$HOME"/.jdks/*/ | head -1)"
MVN="/c/Program Files/JetBrains/IntelliJ IDEA 2025.3.3/plugins/maven/lib/maven3/bin/mvn"
# unit test
SUBUL_TEST_DB=embedded "$MVN" -B -ntp -q test -Dtest='AuthControllerTest' -Dsurefire.failIfNoSpecifiedTests=false
# integration test (method filter optional)
SUBUL_TEST_DB=embedded "$MVN" -B -ntp verify -Dtest=none -Dsurefire.failIfNoSpecifiedTests=false -Dit.test='SubmissionIT#businessRule*'
```

Always finish a cycle with the full suite.

## 2. Where tests go

| Kind | Location | Use for |
|---|---|---|
| Unit (no Spring) | `src/test/java/app/subul/<pkg>/*Test.java` | parsers, services with mocks, `DisplayNames`, rules. `TestFixtures.assertApiError(call, status)` checks thrown `ApiException`s. |
| Integration | `src/test/java/app/subul/*IT.java`, extends `IntegrationTest` | real HTTP + DB. Helpers: `newAdmin()`, `newUser()`, `newBab(admin, published)`, `newClip(...)`, `newSource(admin)`, `submit(user, url, babId)`, `get/post/put/delete(path, body, token)` returning `Res` (`status()`, `map()`, `list()`, `get(key)`), `jdbc` for direct DB setup. |
| Security matrix | `SecurityIT` | every role boundary (see 3a). |

## 3. What to check

### a. Auth and roles (USER vs ADMIN)

Rules in `config/SecurityConfig.java`: `/api/v1/admin/**` needs `ROLE_ADMIN`; `/me`, `/me/submissions`, `POST /submissions` need a token; public GETs ignore bad tokens.

For **every endpoint added or touched**, assert:

- no token → 401 (public GETs: 200)
- USER token → 403 on admin paths
- ADMIN token → 2xx
- malformed or expired token on a public GET → still 200
- deleted user's token → 401 on `/me`; note whether admin paths still accept it (audit P1-1)

List endpoints with `grep -rn "@\(Get\|Post\|Put\|Delete\)Mapping" src/main/java` and make sure each appears in `SecurityIT`.

### b. Errors: RFC 9457 problem+json

- Content type is `application/problem+json`, with `status` and `detail`.
- A 400 about one field **must** carry `errors: {<requestField>: <message>}`. The key must match the JSON field name the app sends: `url`, `babId`, `babIds`, `reason`, `startSec`, `endSec`, `title`, `summary`, `sourceId`, `existingClipId`, `clipIds`, `cursor`, `status`.
  - In code: `ApiException.badRequest(field, message)` for one field.
  - The one-argument `badRequest(message)` is only for whole-request problems.
- Bean-validation 400s also have `errors`, with `detail` = `"<field>: <message>"`.
- When adding a field key, add Arabic text for it in `../subul-app/lib/common/messages.dart` `fieldMessage`.
- Assert with the pattern from `SubmissionIT.assertFieldError(res, "url")`.
- 401 / 403 / 404 / 409 / 429 / 503 keep `detail` and have no `errors`.

### c. Null and missing fields

- Every nullable DB column that reaches JSON must be nullable in the Flutter model, or get a server-side fallback.
- Known fallbacks: `displayName` and `userName` use `auth/DisplayNames.of(name, email)`, which never returns null or blank.
- Nullable today:
  - users: `display_name`, `email`
  - videos: `title`, `channel_title`, `duration_sec`, `thumbnail_url`, `source_id`
  - clips: `summary`, `end_sec`
  - sources: `url`, `image_url`, `description`
  - submissions: `start_sec`, `end_sec`, `review_note`, `clip_id`
- Test with rows forced to null via `jdbc.sql("UPDATE ... SET col = NULL ...")`, then read through the API.

### d. Edge cases by area

- **Video links** (`video/VideoLinkParser*`, audit section 4):
  - every YouTube form maps to one `youtube:<id>`
  - `t` / `start` / `#t=` start times
  - non-http schemes and plain words → 400 `errors.url`
  - `other` links: normalisation and duplicates
  - missing metadata or thumbnail without an API key
- **Bab:**
  - hidden bab is invisible to the public and refused for suggestions (400 `babId`)
  - slug pattern and max lengths
  - duplicate slug → 409
  - delete while referenced → 409
  - reorder must list every clip once (`clipIds`)
- **Submission:**
  - reason ≥ 10 characters after trimming
  - start ≥ 0, end > start
  - daily limit → 429, counted per user
  - expiry 7 days
  - grouping by `videoKey` across link forms
  - accept as new clip (needs `title`) vs attach to an existing clip (same video only, `existingClipId`)
  - reject with note
  - account deletion removes pending suggestions and keeps accepted clips
- **Clip:**
  - at least one bab
  - unknown bab id
  - past the video's end: `startSec` or `endSec`, whichever is past it
  - exactly one of `url` / `videoId`
  - `openUrl` built on the server

## Report template

```
## Spring API QA: <task / audit IDs>
Result: PASS | FAIL
Tests: unit <n> run, <f> failed · IT <n> run, <f> failed (from mvn-verify.log "Tests run:" totals)
Failures:
- <Class#method>: <assertion/exception, 1 line>. Root cause: <file:line + why>. Fix: <done / proposed>
Checks covered: roles [..] · problem+json [..] · nulls [..] · edge cases [..]
Files modified:
- <path>: <what and why> (app logic? yes/no)
Open issues / not covered:
- ...
```
