# PulseChat MongoDB Auth Backend (Option A)

100% free-tier compatible **Node.js + MongoDB Atlas + Argon2id + Firebase Custom Token** authentication backend for PulseChat.
- **Login, Sign Up, Forgot Password, Change Password, and Link Username** run against **MongoDB Atlas**.
- **Chats, Messages, WebRTC Calls, E2EE Key Bundles, and Online/Last Seen Presence** stay on **Cloud Firestore** via Firebase Custom Tokens (`signInWithCustomToken`) — no Firebase Email/Password provider toggle required.

---

## 1. Create Free MongoDB Atlas Database (No Credit Card)
1. Go to [MongoDB Atlas](https://www.mongodb.com/cloud/atlas/register) and sign in.
2. Create an **M0 Free** cluster (`512 MB` storage, `$0/month`).
3. Under **Database Access**, create a database user (save username & password).
4. Under **Network Access**, allow access from anywhere (`0.0.0.0/0`) so your hosted Node.js server can connect.
5. Click **Connect -> Drivers -> Node.js** and copy your connection string:
   ```
   mongodb+srv://<user>:<password>@<cluster>.mongodb.net/?retryWrites=true&w=majority
   ```

## 2. Get Firebase Service Account Key
1. Open Firebase Console for project **`gen-lang-client-0547049184`**.
2. Go to **Project Settings -> Service accounts -> Generate new private key** (downloads a `.json` file).
3. Convert it to a single-line JSON string (or Base64) for `FIREBASE_SERVICE_ACCOUNT_JSON`.

## 3. Deploy Free (Render / Koyeb / Local)
- Push `auth-backend-mongodb/` (or connect repo) to a free Node.js host such as **Render** (Free Web Service — no credit card required).
  - **Root Directory**: `auth-backend-mongodb`
  - **Build Command**: `npm install`
  - **Start Command**: `npm start`
- Set Environment Variables on the host:
  - `NODE_ENV` = `production` *(required in Render; ensures TLS/HTTPS enforcement for sensitive routes with `trust proxy = 1`)*
  - `MONGODB_URI` = your MongoDB Atlas URI
  - `MONGODB_DB_NAME` = `pulsechat_auth`
  - `FIREBASE_SERVICE_ACCOUNT_JSON` = your service account JSON
  - `ADMIN_BOOTSTRAP_USERNAME` and `ADMIN_BOOTSTRAP_PASSWORD` are permanently ignored (synthetic fallback creation removed); omit them on Render.
  - Optional (for password reset emails): `SMTP_HOST`, `SMTP_PORT`, `SMTP_USER`, `SMTP_PASS`, `SMTP_FROM`
- Copy your deployed HTTPS URL (e.g., `https://pulsechat-auth.onrender.com`).

## 4. Connect the Android App
1. Open the **Secrets** panel in Google AI Studio.
2. Add **`AUTH_BACKEND_BASE_URL`** with your deployed HTTPS URL (e.g., `https://pulsechat-auth.onrender.com`).
3. Rebuild/run PulseChat — Username Login, Sign Up, Set Username & Password, Change Password, and Forgot Password will automatically authenticate against MongoDB!

## 5. One-Time Super Admin Activation (`POST /admin/bootstrap/activate`)
Disabled by default. Use only once to promote an existing Firebase Authentication UID without creating a synthetic UID. Legacy `POST /admin/bootstrap-super-admin` is permanently disabled (`410 Gone`).

### Required Render Environment Variables
- `NODE_ENV` = `production`
- `SUPER_ADMIN_BOOTSTRAP_ENABLED` = `true` *(temporary — set back to `false` immediately after activation)*
- `SUPER_ADMIN_BOOTSTRAP_UID` = exact existing Firebase Authentication UID (e.g., `DA5tiaLJFBa6uFqVmQAQea3r8vz1`)
- `SUPER_ADMIN_BOOTSTRAP_SECRET` = strong random secret (min 24 chars, e.g. `node -e "console.log(require('crypto').randomBytes(32).toString('hex'))"`)
- `FIREBASE_DATABASE_ID` = `ai-studio-android-pulsecha-7ae01177-62f7-47f4-a11e-83df8983dbad`
- `MONGODB_URI` = your MongoDB Atlas URI
- `MONGODB_DB_NAME` = `pulsechat_auth`
- Existing `FIREBASE_SERVICE_ACCOUNT_JSON` (or `GOOGLE_APPLICATION_CREDENTIALS`)

### Request Contract
- **Method & URL:** `POST https://<your-render-service>/admin/bootstrap/activate`
- **HTTPS & Proxy Security:** Always requires `req.secure` (Render terminates TLS and forwards `X-Forwarded-Proto: https` with Express `trust proxy = 1`). Spoofed `Host` / `X-Forwarded-Host` localhost headers cannot bypass HTTPS.
- **Headers:**
  - `Authorization: Bearer <FIREBASE_ID_TOKEN_FOR_TARGET_UID>` *(verified with revocation check)*
  - `X-Bootstrap-Secret: <SUPER_ADMIN_BOOTSTRAP_SECRET>` *(never in URL query params)*
  - `Content-Type: application/json`
- **Body:** `{ "username": "<handle>", "displayName": "<name>", "password": "<strong_password>" }` *(body `uid`, `role`, and `admin` fields are ignored)*
- **Rate Limit:** 5 requests per 15 minutes per IP *(in-memory `express-rate-limit` store to avoid paid external Redis services; residual limitation: counters reset on Render restart/redeploy and are per-instance).*
- **Safeguards:** Atomic MongoDB lock (`admin_bootstrap_state`) blocks repeats, races, and cross-UID takeover while allowing safe retry by the same UID after a partial failure. Creates and verifies Firestore `admins/{uid}` and MongoDB `admin_accounts` **before** granting Firebase custom claims (`admin: true`, `adminRole: "super_admin"`), then cross-verifies all stores and revokes refresh tokens.

### Permanently Disable After Activation
1. In Render → **Environment**, set `SUPER_ADMIN_BOOTSTRAP_ENABLED=false`.
2. Delete `SUPER_ADMIN_BOOTSTRAP_SECRET` and `SUPER_ADMIN_BOOTSTRAP_UID`.
3. Trigger a redeploy on Render and verify `POST /admin/bootstrap/activate` returns `404`.
