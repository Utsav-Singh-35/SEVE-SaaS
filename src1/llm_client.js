// llm_client.js - Node.js client for Python LLM service
const { spawn } = require('child_process');
const path = require('path');
const readline = require('readline');

class LLMClient {
  constructor() {
    this.process = null;
    this.ready = false;
    this.pendingCallbacks = new Map();
    this.commandId = 0;
    this._queue = [];        // serialise commands — no parallel inference
    this._running = false;
  }

  async start() {
    if (this.process) return { success: true, message: 'Already started' };

    return new Promise((resolve, reject) => {
      try {
        const scriptPath = path.join(__dirname, '..', 'llm_service.py');
        const pythonExe = process.env.PYTHON || 'python';
        console.log('[LLM Client] Starting Python service:', scriptPath);

        this.process = spawn(pythonExe, [scriptPath], {
          stdio: ['pipe', 'pipe', 'pipe']
        });

        const rl = readline.createInterface({
          input: this.process.stdout,
          crlfDelay: Infinity
        });

        rl.on('line', (line) => {
          try {
            const msg = JSON.parse(line);
            this._handleMessage(msg);
          } catch (_) {}
        });

        this.process.stderr.on('data', (d) => {
          console.log('[LLM Service]', d.toString().trim());
        });

        this.process.on('error', (err) => {
          console.error('[LLM Client] Process error:', err);
          this.ready = false;
        });

        this.process.on('exit', (code) => {
          console.log('[LLM Client] Process exited:', code);
          this.ready = false;
          this.process = null;
        });

        setTimeout(() => {
          this.ready = true;
          resolve({ success: true });
        }, 500);

      } catch (err) {
        reject({ success: false, error: err.message });
      }
    });
  }

  _handleMessage(msg) {
    const id = msg._id;
    const cb = this.pendingCallbacks.get(id);
    if (!cb) return;

    if (msg.type === 'stream' && cb.onToken) {
      // Streaming token — call onToken callback, don't resolve yet
      cb.onToken(msg.token);
    } else if (msg.type === 'done' || msg.type === undefined) {
      // Final response — resolve the promise
      this.pendingCallbacks.delete(id);
      cb.resolve(msg);
    }
  }

  async sendCommand(action, params = {}, onToken = null) {
    if (!this.ready || !this.process) throw new Error('LLM service not ready');

    // Serialise — queue if another command is running
    return new Promise((resolve, reject) => {
      this._queue.push({ action, params, onToken, resolve, reject });
      this._drain();
    });
  }

  _drain() {
    if (this._running || this._queue.length === 0) return;
    this._running = true;
    const { action, params, onToken, resolve, reject } = this._queue.shift();
    this._sendNow(action, params, onToken)
      .then(resolve)
      .catch(reject)
      .finally(() => {
        this._running = false;
        this._drain(); // process next in queue
      });
  }

  async _sendNow(action, params = {}, onToken = null) {
    return new Promise((resolve, reject) => {
      const id = this.commandId++;
      const command = { action, ...params, _id: id };

      console.log(`[LLM Client] Sending command ${id}:`, action);
      this.pendingCallbacks.set(id, { resolve, reject, onToken });

      this.process.stdin.write(JSON.stringify(command) + '\n');

      // 3 min timeout
      setTimeout(() => {
        if (this.pendingCallbacks.has(id)) {
          this.pendingCallbacks.delete(id);
          reject(new Error('Command timeout (180s)'));
        }
      }, 180000);
    });
  }

  async loadModel(modelPath) {
    return await this.sendCommand('load', { model_path: modelPath });
  }

  // Non-streaming generate
  async generate(prompt, options = {}) {
    return await this.sendCommand('generate', {
      prompt,
      max_tokens: options.maxTokens || 200,
      temperature: options.temperature || 0.7,
      top_p: options.topP || 0.9,
      top_k: options.topK || 40,
      stream: false
    });
  }

  // Streaming generate — calls onToken(token) for each token, resolves with full response
  async generateStream(prompt, options = {}, onToken) {
    return await this.sendCommand('generate', {
      prompt,
      max_tokens: options.maxTokens || 200,
      temperature: options.temperature || 0.7,
      top_p: options.topP || 0.9,
      top_k: options.topK || 40,
      stream: true
    }, onToken);
  }

  stop() {
    if (this.process) {
      this.process.kill();
      this.process = null;
      this.ready = false;
    }
  }
}

let client = null;

function getClient() {
  if (!client) client = new LLMClient();
  return client;
}

module.exports = { LLMClient, getClient };
