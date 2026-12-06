// Servidor LOCAL de desenvolvimento: imita a Vercel (arquivos estáticos + o mesmo proxy + os mesmos
// cabeçalhos de segurança do vercel.json). Não é publicado (veja .vercelignore).
//
// Uso:  BACKEND_URL=http://localhost:8080 PROXY_SECRET=... node dev-server.mjs

import { createServer } from 'node:http';
import { readFile } from 'node:fs/promises';
import { extname, join, normalize, sep } from 'node:path';
import { fileURLToPath } from 'node:url';
import { handle } from './api/proxy.js';

// Padrões só para uso local (iguais aos do perfil "dev" do backend).
process.env.BACKEND_URL ??= 'http://localhost:8080';
process.env.PROXY_SECRET ??= 'dev-local-proxy-secret-0123456789abcdef';

const root = fileURLToPath(new URL('./public/', import.meta.url));
const vercel = JSON.parse(await readFile(new URL('./vercel.json', import.meta.url), 'utf8'));
const securityHeaders = vercel.headers[0].headers.filter((h) => h.key !== 'Strict-Transport-Security');
const port = Number(process.env.PORT || 3000);

const types = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'text/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.svg': 'image/svg+xml',
};

async function readRequestBody(req) {
  const chunks = [];
  for await (const chunk of req) chunks.push(chunk);
  return Buffer.concat(chunks);
}

createServer(async (req, res) => {
  for (const { key, value } of securityHeaders) {
    // upgrade-insecure-requests quebraria o http://localhost
    res.setHeader(key, value.replace('; upgrade-insecure-requests', ''));
  }
  const url = new URL(req.url, `http://localhost:${port}`);

  if (url.pathname.startsWith('/api/')) {
    // Simula o rewrite do vercel.json: /api/x/y?a=1 -> /api/proxy?path=x/y&a=1
    const rewritten = new URL('/api/proxy', url);
    rewritten.searchParams.set('path', url.pathname.slice('/api/'.length));
    for (const [k, v] of url.searchParams) rewritten.searchParams.append(k, v);

    const headers = new Headers();
    for (const [k, v] of Object.entries(req.headers)) if (typeof v === 'string') headers.set(k, v);
    headers.set('x-real-ip', req.socket.remoteAddress || '127.0.0.1');
    const hasBody = req.method !== 'GET' && req.method !== 'HEAD';
    const request = new Request(rewritten, {
      method: req.method,
      headers,
      body: hasBody ? await readRequestBody(req) : undefined,
    });
    const response = await handle(request);
    const cookies = response.headers.getSetCookie();
    response.headers.forEach((v, k) => { if (k !== 'set-cookie') res.setHeader(k, v); });
    if (cookies.length) res.setHeader('set-cookie', cookies);
    res.writeHead(response.status);
    res.end(response.body ? Buffer.from(await response.arrayBuffer()) : undefined);
    return;
  }

  const file = normalize(join(root, url.pathname === '/' ? 'index.html' : decodeURIComponent(url.pathname)));
  if (!file.startsWith(root.endsWith(sep) ? root : root + sep)) {
    res.writeHead(403).end();
    return;
  }
  try {
    const data = await readFile(file);
    res.writeHead(200, { 'content-type': types[extname(file)] || 'application/octet-stream' });
    res.end(data);
  } catch {
    res.writeHead(404, { 'content-type': 'text/plain; charset=utf-8' }).end('Não encontrado');
  }
}).listen(port, () => console.log(`Vozzo em http://localhost:${port}`));
