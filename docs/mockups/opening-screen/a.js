function render() {
  const item = chosenId && byId(chosenId);
  $('#title').textContent = item ? item.name : 'Storage';
  $('#left').innerHTML = item ? '<button class="btn" data-id="" data-top>‹ Back</button>' : '';
  if (!item) {
    $('main').innerHTML = `<div class="page">
      <h2>Places</h2><div class="tiles">${places().map(place => `<button class="card tile ${danger(place) ? 'danger' : ''}" data-id="${place.id}" data-top><b>${esc(place.place)}</b><span class="dim small">${esc(place.dev)}</span>${usage(place)}${danger(place) ? `<b class="why-full">${esc(danger(place))}</b>` : ''}<span class="dim small">${esc(place.group.title)}, ${place.snaps ? place.snaps.length || 'no' : 'no'} snapshot${place.snaps && place.snaps.length === 1 ? '' : 's'}</span></button>`).join('')}</div>
      <h2>How it is put together</h2><div class="card stack">${setup().groups.map(group => {
        const disks = group.items.filter(each => each.disk).length, free = group.items.filter(each => each.free).map(each => each.sub + ' not used'), full = group.items.filter(each => each.warn).map(each => `${each.name} is almost full: ${Math.round(each.used * 100)}%`);
        return `<details class="maprow" data-group="${group.id}" ${openGroups.has(group.id) ? 'open' : ''}><summary><span><b>${esc(group.title)}</b> <span class="dim small">${esc(group.tech)}${disks > 1 ? ' on ' + disks + ' disks' : ''}</span></span><span class="small"><span class="dim">${esc(free.join(', '))}</span>${full.length ? ` <span class="warn">${esc(full.join(', '))}</span>` : ''}</span></summary><div class="map-in">${mapRows(group, null, [])}</div></details>`; }).join('')}</div></div>`;
    document.querySelectorAll('.maprow').forEach(row => row.addEventListener('toggle', () => row.open ? openGroups.add(row.dataset.group) : openGroups.delete(row.dataset.group)));
    document.querySelectorAll('[data-cell]').forEach(cell => {
      const connected = byId(cell.dataset.cell), ids = [connected, ...below(connected), ...above(connected)].map(each => each.id);
      const mark = on => document.querySelectorAll('[data-cell]').forEach(other => other.classList.toggle('path', on && ids.includes(other.dataset.cell)));
      cell.onmouseenter = cell.onfocus = () => mark(true); cell.onmouseleave = cell.onblur = () => mark(false);
    });
    return;
  }
  const builtFrom = below(item), usedBy = above(item).filter(each => each.place);
  $('main').innerHTML = `<div class="page"><p class="big"><b>${esc(item.name)}</b></p><p class="dim">${esc(item.layer)}, ${esc(item.dev)}</p>${usage(item)}
    ${goalActions(item)}${mountList(item)}${snapshotList(item)}
    ${item.place ? '' : `<h2>Details</h2>${factList(item)}${layerActions(item)}`}
    ${usedBy.length ? `<h2>Used by</h2><div class="card rows">${usedBy.map(each => `<button class="row" data-id="${each.id}" data-top><b>${esc(each.name)}</b><span class="dim">›</span></button>`).join('')}</div>` : ''}
    ${builtFrom.length ? `<h2>How ${esc(item.name)} is built</h2><p class="dim small" style="margin-bottom:.5rem">Your files are at the top. The hardware is at the bottom.</p><div class="card stack">${(item.place ? [item, ...builtFrom] : builtFrom).map(each => `<details><summary><span><b>${esc(each.layer)}</b> <span class="dim">${esc(each.name === each.layer ? each.dev : each.name)}</span></span><span class="dim small">${esc(each.sub || '')}</span></summary><div class="inner">${factList(each)}${layerActions(each)}</div></details>`).join('')}</div>` : ''}</div>`;
}
start();
