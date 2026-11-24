FROM node:22-alpine
WORKDIR /app
COPY package.json ./
COPY server.js session-store.js google-routes.js ./
ENV NODE_ENV=production
CMD ["node", "server.js"]
