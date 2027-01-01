import test from "node:test";
import assert from "node:assert/strict";
import crypto from "node:crypto";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const {
  generatePkcePair,
  isValidGoogleClientId,
  buildAuthorizationUrl,
  escapeHtml,
  resolveOAuthConfig,
  saveStoredOAuthConfig,
  createGoogleDesktopOAuthController
} = require("../electron/googleOAuth.cjs");

const FAKE_CLIENT_ID = "123456789012-desktopclient.apps.googleusercontent.com";
const FAKE_JWT = "header.payload.signature";

test("isValidGoogleClientId validates Google OAuth client ID format strictly", () => {
  assert.equal(isValidGoogleClientId(FAKE_CLIENT_ID), true);
  assert.equal(isValidGoogleClientId("not-a-client-id"), false);
  assert.equal(isValidGoogleClientId(""), false);
  assert.equal(isValidGoogleClientId("https://evil.apps.googleusercontent.com"), false);
});

test("generatePkcePair creates RFC 7636 S256 verifier and matching challenge", () => {
  const { codeVerifier, codeChallenge } = generatePkcePair();
  assert.ok(codeVerifier.length >= 43);
  const expected = crypto
    .createHash("sha256")
    .update(codeVerifier)
    .digest("base64")
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/g, "");
  assert.equal(codeChallenge, expected);
});

test("buildAuthorizationUrl sets PKCE S256, loopback redirect, select_account, and state", () => {
  const url = new URL(
    buildAuthorizationUrl({
      clientId: FAKE_CLIENT_ID,
      redirectUri: "http://127.0.0.1:54321/oauth2callback",
      state: "test-state-123",
      codeChallenge: "challenge-xyz"
    })
  );
  assert.equal(url.origin, "https://accounts.google.com");
  assert.equal(url.searchParams.get("response_type"), "code");
  assert.equal(url.searchParams.get("code_challenge_method"), "S256");
  assert.equal(url.searchParams.get("code_challenge"), "challenge-xyz");
  assert.equal(url.searchParams.get("state"), "test-state-123");
  assert.equal(url.searchParams.get("prompt"), "select_account");
  assert.equal(url.searchParams.get("scope"), "openid email profile");
});

