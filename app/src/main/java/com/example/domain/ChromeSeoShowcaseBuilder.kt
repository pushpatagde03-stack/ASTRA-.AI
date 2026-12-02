package com.example.domain

object ChromeSeoShowcaseBuilder {

    internal fun htmlEscape(value: String): String = buildString(value.length + 12) {
        for (ch in value) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(ch)
            }
        }
    }

    internal fun jsonEscape(value: String): String = buildString(value.length + 16) {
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

    fun buildSeoHeadTags(
        config: ChromeWebsiteConfig,
        pagePath: String = "",
        pageTitleOverride: String? = null
    ): String {
        val safeTitle = htmlEscape(pageTitleOverride ?: config.siteTitle.ifBlank { ChromeWebsiteConfig.DEFAULT_SITE_TITLE })
        val safeDesc = htmlEscape(config.siteDescription.ifBlank { ChromeWebsiteConfig.DEFAULT_SITE_DESCRIPTION })
        val safeOwner = htmlEscape(AstraPersonaCatalog.APP_OWNER)
        val baseUrl = config.normalizedSiteUrl
        val token = config.verificationToken

        val pageUrl = when {
            baseUrl.isBlank() -> ""
            pagePath.isBlank() -> "$baseUrl/"
            else -> "$baseUrl/${pagePath.trimStart('/')}"
        }

        return buildString {
            appendLine("""  <title>$safeTitle</title>""")
            appendLine("""  <meta name="description" content="$safeDesc" />""")
            appendLine("""  <meta name="keywords" content="Astra AI, Samyak Ashwin Shende, Astra AI Chrome App, AI Assistant, Scan and Answer, AI Image Generator, Voice AI, Android APK, Chrome PWA" />""")
            appendLine("""  <meta name="author" content="$safeOwner" />""")
            appendLine("""  <meta name="robots" content="index, follow, max-image-preview:large, max-snippet:-1" />""")
            if (token.isNotBlank()) {
                appendLine("""  <meta name="google-site-verification" content="${htmlEscape(token)}" />""")
            }
            if (pageUrl.isNotBlank()) {
                val escapedUrl = htmlEscape(pageUrl)
                appendLine("""  <link rel="canonical" href="$escapedUrl" />""")
                appendLine("""  <meta property="og:url" content="$escapedUrl" />""")
                appendLine("""  <meta property="og:image" content="${htmlEscape("$baseUrl/icon.svg")}" />""")
            }
            appendLine("""  <meta property="og:type" content="website" />""")
            appendLine("""  <meta property="og:site_name" content="${htmlEscape(AstraPersonaCatalog.CORE_IDENTITY_NAME)}" />""")
            appendLine("""  <meta property="og:title" content="$safeTitle" />""")
            appendLine("""  <meta property="og:description" content="$safeDesc" />""")
            appendLine("""  <meta name="twitter:card" content="summary_large_image" />""")
            appendLine("""  <meta name="twitter:title" content="$safeTitle" />""")
            append("""  <meta name="twitter:description" content="$safeDesc" />""")
        }
    }

    fun buildStructuredDataJsonLd(config: ChromeWebsiteConfig): String {
        val baseUrl = config.normalizedSiteUrl
        val siteUrlValue = if (baseUrl.isNotBlank()) "$baseUrl/" else "./"
        val appUrlValue = if (baseUrl.isNotBlank()) "$baseUrl/app.html" else "./app.html"
        val apkUrlValue = config.normalizedApkUrl

        val downloadLine = if (apkUrlValue.isNotBlank()) {
            """"downloadUrl": ${jsonEscape(apkUrlValue)},"""
        } else {
            ""
        }

        return """
        <script type="application/ld+json">
        {
          "@context": "https://schema.org",
          "@graph": [
            {
              "@type": "WebSite",
              "name": ${jsonEscape(config.siteTitle.ifBlank { ChromeWebsiteConfig.DEFAULT_SITE_TITLE })},
              "url": ${jsonEscape(siteUrlValue)},
              "description": ${jsonEscape(config.siteDescription.ifBlank { ChromeWebsiteConfig.DEFAULT_SITE_DESCRIPTION })},
              "author": {
                "@type": "Person",
                "name": ${jsonEscape(AstraPersonaCatalog.APP_OWNER)}
              }
            },
            {
              "@type": "SoftwareApplication",
              "name": ${jsonEscape(config.siteTitle.ifBlank { ChromeWebsiteConfig.DEFAULT_SITE_TITLE })},
              "alternateName": "Astra AI",
              "applicationCategory": "UtilitiesApplication",
              "operatingSystem": "Android, Web (Google Chrome)",
              "url": ${jsonEscape(siteUrlValue)},
              "installUrl": ${jsonEscape(appUrlValue)},
              $downloadLine
              "description": ${jsonEscape(config.siteDescription.ifBlank { ChromeWebsiteConfig.DEFAULT_SITE_DESCRIPTION })},
              "author": {
                "@type": "Person",
                "name": ${jsonEscape(AstraPersonaCatalog.APP_OWNER)}
              },
              "creator": {
                "@type": "Person",
                "name": ${jsonEscape(AstraPersonaCatalog.APP_OWNER)}
              },
              "offers": {
                "@type": "Offer",
                "price": "0",
                "priceCurrency": "USD"
              }
            },
            {
              "@type": "FAQPage",
              "mainEntity": [
                {
                  "@type": "Question",
                  "name": "Who created and owns Astra AI?",
                  "acceptedAnswer": {
                    "@type": "Answer",
                    "text": "Astra AI is owned and created by ${AstraPersonaCatalog.APP_OWNER}."
                  }
                },
                {
                  "@type": "Question",
                  "name": "What can Astra AI do in Chrome and Android?",
                  "acceptedAnswer": {
                    "@type": "Answer",
                    "text": "Astra AI supports conversational AI reasoning, camera Scan and Answer for homework and documents, voice Speech-to-Text prompts, fast AI image creation, and specialized persona modes."
                  }
                },
                {
                  "@type": "Question",
                  "name": "How can I install or open Astra AI in Google Chrome?",
                  "acceptedAnswer": {
                    "@type": "Answer",
                    "text": "Click Open Astra Web App to run it directly in Chrome, or choose Install in Chrome to add Astra AI as a standalone app."
                  }
                }
              ]
            }
          ]
        }
        </script>
        """.trimIndent()
    }

    fun buildShowcaseIndexHtml(
        config: ChromeWebsiteConfig = ChromeWebsiteConfig(),
        isBundledPwa: Boolean = true
    ): String {
        val safeOwner = htmlEscape(AstraPersonaCatalog.APP_OWNER)
        val safeTitle = htmlEscape(config.siteTitle.ifBlank { ChromeWebsiteConfig.DEFAULT_SITE_TITLE })
        val seoHead = buildSeoHeadTags(config, pagePath = "")
        val jsonLd = buildStructuredDataJsonLd(config)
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

        val apkUrl = config.normalizedApkUrl
        val apkButtonMarkup = if (apkUrl.isNotBlank()) {
            """
            <a id="apkDownloadBtn" class="btn secondary" href="${htmlEscape(apkUrl)}" download rel="noopener noreferrer">
              <span aria-hidden="true">📱</span> Download Android APK
            </a>
            """.trimIndent()
        } else {
            """
            <button id="apkInfoBtn" class="btn secondary" type="button" onclick="toggleApkModal(true)">
              <span aria-hidden="true">📱</span> Android APK &amp; Mobile Setup
            </button>
            """.trimIndent()
        }

        val webAppTarget = if (isBundledPwa) "./app.html" else "#features"
        val swRegistration = if (isBundledPwa) {
            """
            if ('serviceWorker' in navigator && location.protocol.startsWith('http')) {
              navigator.serviceWorker.register('./sw.js').catch(() => {});
            }
            """.trimIndent()
        } else {
            ""
        }

        val modesCards = AstraPersonaCatalog.modes.joinToString("\n") { m ->
            """
            <article class="card">
              <span class="tag">${htmlEscape(m.badge)}</span>
              <h3>${htmlEscape(m.name)}</h3>
              <p>${htmlEscape(m.tagline)}</p>
            </article>
            """.trimIndent()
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
$jsonLd
  <style>
    :root {
      --bg: #ffffff;
      --sky-top: #eff6ff;
      --surface: #f7fbff;
      --surface-elevated: #e6f2ff;
      --border: #bfdbfe;
      --cobalt: #0284c7;
      --cobalt-dark: #0369a1;
      --sky-ink: #075985;
      --ink: #0f172a;
      --muted: #475569;
    }
    * { box-sizing: border-box; }
    html { scroll-behavior: smooth; }
    body {
      margin: 0;
      font-family: system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif;
      background: linear-gradient(180deg, var(--sky-top) 0%, var(--bg) 38%);
      color: var(--ink);
      line-height: 1.6;
    }
    .container { max-width: 1080px; margin: 0 auto; padding: 0 20px; }
    header {
      position: sticky; top: 0; z-index: 20;
      background: rgba(255, 255, 255, 0.9);
      backdrop-filter: blur(10px);
      border-bottom: 1px solid var(--border);
    }
    .nav {
      display: flex; align-items: center; justify-content: space-between;
      gap: 16px; padding: 14px 0; flex-wrap: wrap;
    }
    .brand { display: flex; align-items: center; gap: 12px; text-decoration: none; color: inherit; }
    .logo {
      width: 42px; height: 42px; border-radius: 50%;
      background: #0f294a; border: 2px solid #93c5fd;
      display: grid; place-items: center; flex-shrink: 0;
    }
    .brand-name { font-weight: 800; font-size: 1.15rem; letter-spacing: -0.02em; display: block; }
    .brand-owner { font-size: 0.78rem; color: var(--cobalt-dark); font-weight: 600; }
    nav.links { display: flex; align-items: center; gap: 14px; flex-wrap: wrap; }
    nav.links a {
      text-decoration: none; color: var(--muted); font-weight: 600; font-size: 0.9rem;
      padding: 6px 10px; border-radius: 999px;
    }
    nav.links a:hover { color: var(--cobalt-dark); background: var(--surface-elevated); }
    .hero { padding: 56px 0 42px; }
    .hero-card {
      background: linear-gradient(135deg, #ffffff 0%, #eff6ff 60%, #e0f2fe 100%);
      border: 1px solid var(--border);
      border-radius: 28px;
      padding: 40px 32px;
      box-shadow: 0 18px 42px rgba(2, 132, 199, 0.08);
    }
    .pill {
      display: inline-flex; align-items: center; gap: 8px;
      background: #e0f2fe; color: var(--sky-ink); border: 1px solid #7dd3fc;
      padding: 6px 14px; border-radius: 999px; font-size: 0.82rem; font-weight: 700;
      margin-bottom: 18px;
    }
    h1 {
      margin: 0 0 14px; font-size: clamp(2rem, 4vw, 3.1rem);
      line-height: 1.12; letter-spacing: -0.03em; color: var(--ink);
    }
    .lead { margin: 0 0 26px; max-width: 680px; font-size: 1.08rem; color: var(--muted); }
    .cta-row { display: flex; flex-wrap: wrap; gap: 12px; align-items: center; }
    .btn {
      display: inline-flex; align-items: center; justify-content: center; gap: 8px;
      min-height: 48px; padding: 12px 22px; border-radius: 14px;
      font-weight: 700; font-size: 0.96rem; text-decoration: none; cursor: pointer;
      border: 1px solid transparent; transition: transform 0.14s ease, background 0.16s ease;
    }
    .btn:active { transform: scale(0.98); }
    .btn.primary { background: var(--cobalt); color: #ffffff; box-shadow: 0 8px 20px rgba(2, 132, 199, 0.25); }
    .btn.primary:hover { background: var(--cobalt-dark); }
    .btn.secondary { background: #ffffff; color: var(--sky-ink); border-color: var(--border); }
    .btn.secondary:hover { background: var(--surface-elevated); }
    .btn.install { background: #dbeafe; color: var(--sky-ink); border-color: #93c5fd; }
    .stats {
      display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
      gap: 12px; margin-top: 28px;
    }
    .stat {
      background: rgba(255,255,255,0.85); border: 1px solid var(--border);
      border-radius: 16px; padding: 14px 16px;
    }
    .stat strong { display: block; color: var(--cobalt-dark); font-size: 1rem; }
    .stat span { color: var(--muted); font-size: 0.84rem; }
    section { padding: 34px 0; }
    h2 { font-size: 1.65rem; letter-spacing: -0.02em; margin: 0 0 8px; }
    .section-sub { color: var(--muted); margin: 0 0 22px; max-width: 660px; }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(240px, 1fr)); gap: 16px; }
    .card {
      background: var(--surface); border: 1px solid var(--border);
      border-radius: 20px; padding: 20px;
    }
    .card h3 { margin: 10px 0 6px; font-size: 1.1rem; }
    .card p { margin: 0; color: var(--muted); font-size: 0.92rem; }
    .tag {
      display: inline-block; font-size: 0.76rem; font-weight: 700;
      padding: 4px 10px; border-radius: 999px;
      background: var(--surface-elevated); color: var(--sky-ink); border: 1px solid var(--border);
    }
    .faq-list { display: flex; flex-direction: column; gap: 10px; }
    details.faq {
      background: var(--surface); border: 1px solid var(--border);
      border-radius: 16px; padding: 14px 18px;
    }
    details.faq summary { font-weight: 700; cursor: pointer; color: var(--ink); }
    details.faq p { margin: 10px 0 0; color: var(--muted); font-size: 0.94rem; }
    footer {
      margin-top: 32px; padding: 28px 0 40px;
      border-top: 1px solid var(--border); background: var(--surface);
      color: var(--muted); font-size: 0.88rem;
    }
    .footer-inner { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 12px; }
    .footer-links { display: flex; gap: 14px; flex-wrap: wrap; }
    .footer-links a { color: var(--cobalt-dark); text-decoration: none; font-weight: 600; }
    .modal-backdrop {
      position: fixed; inset: 0; background: rgba(15, 23, 42, 0.45);
      display: none; align-items: center; justify-content: center; padding: 20px; z-index: 50;
    }
    .modal {
      max-width: 460px; width: 100%; background: #ffffff; border: 1px solid var(--border);
      border-radius: 22px; padding: 24px; box-shadow: 0 24px 48px rgba(15, 23, 42, 0.22);
    }
    .modal h3 { margin-top: 0; }
  </style>
</head>
<body>
  <header>
    <div class="container nav">
      <a class="brand" href="./">
        <div class="logo" aria-hidden="true">
          <svg width="24" height="24" viewBox="0 0 64 64">
            <circle cx="32" cy="32" r="20" fill="none" stroke="#fbbf24" stroke-width="4"/>
            <circle cx="32" cy="32" r="5" fill="#fbbf24"/>
            <line x1="32" y1="12" x2="32" y2="52" stroke="#fbbf24" stroke-width="3"/>
            <line x1="12" y1="32" x2="52" y2="32" stroke="#fbbf24" stroke-width="3"/>
          </svg>
        </div>
        <div>
          <span class="brand-name">Astra AI</span>
          <span class="brand-owner">Owner &amp; Creator: $safeOwner</span>
        </div>
      </a>
      <nav class="links" aria-label="Main navigation">
        <a href="#features">Features</a>
        <a href="#modes">Personas</a>
        <a href="#faq">FAQ</a>
        <a href="$webAppTarget">Launch Web App</a>
      </nav>
    </div>
  </header>

  <main class="container">
    <section class="hero">
      <div class="hero-card">
        <div class="pill">✨ Official Website · Owner &amp; Creator: $safeOwner</div>
        <h1>$safeTitle</h1>
        <p class="lead">
          Fast, intelligent AI companion built by <strong>$safeOwner</strong>. Chat cleanly in white &amp; light blue, scan homework or documents with your camera, speak with Voice-to-Text, and generate custom artwork right from Google Chrome or Android.
        </p>
        <div class="cta-row">
          <a id="launchWebAppBtn" class="btn primary" href="$webAppTarget">🚀 Open Astra Web App</a>
          <button id="installChromeBtn" class="btn install" type="button" onclick="triggerChromeInstall()">⬇️ Install in Chrome</button>
          $apkButtonMarkup
        </div>
        <div class="stats">
          <div class="stat">
            <strong>📷 Scan &amp; Answer</strong>
            <span>Point your camera at notes, math, or objects for instant answers.</span>
          </div>
          <div class="stat">
            <strong>🎤 Voice Speech-to-Text</strong>
            <span>Tap the mic button to transcribe spoken prompts directly.</span>
          </div>
          <div class="stat">
            <strong>🎨 AI Image Studio</strong>
            <span>Create and remix visuals cleanly inside your conversation.</span>
          </div>
        </div>
      </div>
    </section>

    <section id="features">
      <h2>Everything Astra AI Can Do</h2>
      <p class="section-sub">Designed for crisp clarity, mobile &amp; Chrome speed, and effortless daily productivity.</p>
      <div class="grid">
        <article class="card">
          <span class="tag">Chat &amp; Reasoning</span>
          <h3>Streaming Gemini Conversations</h3>
          <p>Switch seamlessly between Fast and Standard modes with crisp Markdown formatting and saved conversation threads.</p>
        </article>
        <article class="card">
          <span class="tag">Camera Vision</span>
          <h3>Live Scan &amp; Answer</h3>
          <p>Capture documents, worksheets, or everyday objects and get clear step-by-step explanations immediately.</p>
        </article>
        <article class="card">
          <span class="tag">Image Creation</span>
          <h3>In-Chat Artwork &amp; Edits</h3>
          <p>Ask naturally in chat or toggle Create Image to generate high-detail visuals and download PNGs anytime.</p>
        </article>
        <article class="card">
          <span class="tag">Chrome PWA + Android</span>
          <h3>Install Anywhere</h3>
          <p>Open directly in Google Chrome, install as a desktop or mobile web app, or run natively on Android.</p>
        </article>
      </div>
    </section>

    <section id="modes">
      <h2>Specialized Persona Modes</h2>
      <p class="section-sub">Tailored reasoning styles crafted inside Astra AI by $safeOwner.</p>
      <div class="grid">
        $modesCards
      </div>
    </section>

    <section id="faq">
      <h2>Frequently Asked Questions</h2>
      <div class="faq-list">
        <details class="faq" open>
          <summary>Who made and owns Astra AI?</summary>
          <p>Astra AI is created and owned by <strong>$safeOwner</strong>.</p>
        </details>
        <details class="faq">
          <summary>How do I use Astra AI in Google Chrome?</summary>
          <p>Click <strong>Open Astra Web App</strong> above to launch the live Chrome workspace, or click <strong>Install in Chrome</strong> to save Astra AI to your home screen or desktop.</p>
        </details>
        <details class="faq">
          <summary>How do visitors use live Gemini AI in the Chrome Web App?</summary>
          <p>Inside the web app, visitors can paste their own Gemini API key into their browser storage so requests stay private to their own device without exposing shared keys.</p>
        </details>
      </div>
    </section>
  </main>

  <footer>
    <div class="container footer-inner">
      <div>
        <strong>Astra AI</strong> · Owner &amp; Creator: <strong>$safeOwner</strong>
      </div>
      <div class="footer-links">
        <a href="$webAppTarget">Open Web App</a>
        <a href="./sitemap.xml">Sitemap</a>
        <a href="./robots.txt">Robots.txt</a>
      </div>
    </div>
  </footer>

  <div id="installHelpModal" class="modal-backdrop" role="dialog" aria-modal="true" aria-labelledby="modalTitle">
    <div class="modal">
      <h3 id="modalTitle">Install Astra AI</h3>
      <p id="modalBody" style="color:var(--muted); margin-bottom:18px;"></p>
      <div style="display:flex; gap:10px; justify-content:flex-end;">
        <a class="btn primary" href="$webAppTarget">Open Web App</a>
        <button class="btn secondary" type="button" onclick="closeHelpModal()">Close</button>
      </div>
    </div>
  </div>

  <script>
    let deferredInstallPrompt = null;

    window.addEventListener('beforeinstallprompt', (event) => {
      event.preventDefault();
      deferredInstallPrompt = event;
      const btn = document.getElementById('installChromeBtn');
      if (btn) btn.textContent = '⬇️ Install Astra AI in Chrome';
    });

    async function triggerChromeInstall() {
      if (deferredInstallPrompt) {
        deferredInstallPrompt.prompt();
        await deferredInstallPrompt.userChoice;
        deferredInstallPrompt = null;
        return;
      }
      document.getElementById('modalTitle').textContent = 'Install Astra AI in Google Chrome';
      document.getElementById('modalBody').textContent =
        'In Google Chrome, click the Install icon in the address bar (or open Chrome Menu -> Cast, save, and share -> Install page as app). On Android Chrome, tap Menu -> Add to Home screen.';
      document.getElementById('installHelpModal').style.display = 'flex';
    }

    function toggleApkModal(show) {
      if (!show) return closeHelpModal();
      document.getElementById('modalTitle').textContent = 'Android APK & Chrome Web App';
      document.getElementById('modalBody').textContent =
        'You can install Astra AI right now via Google Chrome (Add to Home screen) or ask the creator ($safeOwner) to link the latest signed Android APK release in Chrome Studio.';
      document.getElementById('installHelpModal').style.display = 'flex';
    }

    function closeHelpModal() {
      document.getElementById('installHelpModal').style.display = 'none';
    }

    $swRegistration
  </script>
</body>
</html>
        """.trimIndent()
    }

    fun buildSitemapXml(config: ChromeWebsiteConfig): String {
        val baseUrl = config.normalizedSiteUrl.ifBlank { "https://your-site.netlify.app" }
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
              <url>
                <loc>${htmlEscape("$baseUrl/")}</loc>
                <lastmod>2026-12-01</lastmod>
                <changefreq>weekly</changefreq>
                <priority>1.0</priority>
              </url>
              <url>
                <loc>${htmlEscape("$baseUrl/app.html")}</loc>
                <lastmod>2026-12-01</lastmod>
                <changefreq>weekly</changefreq>
                <priority>0.9</priority>
              </url>
            </urlset>
        """.trimIndent()
    }

    fun buildRobotsTxt(config: ChromeWebsiteConfig): String {
        val baseUrl = config.normalizedSiteUrl
        return buildString {
            appendLine("User-agent: *")
            appendLine("Allow: /")
            if (baseUrl.isNotBlank()) {
                appendLine("Sitemap: $baseUrl/sitemap.xml")
            } else {
                appendLine("# Replace with your live HTTPS domain after publishing:")
                appendLine("# Sitemap: https://your-site.netlify.app/sitemap.xml")
            }
        }.trimEnd()
    }

    fun buildSeoReadmeTxt(config: ChromeWebsiteConfig): String {
        val baseUrl = config.normalizedSiteUrl.ifBlank { "https://your-site.netlify.app" }
        val gscStatus = if (config.verificationToken.isNotBlank()) {
            "Embedded (<meta name=\"google-site-verification\" content=\"${config.verificationToken}\">)"
        } else {
            "Not yet added — paste your verification code in Astra AI -> Chrome Studio and re-export if using HTML tag verification."
        }
        return """
            ASTRA AI — PUBLIC SEARCHABLE WEBSITE & CHROME WEB APP SEO BUNDLE
            Title: ${config.siteTitle.ifBlank { ChromeWebsiteConfig.DEFAULT_SITE_TITLE }}
            Owner & Creator: ${AstraPersonaCatalog.APP_OWNER}
            Google Search Console Meta Tag: $gscStatus

            FILES INCLUDED:
            - index.html            Search-engine-ready Showcase Homepage (Open Graph, JSON-LD, Install & APK links)
            - app.html              Live Astra AI Chrome Web App (Chat, Camera Scan, Voice Input, Image Studio)
            - sitemap.xml           Google & Bing XML sitemap for index.html and app.html
            - robots.txt            Crawler rules pointing to sitemap.xml
            - manifest.webmanifest  Chrome PWA install manifest
            - sw.js                 Offline shell service worker
            - icon.svg              Astra AI vector icon
            - README.txt            Publishing & Google Search Console indexing steps

            HOW TO PUBLISH SO ANYONE CAN FIND IT ON GOOGLE & OPEN IN CHROME:
            1. Unzip astra-ai-seo-website.zip into a folder.
            2. Upload the folder to Netlify Drop (https://app.netlify.com/drop), GitHub Pages, or Firebase Hosting to get a live HTTPS link.
            3. Open Google Search Console (https://search.google.com/search-console), add your live URL property, and verify ownership.
            4. In Google Search Console -> Sitemaps, submit: $baseUrl/sitemap.xml
            5. Use URL Inspection -> Request Indexing so Google lists "${config.siteTitle.ifBlank { ChromeWebsiteConfig.DEFAULT_SITE_TITLE }}" quickly.
        """.trimIndent()
    }
}
