#!/usr/bin/env python3
"""
LLM Service - Python-based local AI inference using llama.cpp
Communicates with Electron via JSON stdin/stdout
Supports streaming token output for real-time display
"""
import sys
import json
from llama_cpp import Llama

llm = None
model_path = None

def load_model(path):
    global llm, model_path
    if llm is not None and model_path == path:
        return {"success": True, "message": "Model already loaded"}
    try:
        print(f"[LLM] Loading model from: {path}", file=sys.stderr)
        llm = Llama(
            model_path=path,
            n_ctx=1024,       # Reduced from 2048 — faster inference
            n_batch=512,
            n_threads=4,
            verbose=False
        )
        model_path = path
        print("[LLM] Model loaded successfully", file=sys.stderr)
        return {"success": True, "message": "Model loaded"}
    except Exception as e:
        print(f"[LLM] Error loading model: {e}", file=sys.stderr)
        return {"success": False, "error": str(e)}

def generate(prompt, max_tokens=200, temperature=0.7, top_p=0.9, top_k=40, stream=False, cmd_id=0):
    global llm
    if llm is None:
        return {"success": False, "error": "Model not loaded"}
    try:
        print(f"[LLM] Generating response (max_tokens={max_tokens}, stream={stream})...", file=sys.stderr)

        if stream:
            # Stream tokens one by one
            full_text = ""
            for chunk in llm(
                prompt,
                max_tokens=max_tokens,
                temperature=temperature,
                top_p=top_p,
                top_k=top_k,
                echo=False,
                stop=["</s>", "\n\n\n", "User:", "Question:"],
                repeat_penalty=1.2,
                stream=True
            ):
                token = chunk["choices"][0]["text"]
                full_text += token
                # Emit each token as a stream event
                print(json.dumps({"_id": cmd_id, "type": "stream", "token": token}), flush=True)

            print(f"[LLM] Generated {len(full_text)} characters", file=sys.stderr)
            return {"success": True, "response": full_text, "_id": cmd_id, "type": "done"}
        else:
            output = llm(
                prompt,
                max_tokens=max_tokens,
                temperature=temperature,
                top_p=top_p,
                top_k=top_k,
                echo=False,
                stop=["</s>", "\n\n\n", "User:", "Question:"],
                repeat_penalty=1.2
            )
            response_text = output["choices"][0]["text"].strip()
            print(f"[LLM] Generated {len(response_text)} characters", file=sys.stderr)
            return {"success": True, "response": response_text, "_id": cmd_id, "type": "done"}

    except Exception as e:
        print(f"[LLM] Error generating: {e}", file=sys.stderr)
        return {"success": False, "error": str(e), "_id": cmd_id, "type": "done"}

def handle_command(cmd):
    action = cmd.get("action")
    cmd_id = cmd.get("_id", 0)

    if action == "load":
        result = load_model(cmd.get("model_path"))
        result["_id"] = cmd_id
        return result

    elif action == "generate":
        return generate(
            prompt=cmd.get("prompt", ""),
            max_tokens=cmd.get("max_tokens", 200),
            temperature=cmd.get("temperature", 0.7),
            top_p=cmd.get("top_p", 0.9),
            top_k=cmd.get("top_k", 40),
            stream=cmd.get("stream", False),
            cmd_id=cmd_id
        )

    elif action == "unload":
        global llm, model_path
        llm = None
        model_path = None
        return {"success": True, "message": "Model unloaded", "_id": cmd_id}

    else:
        return {"success": False, "error": f"Unknown action: {action}", "_id": cmd_id}

def main():
    print("[LLM] Service started, waiting for commands...", file=sys.stderr)
    for line in sys.stdin:
        line = line.strip()
        if not line:
            continue
        try:
            cmd = json.loads(line)
            result = handle_command(cmd)
            # For streaming, result is the final "done" message (tokens already emitted)
            print(json.dumps(result), flush=True)
        except json.JSONDecodeError as e:
            print(json.dumps({"success": False, "error": f"Invalid JSON: {e}"}), flush=True)
        except Exception as e:
            print(json.dumps({"success": False, "error": f"Unexpected error: {e}"}), flush=True)

if __name__ == "__main__":
    main()
