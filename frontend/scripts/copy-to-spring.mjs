import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const distDir = path.resolve(__dirname, '../dist');
const staticDir = path.resolve(__dirname, '../../src/main/resources/static');

if (!fs.existsSync(distDir)) {
  console.error('dist directory not found. Run `npm run build` first.');
  process.exit(1);
}

fs.mkdirSync(staticDir, { recursive: true });

for (const entry of fs.readdirSync(staticDir)) {
  if (entry === '.gitkeep') continue;
  fs.rmSync(path.join(staticDir, entry), { recursive: true, force: true });
}

fs.cpSync(distDir, staticDir, { recursive: true });
console.log(`Copied ${distDir} -> ${staticDir}`);
