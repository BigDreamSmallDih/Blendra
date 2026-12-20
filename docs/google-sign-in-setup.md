# Google Sign-In setup (Google Cloud Console, free, no credit card)

Do this once. Send the two values marked **SEND** back to Claude.

1. Open https://console.cloud.google.com and sign in with the Google account that will own the app.
2. Top bar, project picker, **New project**, name it `Blendra`, **Create**, then select it.
3. Menu, **APIs & Services**, **OAuth consent screen** (also called **Google Auth Platform**). Choose **External**.
   App name `Blendra`, support email and developer email: yours. Save. Leave it in **Testing** and add your own Gmail
   (and any friend's) under **Test users**. To let anyone sign in, press **Publish app** later. Sign-in with only the
   basic scopes (openid, email, profile) needs no Google review.
4. **Credentials**, **Create credentials**, **OAuth client ID**, type **Web application**, name `Blendra Web`. Create.
   Copy the **Client ID** (ends with `.apps.googleusercontent.com`). **SEND this.** It is not a secret.
5. **Create credentials**, **OAuth client ID** again, type **Android**:
   - Package name: `com.blendra.app`
   - SHA-1 certificate fingerprint: `34:63:E2:1A:34:5C:9A:33:EE:E4:92:AD:47:87:33:05:06:8F:FA:91`
     (the fixed debug key committed in `app/blendra-debug.keystore`).
   Create. There is nothing to copy from this one; it only has to exist.

Never send a password or the "client secret".

Note: the debug key changed once, so the already installed Blendra must be uninstalled before installing the next APK
(Android refuses to update an app signed with a different key). Export your projects first (File, Save).

## After the client IDs exist (what is still manual)

1. **Redirect URI for the connector page.** In Google Cloud Console open Credentials, then the **Blendra Web** client, and under
   **Authorized redirect URIs** add `https://blendra.yosiznz4.workers.dev/google/callback`. Save. (The phone sign-in does not need this; the
   "Continue with Google" button on the Claude connector login page does.)
2. **Worker secret `AUTH_SECRET`.** In the Cloudflare dashboard open the Worker, Settings, Variables and Secrets, add a **Secret** named
   `AUTH_SECRET` with a long random value (32+ characters, for example from a password manager). It signs each account's device token.
   Changing it later signs everyone out.
3. `GOOGLE_CLIENT_ID` is already in `mcp-server/wrangler.toml` (it is public). Redeploy the Worker.
4. Each person: open the app, MCP, **Continue with Google**. Then add the connector URL `https://blendra.yosiznz4.workers.dev/mcp` in their AI
   app and pick **Continue with Google** with the same account on the login page. The GitHub owner sign-in still works and keeps using the
   original shared relay and device token.
