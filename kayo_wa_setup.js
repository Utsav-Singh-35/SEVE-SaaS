/**
 * KAYO WhatsApp Session Setup
 * Run this ONCE locally to scan QR and save session.
 * Session files are then bundled into the alerter Docker image.
 * 
 * Usage: node kayo_wa_setup.js
 */
const { default: makeWASocket, useMultiFileAuthState, DisconnectReason, fetchLatestBaileysVersion } = require('@whiskeysockets/baileys');
const qrcode = require('qrcode-terminal');
const path = require('path');
const fs = require('fs');
const pino = require('pino');

const SESSION_DIR = path.join(__dirname, 'kayo_alerter', 'wa_session');
const logger = pino({ level: 'silent' });

async function setupWhatsApp() {
    console.log('\n🔐 KAYO WhatsApp Session Setup');
    console.log('================================');
    console.log('Scan the QR code with your WhatsApp to link the account.');
    console.log('Session will be saved to:', SESSION_DIR);
    console.log('');

    if (!fs.existsSync(SESSION_DIR)) {
        fs.mkdirSync(SESSION_DIR, { recursive: true });
    }

    const { version } = await fetchLatestBaileysVersion();
    const { state, saveCreds } = await useMultiFileAuthState(SESSION_DIR);

    const sock = makeWASocket({
        version,
        auth: state,
        printQRInTerminal: false,
        logger
    });

    sock.ev.on('connection.update', async (update) => {
        const { connection, lastDisconnect, qr } = update;

        if (qr) {
            console.log('📱 Scan this QR code with WhatsApp:');
            console.log('');
            qrcode.generate(qr, { small: true });
            console.log('');
            console.log('Waiting for scan...');
        }

        if (connection === 'open') {
            console.log('\n✅ WhatsApp connected successfully!');
            console.log('📁 Session saved to:', SESSION_DIR);
            console.log('');
            console.log('Next steps:');
            console.log('1. The session files are in kayo_alerter/wa_session/');
            console.log('2. Click "Enable Alerts" in KAYO Mode 2 to deploy the alerter');
            console.log('3. The alerter will use this session to send messages from GCP');
            console.log('');

            // Test send
            const testNumber = process.argv[2];
            if (testNumber) {
                console.log(`📤 Sending test message to ${testNumber}...`);
                try {
                    const jid = testNumber.replace(/[^0-9]/g, '') + '@s.whatsapp.net';
                    await sock.sendMessage(jid, { text: '✅ KAYO Alert System connected! You will receive deployment and security alerts here.' });
                    console.log('✅ Test message sent!');
                } catch (e) {
                    console.log('⚠️  Test message failed:', e.message);
                }
            }

            console.log('Session setup complete. You can close this window.');
            process.exit(0);
        }

        if (connection === 'close') {
            const reason = lastDisconnect?.error?.output?.statusCode;
            if (reason === DisconnectReason.loggedOut) {
                console.log('\n❌ Session rejected by WhatsApp.');
                console.log('This can happen if:');
                console.log('  1. You have too many linked devices (max 4) — unlink one first');
                console.log('  2. The QR expired before you scanned it — try again immediately');
                console.log('  3. WhatsApp detected automation — wait 5 minutes and retry');
                console.log('\nDeleting session and exiting...');
                // Clean up bad session
                const files = require('fs').readdirSync(SESSION_DIR);
                files.forEach(f => require('fs').unlinkSync(require('path').join(SESSION_DIR, f)));
                process.exit(1);
            } else if (reason === DisconnectReason.restartRequired) {
                console.log('Reconnecting...');
                setupWhatsApp();
            } else {
                console.log(`Connection closed (reason: ${reason}). Retrying...`);
                setTimeout(setupWhatsApp, 3000);
            }
        }
    });

    sock.ev.on('creds.update', saveCreds);
}

setupWhatsApp().catch(console.error);
