FROM node:20-alpine

WORKDIR /app

# Prisma engines need openssl on alpine
RUN apk add --no-cache openssl

COPY package*.json ./
RUN npm ci --omit=dev

COPY prisma ./prisma
RUN npx prisma generate

COPY . .

EXPOSE 3000

USER node

# Apply migrations, then start the API
CMD ["sh", "-c", "npx prisma migrate deploy && node src/index.js"]
