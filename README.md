# Subul backend

REST API for **Subul (سُبُل)**: Islamic lessons and podcast clips organized into *abwab*, topics a person opens when they need them.

Java 17+ (Docker image and CI use 21) · Spring Boot 4.1 · PostgreSQL · Flyway · plain SQL via `JdbcClient` · JWT auth (Google / Apple sign-in).

## Run it locally

```bash
docker compose up -d                       # PostgreSQL 17 on localhost:5432 (db/user/pass: subul)
SPRING_PROFILES_ACTIVE=dev mvn spring-boot:run
```

Then open <http://localhost:8080/swagger-ui.html>.

The `dev` profile sets a throwaway JWT secret and enables `POST /api/v1/auth/dev`. Use that endpoint to get a token without a Google or Apple account:

```bash
curl -s localhost:8080/api/v1/auth/dev -H 'Content-Type: application/json' \
     -d '{"name":"Mahmoud","admin":true}'
```

Paste `accessToken` into Swagger's **Authorize** button, or run the ready-made walkthrough in `http/subul-api.http` (IntelliJ HTTP Client).

## Run locally without installing PostgreSQL

```bash
SPRING_PROFILES_ACTIVE=dev mvn spring-boot:test-run
```

Starts the real app on :8080 with a throw-away PostgreSQL (Docker if it is running, embedded otherwise), dev sign-in on.
Data lasts only while it runs; for a database that keeps data, use `compose.yaml`.

## Scenario kit (Windows scripts)

Named, repeatable flows that drive the running backend exactly as the app does (code in
`../subul-app/lib/dev/scenarios`). Each script starts the backend as above, on 127.0.0.1 only, unless one
is already running on 8080.

| Script | What it does |
|---|---|
| `run-scenarios.bat` | All checks, then stops the backend. Results: `scenarios.log`, `scenario-report.md` |
| `run-scenarios.bat admin review` | Only the named scenarios. Add `-KeepRunning` to leave the backend up |
| `start-demo.bat` | Backend + demo data (`seed`) + the app in Edge, to click through by hand. `-Lan` lets a phone on the same Wi-Fi in |
| `stop-backend.bat` | Stops whatever backend is on 8080 |
| `check-all.bat` | Backend tests, Flutter analyze + tests, then every scenario |

| Scenario | Proves |
|---|---|
| `browse` | Home, a bab page by page, a clip opening at its time, 404s, all without an account |
| `admin` | Dashboard cycle: hidden bab, add items (time from the link or typed), reorder, publish, edit, hide, delete, and what users see after each |
| `suggest` | Suggest without a reason (it is optional), form checks (link, hidden bab, times), start time from the link, "my suggestions", users see only their own |
| `review` | Two link forms of one video grouped, accept as new, attach to the same or an existing clip, reject with a note, what each user sees |
| `links` | A clip from each accepted site (YouTube, YouTube Music, SoundCloud, Facebook, Instagram, TikTok, Spotify) and the link users get with `opensAtStart`; Vimeo and unknown sites refused for admins and users; two share links of one reel grouped; a source's clips, and its clip kept when the source is deleted |
| `length` | Short, medium or long computed from the times (and short for a Shorts / Reel / TikTok link), unknown without an end time until the admin sets one or picks, the admin's pick kept when the times change, the bab filter by kind |
| `security` | 401 without or with a broken token, 403 for users on admin calls, stale tokens ignored on public reads, CORS origins |
| `seed` | Demo abwab and clips marked [تجريبي], one hidden bab, waiting suggestions. Not part of `all` |

The same scenarios run in the app (Account › فحص الخادم, debug builds), and directly:
`dart run tool/scenarios.dart --list` in `../subul-app`.

## Tests

```bash
mvn test      # 27 unit test classes (no Docker), mirroring the layers: domain rules, use cases with mocked ports,
              # adapters (tokens, YouTube, rate limit), and ArchitectureTest (the onion rules, ArchUnit)
mvn verify    # + 7 integration test classes (*IT.java) over HTTP against PostgreSQL in Testcontainers (Docker required)
SUBUL_TEST_DB=embedded mvn verify   # force the embedded PostgreSQL (picked automatically when Docker is not running)
```

