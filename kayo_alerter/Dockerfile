# Use Node.js as base
FROM node:20-slim

# Install Python
RUN apt-get update && apt-get install -y python3 python3-pip --no-install-recommends && \
    apt-get clean && rm -rf /var/lib/apt/lists/*

WORKDIR /app

# Copy pre-installed node_modules (bundled at build time, no npm install needed)
COPY node_modules/ ./node_modules/

# Copy app files
COPY main.py send_wa.js package.json ./

# Copy WhatsApp session files
COPY wa_session/ ./wa_session/

ENV PORT=8080
EXPOSE 8080
CMD ["python3", "main.py"]
