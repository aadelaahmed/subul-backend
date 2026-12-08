# Subul — QA Contract Audit

> **Paths below are from before the onion restructure (7 Dec 2026).** The packages moved: see the README
> section "Code layout (onion)" (e.g. `submission/SubmissionRepository` is now
> `infrastructure/persistence/JdbcSubmissionRepository` behind the port `application/submission/SubmissionRepository`).

Audit date: 2026-12-03. Scope: `subul-backend` (Spring Boot 4.1.1) and `subul-app` (Flutter 3.50), read-only review, no code changed.
Baseline at audit time: backend tests green, `flutter analyze` clean, 59 Flutter tests, live scenario kit 129/129.
**P2-25 a–c (2026-12-05):** reminders now notice notifications switched off in the phone's settings (start, resume, reminders screen), re-read the server settings on resume at most once a day, and rotate the daily clip through the whole bab page by page (section 3). Re-run on the laptop: backend 287/287, Flutter analyze clean + 605/605 (12 new tests in `reminders_test.dart`), live scenarios 182/182. Production deployment (Render, Neon, Google ids, Play) is deferred to the handover with Ahmed; the step-by-step guide is learning doc 20.
**Feature (clip pictures from the links, 2026-12-07):** a new SoundCloud or Spotify link gets its title and artwork from the site's free oEmbed preview (`infrastructure/oembed/OEmbedClient`, port `LinkPreviewClient`, `SUBUL_OEMBED_ENABLED`); a clip's picture is the YouTube one when it has a YouTube link, else the audio link's artwork, else none (the app's placeholder). Part of P2-23 (Facebook and Instagram need an account and stay without pictures). Tests: `OEmbedClientTest`, `VideoServiceTest`, `AudioLinksIT`.
**Feature (audio links, 2026-12-07):** a clip (and a suggestion) has a video link (`url`, to watch), an audio link (`audioUrl`, to listen to: SoundCloud, Spotify, YouTube Music), or both; at least one. Which sites go in which field is two server settings (`SUBUL_VIDEO_HOSTS`, `SUBUL_AUDIO_HOSTS`; the most specific entry wins, so `music.youtube.com` is audio), read by the app from public `GET /api/v1/link-sites`. One start/end time serves both links. The admin can add, change or clear a link when accepting (attaching to an existing clip adds only the kind it lacks) and in the clip editor (`PUT`: omitted keeps, `""` removes). The app shows one button per link, with only two icons (Adel's choice): a play mark to watch and headphones to listen; the line under the buttons names the apps in words; clip cards carry the same two icons, small. Migration V6 makes `clips.video_id` nullable and adds `audio_id`; existing SoundCloud/Spotify links become audio links. Tests: `AudioLinksIT`, `LinkSitesTest`, service tests, `audio_links_test.dart`, the `links` scenario (54 steps).
**Feature (clip show/hide, 2026-12-05):** admins show or hide one clip at any time: a switch on each clip in the admin bab screen, and an eye button (with a banner and undo) on the clip screen. `PUT /api/v1/admin/clips/{id}/published` changes only `is_published`, so a clip comes back in the same place in every bab. Tests: `AdminApiIT` (hide → gone for users, count drops, public 404, admin still lists it; show → back in place), `ClipServiceTest`, `SecurityIT` (401/403), `clip_visibility_test.dart`, a layout case, and the admin scenario. Re-run on the laptop: backend 287/287, Flutter analyze clean + 593/593 (9 new tests, 15 new layout runs), live scenarios 182/182 (admin 38: hide → users lose it and the count drops, public 404; show → back in place).
**P2-5 (2026-12-05):** fixed with an in-server sign-in limit per client address (`ratelimit/`, section 3). Re-run on the laptop: backend 282/282 (187 unit + 95 IT), Flutter analyze clean + 569/569, live scenarios 175/175. Reminders commit pushed with GitHub Actions CI; app version 0.2.0+2. Still open before the first upload: section 6 items 1–3, 7–9 (Render service, Google ids, content, Play, device run).
**QA verification (reminders + admin badge, 2026-12-04):** endpoints, badge rule, `tazkiya` handling and `manual-smoke-test.md` §7 checked against the code. One wrong claim in §7 fixed (the app cannot see notifications switched off later in the phone's settings: P2-25); `SecurityIT` now also checks 401 without a token on the count endpoint and that `/api/v1/reminders` answers 200 with no token and with a garbage one (every mapped endpoint cross-checked against `SecurityIT`/`PublicApiIT`). Re-run: see the next status line. Launch blockers: section 6.
**Feature (reminders, 2026-12-04):** phone reminders added: a daily clip from باب تزكية النفس and a "suggest a clip" invitation (Tuesday, Friday), scheduled on the phone (no push server, no Firebase); wording/days/time from `GET /api/v1/reminders` (`app.reminders.*`). Admins see a waiting-suggestions badge (`GET /api/v1/admin/submissions/count`) instead of a push. Verified on the laptop: backend 270/270, Flutter analyze clean + 569/569 (22 reminder tests, 30 new layout cases), live scenarios 175/175 (browse reads the reminder settings; review checks the badge count up by 4 and down by 4). Device checks: `docs/manual-smoke-test.md` §7. New gap: P2-24.
**Status (Task 7, 2026-12-03):** launch baseline re-run on the laptop: backend 262/262, Flutter analyze clean + 517/517, live scenarios 168/168. Production config reviewed: safe defaults hold (no dev sign-in or API docs unless asked, JWT secret required, CORS closed, https-only release build). Launch blockers are settings, not code: Google client ids (empty `GOOGLE_SERVER_CLIENT_ID` in `release.json`, `SUBUL_GOOGLE_CLIENT_IDS`), Render variables, Play app-signing SHA-1, and the Play closed test (12 testers, 14 days). Checklist: `docs/manual-smoke-test.md` Part A.
**Status (Task 6, 2026-12-03):** after P1-5 and Task 5: backend 262/262, Flutter analyze clean + 517/517, live scenarios 129/129. New live scenario `links` (every accepted site end to end, `opensAtStart`, refused sites for admins and users, share links grouped, sources): 39/39 steps pass (scenarios 168/168 in all). Manual device checklist: `docs/manual-smoke-test.md`. New gap: P2-23.
**Status (Task 5, 2026-12-03):** layout verified on every user and admin screen and dialog (`test/layout_screens_test.dart`: 5 sizes × text ×1.0/1.3/2.0, plus keyboard up on 320, 360 and landscape wherever there is typing). Found and fixed P2-14 to P2-21. Flutter analyze clean, 517/517 tests (372 new layout cases).
**Status (admin batch, 2026-12-03):** P2-4, P2-6, P2-11 fixed; import screen failure paths tested. Backend 230/230, Flutter analyze clean + 145/145, live scenarios 129/129.
**Status (Task 4, 2026-12-03):** app follow-ups done (P1-3 clip button, 401 on account deletion = signed out cleanly); every list screen tested in loading/empty/error+retry/populated. Found and fixed: "Retry" on the home screen and on the suggest form's bab list threw `setState() callback argument returned a Future` (debug builds). Flutter analyze clean, 131/131 tests.
**P1-5 (2026-12-03):** decided and done — YouTube, Facebook, Instagram, TikTok, SoundCloud, Spotify (admin-managed list: later, see P2-22).
**Status (Task 3, 2026-12-03):** P1-1, P1-2, P1-3 (backend), P2-1, P2-2, P2-8, P2-10 fixed; P1-5 switch added, decision pending; P2-5 deferred. Backend 227/227 (139 unit + 88 IT), Flutter 76/76, live scenarios 129/129 against the new backend.
**Earlier:** P2-12 and P2-13 fixed on 2026-12-03 (Flutter analyze clean, 76/76 tests incl. 12 layout cases). P0-1, P0-2 and P1-4 fixed on 2026-12-03 (backend 101 unit + 74 IT, Flutter 64 tests, scenarios 129/129). Line numbers below are as audited, before those fixes.

Paths are abbreviated: **BE** = `subul-backend/src/main/java/app/subul/`, **APP** = `subul-app/lib/`.

---

## 1. Screen-to-API inventory

Role: **public** = no token, **USER** = any signed-in user, **ADMIN** = `role=admin`. "States" lists what the screen actually renders (L = loading, E = error + retry, ∅ = empty, P = populated).

### End-user screens

| # | Screen (file) | Role | States | Endpoints |
|---|---|---|---|---|
| U1 | Abwab list — `APP features/abwab/abwab_screen.dart` | public | L E ∅ P, pull-to-refresh | `GET /api/v1/babs` (:27, :31) |
| U2 | Bab clips — `APP features/bab/bab_screen.dart` | public | L E ∅ P, infinite scroll | `GET /api/v1/babs/{slug}/clips?cursor&limit` (:52) |
| U3 | Clip detail — `APP features/clip/clip_screen.dart` | public | P only (data passed in); next-clip loads more via U2's callback; admin: show/hide button (eye), hidden banner, undo | one button per link (`clip.links`: video first; a play icon to watch, headphones to listen; the note names the apps), each opening its own `openUrl` externally; admin only: `PUT /api/v1/admin/clips/{id}/published`. A clip hidden here stays in U2's list for the admin, faded and marked, until the next load |
| U4 | Suggest a clip — `APP features/suggest/suggest_screen.dart` | USER | bab dropdown L/E; form validation (at least one link; a link in the wrong field is named before sending); sending; field-level server errors on `url` and `audioUrl` | `GET /api/v1/babs` (:72), `POST /api/v1/submissions` (:93); the sites per field come from `GET /api/v1/link-sites`, loaded at start (`app/link_sites.dart`) |
| U5 | My suggestions — `APP features/suggestions/my_suggestions_screen.dart` | USER | L E ∅ P, paged | `GET /api/v1/me/submissions?cursor&limit` (:65); tapping an accepted one (N9): `GET /api/v1/babs`, `GET /api/v1/babs/{slug}/clips?limit=100` until its clip is found, else `GET /api/v1/clips/{id}` (404 → «لم يعد هذا المقطع متاحًا…») |
| U6 | Account — `APP features/account/account_screen.dart` | USER (shows U7 when signed out) | P; delete confirm | `DELETE /api/v1/me` (:39); `GET /api/v1/me` at start-up (`APP main.dart:27`) |
| U7 | Sign-in — `APP features/account/sign_in_view.dart` | public | busy / error snackbar | `POST /api/v1/auth/google` (:44), `POST /api/v1/auth/dev` (:58, debug builds only) |
| U8 | Reminders — `APP notifications/reminders_screen.dart`; opt-in card `ReminderPromptCard` and bell on U1's header; row in U6 | public | opt-in card (shown once, after stored choices load); switches + time picker; "blocked" banner after a refused permission; "only in the phone app" on web/desktop | `GET /api/v1/reminders` (`notifications/reminders.dart` `refresh`, at start; last answer cached) |
| — | Home shell — `APP app/home_shell.dart` | public | — | none (tabs). Opens tapped reminders: daily → `GET /api/v1/babs/{slug}/clips?limit=100` then U3 at the next index (404 → snackbar); suggest → U4. Admin badge on the حسابي tab: `GET /api/v1/admin/submissions/count` (`features/admin/pending_reviews.dart`) |
| — | Privacy / delete-account web pages | public | static HTML | `GET /privacy`, `GET /delete-account` (`BE site/PublicPagesController.java:36,41`) |

### Admin screens (entry only from Account when `session.isAdmin`, `account_screen.dart:64`)

| # | Screen (file) | States | Endpoints |
|---|---|---|---|
| A1 | Dashboard — `APP features/admin/dashboard_screen.dart` | L E ∅ P (:129–152, :244) | `GET /api/v1/admin/babs` (:44), `GET /api/v1/admin/submissions` (pending count, :47), `POST /api/v1/admin/babs` (:70) |
| A2 | Bab form dialog — `APP features/admin/admin_babs_screen.dart` | client validation | (caller does the POST/PUT) |
| A3 | Admin bab (clips + reorder) — `APP features/admin/admin_bab_screen.dart` | L E ∅ P; a show/hide switch per clip (locked while saving, put back on error) | `GET /api/v1/admin/babs/{id}/clips` (:60), `PUT /api/v1/admin/babs/{id}` (:70), `PUT /api/v1/admin/babs/{id}/clips/order` (:95), `PUT /api/v1/admin/clips/{id}/published` |
| A4 | Clip editor — `APP features/admin/clip_editor_screen.dart` | L E P, busy on resolve/save | `GET /api/v1/admin/babs` (:65), `GET /api/v1/sources` (:66), `GET /api/v1/admin/clips/{id}` (:68), `POST /api/v1/admin/videos/resolve` (:97), `POST /api/v1/admin/clips` (:124), `PUT /api/v1/admin/clips/{id}` (:135), `DELETE /api/v1/admin/clips/{id}` (:172) |
| A5 | Review queue (+ accept/reject dialogs) — `APP features/admin/review_screen.dart` | L E ∅ P (:94–97), status filter | `GET /api/v1/admin/submissions?status` (:29, :35), `POST …/{id}/accept` (:45), `POST …/{id}/reject` (:53). Its entry in U6 shows the waiting count (`_ReviewTile`), refreshed on return |
| A6 | Sources (+ form dialog) — `APP features/admin/sources_screen.dart` | L E ∅ P | `GET /api/v1/sources` (:25), `POST/PUT/DELETE /api/v1/admin/sources[/{id}]` (:42, :45, :75) |
| A7 | Import clips — `APP features/admin/import/import_screen.dart` (parser `clip_import.dart`) | parse preview, per-row result | `GET /api/v1/admin/babs` (:53), `GET /api/v1/sources` (:84), `POST /api/v1/admin/sources` (:91), `POST /api/v1/admin/clips` per row (:111) |
| A8 | Search (N8) — `APP features/admin/admin_search_screen.dart`, opened from A1's search bar | hint before 2 characters, L E ∅ P, results grouped (abwab, clips) with «مخفي»; searches again on return | `GET /api/v1/admin/search?q&limit` (debounced 350 ms; only the latest answer is shown) |
| D1 | Backend check (scenario runner) — `APP dev/backend_check_screen.dart` | dev only (`AppConfig.devLogin`, `account_screen.dart:86`) | runs the scenario kit against any base URL |

**Backend endpoints not used by the app:** `GET /api/v1/babs/{slug}`, `GET /api/v1/clips/{id}`, `GET /api/v1/sources/{id}/clips`, `GET /api/v1/admin/babs/{id}`, `DELETE /api/v1/admin/babs/{id}`, `POST /api/v1/auth/apple`. Harmless, but `DELETE bab` and Apple sign-in have no UI (see P2-6, P2-7).

---

## 2. API contract & schema diff

Common contract (verified): JSON over `/api/v1`; errors are RFC 9457 `application/problem+json` with `detail` and, for field problems (bean validation and, since P1-4, business rules), an `errors` map field→message (`BE common/GlobalExceptionHandler.java:49–57`). Flutter reads `detail`/`title`/`errors` (`APP core/api_exception.dart:36–51`). Pagination is cursor-based `{items, nextCursor}` with `cursor`, `limit` query params (`BE common/Page.java:22`, `APP core/paged.dart`). Dates are ISO-8601 with offset, parsed by `DateTime.parse` (`APP models/models.dart:6`). Status codes used: 200/201/204, 400, 401, 403, 404, 409 (DB integrity), 429 (daily suggestion limit), 503 (provider not configured).

| Endpoint | Request / response vs Flutter model | Result |
|---|---|---|
| `POST /auth/google`, `/auth/dev` → `LoginResponse{accessToken, expiresAt, user: Me}` | `LoginResponse.fromJson` (`models.dart:165–175`) | ✅ names/types match. ⚠️ `user.displayName` nullable on server, non-null in app — **P0-1** |
| `GET /me` → `Me{id, displayName, email?, role}` (`BE auth/AuthController.java:51`) | `Me.fromJson` (`models.dart:145–160`): `displayName as String` | ❌ nullability mismatch — **P0-1**. `role` is lower-case `user`/`admin`; app lower-cases before compare (`:154`) ✅ |
| `DELETE /me` → 204 | `SubulApi.deleteMe` | ✅ |
| `GET /babs` → `Bab[]` | `Bab.fromJson` (`:22–24`) | ✅ |
| `GET /babs/{slug}/clips` → `Page<ClipView>` (with `links[]{kind, site, url, openUrl, opensAtStart}`, video first; `openUrl`/`video` describe the main link); `useVideoPicture` (false: `video.thumbnailUrl` is null for users, the admin views keep it; V7, doc 33) | `Clip.fromJson`, `ClipLink.fromJson`; `Clip.ways` falls back to `openUrl` for a server without `links` | ✅ `openUrl` non-null, `thumbnailUrl`/`title`/`channelTitle` nullable on both sides |
| `GET /link-sites` → `{video: [..], audio: [..]}` (`["*"]` = any site) | `LinkSites.fromJson`, `refreshLinkSites` (keeps the defaults offline) | ✅ |
| `POST /submissions` `{url?, audioUrl?, babId, startSec?, endSec?, reason?}` (at least one link) → `MySubmission` (`url` or `audioUrl` may be null) | `SubulApi.suggest`, `MySubmission.fromJson` (`:202–235`) | ✅ fields match. ⚠️ business-rule 400s have no `errors` map — **P1-4** |
| `GET /me/submissions` → `Page<MySubmission>` | `status` parsed with `unknown` fallback (`:187`) | ✅ enum `pending/accepted/rejected/expired` safe against new values |
| `GET /admin/submissions?status` → `ReviewGroup[]{videoKey, count, earliestExpiresAt, existingClips, items: SubmissionRow[]}` | `SubmissionRow.userName as String` (`models.dart:403`) | ❌ `user_name` comes from nullable `users.display_name` (`BE submission/SubmissionRepository.java:31`) — **P0-2**. List is unpaged — **P2-3** |
| `POST /admin/submissions/{id}/accept` (`url?`/`audioUrl?`: omitted keeps the user's link, `""` drops it) / `reject` | `AdminApi.accept/reject` | ✅ |
| `GET/POST/PUT /admin/babs`, `PUT …/clips/order` | `AdminBab`, `BabFormDialog` | ✅ paths and fields. Client slug regex mirrors `SLUG` (`BE bab/AdminBabController.java:31`) ✅; client has no `maxLength` for name (120) / slug (60) / description (500) — **P2-4** |
| `GET/POST/PUT/DELETE /admin/clips[/{id}]` `{url|videoId, audioUrl?, sourceId?, startSec?, endSec?, title, summary?, published?, babIds[]}` (at least one link; on `PUT`, `url`/`audioUrl` omitted keeps the link, `""` removes it) | `AdminApi.createClip/updateClip` | ✅. Title `maxLength 200`, summary `1000` in app match server |
| `PUT /admin/clips/{id}/published` `{published}` → `AdminClip` (only `is_published` changes; abwab and order kept; 404 unknown id, 400 without `published`) | `AdminApi.setClipPublished` | ✅ |
| `POST /admin/videos/resolve` `{url, sourceId?, kind?}` (`kind: "audio"` checks an audio link) → `ResolvedVideo{…, startSecInLink?}` | `ResolvedVideo.fromJson` (`:306–324`) | ✅ |
| `GET /sources`, `POST/PUT/DELETE /admin/sources` | `Source.fromJson` (`:136–139`) | ✅. Delete is 204; videos keep `source_id = NULL` (FK `ON DELETE SET NULL`) ✅ |
| `GET /reminders` → `{daily, suggest}`, each `{enabled, title, body, time "HH:mm", days [1..7], babSlug?}` (`BE reminder/ReminderProperties.java`; invalid config stops the server at start) | `ReminderConfig.fromJson` (`APP notifications/reminder_config.dart`): days outside 1–7 dropped, bad time → 20:00, empty text or no days → off | ✅ (added 2026-12-04). ISO day numbers on both sides (Dart `DateTime.weekday`) |
| `GET /admin/submissions/count` → `{pending}` | `AdminApi.pendingCount` (`?? 0`) | ✅ same rule as the queue: pending **and** not past `expires_at` (`SubmissionRepository.countPending`), so the badge never counts what the queue hides |

No path, method, field-name, enum-value or date-format mismatches were found beyond the nullability items above.

---

## 3. Security & role guard check

| Check | Backend | App | Verdict |
|---|---|---|---|
| All admin endpoints require ADMIN | Single matcher `/api/v1/admin/**` → `hasRole("ADMIN")` (`BE config/SecurityConfig.java:64`); every admin controller lives under that prefix (`AdminBabController` `/api/v1/admin/babs`, `AdminVideoController` `/api/v1/admin/videos`, `ClipController:84–117`, `SourceController:72–90`, `SubmissionController:89–104`) | Admin entry hidden unless `session.isAdmin` (`account_screen.dart:64`) | ✅ **No admin endpoint lacks role enforcement.** |
| USER endpoints require a token | `POST /submissions`, `GET/DELETE /me`, `GET /me/submissions` fall to `authenticated()` | Suggest/My suggestions require sign-in | ✅ |
| Public reads ignore bad tokens | `BearerTokenResolver` skips tokens on public GETs and `/auth` POSTs | `onUnauthorized` only fires when a token was sent (`APP core/api_client.dart:82`) | ✅ |
| Role freshness | Role is read from the JWT `roles` claim (`BE auth/TokenService.java:45`), TTL 14 days; never re-checked against `users.role` | Cached `Me` refreshed on app start only (`main.dart:27`) | ✅ fixed: role read from the DB on every request (**P1-1**) |
| Dev login | `POST /auth/dev` returns 404 unless `app.auth.dev-login-enabled` (`AuthController.java:79`; only `application-dev.yml:7` sets it) | Button only when `DEV_LOGIN` (defaults to debug builds, `core/config.dart:19`); `release.json` sets `false` | ✅, but it can mint an ADMIN token — **P2-1** guard |
| API docs exposure | `/v3/api-docs/**`, `/swagger-ui/**` `permitAll` in all profiles (`SecurityConfig.java:60`, `application.yml:29`) | — | ⚠️ full admin API map public in production — **P2-2** |
| Client-side admin screens | Admin screens have no own guard; a 403 shows "هذه الصفحة للمشرفين فقط." (`APP common/messages.dart:9`) | — | ✅ acceptable: server is the authority |
| Abuse limits | Suggestions per user/day (429); sign-in per client address (429 + `Retry-After`, `ratelimit/`) | — | ✅ P2-5 fixed 2026-12-05 |
| Reminder settings and badge (2026-12-04) | `GET /api/v1/reminders` is in `permitAll` and `isPublic` (a stale token is ignored: `PublicApiIT.remindersArePublic…`, `JwtTokensTest`); `GET /api/v1/admin/submissions/count` sits under `/api/v1/admin/**` (`SecurityIT`: 401 without a token, 403 for users) | `PendingReviews.refresh` never calls the count unless `session.isAdmin` (`reminders_test.dart` "users never ask for the count") | ✅ No push, no device tokens: nothing new is stored about users |

---

## 4. Video link & category edge-case audit

**Pipeline:** link → `VideoLinkParser.parse` (`BE video/VideoLinkParser.java:33–70`) → `VideoRef{platform: youtube|other, externalId, canonicalUrl, startSec}` → `videos` row (unique `platform, external_id`) → YouTube metadata only if API key set (`BE video/YouTubeClient.java:45–48`) → `openUrl` built server-side (`BE video/OpenUrls.java:12–18`) → app opens it externally (`clip_screen.dart:57`) and shows `thumbnailUrl` or a placeholder (`APP common/widgets.dart` `VideoThumb`, `errorBuilder` falls back) ✅.

**Accepted input:** any `http(s)` URL with a dotted host; a missing scheme gets `https://` (:38–40). Plain words, `ftp:`, `javascript:` are rejected (400) ✅.

| Platform / form | Behaviour today | Gap |
|---|---|---|
| YouTube `watch?v=`, `youtu.be/`, `shorts/`, `live/`, `embed/`, `v/`, `e/`, `m.`, `music.`, `youtube-nocookie.com`, `www.` | Unified to `youtube:<11-char id>`; `t`, `start`, `#t=` read as `90`, `90s`, `1h2m3s` (:114–142) | ✅. Not handled: `t=1:30`-style, `youtube.com/clip/…` (clip ids), `?app=desktop` on `m.` (fine), `attribution_link` (rare) — **P2-8** |
| YouTube thumbnail | Only from the Data API; **null when `YOUTUBE_API_KEY` is unset** | Thumbnail is deterministic (`i.ytimg.com/vi/<id>/hqdefault.jpg`) — **P1-2** |
| YouTube deleted/private video | Metadata empty → row saved without title; thumbnail 404 → placeholder | No broken-link detection after creation — **P2-9** |
| Vimeo / TikTok / Instagram / X / direct `.mp4` | All stored as `other`, key = normalized URL (lower-case host, no `www.`, no fragment, no `utm_*`/`si`/`feature`/`fbclid`/`gclid`/`pp`, no `t`/`start`, no trailing `/`) (:91–112) | No title, duration or thumbnail ever; admin must type the title |
| `other` + start time | `t`/`start`/`#t=` parsed into `startSec`, but **removed from the stored URL**, and `OpenUrls` returns the stored URL unchanged | App shows "شاهد من الدقيقة 1:30" but the video opens at 0:00 — **P1-3** |
| `other` duplicates | `twitter.com` vs `x.com`; Instagram `igsh=`/`igshid=`, TikTok `_r=`/`_t=`, `is_from_webapp=`; query-param order; `http` vs `https` collapse to https | Same video gets several keys → duplicate videos and split review groups — **P2-10** |
| Non-video `other` links (e.g. `https://example.com`) | Accepted as a suggestion and as a clip | No allow-list of supported hosts — **P1-5** (product decision) |
| Client-side checks | Suggest and clip editor only check "not empty" (`suggest_screen.dart:138–142`, `clip_editor_screen.dart:219`) | Server 400 for a bad link has no `errors.url`, so the inline URL hint never shows — part of **P1-4** |
| Category (bab) | Suggestions must target a **published** bab (`BE submission/SubmissionService.java:71–73`); clips need ≥1 valid bab (`BE clip/ClipService.java:102–106`); bab FK on submissions is `RESTRICT` | ✅. Import maps bab names in Arabic/English (`clip_import.dart`) ✅ |
| Clip timing | `start ≥ 0`, `end > start`; end checked against duration only when duration is known (`ClipService.java:88–95`) | Without an API key no upper bound is enforced (acceptable; note for QA) |

---

## 5. Prioritized bug & gap list

### P0 — blockers / contract mismatches

| ID | Issue | Where | Fix direction |
|---|---|---|---|
| P0-1 ✅ fixed 2026-12-03 | `Me.displayName` is non-null in the app but nullable on the server (`users.display_name` nullable; Google/Apple `name` claim optional). A null crashes sign-in and start-up `/me` parsing with a `TypeError`. | APP `models/models.dart:148,158`; BE `auth/AuthController.java:51`, `auth/IdTokenVerifier.java:91`, `db/migration/V1__init_schema.sql:30` | Server: fall back to email local-part or "مستخدم" at login. App: read as `String?` with a fallback. Add a contract test with a null name. |
| P0-2 ✅ fixed 2026-12-03 | `SubmissionRow.userName` is non-null in the app; one submitter without a name breaks the **whole admin review queue**. | APP `models/models.dart:382,403`; BE `submission/SubmissionRepository.java:31` | Same as P0-1 (`COALESCE` in SQL + nullable in app). |

### P1 — functional / validation / security gaps

| ID | Issue | Where | Fix direction |
|---|---|---|---|
| P1-1 ✅ fixed 2026-12-03 | Roles come only from the JWT for 14 days; a demoted or deleted admin keeps admin access. | BE `config/SecurityConfig.java:66,106` (`rolesFromClaim`), `auth/TokenService.java:45` | Re-read role from DB for `/api/v1/admin/**` (cached a few minutes), or a `token_version` column, or a shorter TTL. **Fix:** `auth/UserRoles` reads the role from the DB on every signed-in request; a deleted user's token is 401 everywhere (incl. a repeated `DELETE /me`), a demoted admin is 403 at once, the `roles` claim is ignored. Tests: `UserRolesTest`, `SecurityIT`. |
| P1-2 ✅ fixed 2026-12-03 | No thumbnail for YouTube clips when the API key is missing or the quota is exhausted. | BE `video/VideoService.java:44–51`, `video/YouTubeClient.java:45–48` | Default `thumbnailUrl` to `https://i.ytimg.com/vi/<id>/hqdefault.jpg` for YouTube when metadata is missing. **Fix:** `video/Thumbnails` falls back to `i.ytimg.com/vi/<id>/hqdefault.jpg` in clip JSON and admin resolve. Tests: `SmallHelpersTest`, `PublicApiIT`. |
| P1-3 ✅ fixed 2026-12-03 (backend + app) | Non-YouTube clips ignore `startSec` when opened, while the UI promises "watch from minute X". | BE `video/OpenUrls.java:12–18`, `video/VideoLinkParser.java:103` | Append `#t=<sec>` for Vimeo/direct media; for hosts with no deep link, change the button text when `platform != youtube`. **Fix:** `OpenUrls` adds `#t=Ns` for Vimeo and `#t=N` for direct media files; new clip field `opensAtStart` (false for TikTok/Instagram/X…). **App (Task 4):** `Clip.opensAtStart` parsed (older servers: YouTube-only fallback); the clip screen says "شاهد الفيديو" and tells the user which minute to go to instead of promising the start. |
| P1-4 ✅ fixed 2026-12-03 | Business-rule 400s (invalid link, short reason, unknown bab, bad times) carry no `errors` map, so the app shows "تحقّق من البيانات: <English text>" instead of the Arabic field message. | BE `video/VideoService.java:30`, `submission/SubmissionService.java:65,73,84,87`, `clip/ClipService.java:85–106`; APP `common/messages.dart:13–16`, `suggest_screen.dart:102–108` | Add a `field` to `ApiException.badRequest(...)` so the handler emits `errors: {url: …}` etc. |
| P1-5 ✅ decided 2026-12-03 | Any website URL is accepted as a "video" (suggestions and clips). | BE `video/VideoLinkParser.java:68–69` | **Decision:** YouTube (main), Facebook, Instagram, TikTok, SoundCloud, Spotify. `app.videos.allowed-hosts` defaults to `youtube.com,facebook.com,instagram.com,tiktok.com,soundcloud.com,spotify.com` (env `SUBUL_VIDEO_HOSTS`, `*` = any site); `youtube.com` covers youtu.be, `facebook.com` covers fb.watch, `spotify.com` covers spotify.link, subdomains count (web.facebook.com, vm.tiktok.com, open.spotify.com). SoundCloud clips open at their start (`#t=1:30`); Spotify ones do not. Others get 400 `errors.url`. Links unified: fb.com/web./mbasic. → facebook.com, Facebook `rdid`/`__tn__`/`ref` stripped, Instagram `/reels/X` and `/<user>/reel/X` → `/reel/X`. App: suggest field lists the four sites; the `url` error names them. **Known limit:** short links (fb.watch, vm.tiktok.com, facebook.com/share/…) are redirects, so they are not grouped with the full link of the same video. Tests: `VideoLinkParserTest`, `VideoServiceTest`, `PublicApiIT.onlyTheLaunchSitesAreAcceptedByDefault`. |

### P2 — UX / edge-case polish

| ID | Issue | Where |
|---|---|---|
| P2-1 ✅ fixed 2026-12-03 | Dev login mints ADMIN tokens if the `dev` profile is ever enabled in production. Add a startup guard that fails when `dev-login-enabled` and a non-localhost DB are both set. | BE `auth/AuthController.java:76–86`, `application-dev.yml:7` **Fix:** `config/DevLoginGuard` refuses to start when dev login is on and the DB host is not localhost/127.0.0.1/::1. Tests: `DevLoginGuardTest`. |
| P2-2 ✅ fixed 2026-12-03 | Swagger UI and OpenAPI JSON are public in production. Disable via `springdoc.*.enabled=false` in prod or restrict to ADMIN. | BE `config/SecurityConfig.java:60`, `application.yml:29–31` **Fix:** springdoc off unless `SUBUL_API_DOCS_ENABLED=true` (on in the `dev` profile; `render.yaml` sets false). Test: `SecurityIT.apiDocsAreOffUnlessEnabled`. |
| P2-3 | Admin review queue is unpaged; fine now, slow with hundreds of pending items. | BE `submission/SubmissionController.java:89` |
| P2-4 ✅ fixed 2026-12-03 | Bab form has no `maxLength` (server: slug 60, name 120, description 500); long input fails only on save. | APP `features/admin/admin_babs_screen.dart:70–96` **Fix:** bab and source dialogs cap fields at the server limits (counter shown only near the end), save in place, and show server field errors and a taken slug under the field instead of closing. |
| P2-5 ✅ fixed 2026-12-05 | No rate limit on `/api/v1/auth/*`. | BE `ratelimit/`: an in-server token bucket per client address on `POST /api/v1/auth/*` (default 20 at once, refilling 20 per minute; `SUBUL_AUTH_RATE_LIMIT_*`), answering 429 problem+json with `Retry-After`, registered before Spring Security. The address is Cloudflare's `CF-Connecting-IP` (Render serves every service through Cloudflare, which sets it), never `X-Forwarded-For` (Render only appends to it, so the client controls its first entry); the socket address when the header is missing (safe only off Render: with `forward-headers-strategy: framework`, `getRemoteAddr()` comes from `X-Forwarded-For`; on Render the Cloudflare header is always there, and if it ever were not, a client could dodge the limit but never lock others out). In memory, so per instance and reset on restart (Subul runs one instance). Chosen over a custom domain: no domain to buy, no deadline, and `onrender.com` stays the address. Off in the `dev` profile so the scenario kit is not throttled. Tests: `TokenBucketsTest`, `AuthRateLimitFilterTest`, `SecurityIT`. The app shows a wait message on 429. |
| P2-6 ✅ fixed 2026-12-03 | No UI to delete a bab (endpoint exists; `RESTRICT` FK from submissions returns 409 with an English message). | BE `bab/AdminBabController.java:99` **Fix:** "حذف هذا الباب" on an empty bab (with confirmation). Server now refuses (409) to delete a bab that is the only bab of some clip (it would vanish from the app); clips also in other abwab are simply taken out, as before. A bab with suggestions is still 409. Tests: `BabServiceTest`, `AdminApiIT`, `admin_forms_test.dart`. |
| P2-7 | No Sign in with Apple in the app although the backend supports it; required by App Store guideline 4.8 if iOS ships with Google sign-in. | BE `auth/AuthController.java:68`; APP `features/account/sign_in_view.dart` |
| P2-8 ✅ fixed 2026-12-03 | YouTube `t=1:30` and `youtube.com/clip/…` links are not parsed (start ignored / link treated as `other`). | BE `video/VideoLinkParser.java:23,72–88` **Fix:** `t=1:30` / `1:02:03` (also %-encoded) parsed. `youtube.com/clip/…` stays an `other` link by design (clip ids are not video ids). Tests: `VideoLinkParserTest`. |
| P2-9 | No periodic check for removed/private videos; dead clips stay listed. | BE `video/` (no job) |
| P2-10 ✅ fixed 2026-12-03 | `other` URL keys don't unify `twitter.com`/`x.com`, strip `igsh`/`igshid`/TikTok share params, or sort query params → duplicate videos/review groups. | BE `video/VideoLinkParser.java:27,91–112` **Fix:** twitter.com/mobile → x.com, m.facebook/m.tiktok unified; igsh/igshid/mibextid, X `s`/`ref_src`, TikTok `_r`/`_t`/`is_from_webapp`… stripped; params sorted. Existing `other` rows keep their old key (no prod data yet). Tests: `VideoLinkParserTest`. |
| P2-12 ✅ fixed 2026-12-03 | Home bab cards overflow at large text (×2.0): the card's `Column` overflows 25–59 px on 320, 360 and 412-wide phones, and on 320 the bab name isn't found on screen. Found by `test/layout_test.dart` (2026-12-03). | APP `features/abwab/abwab_screen.dart:121` (`_BabCard`, fixed-ratio grid tile). **Root cause:** `SliverGrid` with `mainAxisExtent: 128` and a one-line name. **Fix:** `_BabGrid` with content-sized cards (two per row only when each is ≥130 px × text scale wide, otherwise one), full bab name. |
| P2-13 ✅ fixed 2026-12-03 | Suggest form: a `Row` overflows 560 px to the right on a 320-wide phone at text ×1.3 with the keyboard open. Found by `test/layout_test.dart`. | APP `features/suggest/suggest_screen.dart`. **Root cause:** the bab `DropdownButtonFormField` was not `isExpanded`, so it sized to the longest bab name; also the 1000-char counter squeezed the reason error to 65–124 px, and errors were capped at one line. **Fix:** `isExpanded` + one-line selected item, time fields stack when narrow, counter only near the limit, theme `errorMaxLines`/`helperMaxLines` 10. |
| P2-11 ✅ fixed 2026-12-03 | Other admin-facing 400/409 messages are English (e.g. "clip runs past the end of the video"). Acceptable for the team; map common ones to Arabic in `messages.dart`. | APP `common/messages.dart` **Fix:** `conflictMessage` translates the known 409s (integrity, already reviewed, expired, bab has clips); call sites can give a context message (`errorMessage(e, conflict: …)`). |
| P2-14 ✅ fixed 2026-12-03 (Task 5) | Two buttons side by side (clip screen, review card, admin bab, import, dev sign-in) squeeze their labels into a few pixels on small phones at large text. | APP new `common/widgets.dart` `ButtonRow`: side by side when there is room, stacked full width otherwise. |
| P2-15 ✅ fixed 2026-12-03 (Task 5) | Review queue: the name/times row overflowed 15–55 px at ×2.0; the status chips had a fixed 52 px height and a label wider than a 320 screen. | APP `features/admin/review_screen.dart`: the row is a `Wrap`; chips grow with the text and wrap their label at screen width. |
| P2-16 ✅ fixed 2026-12-03 (Task 5) | Accept/reject dialogs overflowed with the keyboard up (reject: a 3-line field in a non-scrolling dialog). | APP `review_screen.dart`: `scrollable: true`, narrower side insets. Same for the bab and source form dialogs (`admin_babs_screen.dart`, `sources_screen.dart`), which overflowed 41–223 px with the keyboard up. |
| P2-17 ✅ fixed 2026-12-03 (Task 5) | Bab screen header: fixed 200 px; a 3-line description overflowed 4–56 px even at normal text. | APP `features/bab/bab_screen.dart`: header height measured from the real text at this width and font size. |
| P2-18 ✅ fixed 2026-12-03 (Task 5) | Admin dashboard on phones: the totals cards took the whole screen at large text (the bab list was 77 px tall, a bab could not be tapped); the bab list's trailing status pill squeezed names to ~80 px; the top bar's buttons overflowed. The wide layout overflowed with a keyboard up. | APP `features/admin/dashboard_screen.dart`: totals scroll with the list on phones, status under the name, icon-only buttons when the scaled width is small, wide layout only when there is height for it. |
| P2-19 ✅ fixed 2026-12-03 (Task 5) | Admin bab: the settings card was fixed above the clips, leaving no room on landscape at large text. | APP `features/admin/admin_bab_screen.dart`: the card is the list's header and scrolls with the clips (reorder unchanged). |
| P2-20 ✅ fixed 2026-12-03 (Task 5) | My suggestions: the status pill next to the bab name overflowed 36–76 px at ×2.0. Sources: the top bar's "مصدر جديد" overflowed 22 px. | APP `my_suggestions_screen.dart` (status wraps under the name), `sources_screen.dart` (icon button when narrow). |
| P2-21 ✅ fixed 2026-12-03 (Task 5) | Import preview: the summary and publish switch were fixed above the rows. | APP `features/admin/import/import_screen.dart`: they scroll with the rows; only the buttons stay at the bottom. |
| P2-22 (later; 2026-12-07: now two settings, `SUBUL_VIDEO_HOSTS` and `SUBUL_AUDIO_HOSTS`, kept out of `render.yaml` so the dashboard can change them, and the app reads them from `GET /link-sites`) | Allowed sites are a server setting: adding a site means editing the env var on Render and restarting, and users cannot suggest a link from a site not yet on the list. | Proposed: `allowed_sites` table + admin screen to add/remove sites; optionally let suggestions from unknown sites reach the review queue marked "new site", with an "allow this site" action. |
| P2-25 (a–c ✅ 2026-12-05; d later) | Reminders, small gaps found in QA: (a) notifications switched off later in the phone's settings were not detected; (b) the daily rotation covered only the first 100 clips of the bab; (c) the reminder settings were fetched at app start only; (d) iOS: the app delegate setup for notifications is not done (no iOS build yet, see P2-7). | APP `notifications/`: (a) `Notifier.notificationsEnabled()` (Android `areNotificationsEnabled`) checked at start, on every resume and when the reminders screen opens, after the user has answered; the banner shows only while a reminder is on (`Reminders.blocked`). (b) `Reminders.nextDailyClip` remembers the last clip's id and reads the bab page by page; a hidden last clip → the clip now in its place; an old saved position still works; "next" on the clip screen goes on into later pages. (c) `Reminders.resumed()` re-reads `/api/v1/reminders` when the last answer is older than 24 h (time saved across restarts; a failed start retries on the next resume). Tests: `reminders_test.dart`. (d) with the first iOS build. |
| P2-24 (later) | Reminder wording and times are a server setting (env vars / `application.yml`): changing them means a Render variable edit and restart, not an admin screen. The daily reminder's text is the same every day (it does not name the clip). | Proposed: an admin "التذكيرات" screen backed by a small settings table; optionally schedule a week ahead with each day's clip title. Admin push for new suggestions was dropped on purpose (Firebase setup and device tokens for one admin); revisit if the review queue starts going stale. |
| P2-23 (later) | Clips from sites other than YouTube get no title, length or thumbnail: the card shows a placeholder, the admin types every time, and an end past the video's end is not caught. | BE `video/VideoService.java` (metadata only from `YouTubeClient`). Proposed: oEmbed lookups (SoundCloud, Spotify, TikTok have public oEmbed; Facebook/Instagram need an app token). |

### Suggested task split for Tasks 2–6

1. **Contract fixes:** P0-1, P0-2 (+ contract tests with null names).
2. **Error contract:** P1-4, P2-11 (field-level `errors` for business rules).
3. **Security hardening:** P1-1, P2-1, P2-2, P2-5.
4. **Video links:** P1-2, P1-3, P1-5, P2-8, P2-10.
5. **Admin UX & scale:** P2-3, P2-4, P2-6, P2-9; P2-7 when iOS is planned.
6. **Layout:** P2-12, P2-13 ✅ (guarded by `test/layout_test.dart`); P2-14 to P2-21 ✅ (Task 5, guarded by `test/layout_screens_test.dart`).

### Remaining work, in priority order (set after Task 6)

1. **Launch prep (blocker):** `docs/manual-smoke-test.md` Part A (Google client ids, Render settings, Play Console, release build), then Part B on real phones. P2-5 done (in-server limit, 2026-12-05).
2. **P2-7 Sign in with Apple:** required before an iOS release (needs a Mac and an Apple developer account).
3. **P2-9 dead-link check:** removed or private videos stay listed; matters as the library grows.
4. **P2-3 review queue paging:** when waiting suggestions reach the hundreds.
5. **P2-22 admin-managed allowed sites:** today a server setting; also lets users suggest from new sites for review.
6. **P2-23 titles/thumbnails for non-YouTube clips.**
7. **P2-24 admin-editable reminders**; **P2-25 d** iOS notification setup (a–c done 2026-12-05).

---

## 6. Launch readiness (checked 2026-12-04)

No code blocks the release build: backend, app and scenarios are green, and the Android build compiles with the reminder plugin (compileSdk 37 now installed on the laptop). What is left is configuration and content, in this order:

| # | Item | State today | Where |
|---|---|---|---|
| 1 | **Google Web client id** in `release.json` → `GOOGLE_SERVER_CLIENT_ID` and in Render `SUBUL_GOOGLE_CLIENT_IDS` | `release.json` has it **empty** (checked): a release build would say Google sign-in is not ready | `manual-smoke-test.md` A1, A5 |
| 2 | **Android OAuth client**: package `app.subul.subul` + upload-key SHA-1 (`upload-key-fingerprints.txt`) and debug SHA-1; after the first upload, Play's app-signing SHA-1 | not created | A1 |
| 3 | **Render service and variables**: the service itself, then DB (Neon), `SUBUL_ADMIN_EMAILS`, `SUBUL_CONTACT_EMAIL`, `YOUTUBE_API_KEY`, Google ids; reminder variables optional | **Blocker (checked 2026-12-04 18:1x):** `https://subul-api.onrender.com/actuator/health` and `/api/v1/babs` answer `404 Not Found` with header `x-render-routing: no-server`, meaning Render has no running service at that address (Blueprint not created yet, service suspended, or a different service name). `release.json` and the privacy link point there. Variables cannot be checked until it is up | A2, doc 09 |
| 4 | **Push the reminders commit** (`git-save.bat`) so Render serves `/api/v1/reminders` and the count | ✅ pushed 2026-12-05 (`2ef9449` / `62e7a94`), with GitHub Actions CI | — |
| 5 | **P2-5 decision**: custom domain behind Cloudflare (one free rate-limit rule on `/api/v1/auth/*`) or a small in-server limit. If it is the domain, decide **before the first closed-test build**: the base URL is built into the app | ✅ decided and done 2026-12-05: in-server limit (P2-5); `onrender.com` stays the address | A3 |
| 6 | **Version**: `pubspec.yaml` raised to `0.2.0+2`; `build-release.bat` writes `dist\subul-0.2.0-build2.aab`. The old `dist\subul-0.1.0-build1.aab` predates Tasks 3–7 and the reminders: delete it, never upload it | ✅ version set; build after 1–3 | A5 |
| 7 | **Play Console**: confirm the app id (permanent at first upload), closed test with 12 testers for 14 days, listing, Data safety (reminders add nothing: no push, no device ids), contact email | not started | A4 |
| 8 | **Content**: publish the abwab, and a bab with the address `tazkiya` (تزكية النفس) with clips, the daily reminder's target | not in the seed | `manual-smoke-test.md` §7 |
| 9 | **Device run** of Part B, including §7 on the **release** build (R8 shrinking is on there; reminders must still fire and open the right screen) | after 1–8 | Part B |

Later, not launch blockers: P2-7 (Apple sign-in, iOS), P2-9, P2-3, P2-22, P2-23, P2-24, P2-25 d (iOS).

