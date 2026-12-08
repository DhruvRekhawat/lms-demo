# Practice Pal

A demo of an offline-first practice app for Class IX Mathematics on low-cost Android phones, with a
classroom hub over Nearby Connections, a sync server and a class dashboard. All content is sample content.

All phases of the brief are built: QR-card sign-in on shared phones with one encrypted database per
student, a timed quiz that survives a force-close, the Nearby hub with a hotspot fallback, adaptive
practice with a hint ladder, chunked resumable sync, the class dashboard, a signed release APK (about
15 MB) and a deploy kit for one EC2 instance behind Caddy ([docs/DEPLOY.md](docs/DEPLOY.md)).

The brief is in [CLAUDE.md](CLAUDE.md); run steps and the demo script are in [docs/DEMO.md](docs/DEMO.md).

```
android/app        Compose UI (minSdk 28); loads content/items.json from assets
android/engine     pure Kotlin learner model: BKT, item selection, spaced revision, scoring
server/            Fastify + Postgres sync API
web/               React + Vite dashboard (Bengali and English)
content/           items, hints and shared BKT parameters
deploy/            Docker Compose + Caddy for the server and dashboard
scripts/           name guard, signing key, 50 kbit/s throttle proxy, demo-video pipeline
```

## Learner engine

`PracticeEngine` in `android/engine` implements the brief's model. The defaults are in `BktParams.kt` and in
`content/bkt_params.json`, which the server will use; a unit test keeps them equal. Where the brief leaves
room, the engine:

- serves a mastered topic that is due for revision before the lowest-mastery topic,
- restarts a topic's revision ladder (2, 5, 12, 30 days) after any error in it,
- reuses the closest-difficulty item once every item in a topic has been seen, never the one just answered,
- serves the topic due soonest as an early review when every candidate topic is mastered.

Note that with p(G) = 0 for numeric items, one unaided correct numeric answer sets that topic's mastery to 1.0.
That follows from the parameters as given.
