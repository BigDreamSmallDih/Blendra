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
