// Local preview of site/www: node site/src/serve.mjs  → http://localhost:8790
import { createServer } from "node:http";
import { readFile, stat } from "node:fs/promises";
import { join, extname, dirname } from "node:path";
import { fileURLToPath } from "node:url";
const root = join(dirname(fileURLToPath(import.meta.url)), "..", "www");
const types = { ".html": "text/html; charset=utf-8", ".webp": "image/webp", ".png": "image/png", ".jpg": "image/jpeg", ".xml": "application/xml", ".txt": "text/plain" };
createServer(async (req, res) => {
	let p = join(root, decodeURIComponent(new URL(req.url, "http://x").pathname));
	if (!p.startsWith(root)) return res.writeHead(403).end();
	try { if ((await stat(p)).isDirectory()) p = join(p, "index.html"); res.writeHead(200, { "Content-Type": types[extname(p)] || "application/octet-stream" }).end(await readFile(p)); }
	catch { res.writeHead(404).end("not found"); }
}).listen(8790, "127.0.0.1");
