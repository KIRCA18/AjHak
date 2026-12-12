# Frontend image for RepoRun: builds the Vite app and serves it with nginx, which also proxies /api to the backend,
# so the browser talks to one origin (no VITE_API_BASE, no CORS).
FROM node:22-slim AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY . .
RUN npm run build

FROM nginx:1.27-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
