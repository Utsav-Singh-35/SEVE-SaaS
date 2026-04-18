/**
 * KAYO WhatsApp Sender (Baileys)
 * Called by main.py via subprocess to send a message.
 * Usage: node send_wa.js <number> <message>
 */
const { default: makeWASocket, useMultiFileAuthState, DisconnectReason, fetchLatestBaileysVersion } = require('@whiskeysockets/baileys');
const path = require('path');
const pino = require('pino');

const SESSION_DIR = path.join(__dirname, 'wa_session');
const number = process.argv[2];
const message = process.argv[3];

if (!number || !message) {
    console.error('Usage: node send_wa.js <number> <message>');
    process.exit(1);
}

async function send() {
    const { version } = await fetchLatestBaileysVersion();
    const { state, saveCreds } = await useMultiFileAuthState(SESSION_DIR);
    const sock = makeWASocket({
        version,
        auth: state,
        printQRInTerminal: false,
        logger: pino({ level: 'silent' })
    });

    sock.ev.on('connection.update', async (update) => {
        if (update.connection === 'open') {
            try {
                const jid = number.replace(/[^0-9]/g, '') + '@s.whatsapp.net';
                await sock.sendMessage(jid, { text: message });
                console.log('sent');
                await sock.end();
                process.exit(0);
            } catch (e) {
                console.error('send_error:', e.message);
                process.exit(1);
            }
        }
        if (update.connection === 'close') {
            console.error('connection_closed');
            process.exit(1);
        }
    });

    sock.ev.on('creds.update', saveCreds);

    // Timeout after 30s
    setTimeout(() => {
        console.error('timeout');
        process.exit(1);
    }, 30000);
}

send().catch(e => { console.error(e.message); process.exit(1); });
