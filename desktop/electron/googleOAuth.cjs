"use strict";

const crypto = require("node:crypto");
const fs = require("node:fs");
const http = require("node:http");
const path = require("node:path");

const GOOGLE_AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth";
const GOOGLE_TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token";
const DEFAULT_SCOPES = "openid email profile";
const CALLBACK_PATH = "/oauth2callback";
const DEFAULT_TIMEOUT_MS = 180_000;
const CLIENT_ID_PATTERN = /^[0-9]+-[a-z0-9._-]+\.apps\.googleusercontent\.com$/i;

function base64UrlEncode(buffer) {
  return buffer
    .toString("base64")
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/g, "");
}

function generatePkcePair() {
  const codeVerifier = base64UrlEncode(crypto.randomBytes(32));
  const codeChallenge = base64UrlEncode(
    crypto.createHash("sha256").update(codeVerifier).digest()
  );
  return { codeVerifier, codeChallenge };
}

function generateState() {
  return base64UrlEncode(crypto.randomBytes(24));
}

function safeEqualString(a, b) {
  if (typeof a !== "string" || typeof b !== "string") return false;
  const bufA = Buffer.from(a, "utf8");
  const bufB = Buffer.from(b, "utf8");
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

function escapeHtml(raw) {
  return String(raw ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function isValidGoogleClientId(raw) {
  return typeof raw === "string" && CLIENT_ID_PATTERN.test(raw.trim());
}

function buildAuthorizationUrl({
  clientId,
  redirectUri,
  state,
  codeChallenge,
  scope = DEFAULT_SCOPES,
  authEndpoint = GOOGLE_AUTH_ENDPOINT
}) {
  const params = new URLSearchParams({
    client_id: clientId,
    redirect_uri: redirectUri,
    response_type: "code",
    scope,
    state,
    code_challenge: codeChallenge,
    code_challenge_method: "S256",
    prompt: "select_account",
    access_type: "online"
  });
  return `${authEndpoint}?${params.toString()}`;
}

function renderCallbackPage({ success, title, message }) {
  const accent = success ? "#0f766e" : "#b91c1c";
  const softBg = success ? "#e6f4f1" : "#fee2e2";
  const icon = success ? "&#10003;" : "&#9888;";
  return `<!doctype html>
<html lang="bn">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>${escapeHtml(title)}</title>
  <style>
    body {
      margin: 0;
      min-height: 100vh;
      display: flex;
      align-items: center;
      justify-content: center;
      font-family: "Segoe UI", "Nirmala UI", "Noto Sans Bengali", system-ui, sans-serif;
      background: #f3f7f5;
      color: #10241d;
      padding: 24px;
    }
    .card {
      max-width: 440px;
      width: 100%;
      background: #ffffff;
      border: 1px solid #dce7e1;
      border-radius: 18px;
      padding: 32px 28px;
      text-align: center;
      box-shadow: 0 18px 44px rgba(16, 36, 29, 0.1);
    }
    .badge {
      width: 58px;
      height: 58px;
      border-radius: 999px;
      margin: 0 auto 16px;
      display: flex;
      align-items: center;
      justify-content: center;
      background: ${softBg};
      color: ${accent};
      font-size: 28px;
      font-weight: 800;
    }
    h1 { margin: 0 0 10px; font-size: 20px; color: #10241d; }
    p { margin: 0; font-size: 14px; line-height: 1.65; color: #526b61; }
  </style>
</head>
<body>
  <div class="card">
    <div class="badge">${icon}</div>
    <h1>${escapeHtml(title)}</h1>
    <p>${escapeHtml(message)}</p>
  </div>
  ${success ? "<script>setTimeout(function(){window.close();},1800);</script>" : ""}
</body>
</html>`;
}

function readStoredOAuthConfig(configPath) {
  try {
    if (!configPath || !fs.existsSync(configPath)) return {};
    const parsed = JSON.parse(fs.readFileSync(configPath, "utf8"));
    return {
      clientId: typeof parsed.clientId === "string" ? parsed.clientId.trim() : "",
      clientSecret: typeof parsed.clientSecret === "string" ? parsed.clientSecret.trim() : ""
    };
  } catch {
    return {};
  }
}

function saveStoredOAuthConfig(configPath, { clientId, clientSecret }) {
  const cleanId = String(clientId ?? "").trim();
  const cleanSecret = String(clientSecret ?? "").trim();
  if (cleanId && !isValidGoogleClientId(cleanId)) {
    throw new Error(
      "সঠিক Google Desktop OAuth Client ID দিন (যেমন: 123456-abc.apps.googleusercontent.com)।"
    );
  }
  const dir = path.dirname(configPath);
  fs.mkdirSync(dir, { recursive: true });
  const payload = JSON.stringify(
    {
      clientId: cleanId,
      clientSecret: cleanSecret
    },
    null,
    2
  );
  fs.writeFileSync(configPath, payload, { encoding: "utf8", mode: 0o600 });
  return {
    configured: Boolean(cleanId),
    clientId: cleanId,
    hasClientSecret: Boolean(cleanSecret)
  };
}

function resolveOAuthConfig({ configPath, env = process.env, defaultsPath = "" }) {
  const stored = readStoredOAuthConfig(configPath);
  const defaults = defaultsPath ? readStoredOAuthConfig(defaultsPath) : {};
  const envClientId = String(
    env.BMAS_GOOGLE_CLIENT_ID ||
    env.GOOGLE_OAUTH_CLIENT_ID ||
    env.VITE_GOOGLE_OAUTH_CLIENT_ID ||
    ""
  ).trim();
  const envClientSecret = String(
    env.BMAS_GOOGLE_CLIENT_SECRET ||
    env.GOOGLE_OAUTH_CLIENT_SECRET ||
    ""
  ).trim();

  const clientId = stored.clientId || envClientId || defaults.clientId || "";
  const clientSecret = stored.clientSecret || envClientSecret || defaults.clientSecret || "";
  const source = stored.clientId
    ? "USER_CONFIG"
    : envClientId
      ? "ENV"
      : defaults.clientId
        ? "PACKAGED_DEFAULT"
        : "NONE";

  return {
    configured: isValidGoogleClientId(clientId),
    clientId,
    clientSecret,
    hasClientSecret: Boolean(clientSecret),
    source
  };
}

async function exchangeCodeForTokens({
  code,
  clientId,
  clientSecret = "",
  redirectUri,
  codeVerifier,
  tokenEndpoint = GOOGLE_TOKEN_ENDPOINT,
  fetchImpl = globalThis.fetch
}) {
  const body = new URLSearchParams({
    client_id: clientId,
    code,
    code_verifier: codeVerifier,
    grant_type: "authorization_code",
    redirect_uri: redirectUri
  });
  if (clientSecret) {
    body.set("client_secret", clientSecret);
  }

  const response = await fetchImpl(tokenEndpoint, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: body.toString()
  });

  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const errCode = String(payload.error || "");
    const errDesc = String(payload.error_description || "");
    if (errCode === "invalid_client" || errDesc.toLowerCase().includes("client_secret")) {
      throw new Error(
        "Google OAuth ক্লায়েন্ট সেটিং সঠিক নয়। Desktop OAuth Client ID (এবং প্রয়োজনে Client Secret) যাচাই করুন।"
      );
    }
    if (errCode === "redirect_uri_mismatch") {
      throw new Error(
        "Google OAuth Redirect URI মিলছে না। Google Cloud Console-এ 'Desktop app' ধরনের OAuth Client ID ব্যবহার করুন।"
      );
    }
    if (errCode === "invalid_grant") {
      throw new Error("অনুমোদনের মেয়াদ শেষ হয়ে গেছে। অনুগ্রহ করে আবার Google সাইন-ইন করুন।");
    }
    throw new Error(
      errDesc || errCode || "Google টোকেন যাচাই করা যায়নি। পুনরায় চেষ্টা করুন।"
    );
  }

  const idToken = typeof payload.id_token === "string" ? payload.id_token : "";
  const accessToken = typeof payload.access_token === "string" ? payload.access_token : "";
  if (!idToken || idToken.split(".").length !== 3) {
    throw new Error("Google থেকে বৈধ আইডি টোকেন পাওয়া যায়নি।");
  }
  return { idToken, accessToken };
}

function createGoogleDesktopOAuthController() {
  let activeCancel = null;

  function cancelActiveFlow(reason = "CANCELLED") {
    if (activeCancel) {
      const fn = activeCancel;
      activeCancel = null;
      fn(reason);
      return true;
    }
    return false;
  }

  async function startSignIn({
    clientId,
    clientSecret = "",
    openExternal,
    onCompleteFocus,
    timeoutMs = DEFAULT_TIMEOUT_MS,
    authEndpoint = GOOGLE_AUTH_ENDPOINT,
    tokenEndpoint = GOOGLE_TOKEN_ENDPOINT,
    fetchImpl = globalThis.fetch
  }) {
    if (!isValidGoogleClientId(clientId)) {
      const err = new Error(
        "Google Desktop OAuth Client ID সেট করা নেই। নিচের 'Google OAuth সেটিং' থেকে আপনার Desktop app Client ID দিন।"
      );
      err.code = "OAUTH_NOT_CONFIGURED";
      throw err;
    }
    if (typeof openExternal !== "function") {
      throw new Error("সিস্টেম ব্রাউজার খোলার হ্যান্ডলার পাওয়া যায়নি।");
    }

    // Cancel any previous pending login attempt so no stale loopback server remains open.
    cancelActiveFlow("SUPERSEDED");

    const { codeVerifier, codeChallenge } = generatePkcePair();
    const expectedState = generateState();

    return new Promise((resolve, reject) => {
      let settled = false;
      let timer = null;
      let server = null;

      function cleanup() {
        if (timer) {
          clearTimeout(timer);
          timer = null;
        }
        if (activeCancel === cancelSelf) {
          activeCancel = null;
        }
        if (server) {
          const s = server;
          server = null;
          try {
            s.close();
          } catch {
            // ignore close errors
          }
        }
      }

      function finishResolve(result) {
        if (settled) return;
        settled = true;
        cleanup();
        if (typeof onCompleteFocus === "function") {
          try {
            onCompleteFocus();
          } catch {
            // ignore focus errors
          }
        }
        resolve(result);
      }

      function finishReject(error) {
        if (settled) return;
        settled = true;
        cleanup();
        if (typeof onCompleteFocus === "function") {
          try {
            onCompleteFocus();
          } catch {
            // ignore focus errors
          }
        }
        reject(error);
      }

      function cancelSelf(reason) {
        const message =
          reason === "SUPERSEDED"
            ? "নতুন সাইন-ইন অনুরোধ শুরু হয়েছে।"
            : "Google সাইন-ইন বাতিল করা হয়েছে।";
        const err = new Error(message);
        err.code = reason === "SUPERSEDED" ? "OAUTH_SUPERSEDED" : "OAUTH_CANCELLED";
        finishReject(err);
      }

      activeCancel = cancelSelf;

      server = http.createServer(async (req, res) => {
        if (settled) {
          res.writeHead(409, { "Content-Type": "text/plain; charset=utf-8", Connection: "close" });
          res.end("OAuth flow already completed.");
          return;
        }
        const reqUrl = new URL(req.url || "/", "http://127.0.0.1");
        if (reqUrl.pathname !== CALLBACK_PATH) {
          res.writeHead(404, { "Content-Type": "text/plain; charset=utf-8", Connection: "close" });
          res.end("Not found");
          return;
        }

        const oauthError = reqUrl.searchParams.get("error");
        const oauthErrorDesc = reqUrl.searchParams.get("error_description");
        const code = reqUrl.searchParams.get("code");
        const returnedState = reqUrl.searchParams.get("state") || "";

        if (!safeEqualString(returnedState, expectedState)) {
          const html = renderCallbackPage({
            success: false,
            title: "নিরাপত্তা যাচাই ব্যর্থ",
            message: "OAuth state মিলেনি। অনুগ্রহ করে এই ট্যাবটি বন্ধ করে PC অ্যাপ থেকে পুনরায় চেষ্টা করুন।"
          });
          res.writeHead(400, { "Content-Type": "text/html; charset=utf-8", Connection: "close" });
          res.end(html);
          const err = new Error("Google সাইন-ইন নিরাপত্তা যাচাই (state) ব্যর্থ হয়েছে। আবার চেষ্টা করুন।");
          err.code = "OAUTH_STATE_MISMATCH";
          finishReject(err);
          return;
        }

        if (oauthError) {
          const friendly =
            oauthError === "access_denied"
              ? "আপনি Google সাইন-ইন অনুমতি বাতিল করেছেন।"
              : oauthErrorDesc || `Google OAuth ত্রুটি: ${oauthError}`;
          const html = renderCallbackPage({
            success: false,
            title: "সাইন-ইন সম্পন্ন হয়নি",
            message: `${friendly} এই ট্যাবটি বন্ধ করে PC অ্যাপে ফিরে যান।`
          });
          res.writeHead(400, { "Content-Type": "text/html; charset=utf-8", Connection: "close" });
          res.end(html);
          const err = new Error(friendly);
          err.code = oauthError === "access_denied" ? "OAUTH_CANCELLED" : "OAUTH_PROVIDER_ERROR";
          finishReject(err);
          return;
        }

        if (!code) {
          const html = renderCallbackPage({
            success: false,
            title: "অনুমোদন কোড পাওয়া যায়নি",
            message: "Google থেকে অনুমোদন কোড পাওয়া যায়নি। এই ট্যাবটি বন্ধ করে আবার চেষ্টা করুন।"
          });
          res.writeHead(400, { "Content-Type": "text/html; charset=utf-8", Connection: "close" });
          res.end(html);
          const err = new Error("Google থেকে অনুমোদন কোড পাওয়া যায়নি।");
          err.code = "OAUTH_NO_CODE";
          finishReject(err);
          return;
        }

        const addr = server && server.address();
        const port = addr && typeof addr === "object" ? addr.port : 0;
        const redirectUri = `http://127.0.0.1:${port}${CALLBACK_PATH}`;

        try {
          const tokens = await exchangeCodeForTokens({
            code,
            clientId: clientId.trim(),
            clientSecret: String(clientSecret || "").trim(),
            redirectUri,
            codeVerifier,
            tokenEndpoint,
            fetchImpl
          });
          const html = renderCallbackPage({
            success: true,
            title: "Google সাইন-ইন সফল হয়েছে",
            message: "আপনার অ্যাকাউন্ট যাচাই করা হয়েছে। এখন স্বয়ংক্রিয়ভাবে PC অ্যাপে ফিরে যাচ্ছেন — এই ট্যাবটি বন্ধ করতে পারেন।"
          });
          res.writeHead(200, { "Content-Type": "text/html; charset=utf-8", Connection: "close" });
          res.end(html);
          finishResolve(tokens);
        } catch (exchangeErr) {
          const msg =
            exchangeErr instanceof Error
              ? exchangeErr.message
              : "Google টোকেন বিনিময় ব্যর্থ হয়েছে।";
          const html = renderCallbackPage({
            success: false,
            title: "লগইন যাচাই ব্যর্থ",
            message: `${msg} এই ট্যাবটি বন্ধ করে PC অ্যাপ থেকে পুনরায় চেষ্টা করুন।`
          });
          res.writeHead(500, { "Content-Type": "text/html; charset=utf-8", Connection: "close" });
          res.end(html);
          finishReject(
            exchangeErr instanceof Error ? exchangeErr : new Error(msg)
          );
        }
      });

      server.on("error", (listenErr) => {
        const err = new Error(
          `লোকাল OAuth লিসেনার শুরু করা যায়নি: ${listenErr.message}`
        );
        err.code = "OAUTH_LOOPBACK_ERROR";
        finishReject(err);
      });

      server.listen(0, "127.0.0.1", async () => {
        if (settled || !server) return;
        const address = server.address();
        const port = address && typeof address === "object" ? address.port : 0;
        const redirectUri = `http://127.0.0.1:${port}${CALLBACK_PATH}`;
        const authUrl = buildAuthorizationUrl({
          clientId: clientId.trim(),
          redirectUri,
          state: expectedState,
          codeChallenge,
          authEndpoint
        });

        timer = setTimeout(() => {
          const err = new Error(
            "Google সাইন-ইনের সময়সীমা শেষ হয়েছে (৩ মিনিট)। অনুগ্রহ করে আবার চেষ্টা করুন।"
          );
          err.code = "OAUTH_TIMEOUT";
          finishReject(err);
        }, timeoutMs);

        try {
          await openExternal(authUrl);
        } catch (openErr) {
          const err = new Error(
            `সিস্টেম ব্রাউজার খোলা যায়নি: ${openErr instanceof Error ? openErr.message : String(openErr)}`
          );
          err.code = "OAUTH_BROWSER_ERROR";
          finishReject(err);
        }
      });
    });
  }

  return {
    startSignIn,
    cancelActiveFlow
  };
}

module.exports = {
  GOOGLE_AUTH_ENDPOINT,
  GOOGLE_TOKEN_ENDPOINT,
  CALLBACK_PATH,
  generatePkcePair,
  generateState,
  safeEqualString,
  escapeHtml,
  isValidGoogleClientId,
  buildAuthorizationUrl,
  renderCallbackPage,
  readStoredOAuthConfig,
  saveStoredOAuthConfig,
  resolveOAuthConfig,
  exchangeCodeForTokens,
  createGoogleDesktopOAuthController
};
