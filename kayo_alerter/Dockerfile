# Use Node.js as base (has both node and can run python via pip)
FROM node:20-slim

# Install Python
RUN apt-get update && apt-get install -y python3 python3-pip && \
    apt-get clean && rm -rf /var/lib/apt/lists/*

WORKDIR /app

# Install Node dependencies (Baileys)
COPY package.json ./
RUN npm install --production

# Copy Python app and Node sender
COPY main.py send_wa.js ./

# Copy WhatsApp session files
COPY wa_session/ ./wa_session/

ENV PORT=8080
EXPOSE 8080
CMD ["python3", "main.py"]
