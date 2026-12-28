FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:1.27-alpine
COPY nginx/default.conf /etc/nginx/conf.d/default.conf
COPY nginx/app.conf nginx/headers.conf nginx/proxy.conf /etc/nginx/snippets/
# Chỉ dùng khi NGINX_ENVSUBST_TEMPLATE_DIR trỏ tới đây (docker-compose.prod.yml)
COPY nginx/https /etc/nginx/https
COPY --chmod=755 nginx/99-reload-cert.sh /docker-entrypoint.d/
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
HEALTHCHECK --interval=10s --timeout=3s CMD wget -qO /dev/null http://127.0.0.1/ || exit 1
