# Practice Pal demo: run steps, device setup and script

Status: all phases (0–7) are built. Everything except the parts that need real phones, radios and
AWS has been run here; see "What has and hasn't been checked" at the end.

## 1. Prerequisites

| Tool | Version | Used for |
| --- | --- | --- |
| JDK | 17 or newer (21 tested) | Android build, engine tests |
| Android SDK | platform 36, build-tools 36.0.0 | `make apk`. Set `ANDROID_HOME`, or put `sdk.dir=...` in `android/local.properties` |
| Node.js | 20.19 or newer | server and dashboard |
| Docker | with Compose v2 | Postgres 16 for `make server` |
| Python | 3.10 or newer | content checks, QR card PDFs |

The Gradle wrapper (`android/gradlew`) downloads Gradle 8.14.3 itself.

## 2. Run steps

```bash
make test           # name guard, content checks, engine + app unit tests, server tests, web typecheck
make apk-debug      # first build: also writes the git-ignored android/demo-secrets.properties
make server         # Postgres in Docker + API on http://localhost:8080 (GET /health)
make web            # dashboard on http://localhost:5173, proxies /api to the API
make sync-test      # the phone's real sync code through a 50 kbit/s proxy to the running server
make demo-keystore  # once: the git-ignored demo signing key
make apk            # release APK signed with the demo key, fails if over 30 MB
python3 content/cards.py   # the two student QR cards as an A4 PDF in content/cards/
```

`make test` runs the app's Robolectric tests. If Robolectric cannot download its Android jars
(offline or behind a proxy), put them in a folder and set `ROBOLECTRIC_DEPS_DIR` to it.

The first Android build generates `android/demo-secrets.properties` (git-ignored): the HMAC key the
QR cards are signed with, the sync token the phone and server share, and an optional `serverUrl`.
Build the APK, print the cards and start the server from the same checkout so they all match. To
point the phones at the deployed server, see [DEPLOY.md](DEPLOY.md).

Install on a phone connected over USB:

```bash
adb install -r android/app/build/outputs/apk/release/app-release.apk
```

Without Docker, point the server at any Postgres 16:

```bash
make server DATABASE_URL=postgres://user@127.0.0.1:5432/practicepal
```

(`make server` still calls `docker compose`; run `cd server && DATABASE_URL=... npm run dev` to skip it.)

### Editing content

`content/items.json` is generated from `content/build_items.py`. Edit the Python file, then run:

```bash
python3 content/build_items.py
python3 content/validate.py
```

Every Bengali string is a draft (`"bn_checked": false`); debug builds show an orange dot on those items.
After a native Bengali reader has checked an item, set `bn_checked` to `True` for it in `build_items.py`.

## 3. Device setup

Three phones, Android 9 or newer, one with 2 GB RAM for the performance check.

| Phone | Role | Setup |
| --- | --- | --- |
| A | Teacher | App installed; teacher PIN set on first entry to Teacher mode |
| B | Shared student phone | App installed; language left on the device default |
| C | Shared student phone | App installed |

Before the demo:

1. Charge all three phones, set screen timeout to 10 minutes and turn on Do Not Disturb.
2. Airplane mode on, then turn Bluetooth and Wi-Fi back on (Nearby needs them; no internet). Grant the
   Nearby permissions on first launch; on Android 9–11 Nearby also needs Location turned on.
3. Print the two student QR cards: `python3 content/cards.py`.
4. Teacher phone: Teacher mode → set the sync server address (the laptop's address on the hotspot, e.g.
   `http://192.168.43.10:8080`, or the deployed `https://<domain>/api`).
5. Laptop: `make server` and `make web`, dashboard open in a browser. For the slow-sync step, the laptop
   shares a hotspot throttled to about 50 kbps (`tc` on Linux, Network Link Conditioner on macOS).
6. Start an on-screen timer for the 3 minutes.

If Nearby has not connected a student phone within 10 seconds, the teacher phone also starts a
local-only hotspot and shows a QR code; students scan it from the waiting screen and join over Wi-Fi.

## 4. Demo script (3 minutes)

| Time | Step | Shows |
| --- | --- | --- |
| 0:00 | Three phones on the table, all in airplane mode. The teacher starts a 5-question, 10-minute quiz. | Offline-first |
| 0:20 | Two students scan their QR cards and start answering, one in Bengali, one in English. | Shared-device sign-in, both languages |
| 0:50 | Force-close one student app mid-quiz, reopen it: it resumes on the same question with the same time left. | Auto-save and resume |
| 1:20 | Both submit; results appear on the teacher phone over Nearby, still with no internet. | Classroom hub |
| 1:50 | A student practises: a wrong answer brings up "Need a hint?" and the hint ladder; the next item is easier. | Adaptive practice |
| 2:30 | The teacher phone joins the throttled hotspot and syncs; the dashboard's mastery bars update. | Slow-network sync |
| 3:00 | End. | |

For the practice step to land on the hint ladder, the quiz should leave linear equations out (the
rendered video uses po-03, cg-03, ns-03, po-02, ns-02) or the student should be one who hasn't seen it.

### Why "the next item is easier" (step at 1:50)

From a fresh start every topic has mastery 0.30, so the target difficulty is 2 × 0.30 − 1 = −0.4 and
the first item is le-03 (linear equations, difficulty 0, the one with a hint ladder). It is a numeric
item, so p(G) = 0: a wrong answer drops the topic to about 0.18, giving a target of −0.63, so the next
item is le-02 with difficulty −1. Taking hints and then viewing the solution records nothing more; a
correct retry after a hint would be recorded as weaker evidence (p(G) = 0.5). The engine's `explain()` sentence says this in plain words.


## 5. Rendered demo video

`scripts/demo-video/make-video.sh` renders a narrated walkthrough of the script above (about 2:50). The phone screens come from `DemoFramesTest`, which drives the real app code: the
quiz goes through the hub protocol (in process, no radio), cards are signed and verified, Rahul's quiz
controller is thrown away and rebuilt from the database, practice runs the learner model, and the
teacher phone syncs to the running server through a 50 kbit/s proxy. The dashboard frames are
screenshots of the running web app. Narration is Piper TTS. It is not a recording of real phones;
record the real run (for example with a screen recorder plus a camera on the table) for that.

```bash
PIPER=/path/to/piper VOICE=/path/to/en_US-lessac-medium.onnx \
  DATABASE_URL=postgres://...dev... scripts/demo-video/make-video.sh
```

It empties the events tables of `DATABASE_URL` first, so use a development database.

The shipped cut uses an Indian male voice instead of Piper: Kokoro's `hm_omega` voice reading English
with British-English phonemes, recorded with `scripts/demo-video/kokoro_narration.py` and passed to
`compose.py --audio-dir`. Both are open-source and run on a CPU.

## 6. What has and hasn't been checked

Checked in development: `make test` (engine, app Robolectric tests including screenshots, server
tests against Postgres 16, web typecheck), the 30 MB APK limit (release APK about 15 MB, signed with the
demo key), sync at 50 kbit/s with 300 ms latency, and the Caddy routing in `deploy/`.

Not checked, because it needs hardware or accounts: the app on real phones (including the 2 GB Android 9
phone and Bengali rendering there), Nearby Connections and the hotspot fallback over real radios, the
camera QR scan, the Docker image builds, and the EC2/DNS/HTTPS deployment. Run the device setup above
once before recording.
