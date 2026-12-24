// Parts shared by the three versions. Each page defines render().
let setupKey = 'yours', chosenId = null;
const openGroups = new Set();
const $ = selector => document.querySelector(selector);
const esc = text => String(text).replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
const setup = () => SETUPS[setupKey];
const allItems = () => setup().groups.flatMap(group => group.items.map(item => Object.assign(item, { group })));
const byId = id => allItems().find(item => item.id === id);
const placeOrder = item => item.place === 'Home' ? 0 : item.place === 'System' ? 1 : item.dev.startsWith('/boot') ? 3 : 2;
const places = () => allItems().filter(item => item.place).sort((one, two) => placeOrder(one) - placeOrder(two) || one.place.localeCompare(two.place));
const below = item => { const seen = new Set(); const walk = current => current.on.forEach(id => { if (!seen.has(id)) { seen.add(id); walk(byId(id)); } }); walk(item); return allItems().filter(other => seen.has(other.id)).sort((one, two) => one.group.layers.indexOf(one.layer) - two.group.layers.indexOf(two.layer)); };
const danger = item => { const full = [item, ...below(item)].find(each => each.warn); return full ? `The ${full.pool ? 'pool' : 'filesystem'} is almost full: ${Math.round(full.used * 100)}%` : ''; };
const listName = item => item.free ? item.sub + ' on ' + item.group.title : item.name === item.layer ? item.layer + ' on ' + item.dev.replace(/^\/dev\/(mapper\/)?/, '').replace(/^(luks-[0-9a-f]{8})-.*/, '$1…') : item.name;
const above = item => allItems().filter(other => below(other).includes(item));
const usage = item => item.used === undefined ? `<span class="dim small">${esc(item.shares || item.sub)}</span>` :
  `<span class="meter"><i class="${item.warn ? 'high' : ''}" style="width:${item.used * 100}%"></i></span><span class="small ${item.warn ? 'warn' : 'dim'}">${Math.round(item.used * 100)}% of ${GIB(item.size)}</span>`;
