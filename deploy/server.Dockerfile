# The sync API. Build from the repo root: it needs content/ for the shared BKT parameters.
FROM node:20-alpine AS build
WORKDIR /app/server
COPY server/package.json server/package-lock.json ./
RUN npm ci
COPY server/tsconfig.json ./
COPY server/src ./src
COPY server/test ./test
RUN npx tsc -p tsconfig.json && npm prune --omit=dev

FROM node:20-alpine
ENV NODE_ENV=production PORT=8080 HOST=0.0.0.0 CONTENT_DIR=/app/content
WORKDIR /app/server
COPY --from=build /app/server/node_modules ./node_modules
COPY --from=build /app/server/dist ./dist
COPY server/package.json ./
COPY content/items.json content/bkt_params.json /app/content/
USER node
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s CMD wget -qO- http://127.0.0.1:8080/health || exit 1
CMD ["node", "dist/src/index.js"]
