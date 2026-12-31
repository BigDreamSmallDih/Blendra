import { LOGO_DATA_URI } from "./logo.js";

const STYLE = `
:root{color-scheme:dark;--bg:#211e19;--surface:#2b2620;--surface2:#332c24;--text:#f5ecdf;--dim:#c4b5a2;--line:#55483b;--accent:#e6b178;--accent2:#efc290;--ink:#211a13}
*{box-sizing:border-box}
html{scroll-behavior:smooth}
body{margin:0;min-height:100vh;min-height:100dvh;background:radial-gradient(900px 520px at 50% -10%,#3d3328 0,var(--bg) 58%);color:var(--text);font:15px/1.6 system-ui,-apple-system,Roboto,"Segoe UI",sans-serif}
a{color:var(--text);cursor:pointer}
a:focus-visible{outline:3px solid var(--accent);outline-offset:3px;border-radius:6px}
.signin{display:block;padding:24px 16px}
.signin main{width:100%;max-width:360px;margin:7vh auto;text-align:center;background:color-mix(in srgb,var(--surface) 88%,transparent);border:1px solid var(--line);border-radius:24px;padding:32px 28px;box-shadow:0 24px 70px rgb(0 0 0/.35)}
.logo{display:block;width:112px;height:112px;margin:0 auto 12px;border-radius:28px;object-fit:cover}
h1{margin:0 0 8px;font-size:24px;line-height:1.2;font-weight:700;letter-spacing:-.02em}
p{margin:0;color:var(--dim);overflow-wrap:anywhere}
nav{margin-top:28px}
.primary{display:flex;align-items:center;justify-content:center;min-height:50px;border-radius:14px;background:var(--accent);color:var(--ink);font-weight:700;text-decoration:none;box-shadow:0 10px 28px rgb(230 177 120/.22)}
.primary:hover{background:var(--accent2)}
.primary:active{transform:translateY(1px)}
.quiet{display:inline-flex;align-items:center;min-height:44px;margin-top:10px;color:var(--dim);font-size:14px;text-underline-offset:3px}
.quiet:hover{color:var(--text);text-decoration-thickness:2px}
.quiet:active{color:var(--accent)}
.consent{margin-top:18px;padding-top:14px;border-top:1px solid var(--line);font-size:13px}
.consent strong{color:var(--text)}
.spinner{width:34px;height:34px;margin:22px auto 4px;border-radius:50%;border:4px solid var(--line);border-top-color:var(--accent);animation:spin .9s linear infinite}
@keyframes spin{to{transform:rotate(360deg)}}
.home{max-width:1120px;margin:0 auto;padding:28px 20px 56px}
.topbar{display:flex;align-items:center;justify-content:space-between;gap:16px}
.brand{display:flex;align-items:center;gap:12px;font-weight:800;font-size:20px;letter-spacing:-.02em;text-decoration:none}
.brand img{width:44px;height:44px;border-radius:12px;object-fit:cover}
.topbar nav{margin:0;display:flex;gap:18px;align-items:center}
.topbar nav a{color:var(--dim);text-decoration:none;font-weight:600;white-space:nowrap}
.topbar nav a:hover{color:var(--text)}
.hero{text-align:center;padding:56px 0 44px}
.hero .logo{width:152px;height:152px;border-radius:36px}
.eyebrow{color:var(--accent);font-weight:800;letter-spacing:.14em;text-transform:uppercase;font-size:12px}
.hero h1{font-size:clamp(38px,7vw,68px);max-width:820px;margin:14px auto 16px}
.hero p{font-size:clamp(16px,2.4vw,20px);max-width:720px;margin:0 auto}
.actions{display:flex;flex-wrap:wrap;gap:12px;justify-content:center;margin-top:30px}
.actions .primary{padding:0 24px}
.secondary{display:inline-flex;align-items:center;justify-content:center;min-height:50px;padding:0 22px;border:1px solid var(--line);border-radius:14px;background:var(--surface);font-weight:700;text-decoration:none}
.secondary:hover{border-color:var(--accent);color:var(--accent2)}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(240px,1fr));gap:16px;margin-top:28px}
.card{background:var(--surface);border:1px solid var(--line);border-radius:20px;padding:24px;text-align:left}
.card h2{margin:0 0 8px;font-size:19px}
.card .tag{color:var(--accent);font-weight:800;font-size:12px;letter-spacing:.12em;text-transform:uppercase}
.steps{margin-top:56px;background:var(--surface);border:1px solid var(--line);border-radius:24px;padding:30px}
.steps h2{margin:0 0 18px;font-size:28px;letter-spacing:-.02em}
.steps ol{margin:0;padding-left:22px;color:var(--dim)}
.steps li+li{margin-top:10px}
.steps strong{color:var(--text)}
code{background:var(--surface2);border:1px solid var(--line);border-radius:7px;padding:1px 6px;color:var(--accent2);overflow-wrap:anywhere}
footer{margin-top:44px;color:var(--dim);text-align:center;font-size:14px}
@media (max-width:560px){.topbar nav a:not(:last-child){display:none}.hero{padding-top:48px}.steps{padding:24px 20px}.signin main{padding:28px 22px}}
@media (prefers-reduced-motion:reduce){html{scroll-behavior:auto}.spinner{animation:none}.primary:active{transform:none}}
`;