const factList = item => `<dl class="facts"><div><dt>Address</dt><dd>${esc(item.dev)}</dd></div>${Object.entries(item.facts).map(([name, fact]) => `<div><dt>${esc(name)}</dt><dd>${esc(fact)}</dd></div>`).join('')}</dl>`;
const mountList = item => !item.mounts ? '' : `<h2>One filesystem, mounted in ${item.mounts.length} places</h2><p class="dim small" style="margin-bottom:.5rem">They share the same space, so they fill up and grow together.</p><div class="card rows">${item.mounts.map(([mount, folder]) => `<div style="flex-wrap:wrap"><b>${esc(mount)}</b><span class="dim small" style="overflow-wrap:anywhere">${esc(folder)}</span></div>`).join('')}</div>`;
const mapRows = (group, chosen, path) => group.layers.map(layer => `<div class="layer"><span class="dim small">${layer}</span><div class="cells" style="grid-template-columns:repeat(${group.cols},minmax(0,1fr))">${group.items.filter(each => each.layer === layer).map(each => `<button class="cell ${each.free ? 'free' : ''} ${each.id === chosen ? 'on' : path.includes(each.id) ? 'path' : ''}" style="grid-column:${each.at[0]}/span ${each.at[1]};grid-row:1" data-id="${each.id === chosen ? '' : each.id}" data-cell="${each.id}" title="${esc(each.name)}"><b>${esc(each.name)}</b><span class="small ${each.warn ? 'warn' : 'dim'}">${esc(each.used !== undefined ? Math.round(each.used * 100) + '% of ' + GIB(each.size) : each.sub)}</span></button>`).join('')}</div></div>`).join('');
const layerActions = item => (item.only || []).length ? `<p class="dim small" style="margin-top:.8rem">Only this layer</p><div class="acts" style="margin-top:.3rem">${item.only.map(label => `<button class="btn" data-todo>${esc(label)}</button>`).join('')}</div>` : '';
function goalActions(item) {
  if (!item.place) return '';
  const canSpace = Array.isArray(item.space), canSnap = typeof item.snap === 'function';
  return `<div class="acts"><button class="btn main" data-space="${item.id}" ${canSpace ? '' : 'disabled'}>Add space…</button><button class="btn" data-snap="${item.id}" ${canSnap ? '' : 'disabled'}>Take snapshot…</button></div>
    ${canSpace ? '' : `<p class="dim small why"><b>Add space:</b> ${esc(item.space)}</p>`}${canSnap ? '' : `<p class="dim small why"><b>Snapshots:</b> ${esc(item.snap)}</p>`}`;
}
const snapshotList = item => !item.snaps ? '' : `<h2>Snapshots</h2><div class="card rows">${item.snaps.length ? item.snaps.map(name => `<div><span>${esc(name)}</span><span><button class="btn flat" data-todo>Browse</button><button class="btn flat" data-todo>Restore…</button><button class="btn flat" data-todo>Delete…</button></span></div>`).join('') : '<div class="dim">No snapshots yet</div>'}</div>`;
const dialog = html => { $('dialog').innerHTML = html; if (!$('dialog').open) $('dialog').showModal(); };
function showPlan(title, steps) {
  dialog(`<h2 class="big">${esc(title)}</h2><p class="dim">These ${steps.length === 1 ? 'is the one command' : steps.length + ' commands'} the app will run. You type your administrator password once.</p>`.replace('These is', 'This is').replace(/These (\d+) commands the/, 'These are the $1 commands the') +
    `<ol>${steps.map(([sentence, command]) => `<li>${esc(sentence)}<code>${esc(command)}</code></li>`).join('')}</ol><div class="acts" style="justify-content:flex-end"><button class="btn" data-close>Cancel</button><button class="btn main" data-close>Apply (mockup: nothing runs)</button></div>`);
}
function askSpace(item) {
  const source = item.space[0];
  dialog(`<h2 class="big">Add space to ${esc(item.place)}</h2><p class="dim">The app found this space for you.</p>
    <label class="card src"><input type="radio" checked><span><b>${esc(source.label)}</b><br><span class="dim">${esc(source.detail)}</span></span></label>
    ${source.fixed ? `<p>The whole pool gets the space, so everything in it can use it.</p>` : `<p>Add <b id="amount">${source.start}</b> GiB</p><input type="range" min="10" max="${source.max}" value="${source.start}" aria-label="Space to add in GiB">`}
    <div class="acts" style="justify-content:flex-end"><button class="btn" data-close>Cancel</button><button class="btn main" id="next">Show the plan</button></div>`);
  const slider = $('dialog input[type=range]');
  if (slider) slider.oninput = () => { $('#amount').textContent = slider.value; };
  $('#next').onclick = () => showPlan('Add space to ' + item.place, source.steps(slider ? Number(slider.value) : 0));
}
function choose(id) { chosenId = id; draw(); }
function draw() {
  history.replaceState(null, '', '#' + setupKey + (chosenId ? '/' + chosenId : ''));
  $('.switch').innerHTML = `<b>Example setup:</b>${Object.entries(SETUPS).map(([key, each]) => `<button class="btn ${key === setupKey ? 'on' : ''}" data-setup="${key}">${each.title}</button>`).join('')}<span>This bar is not part of the app.</span>`;
  render();
}
document.addEventListener('click', event => {
  const target = event.target.closest('button'); if (!target) return;
  const data = target.dataset;
  if (data.setup) { setupKey = data.setup; chosenId = null; draw(); }
  else if (data.id !== undefined) { choose(data.id || null); if (data.top !== undefined) scrollTo(0, 0); }
  else if (data.space) askSpace(byId(data.space));
  else if (data.snap) { const item = byId(data.snap); showPlan('Take a snapshot of ' + item.place, item.snap(today)); }
  else if (data.close !== undefined) $('dialog').close();
  else if (data.todo !== undefined) dialog(`<h2 class="big">${esc(target.textContent)}</h2><p class="dim">This action is not drawn yet.</p><div class="acts"><button class="btn" data-close>Close</button></div>`);
});
function start() {
  document.body.insertAdjacentHTML('afterbegin', '<div class="switch"></div>');
  document.body.insertAdjacentHTML('beforeend', '<dialog></dialog>');
  const [key, id, action] = location.hash.slice(1).split('/');
  if (SETUPS[key]) { setupKey = key; chosenId = id && byId(id) ? id : null; }
  if (action === 'open') setup().groups.forEach(group => openGroups.add(group.id));
  draw();
  if (action === 'space') askSpace(byId(chosenId));
  if (action === 'plan') { askSpace(byId(chosenId)); $('#next').click(); }
}