test("saveStoredOAuthConfig and resolveOAuthConfig persist securely and respect priority", () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), "bmas-oauth-test-"));
  const cfgPath = path.join(tmpDir, "oauth-config.json");
  try {
    const empty = resolveOAuthConfig({ configPath: cfgPath, env: {} });
    assert.equal(empty.configured, false);
    assert.equal(empty.source, "NONE");

    assert.throws(() => saveStoredOAuthConfig(cfgPath, { clientId: "bad-id" }));

    const envOnly = resolveOAuthConfig({
      configPath: cfgPath,
      env: { BMAS_GOOGLE_CLIENT_ID: FAKE_CLIENT_ID }
    });
    assert.equal(envOnly.configured, true);
    assert.equal(envOnly.source, "ENV");

    const saved = saveStoredOAuthConfig(cfgPath, {
      clientId: FAKE_CLIENT_ID,
      clientSecret: "sec-123"
    });
    assert.equal(saved.configured, true);
    assert.equal(saved.hasClientSecret, true);

    const resolved = resolveOAuthConfig({ configPath: cfgPath, env: {} });
    assert.equal(resolved.configured, true);
    assert.equal(resolved.source, "USER_CONFIG");
    assert.equal(resolved.clientSecret, "sec-123");
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test("loopback PKCE flow exchanges code, verifies S256 verifier, returns tokens, and focuses window", async () => {
  const controller = createGoogleDesktopOAuthController();
  let focused = 0;
  let capturedAuthUrl = "";
  let exchangedBody = null;

  const resultPromise = controller.startSignIn({
    clientId: FAKE_CLIENT_ID,
    clientSecret: "desktop-secret",
    onCompleteFocus: () => {
      focused += 1;
    },
    openExternal: async (authUrl) => {
      capturedAuthUrl = authUrl;
      const parsed = new URL(authUrl);
      const redirectUri = parsed.searchParams.get("redirect_uri");
      const state = parsed.searchParams.get("state");
      assert.match(redirectUri, /^http:\/\/127\.0\.0\.1:\d+\/oauth2callback$/);
      const cbRes = await fetch(
        `${redirectUri}?code=auth-code-999&state=${encodeURIComponent(state)}`
      );
      assert.equal(cbRes.status, 200);
      const html = await cbRes.text();
      assert.ok(html.includes("Google সাইন-ইন সফল হয়েছে"));
    },
    fetchImpl: async (_url, opts) => {
      exchangedBody = new URLSearchParams(opts.body);
      return new Response(
        JSON.stringify({ id_token: FAKE_JWT, access_token: "ya29.test" }),
        { status: 200, headers: { "Content-Type": "application/json" } }
      );
    }
  });

  const tokens = await resultPromise;
  assert.equal(tokens.idToken, FAKE_JWT);
  assert.equal(tokens.accessToken, "ya29.test");
  assert.equal(focused, 1);

  const authParams = new URL(capturedAuthUrl).searchParams;
  const verifier = exchangedBody.get("code_verifier");
  const expectedChallenge = crypto
    .createHash("sha256")
    .update(verifier)
    .digest("base64")
    .replace(/\+/g, "-")
    .replace(/\//g, "_")
    .replace(/=+$/g, "");
  assert.equal(expectedChallenge, authParams.get("code_challenge"));
  assert.equal(exchangedBody.get("code"), "auth-code-999");
  assert.equal(exchangedBody.get("client_id"), FAKE_CLIENT_ID);
  assert.equal(exchangedBody.get("client_secret"), "desktop-secret");
});

test("loopback PKCE flow rejects CSRF state mismatch", async () => {
  const controller = createGoogleDesktopOAuthController();

  await assert.rejects(
    controller.startSignIn({
      clientId: FAKE_CLIENT_ID,
      openExternal: async (authUrl) => {
        const redirectUri = new URL(authUrl).searchParams.get("redirect_uri");
        const res = await fetch(`${redirectUri}?code=evil-code&state=wrong-state`);
        assert.equal(res.status, 400);
      }
    }),
    (err) => err.code === "OAUTH_STATE_MISMATCH"
  );
});

test("loopback PKCE flow handles access_denied cancellation and escapes XSS in error description", async () => {
  const controller = createGoogleDesktopOAuthController();

  await assert.rejects(
    controller.startSignIn({
      clientId: FAKE_CLIENT_ID,
      openExternal: async (authUrl) => {
        const params = new URL(authUrl).searchParams;
        const redirectUri = params.get("redirect_uri");
        const state = params.get("state");
        const xss = "<script>alert(1)</script>";
        const res = await fetch(
          `${redirectUri}?error=invalid_request&error_description=${encodeURIComponent(xss)}&state=${encodeURIComponent(state)}`
        );
        assert.equal(res.status, 400);
        const body = await res.text();
        assert.equal(body.includes("<script>alert(1)</script>"), false);
        assert.ok(body.includes(escapeHtml(xss)));
      }
    }),
    (err) => err.code === "OAUTH_PROVIDER_ERROR"
  );
});

test("cancelActiveFlow cleanly aborts waiting OAuth listener and rejects unconfigured clientId", async () => {
  const controller = createGoogleDesktopOAuthController();
  await assert.rejects(
    controller.startSignIn({ clientId: "", openExternal: async () => {} }),
    (err) => err.code === "OAUTH_NOT_CONFIGURED"
  );

  const pending = controller.startSignIn({
    clientId: FAKE_CLIENT_ID,
    timeoutMs: 10_000,
    openExternal: async () => {
      // Simulate user leaving browser open and clicking Cancel in the desktop app.
      setTimeout(() => controller.cancelActiveFlow("CANCELLED"), 20);
    }
  });
  await assert.rejects(pending, (err) => err.code === "OAUTH_CANCELLED");
});
