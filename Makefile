# Practice Pal demo. Run `make help` for the targets.
SHELL := /bin/bash
.DEFAULT_GOAL := help

# Local-only demo database from server/docker-compose.yml. Override for other setups.
DATABASE_URL ?= postgres://practicepal:practicepal-local@127.0.0.1:5432/practicepal
PORT ?= 8080
# The phone's sync token, from the git-ignored file the Android build generates (or set SYNC_TOKEN).
SYNC_TOKEN ?= $(shell sed -n 's/^syncToken=//p' android/demo-secrets.properties 2>/dev/null)
APK := android/app/build/outputs/apk/release/app-release.apk
APK_LIMIT_BYTES := 31457280

.PHONY: help server web test check-names test-content test-engine test-app test-server test-web sync-test demo-keystore apk apk-debug

help:
	@echo "make server   start Postgres (docker compose) and the API on :$(PORT)"
	@echo "make web      start the dashboard dev server on :5173 (proxies /api to the API)"
	@echo "make test     name guard, content checks, engine and app unit tests, server tests, web typecheck"
	@echo "make sync-test  send the phone's real sync code through a 50 kbit/s proxy to a running server"
	@echo "make demo-keystore  create the git-ignored demo signing key (once)"
	@echo "make apk      build the release APK signed with the demo key and check it is under 30 MB"

server: server/node_modules
	cd server && docker compose up -d --wait db
	@[ -n "$(SYNC_TOKEN)" ] || echo "Note: no SYNC_TOKEN yet; build the app once (make apk-debug) so the phone and server share one."
	cd server && DATABASE_URL="$(DATABASE_URL)" SYNC_TOKEN="$(SYNC_TOKEN)" PORT=$(PORT) npm run dev

web: web/node_modules
	cd web && npm run dev

server/node_modules: server/package-lock.json
	cd server && npm ci
	@touch $@

web/node_modules: web/package-lock.json
	cd web && npm ci
	@touch $@

test: check-names test-content test-engine test-app test-server test-web
	@echo "All checks passed."

check-names:
	@scripts/check-names.sh

test-content:
	python3 content/validate.py
	python3 content/make_bkt_vectors.py --check

test-engine:
	cd android && ./gradlew :engine:test --console=plain

test-app:
	cd android && ./gradlew :app:testDebugUnitTest --console=plain

# Database tests run when TEST_DATABASE_URL points at a scratch database (they drop its tables).
test-server: server/node_modules
	cd server && npm test

sync-test:
	SYNC_TOKEN="$(SYNC_TOKEN)" SERVER=http://127.0.0.1:$(PORT) scripts/sync-throttle-test.sh

test-web: web/node_modules
	cd web && npm run typecheck

demo-keystore:
	scripts/make-demo-keystore.sh

apk:
	@[ -f android/keystore.properties ] || echo "Note: no demo key yet (make demo-keystore); signing with the debug key."
	cd android && ./gradlew :app:assembleRelease --console=plain
	@size=$$(stat -c %s $(APK) 2>/dev/null || stat -f %z $(APK)); \
	  echo "$(APK): $$((size / 1024)) KB"; \
	  if [ $$size -gt $(APK_LIMIT_BYTES) ]; then echo "APK is over the 30 MB limit"; exit 1; fi

apk-debug:
	cd android && ./gradlew :app:assembleDebug --console=plain