On Windows without Docker, double-click `run-tests.bat`: it finds a JDK 17/21 (IntelliJ's `%USERPROFILE%\.jdks` first, downloads one only if none), uses IntelliJ's bundled Maven, runs `mvn verify` on the embedded database and writes `run-tests.log`, `mvn-verify.log` and `test-summary.log`.

CI runs `mvn verify`, then builds the Docker image, on every push to `main` and every pull request. The workflow
lives in `ci/ci.yml`; `setup-ci.bat` copies it to `.github/workflows/` before the first push. Deploying: `render.yaml`
and doc 09 (Render + Neon); set Render's auto-deploy to wait for CI.

## Configuration

| Env var | What | Needed |
| --- | --- | --- |
| `SUBUL_DB_URL`, `SUBUL_DB_USER`, `SUBUL_DB_PASSWORD` | PostgreSQL connection | Prod |
| `SUBUL_JWT_SECRET` | HS256 secret for our tokens, 32+ bytes | Prod (startup fails without it) |
| `SUBUL_GOOGLE_CLIENT_IDS` | Comma-separated OAuth client ids of our apps | To enable Google sign-in |
| `SUBUL_APPLE_AUDIENCES` | iOS bundle id (and Services ID for web) | To enable Apple sign-in |
| `SUBUL_ADMIN_EMAILS` | Verified emails that become admin on sign-in | To bootstrap admins |
| `YOUTUBE_API_KEY` | YouTube Data API v3 key: title, length and picture of YouTube links | Optional; without it (or when the API fails) YouTube's free oEmbed preview gives the title and picture, no length (doc 41) |
| `SUBUL_VIDEO_HOSTS` | Sites accepted for a clip's **video link** (`url`, to watch). `youtube.com` covers youtu.be, `facebook.com` covers fb.watch, subdomains included | Optional; default `youtube.com,facebook.com,instagram.com,tiktok.com`; `*` accepts any http(s) link |
| `SUBUL_AUDIO_HOSTS` | Sites accepted for a clip's **audio link** (`audioUrl`, to listen to). `spotify.com` covers spotify.link. A site matching both lists goes by the most specific entry: `music.youtube.com` is audio although `youtube.com` is video. The app reads both lists from `GET /api/v1/link-sites`, so adding a site needs no app release (the app names a new site in words only after a release; until then it shows no name) | Optional; default `soundcloud.com,spotify.com,music.youtube.com`; `*` accepts any http(s) link |
| `SUBUL_OEMBED_ENABLED` | Looks up the title and picture of SoundCloud and Spotify links (and of YouTube links when the YouTube API gave nothing, doc 41) through their free oEmbed preview when a link is first added, so an audio-only clip shows its artwork. A clip's picture is the YouTube one when it has a YouTube link, else its audio link's artwork | Optional; default `true`; `false` never calls those sites (the tests run with it off) |
| `SUBUL_KEEP_AWAKE`, `SUBUL_KEEP_AWAKE_URL`, `SUBUL_KEEP_AWAKE_MINUTES` | N29: on Render's free plan the server calls its own `/actuator/health/liveness` every 10 minutes so it is never stopped for 15 idle minutes (no cold start for users). The address defaults to Render's own `RENDER_EXTERNAL_URL`; the path never touches the database, and Hikari keeps no idle connection (`minimum-idle: 0`), so Neon can still suspend | Optional; nothing to set on Render. Off where there is no address (the laptop, tests); `SUBUL_KEEP_AWAKE=false` turns it off; minutes 1-14 |
| `SUBUL_FCM_CREDENTIALS_FILE`, `SUBUL_FCM_CREDENTIALS` | The Firebase project's service account key (N18, doc 43): a file path (the laptop, e.g. `%USERPROFILE%\.subul-secrets\firebase-admin.json`) or the JSON itself (Render: a secret value). **A secret: never in the repo.** | Optional; without it a broadcast is only shown in the app (`pushed: false`) |
| `SUBUL_FCM_TOPIC` | The topic every phone listens to | Optional; `all` (the `dev` profile: `all-dev`, which debug builds of the app listen to) |
| `SUBUL_BROADCASTS_PER_DAY`, `SUBUL_BROADCAST_SHOW_FOR` | At most this many broadcasts in 24 hours; how long the newest shows on the app's home screen | Optional; 5 (dev 100) and `7d` |
| `SUBUL_LINK_PICTURES_ENABLED` | Fetches the picture of TikTok, Instagram and Facebook links with yt-dlp, once, right after a clip with such a link is saved (their previews give none since 2025-2026), and keeps a small JPEG (`video_pictures`, V8; doc 38). It also reads their title, author and length when the admin adds such a link or opens a suggestion with one (at most 20 s; doc 41). A link that gives none is tried again after 12 hours, 3 times at most; Instagram and Facebook often refuse servers. It reads those sites' pages, which their terms do not allow (Adel's decision, 8 Dec 2026) | Optional; default `true`; `false` never runs yt-dlp (the tests run with it off) |
| `SUBUL_YT_DLP` | The yt-dlp program, a name on the PATH or a full path. The Docker image downloads the latest yt-dlp each time it is built: redeploy when those sites change and pictures stop coming | Optional; default `yt-dlp`. Without it (a laptop), link pictures are simply skipped |
| `SUBUL_AUTH_RATE_LIMIT_BURST`, `_PER_MINUTE`, `_ENABLED` | Sign-in (`POST /api/v1/auth/*`) per client address: attempts allowed at once, refill per minute, on/off | Optional; default 20, 20, on (off in the `dev` profile) |
| `SUBUL_API_DOCS_ENABLED` | `true` serves Swagger UI and `/v3/api-docs` | Optional; off by default (on in the `dev` profile) |
| `SUBUL_DAILY_REMINDER_TITLE`, `_BODY`, `_TIME`, `_DAYS`, `_BAB`, `_ENABLED` | The daily reminder the app schedules on the phone: wording, `HH:mm`, days as ISO numbers (6 = Saturday, 7 = Sunday, 1 = Monday ... 5 = Friday; the app lists them Saturday to Friday), the bab its tap opens (empty: a different bab each day, picked by the app among the abwab with clips of the day's length; `{bab}` in the texts becomes that bab's name, N21) | Optional; defaults in `application.yml` (every day 20:00, a different bab each day) |
| `SUBUL_DAILY_BY_LENGTH`, `SUBUL_DAILY_MEDIUM_DAYS`, `SUBUL_DAILY_LONG_DAYS` | Which clip the daily reminder opens: medium on the medium days, long on the long days, short on the rest. A day can't be in both lists; empty lists mean short every day; `false` means any clip, as before | Optional; default on, medium Tuesday (`2`), long Friday (`5`) |
| `SUBUL_DAILY_SHORT_BODY`, `_MEDIUM_BODY`, `_LONG_BODY` | The notification text on a short, medium or long day | Optional; empty uses `SUBUL_DAILY_REMINDER_BODY` |
| `SUBUL_SUGGEST_REMINDER_TITLE`, `_BODY`, `_TIME`, `_DAYS`, `_ENABLED` | The "suggest a clip" reminder | Optional; default Tuesday and Friday 21:00 |
| `SUBUL_SHORT_UNDER_MINUTES`, `SUBUL_LONG_OVER_MINUTES` | Where short, medium and long split, in whole minutes. The server computes every clip's length from its times with them (see "API at a glance"), and the app shows them under each choice | Optional; default 8 and 45 (under 8 قصير, 8 to 45 included متوسط, over 45 طويل) |

