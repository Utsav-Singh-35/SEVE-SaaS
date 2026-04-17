// local_ai_chat.js - General purpose chat interface for local AI
const path = require('path');
const { getClient } = require('./llm_client');

let client = null;

async function initChatSession() {
  if (client) return { success: true };
  try {
    client = getClient();
    await client.start();
    const modelPath = path.join(__dirname, '..', 'models', 'phi-2-q4.gguf');
    const loadResult = await client.loadModel(modelPath);
    if (!loadResult.success) return { success: false, error: loadResult.error };
    return { success: true };
  } catch (err) {
    return { success: false, error: err.message };
  }
}

async function sendMessage(message, options = {}) {
  if (!client) {
    const init = await initChatSession();
    if (!init.success) return { success: false, error: init.error };
  }

  try {
    const startTime = Date.now();
    const scanContext = options.scanContext || '';

    let prompt = 'You are SEVE AI Assistant - expert in the SEVE security suite and KAYO web scanner.\n';
    prompt += 'SEVE: 5-level secure erasure (DOD 5220.22-M), forensic recovery, browser privacy, malware/network/exfiltration/anomaly detection. 100% offline.\n';
    prompt += 'KAYO: Web app security scanning - ports, SSL, CORS, rate limiting, injection, broken auth, DNS.\n';
    if (scanContext) {
      prompt += '\n=== LIVE SESSION DATA ===\n' + scanContext + '\n========================\n';
    }
    prompt += '\nUser: ' + message + '\n\nAssistant:';

    const result = await client.generate(prompt, {
      maxTokens: options.maxTokens || 200,
      temperature: options.temperature || 0.7
    });

    const inferenceTime = Date.now() - startTime;
    if (!result.success) return { success: false, error: result.error };

    return {
      success: true,
      response: result.response,
      inference_time_ms: inferenceTime
    };
  } catch (err) {
    return { success: false, error: err.message };
  }
}

async function analyzeFileContent(filePath, content, snippet) {
  if (!client) {
    const init = await initChatSession();
    if (!init.success) return { success: false, error: init.error };
  }

  try {
    let prompt = 'Analyze this file for sensitive data (passwords, API keys, personal info, etc.):\n\n';
    prompt += 'File: ' + filePath + '\nContent preview:\n' + (snippet || content.substring(0, 1000));
    prompt += '\n\nIdentify:\n1. Type of sensitive data found\n2. Risk level (critical/high/medium/low)\n3. Recommendation\n\nAnalysis:';

    const result = await client.generate(prompt, { maxTokens: 150, temperature: 0.3 });
    if (!result.success) return { success: false, error: result.error };
    return { success: true, analysis: result.response };
  } catch (err) {
    return { success: false, error: err.message };
  }
}

async function generateFileRemarks(files) {
  if (!files || files.length === 0) return { success: false, error: 'No files provided' };
  if (!client) {
    const init = await initChatSession();
    if (!init.success) return { success: false, error: init.error };
  }

  try {
    const fileList = files.slice(0, 10).map(f => '- ' + (f.name || f.path || 'unknown')).join('\n');
    let prompt = 'Briefly classify these files for data sensitivity (1 line each):\n' + fileList + '\n\nClassification:';
    const result = await client.generate(prompt, { maxTokens: 200, temperature: 0.3 });
    if (!result.success) return { success: false, error: result.error };
    return { success: true, remarks: result.response };
  } catch (err) {
    return { success: false, error: err.message };
  }
}

function resetChat() {
  return { success: true };
}

module.exports = {
  sendMessage,
  analyzeFileContent,
  generateFileRemarks,
  resetChat
};
