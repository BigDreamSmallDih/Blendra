import { LOGO_DATA_URI } from "./logo.js";

const STYLE = `
:root{color-scheme:dark;--bg:#211e19;--text:#f2e9dd;--dim:#b9aa99;--line:#4a4037;--accent:#e6b178}
*{box-sizing:border-box}
body{margin:0;min-height:100vh;min-height:100dvh;display:grid;place-items:center;padding:24px 16px;background:var(--bg);color:var(--text);font:15px/1.55 system-ui,-apple-system,Roboto,sans-serif}
main{width:100%;max-width:320px;text-align:center}
img{display:block;width:112px;height:112px;margin:0 auto 12px;-webkit-mask-image:radial-gradient(closest-side,#000 84%,transparent);mask-image:radial-gradient(closest-side,#000 84%,transparent)}
h1{margin:0 0 8px;font-size:22px;font-weight:650;letter-spacing:-.01em}
p{margin:0;color:var(--dim);overflow-wrap:anywhere}
nav{margin-top:28px}
a{color:var(--text);cursor:pointer}
a:focus-visible{outline:2px solid var(--accent);outline-offset:3px}
.primary{display:flex;align-items:center;justify-content:center;min-height:48px;border-radius:12px;background:var(--accent);color:#211a13;font-weight:600;text-decoration:none}
.primary:hover{background:#efc290}
.primary:active{transform:translateY(1px)}
.quiet{display:inline-flex;align-items:center;min-height:44px;margin-top:12px;color:var(--dim);font-size:14px;text-underline-offset:3px}
.quiet:hover{color:var(--text);text-decoration-thickness:2px}
.quiet:active{color:var(--accent)}
`;

/** Wraps a sign-in screen. `body` is trusted markup: escape anything that came from a request or a provider. */
export function page(status: number, title: string, body: string, headers: HeadersInit = {}): Response {
  const doc = `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="theme-color" content="#211e19"><title>${title} · Blendra</title><style>${STYLE}</style></head>
<body><main><img src="${LOGO_DATA_URI}" alt="" width="112" height="112"><h1>${title}</h1>${body}</main></body></html>`;
  return new Response(doc, {
    status,
    headers: { "Content-Type": "text/html; charset=utf-8", "Cache-Control": "no-store", ...headers },
  });
}

export const escapeHtml = (s: string) =>
  s.replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[c]!);