`.env.example` lists them all. Spring doesn't read `.env` by itself: export the variables, or set them in your IDE run configuration or container platform.

Other settings live in `src/main/resources/application.yml` (`app.submissions.review-window`, `app.submissions.max-per-day`, `app.auth.token-ttl`).

## API at a glance

| Who | Endpoints |
| --- | --- |
| Anyone | `GET /api/v1/announcement` (the newest broadcast of the last week; 204 when none), `GET /api/v1/babs`, `/babs/{slug}`, `/babs/{slug}/clips`, `/clips/{id}`, `/clips/{id}/picture` (a clip's own picture, JPEG), `/videos/{id}/picture` (a link's picture kept here), `/sources`, `/sources/{id}/clips`, `/reminders`, `/clip-lengths` |
| Sign-in | `POST /api/v1/auth/google`, `/auth/apple` (and `/auth/dev` in dev) |
| Web pages | `GET /privacy`, `/delete-account`; the web version of the app at `/app/` (N25: the Flutter web build in `src/main/resources/static/app`, copied in by subul-app's `build-web.bat`; `/app` and `/admin` redirect there; 404 until a build is copied in) |
| Signed-in user | `GET /api/v1/me`, `POST /api/v1/submissions`, `GET /api/v1/me/submissions`, `PUT /api/v1/me/submissions/{id}` (edit one's own suggestion while it waits), `PUT /api/v1/me/push-device` and `POST /api/v1/me/push-device/delete` (this phone's Firebase token, for personal notifications, N19) |
| Admin | `/api/v1/admin/babs`, `/admin/sources`, `/admin/clips`, `/admin/videos/resolve`, `/admin/search?q=` (abwab and clips, hidden ones too), `/admin/search/similar?title=` (clips that may be the same episode as a link with that title, doc 41), `/admin/submissions` (+ `/count`, `/list` one row per suggestion newest first, `/{id}` one suggestion's review page, its `existingClips` with their minutes, abwab, state and episode length, `/{id}/accept`, `/{id}/reject`), `POST /admin/babs/delete` and `/admin/clips/delete` (several at once; abwab with a dry run), `POST` / `GET /admin/broadcasts` (a notification to every user, N18), `PUT /admin/babs/{id}/clips/order`, `PUT /admin/clips/{id}/published` (show/hide a clip), `PUT /admin/clips/{id}/length` (the admin picks short / medium / long), `PUT` / `DELETE /admin/clips/{id}/picture` (the clip's own picture: the image file as the body) |

Lists use cursor pagination: pass `nextCursor` back as `?cursor=`. Every clip has a `length`: `"short"`, `"medium"` or `"long"`. **Nobody chooses it; the server computes it** (`ClipLengths`): a YouTube Shorts, Instagram / Facebook Reel or TikTok link is short; otherwise the span (end − start, or the video's length − start when there is no end) is short under `SUBUL_SHORT_UNDER_MINUTES` (8), medium up to `SUBUL_LONG_OVER_MINUTES` (45, included) and long above. A suggestion's `length` is computed only from what the user typed (suggesting never calls YouTube), so it is `null` when there is no end time; the admin sets the end time while accepting and the length is computed from the final times. The request's `length` is the admin's pick: optional on `POST /admin/clips` and accept, required only when the length can't be computed (400 with `errors.length`). A pick (there, on `PUT /admin/clips/{id}` when it differs from the clip's, or through `PUT /admin/clips/{id}/length`) is remembered in `clips.length_manual` (V4); otherwise a time change computes the length again. A user's `length` on a suggestion is ignored. `/babs/{slug}/clips?length=short` lists only one kind; a bab carries `shortCount`, `mediumCount` and `longCount`. The minutes are served at `/clip-lengths` for the app. A suggestion's `reason` is optional (V5; blank is stored as `null`, at most 1000 characters), and so is its `title` (V10, doc 42: the clip's title as the user would call it, at most 200; the admin's review page starts with it, and accepting still needs the admin's `title`). A **playlist** link (a YouTube `/playlist?list=…`, a SoundCloud `/sets/…`, a Spotify playlist, album or show: `Playlists`) is a whole playlist: it keeps no start or end time and counts as long; a `watch?v=…&list=…` link is that one video. A clip can have its own picture (V8 `clip_pictures`, doc 38), for links whose site gives none (TikTok, Instagram and Facebook previews stopped sending one): the admin sends the image file as the body of `PUT /admin/clips/{id}/picture` (JPEG or PNG, at most 10 MB); the server keeps a JPEG it makes from it (upright, at most 1280 px a side, no metadata) and clips carry `ownPicture`, a path such as `/api/v1/clips/12/picture?v=…` on this server, which the app shows before the link's picture. A TikTok, Instagram or Facebook link's picture is fetched automatically (`SUBUL_LINK_PICTURES_ENABLED`) and appears as `video.thumbnailUrl` = `/api/v1/videos/{id}/picture?v=…`; both kinds are at most 800 px a side. Paths starting with `/` are on this server: the app puts its API address in front. A suggestion has a `version` (V9, doc 39): 1 when sent, +1 each time its owner edits it while it waits (`PUT /me/submissions/{id}`; editing does not move `expiresAt`). Accept and reject take the `version` the admin saw; if the user changed it since, the answer is 409 with `errors.version`, and the admin reloads and decides again (without `version`, no check). Deleting a bab (`DELETE /admin/babs/{id}`, or several with `POST /admin/babs/delete {ids, dryRun}` → `{babs, clips}`) also deletes the clips that are in no other bab; suggestions keep the bab's name (`babId` becomes null). A clip from an accepted suggestion can be deleted: the suggestion stays accepted with `clipId` null. Accepting onto an existing clip (`existingClipId`) needs a link in common, or (found by search, doc 41) a clip that lacks every kind of link the suggestion brings: an audio link joins a YouTube-only clip, a second video link is refused (400 `errors.existingClipId`). An admin's **broadcast** (V11, doc 43) is saved, pushed through Firebase Cloud Messaging to one topic (the server keeps no device tokens; it signs in with the service account itself, RS256 with the JDK, no Google library) and shown on the app's home screen for a week; it may open a clip shown to users. Without Firebase, or when Google refuses, it is saved with `pushed: false` and the reason. **Personal notifications** (V12, doc 44) go to the phones a signed-in user registered (`push_devices`, deleted with the account or at sign-out): «قُبل اقتراحك» when an admin accepts their suggestion, and «اقتراح جديد ينتظر المراجعة» to every admin for each new suggestion. They are sent after the change is saved, on a thread of their own; tokens Firebase no longer knows are forgotten. Errors are RFC 9457 `application/problem+json`.

## Code layout (onion)

Dependencies point inward only. `ArchitectureTest` (ArchUnit) fails the build when a class breaks a rule.

```
app.subul
├── domain           ring 1, plain Java (no Spring, no SQL, no HTTP)
│   ├── DomainException   a refused rule + its Reason (INVALID, NOT_FOUND, CONFLICT, ...); no HTTP status
│   ├── catalog      Bab, ClipView, RankedClip, Source, Video, VideoMetadata; rules: ClipLength(s), LengthBands,
│   │                VideoLinkParser, VideoRef, OpenUrls, Thumbnails
│   ├── submission   Submission, ExistingClip
│   └── account      User, DisplayNames
├── application      ring 2, use cases + the ports they need (Spring only for @Service, @Transactional, settings)
│   ├── shared       Cursor, Page (keyset paging)
│   ├── catalog      BrowseService (public reads), AddClipService, BabService, ClipService, SourceService,
│   │                VideoService;
│   │                ports BabRepository, ClipRepository, SourceRepository, VideoRepository, VideoMetadataClient;
│   │                ClipLengthSettings, VideoSettings
│   ├── submission   SubmissionService; port SubmissionRepository; SubmissionSettings
│   ├── account      AccountService; ports UserRepository, IdentityVerifier, TokenIssuer; AccountSettings
│   └── reminder     ReminderSettings (served as is at GET /api/v1/reminders)
├── infrastructure   ring 3, driven adapters (what the core calls out to)
│   ├── persistence  Jdbc*Repository: all SQL (JdbcClient), one per port; Sql.write turns a refused write into 409
│   ├── youtube      YouTubeClient implements VideoMetadataClient; YouTubeProperties
│   ├── auth         JwtTokenIssuer, IdTokenVerifier (Google/Apple), JwtConfig (keys), DevLoginGuard, AuthProperties
│   ├── scheduling   SubmissionExpiryJob (hourly)
│   └── config       Clock, CatalogBeans (domain rules as beans)
└── web              ring 3, driving adapter (HTTP in)
    ├── catalog, submission, account, reminder, site   controllers + request/response records
    ├── security     SecurityConfig (filter chain, CORS), UserRoles, CurrentUser
    ├── ratelimit    sign-in rate limit filter
    └── GlobalExceptionHandler   DomainException.Reason -> HTTP status, problem+json with errors{field}
```

The rules `ArchitectureTest` checks:

| Rule | Why |
| --- | --- |
| `domain` depends only on `domain` and `java.*` | The center knows nothing about frameworks, storage or HTTP |
| `application` depends only on `application`, `domain`, `java.*` and Spring's bean / transaction / settings annotations | Use cases reach the outside only through their own ports |
| `infrastructure` and `web` never depend on each other | Adapters are independent; Spring wires them by the port types |
| `web` never uses a port (an interface in `application`) | Controllers call a use case, never a repository or client directly |
| Only `infrastructure` touches JDBC and its errors (`org.springframework.jdbc`, `org.springframework.dao`, `java.sql`, `javax.sql`) | SQL has one home; a refused write leaves it as a `DomainException` CONFLICT |
| No cycles between `application.*` areas, nor between `domain.*` areas | catalog ← submission → account, one way only |

**Where new code goes.** A new rule → `domain`. A new action → a method on a service in `application` (and a port
method if it needs storage or another system). A new table or query → the port in `application` plus its
`Jdbc*Repository`. A new outside system (oEmbed, an LLM, email) → a port in `application`, its adapter in
`infrastructure`. A new endpoint → a controller in `web` that calls one service. A new setting → a `*Settings`
record next to the use case that needs it (or `*Properties` in the adapter when only the adapter uses it).

Schema changes go in a new `src/main/resources/db/migration/V<n>__<what>.sql`; never edit a migration that has run.

## How a change is verified

Every change goes through `check-all.bat` (also `..\zz-run-checks.bat`), about 10 minutes, and is done only when all
three parts are green:

1. `run-tests.bat`: `mvn clean verify` on an embedded PostgreSQL: the unit tests (including `ArchitectureTest`, the
   onion rules) and the `*IT` integration tests, which call every endpoint over HTTP. Logs: `run-tests.log`,
   `mvn-verify.log`, `test-summary.log`.
2. `..\subul-app\flutter-check.bat`: `flutter analyze` and `flutter test` (logs in UTF-16).
3. `run-scenarios.bat`: starts this backend in dev mode and drives every app scenario against it. Results:
   `scenario-report.md`. It reuses a backend already listening on 8080, so stop any old one first.

The first version of this code was written in an environment without Maven Central; that is history now, as every
build since then has run on a real JDK, Maven and PostgreSQL.
