package com.example.domain

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ChromeWebAppExporter {

    private fun jsonEscape(value: String): String = buildString(value.length + 16) {
        append('"')
        for (ch in value) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '<' -> append("\\u003C")
                '>' -> append("\\u003E")
                '&' -> append("\\u0026")
                else -> if (ch.code < 0x20) {
                    append("\\u%04x".format(ch.code))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }

    fun buildIconSvg(): String = """
        <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 512 512">
          <defs>
            <radialGradient id="bg" cx="50%" cy="45%" r="65%">
              <stop offset="0%" stop-color="#142952"/>
              <stop offset="100%" stop-color="#04122c"/>
            </radialGradient>
            <linearGradient id="gold" x1="0%" y1="0%" x2="100%" y2="100%">
              <stop offset="0%" stop-color="#fde68a"/>
              <stop offset="50%" stop-color="#f59e0b"/>
              <stop offset="100%" stop-color="#b45309"/>
            </linearGradient>
          </defs>
          <rect width="512" height="512" rx="112" fill="url(#bg)"/>
          <circle cx="256" cy="248" r="144" fill="none" stroke="#38bdf8" stroke-opacity="0.35" stroke-width="10"/>
          <circle cx="256" cy="248" r="108" fill="none" stroke="url(#gold)" stroke-width="16"/>
          <circle cx="256" cy="248" r="28" fill="url(#gold)"/>
          <g stroke="url(#gold)" stroke-width="10" stroke-linecap="round">
            <line x1="256" y1="126" x2="256" y2="370"/>
            <line x1="134" y1="248" x2="378" y2="248"/>
            <line x1="170" y1="162" x2="342" y2="334"/>
            <line x1="342" y1="162" x2="170" y2="334"/>
          </g>
          <path d="M256 322 C226 364 188 380 156 376 C192 406 232 414 256 410 C280 414 320 406 356 376 C324 380 286 364 256 322 Z" fill="url(#gold)" opacity="0.95"/>
        </svg>
    """.trimIndent()

    fun buildManifestJson(config: ChromeWebsiteConfig = ChromeWebsiteConfig()): String {
        val fullName = config.siteTitle.ifBlank { ChromeWebsiteConfig.DEFAULT_SITE_TITLE }
        val description = config.siteDescription.ifBlank { ChromeWebsiteConfig.DEFAULT_SITE_DESCRIPTION }
        return """
            {
              "name": ${jsonEscape(fullName)},
              "short_name": ${jsonEscape(AstraPersonaCatalog.CORE_IDENTITY_NAME)},
              "description": ${jsonEscape(description)},
              "start_url": "./index.html",
              "scope": "./",
              "display": "standalone",
              "background_color": "#ffffff",
              "theme_color": "#e0f2fe",
              "icons": [
                {
                  "src": "icon.svg",
                  "sizes": "any",
                  "type": "image/svg+xml",
                  "purpose": "any maskable"
                }
              ]
            }
        """.trimIndent()
    }

    fun buildServiceWorkerJs(): String = """
        const CACHE_NAME = 'astra-ai-chrome-v2';
        const ASSETS = ['./', './index.html', './app.html', './manifest.webmanifest', './icon.svg'];

        self.addEventListener('install', (event) => {
          event.waitUntil(
            caches.open(CACHE_NAME).then((cache) => cache.addAll(ASSETS)).catch(() => {})
          );
          self.skipWaiting();
        });

        self.addEventListener('activate', (event) => {
          event.waitUntil(
            caches.keys().then((keys) =>
              Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k)))
            )
          );
          self.clients.claim();
        });

        self.addEventListener('fetch', (event) => {
          if (event.request.method !== 'GET') return;
          event.respondWith(
            caches.match(event.request).then((cached) => cached || fetch(event.request))
          );
        });
    """.trimIndent()

    fun buildReadmeTxt(): String = """
        ASTRA AI — CHROME INSTALLABLE WEB APP (PWA)
        Owner & Creator: ${AstraPersonaCatalog.APP_OWNER}

        FILES INCLUDED:
        - index.html            Complete Astra AI web app (Chat + Image Generation + Modes)
        - manifest.webmanifest  Chrome PWA install manifest
        - sw.js                 Offline shell service worker
        - icon.svg              Dharmachakra & Lotus Chrome app icon

        HOW TO PUBLISH SO ANYONE CAN OPEN IT IN GOOGLE CHROME:

        Option 1 — Netlify Drop (Fastest, Free HTTPS link in ~10 seconds):
        1. Unzip astra-ai-chrome-webapp.zip into a folder.
        2. Open https://app.netlify.com/drop in Google Chrome.
        3. Drag and drop the unzipped folder onto the page.
        4. Share the public https://...netlify.app URL with anyone!
           Visitors can also click "Install Astra AI" in Chrome's address bar.

        Option 2 — GitHub Pages (Free custom/GitHub URL):
        1. Create a public repository on GitHub and upload all 4 files (index.html, manifest.webmanifest, sw.js, icon.svg).
        2. Go to Repository -> Settings -> Pages -> Deploy from main branch.
        3. Share your https://<username>.github.io/<repo>/ link.

        Option 3 — Local Google Chrome:
        Open index.html directly in Google Chrome on any desktop or laptop.

        NOTE ON API KEY SECURITY:
        Each visitor can enter their own Gemini API key in the web app (saved only in their browser localStorage) — no server or hardcoded key is exposed publicly.
    """.trimIndent()

    fun buildStandaloneIndexHtml(
        isBundledPwa: Boolean = false,
        config: ChromeWebsiteConfig = ChromeWebsiteConfig(),
        showShowcaseBackLink: Boolean = false
    ): String {
        val modesJson = AstraPersonaCatalog.modes.joinToString(
            prefix = "[",
            postfix = "]",
            separator = ","
        ) { m ->
            """{"id":${jsonEscape(m.id)},"name":${jsonEscape(m.name)},"badge":${jsonEscape(m.badge)},"tagline":${jsonEscape(m.tagline)},"systemPrompt":${jsonEscape(m.systemPrompt)}}"""
        }
        val templatesJson = AstraPersonaCatalog.templates.joinToString(
            prefix = "[",
            postfix = "]",
            separator = ","
        ) { t ->
            """{"title":${jsonEscape(t.title)},"modeId":${jsonEscape(t.modeId)},"promptBody":${jsonEscape(t.promptBody)}}"""
        }

        val seoHead = ChromeSeoShowcaseBuilder.buildSeoHeadTags(
            config = config,
            pagePath = if (showShowcaseBackLink) "app.html" else ""
        )

        val manifestHead = if (isBundledPwa) {
            """
            <link rel="manifest" href="manifest.webmanifest" />
            <link rel="icon" type="image/svg+xml" href="icon.svg" />
            """.trimIndent()
        } else {
            """
            <link rel="icon" type="image/svg+xml" href="data:image/svg+xml;utf8,%3Csvg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 64 64'%3E%3Crect width='64' height='64' rx='14' fill='%2304122c'/%3E%3Ccircle cx='32' cy='32' r='16' fill='none' stroke='%23f59e0b' stroke-width='3'/%3E%3Ccircle cx='32' cy='32' r='4' fill='%23f59e0b'/%3E%3C/svg%3E" />
            """.trimIndent()
        }

        val swRegistration = if (isBundledPwa) {
            """
            if ('serviceWorker' in navigator && location.protocol.startsWith('http')) {
              navigator.serviceWorker.register('./sw.js').catch(() => {});
            }
            """.trimIndent()
        } else {
            ""
        }

        val showcaseLink = if (showShowcaseBackLink) {
            """<a class="chip" href="./index.html" style="text-decoration:none;">← Website Home</a>"""
        } else {
            ""
        }

        return """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <meta name="theme-color" content="#e0f2fe" />
$seoHead
  $manifestHead
  <style>
    :root { --bg: #ffffff; --surface: #f4f9ff; --surface2: #e8f3ff; --border: #bfdbfe; --cyan: #0284c7; --gold: #0369a1; --text: #0f172a; --muted: #475569; --err: #dc2626; }
    * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
    body { margin: 0; font-family: system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif; background: linear-gradient(180deg, #eff6ff 0%, #ffffff 42%); color: var(--text); min-height: 100vh; display: flex; flex-direction: column; }
    .app { max-width: 980px; width: 100%; margin: 0 auto; padding: 16px; display: flex; flex-direction: column; gap: 14px; flex: 1; }
    header { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px; border-bottom: 1px solid var(--border); padding-bottom: 12px; }
    .brand { display: flex; align-items: center; gap: 12px; }
    .logo { width: 42px; height: 42px; border-radius: 50%; border: 1.5px solid #93c5fd; background: #0f294a; display: grid; place-items: center; flex-shrink: 0; }
    h1 { margin: 0; font-size: 1.45rem; letter-spacing: -0.02em; }
    .owner { margin: 2px 0 0; font-size: 0.82rem; color: var(--gold); font-weight: 600; }
    .header-actions { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
    .chip { background: #ffffff; color: var(--text); border: 1px solid var(--border); padding: 7px 12px; border-radius: 999px; cursor: pointer; font-size: 0.82rem; font-weight: 600; touch-action: manipulation; transition: background 0.16s ease, border-color 0.16s ease, transform 0.12s ease; }
    .chip:active { transform: scale(0.97); }
    .chip.active { border-color: var(--cyan); background: #dbeafe; color: #075985; }
    .chip.gold { border-color: #7dd3fc; background: #e0f2fe; color: #0369a1; }
    .modes, .tpls { display: flex; flex-wrap: wrap; gap: 8px; }
    .chat-box { background: #ffffff; border: 1px solid var(--border); border-radius: 18px; padding: 16px; flex: 1; min-height: 360px; max-height: 58vh; overflow-y: auto; scroll-behavior: smooth; display: flex; flex-direction: column; gap: 12px; box-shadow: 0 4px 18px rgba(14, 165, 233, 0.06); }
    @keyframes msgIn { from { opacity: 0; transform: translateY(6px); } to { opacity: 1; transform: translateY(0); } }
    .msg { max-width: 85%; padding: 11px 14px; border-radius: 16px; line-height: 1.5; white-space: pre-wrap; word-wrap: break-word; font-size: 0.95rem; animation: msgIn 0.18s ease-out; }
    .msg.user { align-self: flex-end; background: #dbeafe; border: 1px solid #93c5fd; border-bottom-right-radius: 4px; color: #0c4a6e; }
    .msg.model { align-self: flex-start; background: var(--surface); border: 1px solid var(--border); border-bottom-left-radius: 4px; }
    .msg img { max-width: 100%; border-radius: 12px; margin-bottom: 8px; display: block; background: #eff6ff; }
    .msg-meta { font-size: 0.72rem; color: var(--muted); margin-bottom: 4px; }
    .composer { background: var(--surface); border: 1px solid var(--border); border-radius: 18px; padding: 12px; display: flex; flex-direction: column; gap: 10px; }
    .composer-row { display: flex; gap: 10px; align-items: flex-end; }
    textarea { flex: 1; background: #ffffff; color: var(--text); border: 1px solid var(--border); border-radius: 12px; padding: 11px 13px; font-family: inherit; font-size: 0.95rem; resize: vertical; min-height: 48px; max-height: 160px; transition: border-color 0.16s ease; }
    textarea:focus { outline: none; border-color: var(--cyan); }
    button.primary { background: var(--cyan); color: #ffffff; border: none; padding: 12px 18px; border-radius: 12px; font-weight: 700; cursor: pointer; font-size: 0.9rem; touch-action: manipulation; transition: opacity 0.16s ease, transform 0.12s ease; }
    button.primary:active:not(:disabled) { transform: scale(0.97); }
    button.primary:disabled { opacity: 0.5; cursor: not-allowed; }
    .key-bar { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; background: var(--surface); border: 1px solid var(--border); border-radius: 14px; padding: 10px 14px; }
    .key-bar input { flex: 1; min-width: 200px; background: #ffffff; color: var(--text); border: 1px solid var(--border); border-radius: 10px; padding: 8px 11px; font-size: 0.85rem; }
    .empty-note { color: var(--muted); text-align: center; margin: auto; max-width: 480px; line-height: 1.55; }
    .dl-btn { display: inline-block; margin-top: 6px; padding: 5px 10px; border-radius: 8px; border: 1px solid var(--cyan); color: var(--cyan); text-decoration: none; font-size: 0.78rem; font-weight: 600; }
  </style>
</head>
<body>
  <div class="app">
    <header>
      <div class="brand">
        <div class="logo" aria-hidden="true">
          <svg width="26" height="26" viewBox="0 0 64 64">
            <circle cx="32" cy="32" r="20" fill="none" stroke="#fbbf24" stroke-width="4"/>
            <circle cx="32" cy="32" r="5" fill="#fbbf24"/>
            <line x1="32" y1="12" x2="32" y2="52" stroke="#fbbf24" stroke-width="3"/>
            <line x1="12" y1="32" x2="52" y2="32" stroke="#fbbf24" stroke-width="3"/>
          </svg>
        </div>
        <div>
          <h1>Astra AI</h1>
          <p class="owner">Owner &amp; Creator: ${AstraPersonaCatalog.APP_OWNER}</p>
        </div>
      </div>
      <div class="header-actions">
        $showcaseLink
        <button id="installBtn" class="chip gold" style="display:none">Install in Chrome</button>
        <button id="speedBtn" class="chip active" onclick="toggleSpeed()">⚡ Fast Mode</button>
        <button class="chip" onclick="newChat()">+ New Chat</button>
      </div>
    </header>

    <div class="modes" id="modes"></div>
    <div class="tpls" id="tpls"></div>

    <div class="chat-box" id="chatBox"></div>

    <div class="composer">
      <div style="display:flex; gap:8px; align-items:center; flex-wrap:wrap;">
        <button id="scanBtn" class="chip gold" type="button" onclick="document.getElementById('scanFileInput').click()">📷 Scan &amp; Answer</button>
        <input id="scanFileInput" type="file" accept="image/*" capture="environment" style="display:none" onchange="handleScanFile(this)" />
        <button id="imgModeBtn" class="chip" onclick="toggleImageMode()">🎨 Create Image</button>
        <span style="font-size:0.78rem; color:var(--muted);" id="modeHint">No sign-in required • Scan, speak, or type</span>
      </div>
      <div id="scanPreviewBar" style="display:none; align-items:center; gap:8px;">
        <img id="scanPreviewImg" alt="Scanned preview" style="width:52px; height:52px; object-fit:cover; border-radius:10px; border:1px solid var(--border);" />
        <span style="font-size:0.8rem; color:var(--muted); flex:1;">Scanned image ready to answer</span>
        <button class="chip" type="button" onclick="clearPendingScan()">Remove</button>
      </div>
      <div class="composer-row">
        <textarea id="promptInput" rows="2" placeholder="Ask Astra AI anything..." onkeydown="if(event.key==='Enter' && !event.shiftKey){ event.preventDefault(); sendMessage(); }"></textarea>
        <button id="micBtn" class="chip" type="button" onclick="toggleVoiceInput()" title="Voice input (Speech-to-Text)" aria-label="Voice input">🎤</button>
        <button id="sendBtn" class="primary" onclick="sendMessage()">Send</button>
      </div>
    </div>

    <div class="key-bar">
      <span style="font-size:0.82rem; color:var(--muted);">Gemini API Key (stored only in your browser):</span>
      <input id="apiKeyInput" type="password" placeholder="Paste your AI Studio Gemini API key to chat & generate images..." oninput="localStorage.setItem('astra_web_key', this.value.trim())" />
      <button class="chip" onclick="copyCurrentPrompt()">Copy Prompt</button>
    </div>
  </div>

  <script>
    const MODES = $modesJson;
    const TEMPLATES = $templatesJson;
    const STORAGE_KEY = 'astra_web_messages_v1';
    let activeMode = MODES[0];
    let fastMode = true;
    let imageMode = false;
    let pendingScan = null;
    let messages = [];
    let deferredPrompt = null;

    try { messages = JSON.parse(localStorage.getItem(STORAGE_KEY) || '[]'); } catch (_) { messages = []; }
    document.getElementById('apiKeyInput').value = localStorage.getItem('astra_web_key') || '';

    window.addEventListener('beforeinstallprompt', (e) => {
      e.preventDefault();
      deferredPrompt = e;
      const btn = document.getElementById('installBtn');
      btn.style.display = 'inline-block';
      btn.onclick = async () => {
        if (!deferredPrompt) return;
        deferredPrompt.prompt();
        await deferredPrompt.userChoice;
        deferredPrompt = null;
        btn.style.display = 'none';
      };
    });

    function toggleSpeed() {
      fastMode = !fastMode;
      const b = document.getElementById('speedBtn');
      b.textContent = fastMode ? '⚡ Fast Mode' : '✨ Standard Mode';
      b.classList.toggle('active', fastMode);
    }

    function toggleImageMode() {
      imageMode = !imageMode;
      const b = document.getElementById('imgModeBtn');
      b.classList.toggle('active', imageMode);
      document.getElementById('promptInput').placeholder = imageMode ? 'Describe the image to generate...' : 'Ask Astra AI anything...';
    }

    function clearPendingScan() {
      pendingScan = null;
      document.getElementById('scanPreviewBar').style.display = 'none';
      document.getElementById('scanFileInput').value = '';
    }

    function handleScanFile(inputEl) {
      const file = inputEl.files && inputEl.files[0];
      if (!file) return;
      const reader = new FileReader();
      reader.onload = () => {
        const dataUrl = String(reader.result || '');
        const commaIdx = dataUrl.indexOf(',');
        if (commaIdx < 0) return;
        const mime = (file.type && file.type.startsWith('image/')) ? file.type : 'image/jpeg';
        pendingScan = { mimeType: mime, base64: dataUrl.slice(commaIdx + 1), dataUrl };
        document.getElementById('scanPreviewImg').src = dataUrl;
        document.getElementById('scanPreviewBar').style.display = 'flex';
        const promptInput = document.getElementById('promptInput');
        if (!promptInput.value.trim()) {
          sendMessage();
        }
      };
      reader.readAsDataURL(file);
    }

    let recognition = null;
    let isListening = false;
    let baseSpeechText = '';

    function toggleVoiceInput() {
      const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
      const btn = document.getElementById('micBtn');
      const input = document.getElementById('promptInput');
      if (!SR) {
        alert('Speech recognition is not supported in this browser.');
        return;
      }
      if (isListening && recognition) {
        recognition.stop();
        return;
      }
      baseSpeechText = input.value.trim();
      recognition = new SR();
      recognition.interimResults = true;
      recognition.lang = navigator.language || 'en-US';
      recognition.onstart = () => {
        isListening = true;
        btn.classList.add('active');
        btn.textContent = '⏹️';
      };
      recognition.onresult = (event) => {
        let spoken = '';
        for (let i = 0; i < event.results.length; i++) {
          spoken += event.results[i][0].transcript;
        }
        spoken = spoken.trim();
        input.value = baseSpeechText ? (baseSpeechText + ' ' + spoken) : spoken;
      };
      recognition.onend = () => {
        isListening = false;
        btn.classList.remove('active');
        btn.textContent = '🎤';
      };
      recognition.onerror = () => {
        isListening = false;
        btn.classList.remove('active');
        btn.textContent = '🎤';
      };
      recognition.start();
    }

    function newChat() {
      messages = [];
      localStorage.setItem(STORAGE_KEY, '[]');
      renderChat();
    }

    function renderModes() {
      const mc = document.getElementById('modes');
      mc.innerHTML = '';
      MODES.forEach(m => {
        const b = document.createElement('button');
        b.className = 'chip' + (m.id === activeMode.id ? ' active' : '');
        b.textContent = m.name + ' · ' + m.badge;
        b.onclick = () => { activeMode = m; renderModes(); };
        mc.appendChild(b);
      });
      const tc = document.getElementById('tpls');
      tc.innerHTML = '';
      TEMPLATES.filter(t => t.modeId === activeMode.id).forEach(t => {
        const b = document.createElement('button');
        b.className = 'chip';
        b.textContent = t.title;
        b.onclick = () => { document.getElementById('promptInput').value = t.promptBody; };
        tc.appendChild(b);
      });
    }

    function renderChat() {
      const box = document.getElementById('chatBox');
      box.innerHTML = '';
      if (!messages.length) {
        const empty = document.createElement('div');
        empty.className = 'empty-note';
        empty.innerHTML = '<strong>Welcome to Astra AI</strong><br/>Owner &amp; Creator: ${AstraPersonaCatalog.APP_OWNER}<br/><br/>Paste your Gemini API key below to start chatting or generating images right in Google Chrome.';
        box.appendChild(empty);
        return;
      }
      messages.forEach(m => {
        const wrap = document.createElement('div');
        wrap.className = 'msg ' + (m.role === 'user' ? 'user' : 'model');
        const meta = document.createElement('div');
        meta.className = 'msg-meta';
        meta.textContent = m.role === 'user' ? 'You' : ('Astra · ' + (m.modeName || activeMode.name));
        wrap.appendChild(meta);
        if (m.imageDataUrl) {
          const img = document.createElement('img');
          img.src = m.imageDataUrl;
          img.alt = m.text || 'Generated image';
          wrap.appendChild(img);
          const dl = document.createElement('a');
          dl.className = 'dl-btn';
          dl.href = m.imageDataUrl;
          dl.download = 'astra-image-' + Date.now() + '.png';
          dl.textContent = 'Download PNG';
          wrap.appendChild(dl);
        }
        const txt = document.createElement('div');
        txt.textContent = m.text;
        wrap.appendChild(txt);
        box.appendChild(wrap);
      });
      box.scrollTop = box.scrollHeight;
    }

    function isImagePrompt(text) {
      if (imageMode) return true;
      if (/^\/(imagine|image|draw)\b/i.test(text)) return true;
      return /^(please\s+)?(can you\s+|could you\s+)?(generate|create|make|draw|paint|render|illustrate)\s+(me\s+)?(an?\s+)?(image|picture|photo|artwork|illustration|drawing|wallpaper|logo|poster|portrait)\b/i.test(text);
    }

    async function sendMessage() {
      const input = document.getElementById('promptInput');
      const raw = input.value.trim();
      const scanAttachment = pendingScan;
      const apiKey = document.getElementById('apiKeyInput').value.trim();
      if (!raw && !scanAttachment) return;
      const effectivePrompt = raw || 'Scan this image carefully. Read any visible text, questions, or objects, and give a clear, direct answer.';
      const wantImage = isImagePrompt(effectivePrompt) && !scanAttachment;
      const cleanImagePrompt = effectivePrompt.replace(/^\/(imagine|image|draw)\s*/i, '').trim() || effectivePrompt;

      messages.push({ role: 'user', text: effectivePrompt, imageDataUrl: scanAttachment ? scanAttachment.dataUrl : null, modeName: activeMode.name });
      input.value = '';
      clearPendingScan();
      if (imageMode) toggleImageMode();
      renderChat();

      if (!apiKey) {
        messages.push({ role: 'model', text: 'Please paste a Gemini API key in the box below to run live AI responses in Chrome.', modeName: activeMode.name });
        renderChat();
        return;
      }

      const sendBtn = document.getElementById('sendBtn');
      sendBtn.disabled = true;
      sendBtn.textContent = wantImage ? 'Creating...' : 'Thinking...';

      try {
        if (wantImage) {
          const res = await fetch('https://generativelanguage.googleapis.com/v1beta/models/gemini-nano-banana-2.1:generateContent?key=' + encodeURIComponent(apiKey), {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
              contents: [{ role: 'user', parts: [{ text: cleanImagePrompt }] }],
              generationConfig: { responseModalities: ['IMAGE'] }
            })
          });
          const data = await res.json();
          const parts = data?.candidates?.[0]?.content?.parts || [];
          const imgPart = parts.find(p => p.inlineData && p.inlineData.data);
          if (imgPart) {
            const mime = imgPart.inlineData.mimeType || 'image/png';
            messages.push({ role: 'model', text: 'Generated image for: "' + cleanImagePrompt + '"', imageDataUrl: 'data:' + mime + ';base64,' + imgPart.inlineData.data, modeName: activeMode.name });
          } else {
            messages.push({ role: 'model', text: data?.error?.message || 'No image was returned by the model.', modeName: activeMode.name });
          }
        } else {
          const modelId = fastMode ? 'gemini-3.5-flash-lite' : 'gemini-3.8-flash';
          const recent = messages.slice(-8);
          const historyContents = recent.map((m, idx) => {
            const parts = [{ text: m.text }];
            if (idx === recent.length - 1 && scanAttachment && m.role === 'user') {
              parts.unshift({ inlineData: { mimeType: scanAttachment.mimeType, data: scanAttachment.base64 } });
            }
            return { role: m.role === 'model' ? 'model' : 'user', parts };
          });
          const box = document.getElementById('chatBox');
          const liveWrap = document.createElement('div');
          liveWrap.className = 'msg model';
          const liveMeta = document.createElement('div');
          liveMeta.className = 'msg-meta';
          liveMeta.textContent = 'Astra · ' + activeMode.name;
          const liveTxt = document.createElement('div');
          liveTxt.textContent = 'Thinking…';
          liveWrap.appendChild(liveMeta);
          liveWrap.appendChild(liveTxt);
          box.appendChild(liveWrap);
          box.scrollTop = box.scrollHeight;

          const res = await fetch('https://generativelanguage.googleapis.com/v1beta/models/' + modelId + ':streamGenerateContent?alt=sse&key=' + encodeURIComponent(apiKey), {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
              systemInstruction: { parts: [{ text: activeMode.systemPrompt }] },
              contents: historyContents
            })
          });

          if (!res.ok) {
            const errJson = await res.json().catch(() => ({}));
            messages.push({ role: 'model', text: errJson?.error?.message || ('Request failed (' + res.status + ').'), modeName: activeMode.name });
          } else if (res.body && res.body.getReader) {
            const reader = res.body.getReader();
            const decoder = new TextDecoder();
            let buffer = '';
            let fullReply = '';
            let rafPending = false;
            const scheduleUpdate = () => {
              if (rafPending) return;
              rafPending = true;
              requestAnimationFrame(() => {
                rafPending = false;
                liveTxt.textContent = (fullReply || 'Thinking…') + ' ▌';
                if (box.scrollHeight - box.scrollTop - box.clientHeight < 120) {
                  box.scrollTop = box.scrollHeight;
                }
              });
            };
            while (true) {
              const { value, done } = await reader.read();
              if (done) break;
              buffer += decoder.decode(value, { stream: true });
              const lines = buffer.split('\n');
              buffer = lines.pop() || '';
              for (const line of lines) {
                if (!line.startsWith('data:')) continue;
                const jsonStr = line.slice(5).trim();
                if (!jsonStr || jsonStr === '[DONE]') continue;
                try {
                  const chunk = JSON.parse(jsonStr);
                  const partText = (chunk?.candidates?.[0]?.content?.parts || []).map(p => p.text || '').join('');
                  if (partText) {
                    fullReply += partText;
                    scheduleUpdate();
                  }
                } catch (_) {}
              }
            }
            messages.push({ role: 'model', text: fullReply.trim() || 'No response returned.', modeName: activeMode.name });
          } else {
            const data = await res.json();
            const reply = data?.candidates?.[0]?.content?.parts?.[0]?.text || data?.error?.message || 'No response returned.';
            messages.push({ role: 'model', text: reply, modeName: activeMode.name });
          }
        }
        try { localStorage.setItem(STORAGE_KEY, JSON.stringify(messages.slice(-20).map(m => ({ role: m.role, text: m.text, modeName: m.modeName })))); } catch (_) {}
      } catch (e) {
        messages.push({ role: 'model', text: 'Request failed: ' + e.message, modeName: activeMode.name });
      } finally {
        sendBtn.disabled = false;
        sendBtn.textContent = 'Send';
        renderChat();
      }
    }

    function copyCurrentPrompt() {
      const u = document.getElementById('promptInput').value.trim();
      navigator.clipboard.writeText('[SYSTEM]\n' + activeMode.systemPrompt + '\n\n[USER]\n' + u);
    }

    $swRegistration
    renderModes();
    renderChat();
  </script>
</body>
</html>
        """.trimIndent()
    }

    fun writeChromePwaZip(outputStream: OutputStream) {
        val entries = listOf(
            "index.html" to buildStandaloneIndexHtml(isBundledPwa = true),
            "manifest.webmanifest" to buildManifestJson(),
            "sw.js" to buildServiceWorkerJs(),
            "icon.svg" to buildIconSvg(),
            "README.txt" to buildReadmeTxt()
        )
        ZipOutputStream(outputStream).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }

    fun writeSeoWebsiteZip(
        outputStream: OutputStream,
        config: ChromeWebsiteConfig = ChromeWebsiteConfig()
    ) {
        val entries = listOf(
            "index.html" to ChromeSeoShowcaseBuilder.buildShowcaseIndexHtml(
                config = config,
                isBundledPwa = true
            ),
            "app.html" to buildStandaloneIndexHtml(
                isBundledPwa = true,
                config = config,
                showShowcaseBackLink = true
            ),
            "sitemap.xml" to ChromeSeoShowcaseBuilder.buildSitemapXml(config),
            "robots.txt" to ChromeSeoShowcaseBuilder.buildRobotsTxt(config),
            "manifest.webmanifest" to buildManifestJson(config),
            "sw.js" to buildServiceWorkerJs(),
            "icon.svg" to buildIconSvg(),
            "README.txt" to ChromeSeoShowcaseBuilder.buildSeoReadmeTxt(config)
        )
        ZipOutputStream(outputStream).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }
}
