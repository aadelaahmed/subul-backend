# Subul — Manual device smoke test

Run before every store release, on real phones. Automated checks (`check-all.bat`) must already be green.
Tick each box; anything that fails becomes an item in `qa-contract-audit.md`.

## 0. Setup

| What | How |
|---|---|
| Android, against your laptop | `start-demo.bat` (backend + demo data), then `flutter run` on the phone or emulator. The emulator reaches the laptop at `10.0.2.2:8080`; a real phone needs the laptop's IP on the same Wi-Fi (`--dart-define=API_BASE_URL=http://<ip>:8080`). |
| Android, release build | `build-release.bat` → upload `dist\subul-<version>.aab` to Play Console › Internal testing, install from the testing link (an .aab cannot be installed directly). Uses `release.json`: real server, `DEV_LOGIN=false`. |
| iOS | Simulator or a device needs a Mac with Xcode (`flutter run -d ios`). Not possible from Windows; skip or borrow a Mac. |
| Phones to cover | One small Android (≈5″), one large; Android 10+ and the newest. Font size: default, then the largest. |
| Accounts | One normal Google account, one admin (its email in `SUBUL_ADMIN_EMAILS`). |

## 1. First launch and browsing (no account)

- [ ] App opens in Arabic, right to left, with the app's fonts (no boxes/tofu).
- [ ] Home shows the published abwab; pull down refreshes.
- [ ] Airplane mode → open the app: an Arabic "check your connection" message and **إعادة المحاولة**; turn the network on, retry loads.
- [ ] Open a bab: header, description, clip cards; scroll to the end loads every clip once.
- [ ] Open a clip: title, source, time range, summary; **المقطع التالي** goes through the bab and says when it is the last one.
- [ ] Android back / iOS swipe back returns to the previous screen with the list where it was.

## 2. Real links: opening the video (the part tests cannot do)

Use real lessons from your channels (e.g. بودكاست وعي). Add one clip per row from the admin clip editor, starting at a known minute (e.g. 41:05), then open it as a user.

| Link form | Expected when opened |
|---|---|
| YouTube `youtube.com/watch?v=…&t=…`, `youtu.be/…?t=…` | YouTube app (or browser) **at 41:05**; button says "شاهد من الدقيقة 41:05" |
| YouTube Shorts `youtube.com/shorts/…` | Opens the short. Check whether the start minute is kept (Shorts may ignore it) |
| YouTube Music `music.youtube.com/watch?v=…` | Opens in YouTube at 41:05 (not the Music app; accepted) |
| SoundCloud `soundcloud.com/…` | SoundCloud app/browser at 41:05 |
| Facebook `facebook.com/watch/?v=…`, `fb.watch/…`, `web.facebook.com/…` | Facebook opens the video **from the beginning**; button says "شاهد الفيديو" and the note says go to 41:05 |
| Instagram reel, TikTok, Spotify episode | Same as Facebook: opens at the beginning, note shows the minute |
| Vimeo, any other site, plain text | **Refused**: under the link field "الرابط غير مقبول…" (suggest form and clip editor), nothing saved |

For each accepted row:
- [ ] The right app opens (or the browser when the app is not installed).
- [ ] Coming back (back button / app switcher) returns to the same clip screen, nothing reloaded or lost.
- [ ] With the other app missing, the browser opens; with no browser at all the app says "تعذّر فتح الفيديو."

## 3. Account

- [ ] **المتابعة بحساب Google** → account picker → signed in; name shown under حسابي. Cancel the picker: nothing changes.
- [ ] Release build: no "دخول تجريبي" buttons anywhere.
- [ ] Sign out, sign in again: the picker shows again.
- [ ] **حذف الحساب** asks first; confirm → signed out with "حُذف حسابك."; signing in again creates a fresh account.

## 4. Suggesting (normal user)

- [ ] Open a bab → **اقترح مقطعًا لهذا الباب** → form with that bab chosen.
- [ ] Paste a YouTube link with `?t=125`: the helper says the start was found (2:05).
- [ ] Keyboard open on the small phone at the largest font: every field and **أرسل الاقتراح** can be reached by scrolling; nothing hidden behind the keyboard.
- [ ] Short reason → Arabic message under the reason, nothing sent. A Vimeo link → refused under the link field.
- [ ] Send → success message; **اقتراحاتي** shows it as "قيد المراجعة" with the days left.

## 5. Admin (admin account; phone, then tablet or the web build on the laptop)

- [ ] حسابي › **لوحة التحكم**: totals, abwab with منشور/مخفي. Largest font: totals scroll with the list.
- [ ] **باب جديد**: a bad address is refused under the field; save → listed.
- [ ] Open a bab → **أضف مقطعًا** → paste a YouTube link → **جلب** shows title and length; times from the link; save.
- [ ] Drag clips into a new order (long-press on the phone); the user side shows the same order.
- [ ] Publish/hide a bab with the switch; the user side follows after a refresh.
- [ ] حسابي › **مراجعة الاقتراحات**: the suggestion from step 4 is there; **قبول** with a title → the clip appears in the bab for users; the suggester sees "قُبل". **رفض** with a note → they see the note.
- [ ] Sources: add one with a channel link, give a clip that source, delete the source → the clip stays, without a source name.
- [ ] Import (laptop web build is easiest): copy 3 rows from Google Sheets (one with an unknown bab) → preview says 2 ready, 1 with a problem → import → the 2 clips are in their abwab.

## 6. Device conditions

- [ ] Rotate on the clip, suggest and editor screens: no overflow stripes, typed text kept.
- [ ] Largest font + smallest phone on every screen above: no yellow/black overflow stripes, no cut-off buttons.
- [ ] App in the background for 10+ minutes, then back: still signed in, the screen still works (pull to refresh).
- [ ] Slow network (Developer options or a weak signal): spinners show, no double submissions when tapping twice.

## 7. Release configuration (before publishing)

- [ ] Render: `SPRING_PROFILES_ACTIVE` without `dev`; `SUBUL_JWT_SECRET` long and random; `SUBUL_API_DOCS_ENABLED=false`; `SUBUL_GOOGLE_CLIENT_IDS` set; `SUBUL_ADMIN_EMAILS` set; `SUBUL_VIDEO_HOSTS` as decided (default list if unset).
- [ ] `https://<server>/privacy` and `/delete-account` open on the phone (store listing links).
- [ ] App built with the real `API_BASE_URL` and `DEV_LOGIN=false`; version number raised.
