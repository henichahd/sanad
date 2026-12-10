// Loads the scripts embedded in verificateur/index.html, so the tests check the exact code of the page.
const fs = require('fs');
const path = require('path');
const html = fs.readFileSync(path.join(__dirname, '..', 'verificateur', 'index.html'), 'utf8');
function bloc(id) {
  const m = new RegExp(`<script id="${id}">([\\s\\S]*?)</script>`).exec(html);
  if (!m) throw new Error(`script ${id} not found in index.html`);
  const module = { exports: {} };
  new Function('module', m[1])(module);
  return module.exports;
}
module.exports = { verif: bloc('verif-js'), simulateur: bloc('simulateur-js') };
