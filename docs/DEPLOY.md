# Deploying the server and dashboard

One small EC2 instance in AWS Mumbai (`ap-south-1`) runs three containers from
[`deploy/docker-compose.yml`](../deploy/docker-compose.yml):

| Container | What it does |
| --- | --- |
| `db` | PostgreSQL 16, data in a Docker volume |
| `api` | The Fastify sync API (`server/`), with the shared `content/` files |
| `web` | Caddy: HTTPS (Let's Encrypt), the built dashboard, and `/api/*` → `api:8080` |

The teacher phone syncs to `https://<domain>/api` and the dashboard is at `https://<domain>/`.

## 1. Create the instance

In the AWS console, in your own account, with the region set to **Asia Pacific (Mumbai) ap-south-1**:

1. **Launch an instance:**
   - Image: Ubuntu Server 24.04 LTS (x86_64).
   - Type: `t3.small` (2 GB RAM is plenty).
   - Storage: 20 GB gp3.
   - Key pair: one you hold.
2. **Security group:**
   - SSH (22) from your own IP only.
   - HTTP (80) and HTTPS (443) from anywhere. Caddy needs port 80 for the certificate challenge and for redirects.
3. **Allocate an Elastic IP** and associate it with the instance, so the address survives restarts.

## 2. Point the subdomain at it

At the DNS provider for your domain, add an **A record** for the subdomain (for example
`lms-demo.stardewlabs.com`) pointing at the Elastic IP. Wait until
`dig +short lms-demo.stardewlabs.com` returns that IP. Caddy cannot get a certificate before then.

## 3. Install Docker and start the stack

```bash
ssh ubuntu@<elastic-ip>
```

```bash
sudo apt-get update && sudo apt-get install -y docker.io docker-compose-v2 git
```

```bash
sudo usermod -aG docker ubuntu && exit
```

Log in again so the group change applies, then:

```bash
git clone https://github.com/DhruvRekhawat/lms-demo.git && cd lms-demo
```

```bash
cp deploy/.env.example deploy/.env && chmod 600 deploy/.env && nano deploy/.env
```

Fill in `deploy/.env`:

- `DOMAIN`: the subdomain from step 2.
- `POSTGRES_PASSWORD`: a long random string, for example from `openssl rand -hex 24`.
- `SYNC_TOKEN`: the value of `syncToken` in `android/demo-secrets.properties` on the machine
  that built the APK. The phone and the server must share it. That file is git-ignored, so copy
  the value across by hand, and never commit it.

Then build and start:

```bash
docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build
```

Check it:

```bash
curl https://lms-demo.stardewlabs.com/api/health
```

That should return `{"status":"ok","db":"ok"}`. Opening `https://lms-demo.stardewlabs.com/` should
show the dashboard with the "Sample content" banner.

## 4. Point the teacher phone at it

Either:

- In teacher mode, under **Class dashboard sync**, set the server address to
  `https://lms-demo.stardewlabs.com/api` and tap **Sync now**. The address is remembered.
- Or build the APK with the address as the default:
  `PRACTICEPAL_SERVERURL=https://lms-demo.stardewlabs.com/api make apk`.

## Day to day

| Task | Command (from `lms-demo/` on the server) |
| --- | --- |
| Logs | `docker compose -f deploy/docker-compose.yml logs -f api` |
| Update after a `git pull` | `docker compose -f deploy/docker-compose.yml --env-file deploy/.env up -d --build` |
| Back up the database | `docker compose -f deploy/docker-compose.yml exec db pg_dump -U practicepal practicepal > backup.sql` |
| Clear the demo data | `docker compose -f deploy/docker-compose.yml exec db psql -U practicepal -c "TRUNCATE events, sync_batches CASCADE"` |
| Stop everything | `docker compose -f deploy/docker-compose.yml down` (add `-v` to delete the data too) |

## What was and was not verified

Verified in the build environment:

- The compose file validates.
- The Caddyfile validates with Caddy 2.10.
- The Caddyfile's routing was run locally against the real API and the built dashboard:
  - `/api` is stripped before reaching the API.
  - The dashboard serves its own routes.
  - Oversized bodies are refused.
- The phone's sync code completed a sync through that Caddy route.

Not verified, because there was no Docker daemon or AWS access:

- Building the images.
- The EC2 instance, DNS and Let's Encrypt.

Run step 3's health check after deploying.

## Security notes for a demo

- **Sync:** needs the bearer token, compared in constant time. Each chunk is at most 32 KB,
  and each batch is checksummed and size-limited.
- **Dashboard and `/api/dashboard`:** readable without a login. They show only class-level
  aggregates and quiz titles from sample content. Add authentication before using real student data.
- **Secrets:** the database password and sync token live only in `deploy/.env` on the server,
  which is git-ignored.
