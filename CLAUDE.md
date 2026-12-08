# LMS demo: handoff to Claude Code

Put this file in the root of a new repo as `CLAUDE.md`. Run Claude Code from the repo root and work through the phases in order. Use plan mode at the start of each phase and commit at the end of each one.

## Goal

Build a 3-minute working demo of an offline-first learning app for Class IX students on low-cost Android phones. It must show:

1. Three phones in airplane mode: one teacher phone and two shared student phones.
2. Students sign in by scanning printed QR cards. Each student sees only their own data.
3. A timed 5-question quiz that survives the app being force-closed and resumes on the same question.
4. Results moving to the teacher phone over Nearby Connections with no internet, with a local-hotspot fallback.
5. Daily practice that adapts to answers on the device, with a three-level hint ladder.
6. The teacher phone syncing over a slow connection, and a web dashboard showing class mastery by topic.
7. Bengali and English on every screen.

This is a demo, not production. Keep the code clean, but skip real roster sync, consent, SMS and admin consoles.

## Hard rules

- Show a "Sample content" banner on every screen.
- Never use the names "Grey Platforms", the end client or any state department in code, content or UI. Call the product "Practice Pal".
- Must run smoothly on an Android 9 phone with 2 GB RAM. Keep the APK under 30 MB.
- No secrets in the repo.

## Stack (fixed)

| Layer | Choice |
| --- | --- |
| Android app | Kotlin, Jetpack Compose, min SDK 28, single app module plus a pure-Kotlin `engine` module |
| Local storage | Room with SQLCipher (`net.zetetic:sqlcipher-android`); one database file per signed-in student |
| QR scanning | CameraX + ML Kit barcode scanning (bundled model) |
| Classroom hub | Google Nearby Connections (`P2P_STAR`, teacher = advertiser); fallback: teacher starts a local-only hotspot and runs a tiny HTTP server (Ktor server CIO) |
| Server | Node.js 20, TypeScript, Fastify, PostgreSQL 16 |
| Web dashboard | React 18 + Vite + TypeScript, i18next |
| Fonts | Noto Sans Bengali bundled in the app |

## Repo layout

```
android/app        Compose UI, Room, Nearby, sync
android/engine     pure Kotlin: learner model, item selection, scoring (unit-tested, no Android imports)
server/            Fastify sync API + Postgres
web/               teacher and class dashboard
content/           items and hints as JSON, Bengali and English
docs/DEMO.md       run steps and demo script
```

## Content (content/items.json)

- 20 Class IX Mathematics items across 4 topics: linear equations in one variable, polynomials, coordinate geometry basics and number systems.
- Each item has: `id`, `topic`, `outcome`, `difficulty` (-2 to +2), `type` (mcq or numeric), `stem` {bn, en}, `options` {bn, en}, `answer`, `solution` {bn, en} and, for 3 items, `hints` [{bn, en} × 3]: prompt to rethink, concept reminder, worked step.
- Claude Code drafts the content. **A native Bengali reader must check every Bengali string before recording.** Mark unchecked items with `"bn_checked": false` and show a small dot in debug builds.

## Learner model (engine module, implement exactly, with unit tests)

- Bayesian Knowledge Tracing per topic. Defaults: p(L0) = 0.3, p(T) = 0.15, p(S) = 0.1, p(G) = 0.25 (0.0 for numeric items). Update after every answer.
- A correct answer after using any hint is treated as weaker evidence: apply the update with p(G) raised to 0.5 for that response.
- Next item: choose the topic with the lowest mastery below 0.95, then pick the unseen item whose difficulty is closest to `2 × mastery − 1`. If the class has pinned a topic, use only that topic.
- Spaced revision: a mastered topic returns after 2, 5, 12 and 30 days, and sooner after an error. Use an injectable clock so tests can control time.
- `explain(studentId)` returns a plain sentence saying why the next item was picked.

Write tests for each update rule, for hint-weakened evidence, for item selection and for revision timing.