const SECURITY_HEADERS: HeadersInit = {
  "Content-Type": "text/html; charset=utf-8",
  "Cache-Control": "no-store",
  "Referrer-Policy": "no-referrer",
  "X-Content-Type-Options": "nosniff",
  "X-Frame-Options": "DENY",
  "Permissions-Policy": "camera=(), microphone=(), geolocation=()",
  "Content-Security-Policy":
    "default-src 'none'; img-src data:; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'",
};

function document(title: string, body: string, bodyClass = "", noindex = false): string {
  const safeTitle = escapeHtml(title);
  return `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
${noindex ? '<meta name="robots" content="noindex,nofollow">' : ""}<meta name="theme-color" content="#211e19"><meta name="description" content="Blendra is a free, open source 3D modeling editor for Android that an AI can model in with you over MCP.">
<link rel="icon" href="${LOGO_DATA_URI}"><title>${safeTitle} · Blendra</title><style>${STYLE}</style></head>
<body${bodyClass ? ` class="${bodyClass}"` : ""}>${body}</body></html>`;
}

/** Wraps a sign-in screen. `body` is trusted markup: escape anything that came from a request or a provider. */
export function page(status: number, title: string, body: string, headers: HeadersInit = {}): Response {
  const doc = document(
    title,
    `<main><img class="logo" src="${LOGO_DATA_URI}" alt="" width="112" height="112"><h1>${escapeHtml(title)}</h1>${body}</main>`,
    "signin",
    true,
  );
  return new Response(doc, { status, headers: { ...headers, ...SECURITY_HEADERS, ...(headers as Record<string,string>)["Set-Cookie"] ? { "Set-Cookie": (headers as Record<string,string>)["Set-Cookie"] } : {} } });
}

/** The public landing page for the hosted MCP server. Sign-in itself starts from an MCP connector. */
export function homePage(origin: string): Response {
  const mcpUrl = escapeHtml(`${origin}/mcp`);
  const body = `<div class="home">
<header class="topbar">
  <a class="brand" href="/"><img src="${LOGO_DATA_URI}" alt="" width="44" height="44">Blendra</a>
  <nav aria-label="Main">
    <a href="#features">Features</a>
    <a href="#connect">Connect an AI</a>
    <a href="https://github.com/BigDreamSmallDih/Blendra">GitHub</a>
  </nav>
</header>
<main>
  <section class="hero">
    <img class="logo" src="${LOGO_DATA_URI}" alt="Blendra logo" width="168" height="168">
    <div class="eyebrow">Free · Open source · Android</div>
    <h1>3D modeling on your phone, built together with an AI.</h1>
    <p>Blendra is a native Android 3D editor. Connect an AI over the Model Context Protocol and watch it create, move,
    paint and mesh objects live in the scene on your phone. Every change can be undone, and deleting always asks you first.</p>
    <div class="actions">
      <a class="primary" href="https://github.com/BigDreamSmallDih/Blendra">Get Blendra on GitHub</a>
      <a class="secondary" href="#connect">How connecting works</a>
    </div>
  </section>
  <section class="grid" id="features" aria-label="Features">
    <article class="card"><div class="tag">Editor</div><h2>Cozy, compact, landscape</h2>
      <p>Toolbar, viewport, outliner, properties and an axis gizmo. Eight base shapes, exact numeric transforms,
      ten colour themes, English and Bahasa Indonesia, and Blen the pixel mascot as your guide.</p></article>
    <article class="card"><div class="tag">DraMesh</div><h2>A real mesh engine</h2>
      <p>Free-form meshes, lathe and extrude, join, mirror, Loop subdivide, smooth, bevel, arrays, taper and twist.
      Pure unit-tested geometry that stays light on low-end phones.</p></article>
    <article class="card"><div class="tag">Aero</div><h2>Filament rendering</h2>
      <p>Procedural sky lighting and reflections, soft shadows, a ground grid, selection outlines and viewport
      screenshots so the AI can check its own work.</p></article>
    <article class="card"><div class="tag">MCP</div><h2>33 safe AI tools</h2>
      <p>The AI gets a fixed, validated tool list only. It cannot read device files or run commands, and each
      Google account gets its own private connection to its own phone.</p></article>
  </section>
  <section class="steps" id="connect">
    <h2>Connect an AI in three steps</h2>
    <ol>
      <li><strong>Open Blendra</strong> on your Android phone and tap <strong>MCP</strong>.</li>
      <li><strong>Sign in with Google</strong> in the app, then press Connect. Keep the app open in the foreground.</li>
      <li><strong>Add this server as an MCP connector</strong> in your AI client: <code>${mcpUrl}</code> and sign in
      with exactly the same Google account when asked.</li>
    </ol>
  </section>
</main>
<footer>Blendra is MIT licensed and made by Langit together with Claude. Inspired by Blender's layout, not affiliated with the Blender Foundation.</footer>
</div>`;
  return new Response(document("Blendra", body), { status: 200, headers: SECURITY_HEADERS });
}

export const escapeHtml = (s: string) =>
  s.replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]!);
