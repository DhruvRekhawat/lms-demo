# Practice Pal demo: run steps, device setup and script

Status: Phases 0 and 1 are done (scaffold, content, learner engine). Sections marked
_(Phase n)_ describe steps that work once that phase lands.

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
make test      # name guard, content checks, engine unit tests, server tests, web typecheck
make server    # Postgres in Docker + API on http://localhost:8080 (GET /health)
make web       # dashboard on http://localhost:5173, proxies /api to the API
make apk       # release APK, fails if over 30 MB
```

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
| A | Teacher | App installed; teacher PIN set _(Phase 2)_ |
| B | Shared student phone | App installed; language left on the device default |
| C | Shared student phone | App installed |

Before the demo:

1. Charge all three phones, set screen timeout to 10 minutes and turn on Do Not Disturb.
2. Airplane mode on, then turn Bluetooth and Wi-Fi back on (Nearby needs them; no internet) _(Phase 4)_.
3. Print the two student QR cards: `python3 content/cards.py` _(Phase 2)_.
4. Laptop: `make server` and `make web`, dashboard open in a browser. For the slow-sync step, the laptop
   shares a hotspot throttled to about 50 kbps (`tc` on Linux, Network Link Conditioner on macOS) _(Phase 6)_.
5. Start an on-screen timer for the 3 minutes.

## 4. Demo script (3 minutes)

| Time | Step | Shows |
| --- | --- | --- |
| 0:00 | Three phones on the table, all in airplane mode. The teacher starts a 5-question, 10-minute quiz. | Offline-first _(Phases 3–4)_ |
| 0:20 | Two students scan their QR cards and start answering, one in Bengali, one in English. | Shared-device sign-in, both languages _(Phases 2, 5)_ |
| 0:50 | Force-close one student app mid-quiz, reopen it: it resumes on the same question with the same time left. | Auto-save and resume _(Phase 3)_ |
| 1:20 | Both submit; results appear on the teacher phone over Nearby, still with no internet. | Classroom hub _(Phase 4)_ |
| 1:50 | A student practises: a wrong answer brings up "Need a hint?" and the hint ladder; the next item is easier. | Adaptive practice _(Phase 5)_ |
| 2:30 | The teacher phone joins the throttled hotspot and syncs; the dashboard's mastery bars update. | Slow-network sync _(Phase 6)_ |
| 3:00 | End. | |

### Why "the next item is easier" (step at 1:50)

From a fresh start every topic has mastery 0.30, so the target difficulty is 2 × 0.30 − 1 = −0.4 and
the first item is le-03 (linear equations, difficulty 0, the one with a hint ladder). It is a numeric
item, so p(G) = 0: a wrong answer drops the topic to about 0.18, giving a target of −0.63, so the next
item is le-02 with difficulty −1. Taking hints and then viewing the solution records nothing more; a
correct retry after a hint would be recorded as weaker evidence (p(G) = 0.5). The engine's `explain()` sentence says this in plain words.
