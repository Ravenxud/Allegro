# 零依赖：不需要 npm install，直接把源码拷进去
FROM node:24-alpine

WORKDIR /app

# 只拷运行时需要的文件
COPY package.json ./
COPY src ./src

# 数据目录（挂载卷）
RUN mkdir -p /app/data && chown -R node:node /app

USER node

ENV PORT=3000 \
    DATABASE_PATH=/app/data/allegro.db \
    NODE_ENV=production

EXPOSE 3000

# 容器健康检查：不需要 curl，用 node 自己打 /healthz
HEALTHCHECK --interval=30s --timeout=5s --start-period=5s --retries=3 \
  CMD node -e "fetch('http://127.0.0.1:'+(process.env.PORT||3000)+'/healthz').then(r=>process.exit(r.ok?0:1)).catch(()=>process.exit(1))"

CMD ["node", "src/server.mjs"]