## Phases

### Phase 0: scaffold

Gradle project with `app` and `engine` modules, the server with docker-compose (Postgres), the web app, and a root `Makefile`: `make server`, `make web`, `make test`, `make apk`.

**Check:** the empty app installs on a phone, and `GET /health` returns ok.

### Phase 1: content and engine

Load `content/items.json` into the app assets. Build the engine module and its tests.

**Check:** `./gradlew :engine:test` passes.

### Phase 2: sign-in and shared-device mode

- Student QR card format: a signed token holding `studentId`, `classId` and the display name. A script in `content/cards.py` prints a 2-card A4 PDF.
- The app starts in "Shared device" mode: scan a QR card and that student's encrypted database opens. "Done" or 2 minutes idle signs the student out and closes the database.
- Teacher mode is a separate entry with a PIN.

**Check:** two students on one phone in turn; neither can see the other's attempts.

### Phase 3: quiz with auto-save and resume

- The teacher creates a 5-question timed quiz (10 minutes) from the item list.
- Every answer is written to Room immediately. On launch, any open attempt resumes on its current question with the remaining time.
- Seal the attempt on submit. Use a monotonic clock (`SystemClock.elapsedRealtime`) plus the teacher-issued start time, so changing the device clock doesn't extend the timer.

**Check:** force-close in the middle of a quiz, reopen it and it resumes on the same question. Changing the system time has no effect.

### Phase 4: classroom hub

- The teacher phone advertises a session over Nearby Connections. Student phones discover it and join.
- The teacher pushes the quiz definition. Students send results back on submit. The teacher view shows a live list of who has submitted, with scores.
- Fallback: if Nearby fails within 10 seconds, the teacher phone shows a hotspot QR, and students join over Wi-Fi to the Ktor server.

**Check:** all three phones in airplane mode with only Bluetooth and Wi-Fi on; results reach the teacher phone.

### Phase 5: practice, hints, language

- "Today's practice": 5 items chosen by the engine, feedback after each one, and a worked solution.
- On a wrong answer, show "Need a hint?" and climb the hint ladder one step at a time. The full solution appears only after all three hints.
- Progress screen: topics mastered or in progress. No ranking.
- A language switch (বাংলা / English) applies to the UI and content. Check Bengali rendering on the 2 GB phone.

### Phase 6: sync and dashboard

- An outbox on the teacher phone holds attempts and practice events. It syncs to `POST /sync` in 32 KB gzip chunks, resumable by chunk index. Show the last synced time and the number of items waiting.
- Server: store events, and compute mastery by topic per class (replay the same BKT; share the parameters through a JSON file).
- Web dashboard: class mastery by topic as bars, submissions per quiz, and a "last synced" timestamp. Bengali and English.

**Check:** throttle the teacher phone's network to about 50 kbps, using a laptop hotspot with `tc` or the macOS Network Link Conditioner. Sync completes and the dashboard updates.

### Phase 7: package

- Release APK under 30 MB, signed with a demo key. Install it on the three test phones.
- Deploy the server and dashboard on one EC2 instance in AWS Mumbai under Foxus's own account, with HTTPS via Caddy at a subdomain such as `lms-demo.stardewlabs.com`.

## Definition of done

The 3-minute script runs end to end without edits, with a timer on screen:

1. Three phones on the table, all in airplane mode. The teacher starts a quiz.
2. Two students scan their QR cards and start answering, one in Bengali and one in English.
3. One app is force-closed mid-quiz, reopened, and continues on the same question.
4. Results arrive on the teacher phone over Nearby, still with no internet.
5. A student practises: a wrong answer brings up the hint ladder, and the next item gets easier.
6. The teacher phone joins a throttled network, syncs, and the dashboard updates.

## Working notes for Claude Code

- Ask before adding any dependency not listed above.
- Keep the `engine` module free of Android imports so it can be tested on the JVM.
- Write `docs/DEMO.md` with run steps, the device setup and the demo script.
