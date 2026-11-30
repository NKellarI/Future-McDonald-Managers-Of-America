const form = document.querySelector('#shop');
const address = document.querySelector('#address');
const search = document.querySelector('#search');
const products = document.querySelector('#products');
const cart = document.querySelector('#cart');
const resultsCard = document.querySelector('#results-card');
const results = document.querySelector('#results');
let pendingComparison;

function clearResults() {
  // Stop an old request from putting stale prices back on screen
  pendingComparison?.abort();
  resultsCard.hidden = true;
}

function updateCart(message) {
  document.querySelector('#empty').hidden = cart.children.length > 0;
  document.querySelector('#compare').disabled = cart.children.length === 0;
  document.querySelector('#cart-status').textContent = message;
  clearResults();
}

search.addEventListener('input', function filterProducts() {
  // Search the name, size and category shown in each result
  const query = search.value.trim().toLowerCase();
  let matches = 0;
  for (const row of products.children) {
    row.hidden = !row.querySelector('div').textContent.toLowerCase().includes(query);
    if (!row.hidden) matches++;
  }
  document.querySelector('#no-items').hidden = matches > 0;
});

products.addEventListener('click', function addItem(event) {
  const button = event.target.closest('button[data-item]');
  if (!button) return;

  const product = button.closest('li');
  const name = product.querySelector('strong').textContent;
  const field = 'item' + button.dataset.item;
  const existing = form.elements.namedItem(field);
  if (existing) {
    // Add to the existing row. One milk empire per cart is enough.
    existing.value = Math.min(99, (Number(existing.value) || 0) + 1);
    updateCart(name + ' quantity is ' + existing.value);
    return;
  }

  const row = document.createElement('li');
  // Copy the display label so the item stays in the search results
  const label = product.querySelector('div').cloneNode(true);
  const quantity = document.createElement('input');
  quantity.type = 'number';
  quantity.name = field;
  quantity.min = '1';
  quantity.max = '99';
  quantity.value = '1';
  quantity.required = true;
  quantity.setAttribute('aria-label', 'Quantity for ' + name);
  const remove = document.createElement('button');
  remove.type = 'button';
  remove.textContent = 'Remove';
  remove.setAttribute('aria-label', 'Remove ' + name);
  quantity.addEventListener('input', clearResults);
  remove.addEventListener('click', function removeItem() {
    row.remove();
    button.focus();
    updateCart(name + ' removed');
  });
  row.append(label, quantity, remove);
  cart.append(row);
  updateCart(name + ' added');
});

address.addEventListener('input', clearResults);

form.addEventListener('submit', async function compareStores(event) {
  event.preventDefault();
  clearResults();
  pendingComparison = new AbortController();
  resultsCard.hidden = false;
  results.textContent = 'Comparing stores…';
  // Send the address in the POST body so it stays out of the URL
  const fields = new URLSearchParams(new FormData(form));
  try {
    const response = await fetch('/compare', { method: 'POST', body: fields, signal: pendingComparison.signal });
    const body = await response.text();
    if (response.ok) {
      // The Java server builds and escapes the result markup
      results.innerHTML = body;
      resultsCard.scrollIntoView({ block: 'nearest' });
    } else {
      results.textContent = body;
    }
  } catch (error) {
    if (error.name !== 'AbortError') results.textContent = 'Could not compare stores. Try again.';
  }
});
