FROM python:3.11-slim

# Install Node.js 20
RUN apt-get update && apt-get install -y curl ca-certificates && \
    curl -fsSL https://deb.nodesource.com/setup_20.x | bash - && \
    apt-get install -y nodejs && \
    apt-get clean && rm -rf /var/lib/apt/lists/*

WORKDIR /app

# Install Baileys
COPY package.json ./
RUN npm install --production

# Copy Python app and Node sender
COPY main.py send_wa.js ./

# Copy WhatsApp session files
COPY wa_session/ ./wa_session/

ENV PORT=8080
EXPOSE 8080
CMD ["python", "main.py"]
