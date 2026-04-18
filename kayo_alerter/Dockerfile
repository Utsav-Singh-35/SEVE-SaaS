FROM python:3.11-slim

# Install Node.js for Baileys WhatsApp sender
RUN apt-get update && apt-get install -y curl && \
    curl -fsSL https://deb.nodesource.com/setup_20.x | bash - && \
    apt-get install -y nodejs && \
    apt-get clean && rm -rf /var/lib/apt/lists/*

WORKDIR /app

# Install Baileys
COPY package.json ./
RUN npm install --production 2>/dev/null || npm install @whiskeysockets/baileys qrcode-terminal

# Copy app files
COPY main.py send_wa.js ./

# Copy WhatsApp session (must exist before building)
COPY wa_session/ ./wa_session/

ENV PORT=8080
EXPOSE 8080
CMD ["python", "main.py"]
