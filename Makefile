# Practice Pal demo. Run `make help` for the targets.
SHELL := /bin/bash
.DEFAULT_GOAL := help

# Local-only demo database from server/docker-compose.yml. Override for other setups.
DATABASE_URL ?= postgres://practicepal:practicepal-local@127.0.0.1:5432/practicepal
PORT ?= 8080
APK := android/app/build/outputs/apk/release/app-release.apk
APK_LIMIT_BYTES := 31457280

.PHONY: help server web test check-names test-content test-engine test-server test-web apk apk-debug

help:
	@echo "make server   start Postgres (docker compose) and the API on :$(PORT)"
	@echo "make web      start the dashboard dev server on :5173 (proxies /api to the API)"
	@echo "make test     name guard, content checks, engine unit tests, server tests, web typecheck"
	@echo "make apk      build the release APK and check it is under 30 MB"

server: server/node_modules
	cd server && docker compose up -d --wait db
	cd server && DATABASE_URL="$(DATABASE_URL)" PORT=$(PORT) npm run dev

web: web/node_modules
	cd web && npm run dev

server/node_modules: server/package-lock.json
	cd server && npm ci
	@touch $@

web/node_modules: web/package-lock.json
	cd web && npm ci
	@touch $@

test: check-names test-content test-engine test-server test-web
	@echo "All checks passed."

check-names:
	@scripts/check-names.sh

test-content:
	python3 content/validate.py

test-engine:
	cd android && ./gradlew :engine:test --console=plain

test-server: server/node_modules
	cd server && npm test

test-web: web/node_modules
	cd web && npm run typecheck

apk:
	cd android && ./gradlew :app:assembleRelease --console=plain
	@size=$$(stat -c %s $(APK) 2>/dev/null || stat -f %z $(APK)); \
	  echo "$(APK): $$((size / 1024)) KB"; \
	  if [ $$size -gt $(APK_LIMIT_BYTES) ]; then echo "APK is over the 30 MB limit"; exit 1; fi

apk-debug:
	cd android && ./gradlew :app:assembleDebug --console=plain
