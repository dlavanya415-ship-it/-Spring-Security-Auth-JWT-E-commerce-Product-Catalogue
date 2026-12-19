import { useState, useMemo } from 'react';
import {
  Search,
  ChevronLeft,
  ChevronRight,
  Trash2,
  Plus,
  RotateCcw,
  ShieldAlert,
  Lock,
  Eye,
  EyeOff,
} from 'lucide-react';
import {
  PRODUCT_CATEGORIES,
  Product,
  ProductCategory,
  RoleMode,
  SimSession,
  ApiErrorResponse,
  authorizeAdminAction,
  executeSimulatedQuery,
  TimingMetrics,
} from '../lib/catalogueEngine';

interface Props {
  products: Product[];
  byCategory: Map<ProductCategory, Product[]>;
  seedTimings: TimingMetrics;
  session: SimSession;
  onChangeRole: (role: RoleMode) => void;
  onToggleTamper: () => void;
  onReseed: (count: number) => void;
  onEmpty: () => void;
  onCreateProduct: (p: Omit<Product, 'id' | 'createdAt'>) => void;
  onDeleteProduct: (id: number) => void;
}

const EDGE_PRESETS: Array<{ label: string; apply: () => Record<string, string> }> = [
  { label: 'page=-1', apply: () => ({ page: '-1' }) },
  { label: 'size=5000', apply: () => ({ size: '5000' }) },
  { label: 'min > max price', apply: () => ({ minPrice: '800', maxPrice: '100' }) },
  { label: 'Oversized q (>80)', apply: () => ({ q: 'x'.repeat(96) }) },
  { label: 'Invalid category', apply: () => ({ category: 'UNKNOWN_CAT' }) },
  { label: 'Bad sort field', apply: () => ({ sort: 'dropTable,desc' }) },
  { label: 'page=abc', apply: () => ({ page: 'abc' }) },
];

export function CatalogueView({
  products,
  byCategory,
  seedTimings,
  session,
  onChangeRole,
  onToggleTamper,
  onReseed,
  onEmpty,
  onCreateProduct,
  onDeleteProduct,
}: Props) {
  const [q, setQ] = useState('');
  const [category, setCategory] = useState('ALL');
  const [minPrice, setMinPrice] = useState('');
  const [maxPrice, setMaxPrice] = useState('');
  const [minRating, setMinRating] = useState('');
  const [inStock, setInStock] = useState(false);
  const [sort, setSort] = useState('id,asc');
  const [page, setPage] = useState('0');
  const [size, setSize] = useState('25');

  const [showJwt, setShowJwt] = useState(false);
  const [showCreateForm, setShowCreateForm] = useState(false);
  const [actionError, setActionError] = useState<ApiErrorResponse | null>(null);
  const [actionNotice, setActionNotice] = useState<string | null>(null);

  const [newSku, setNewSku] = useState('NEW-200001');
  const [newName, setNewName] = useState('Kestrel Studio Microphone');
  const [newCategory, setNewCategory] = useState<ProductCategory>('AUDIO');
  const [newBrand, setNewBrand] = useState('Kestrel');
  const [newPrice, setNewPrice] = useState('189.00');
  const [newStock, setNewStock] = useState('40');
  const [newRating, setNewRating] = useState('4.7');

  const queryResult = useMemo(() => {
    return executeSimulatedQuery(products, byCategory, session, {
      q,
      category,
      minPrice,
      maxPrice,
      minRating,
      inStock,
      activeOnly: true,
      sort,
      page,
      size,
    });
  }, [products, byCategory, session, q, category, minPrice, maxPrice, minRating, inStock, sort, page, size]);

  function resetFilters() {
    setQ('');
    setCategory('ALL');
    setMinPrice('');
    setMaxPrice('');
    setMinRating('');
    setInStock(false);
    setSort('id,asc');
    setPage('0');
    setSize('25');
    setActionError(null);
    setActionNotice(null);
  }

  function applyPreset(overrides: Record<string, string>) {
    setActionError(null);
    setActionNotice(null);
    if ('page' in overrides) setPage(overrides.page);
    if ('size' in overrides) setSize(overrides.size);
    if ('minPrice' in overrides) setMinPrice(overrides.minPrice);
    if ('maxPrice' in overrides) setMaxPrice(overrides.maxPrice);
    if ('q' in overrides) setQ(overrides.q);
    if ('category' in overrides) setCategory(overrides.category);
    if ('sort' in overrides) setSort(overrides.sort);
  }

  function handleOpenCreate() {
    setActionError(null);
    setActionNotice(null);
    const err = authorizeAdminAction(session, '/api/v1/products');
    if (err) {
      setActionError(err);
      return;
    }
    setShowCreateForm((v) => !v);
  }

  function handleCreateSubmit(e: React.FormEvent) {
    e.preventDefault();
    setActionError(null);
    const err = authorizeAdminAction(session, '/api/v1/products');
    if (err) {
      setActionError(err);
      return;
    }
    const price = Number(newPrice);
    const stock = Number(newStock);
    const rating = Number(newRating);
    if (!/^[A-Z0-9-]{4,32}$/.test(newSku.trim().toUpperCase())) {
      setActionError({
        timestamp: new Date().toISOString(),
        status: 400,
        error: 'Bad Request',
        code: 'VALIDATION_FAILED',
        message: 'Request body failed validation',
        path: '/api/v1/products',
        correlationId: `sim-${Date.now()}`,
        fieldErrors: { sku: 'SKU must be 4-32 uppercase alphanumeric or hyphen characters' },
      });
      return;
    }
    if (!Number.isFinite(price) || price <= 0 || !Number.isInteger(stock) || stock < 0 || !Number.isFinite(rating) || rating < 0 || rating > 5) {
      setActionError({
        timestamp: new Date().toISOString(),
        status: 400,
        error: 'Bad Request',
        code: 'VALIDATION_FAILED',
        message: 'Request body failed validation',
        path: '/api/v1/products',
        correlationId: `sim-${Date.now()}`,
        fieldErrors: { payload: 'Price must be > 0, stock an integer >= 0, rating between 0.0 and 5.0' },
      });
      return;
    }

    onCreateProduct({
      sku: newSku.trim().toUpperCase(),
      name: newName.trim(),
      category: newCategory,
      brand: newBrand.trim(),
      description: 'Added via ROLE_ADMIN workbench simulation.',
      price: Math.round(price * 100) / 100,
      stock,
      rating: Math.round(rating * 10) / 10,
      active: true,
    });
    setShowCreateForm(false);
    setActionNotice(`201 Created — ${newSku.trim().toUpperCase()} added to catalogue.`);
    setNewSku(`NEW-${200001 + Math.floor(Math.random() * 9000)}`);
  }

  function handleDelete(id: number) {
    setActionError(null);
    setActionNotice(null);
    const err = authorizeAdminAction(session, `/api/v1/products/${id}`);
    if (err) {
      setActionError(err);
      return;
    }
    onDeleteProduct(id);
    setActionNotice(`204 No Content — Product #${id} removed.`);
  }

  function handleAdminDatasetAction(fn: () => void, path: string, notice: string) {
    setActionError(null);
    setActionNotice(null);
    const err = authorizeAdminAction(session, path);
    if (err) {
      setActionError(err);
      return;
    }
    fn();
    setPage('0');
    setActionNotice(notice);
  }

  const activeData = queryResult.ok ? queryResult.data : null;

  return (
    <div className="space-y-6">
      {/* Intro & Summary Row */}
      <div className="flex flex-col gap-4 lg:flex-row lg:items-end lg:justify-between">
        <div className="space-y-1.5">
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900 sm:text-3xl">
            Product Catalogue Simulator
          </h1>
          <p className="max-w-2xl text-sm text-slate-600">
            Interactive browser simulation of the Spring Boot 3 / Java 21 API rules, JWT RBAC middleware, upfront query validation, and 20,000-record dataset. Timings shown below are browser <span className="font-mono text-xs">performance.now()</span> measurements; run <span className="font-mono text-xs">./run.sh --test-only</span> for authoritative JVM <span className="font-mono text-xs">System.nanoTime()</span> results.
          </p>
        </div>

        {/* Functional Role Switcher */}
        <div className="flex flex-wrap items-center gap-3">
          <div className="flex items-center gap-1 rounded-lg bg-slate-100 p-1">
            {(['anonymous', 'ROLE_USER', 'ROLE_ADMIN'] as RoleMode[]).map((r) => (
              <button
                key={r}
                type="button"
                onClick={() => {
                  onChangeRole(r);
                  setActionError(null);
                  setActionNotice(null);
                }}
                className={`whitespace-nowrap shrink-0 rounded-md px-3 py-1.5 text-xs font-medium transition-colors cursor-pointer ${
                  session.mode === r
                    ? 'bg-white text-slate-900 shadow-sm'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                {r === 'anonymous' ? 'Anonymous' : r}
              </button>
            ))}
          </div>

          {session.mode !== 'anonymous' && (
            <button
              type="button"
              onClick={onToggleTamper}
              className={`whitespace-nowrap shrink-0 rounded-md border px-3 py-1.5 text-xs font-medium transition-colors cursor-pointer ${
                session.tampered
                  ? 'border-red-300 bg-red-50 text-red-800'
                  : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
              }`}
            >
              {session.tampered ? 'Restore signature' : 'Tamper JWT'}
            </button>
          )}
        </div>
      </div>

      {/* Compact Flat KPI Strip */}
      <div className="grid grid-cols-2 divide-x divide-y divide-slate-200 border border-slate-200 bg-white lg:grid-cols-4 lg:divide-y-0">
        <div className="p-4">
          <div className="text-xs text-slate-500">Dataset Records</div>
          <div className="mt-1 font-mono text-xl font-semibold text-slate-900 tabular-nums">
            {products.length.toLocaleString()}
          </div>
          <div className="mt-0.5 text-xs text-slate-500">
            Seed {seedTimings.operationMs.toFixed(2)} ms · budget {seedTimings.budgetMs} ms
          </div>
        </div>
        <div className="p-4">
          <div className="text-xs text-slate-500">Matched Results</div>
          <div className="mt-1 font-mono text-xl font-semibold text-slate-900 tabular-nums">
            {activeData ? activeData.totalItems.toLocaleString() : '—'}
          </div>
          <div className="mt-0.5 text-xs text-slate-500">
            {queryResult.ok
              ? `${queryResult.data.totalPages.toLocaleString()} pages · size ${queryResult.data.size}`
              : `HTTP ${queryResult.error.status}`}
          </div>
        </div>
        <div className="p-4">
          <div className="text-xs text-slate-500">Query Latency (Browser)</div>
          <div className="mt-1 font-mono text-xl font-semibold text-slate-900 tabular-nums">
            {activeData ? `${activeData.timings.operationMs.toFixed(3)} ms` : '—'}
          </div>
          <div className={`mt-0.5 text-xs ${activeData ? (activeData.timings.withinBudget ? 'text-teal-700' : 'text-red-700') : 'text-slate-500'}`}>
            {activeData
              ? `${activeData.timings.withinBudget ? 'Within' : 'Over'} ${activeData.timings.budgetMs} ms budget`
              : 'Blocked before scan'}
          </div>
        </div>
        <div className="p-4">
          <div className="text-xs text-slate-500">Security Principal</div>
          <div className="mt-1 flex items-center justify-between gap-2">
            <span className="truncate font-mono text-sm font-semibold text-slate-900">
              {session.username ?? 'Unauthenticated'}
            </span>
            {session.mode !== 'anonymous' && (
              <button
                type="button"
                onClick={() => setShowJwt((v) => !v)}
                className="flex shrink-0 items-center gap-1 text-xs font-medium text-teal-700 hover:text-teal-900 cursor-pointer"
              >
                {showJwt ? <EyeOff className="h-3.5 w-3.5" /> : <Eye className="h-3.5 w-3.5" />}
                <span>{showJwt ? 'Hide' : 'Inspect'}</span>
              </button>
            )}
          </div>
          <div className="mt-0.5 text-xs text-slate-500">
            {session.mode === 'anonymous'
              ? 'No Authorization header'
              : session.tampered
              ? 'Signature invalid (401)'
              : `${session.roles.join(' · ')}`}
          </div>
        </div>
      </div>

      {/* Expandable JWT Inspector */}
      {showJwt && session.tokenPreview && (
        <div className="border border-slate-200 bg-white p-5">
          <div className="flex flex-wrap items-center justify-between gap-2 pb-3 border-b border-slate-100">
            <div className="text-sm font-semibold text-slate-900">Simulated Bearer JWT Payload</div>
            <div className="text-xs text-slate-500">
              HS256 · iss={session.issuer} · ttl=900s · browser preview only
            </div>
          </div>
          <div className="mt-3 grid gap-4 lg:grid-cols-2">
            <div>
              <div className="mb-1 text-xs font-medium text-slate-500">Header</div>
              <pre className="overflow-x-auto bg-slate-50 p-3 font-mono text-xs text-slate-800 border border-slate-200">
                {session.decodedHeader}
              </pre>
            </div>
            <div>
              <div className="mb-1 text-xs font-medium text-slate-500">Claims</div>
              <pre className="overflow-x-auto bg-slate-50 p-3 font-mono text-xs text-slate-800 border border-slate-200">
                {session.decodedPayload}
              </pre>
            </div>
          </div>
        </div>
      )}

      {/* Toolbar: Filters & Admin Controls */}
      <div className="space-y-4 border border-slate-200 bg-white p-4">
        <div className="grid gap-3 md:grid-cols-2 lg:grid-cols-12">
          <div className="relative lg:col-span-3">
            <label htmlFor="cat-search" className="sr-only">Search</label>
            <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input
              id="cat-search"
              type="text"
              value={q}
              onChange={(e) => { setQ(e.target.value); setPage('0'); }}
              placeholder="Search name, brand, or SKU..."
              className="w-full border border-slate-200 bg-white py-2 pl-9 pr-3 text-sm text-slate-900 placeholder:text-slate-400 focus:border-teal-700 focus:outline-none"
            />
          </div>

          <div className="lg:col-span-2">
            <select
              aria-label="Category"
              value={category}
              onChange={(e) => { setCategory(e.target.value); setPage('0'); }}
              className="w-full border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900 focus:border-teal-700 focus:outline-none"
            >
              <option value="ALL">All categories</option>
              {PRODUCT_CATEGORIES.map((c) => (
                <option key={c} value={c}>{c}</option>
              ))}
              {category !== 'ALL' && !PRODUCT_CATEGORIES.includes(category as ProductCategory) && (
                <option value={category}>{category}</option>
              )}
            </select>
          </div>

          <div className="grid grid-cols-2 gap-2 lg:col-span-2">
            <input
              type="text"
              inputMode="decimal"
              value={minPrice}
              onChange={(e) => { setMinPrice(e.target.value); setPage('0'); }}
              placeholder="Min $"
              aria-label="Min price"
              className="w-full border border-slate-200 bg-white px-2.5 py-2 font-mono text-sm text-slate-900 placeholder:text-slate-400 focus:border-teal-700 focus:outline-none tabular-nums"
            />
            <input
              type="text"
              inputMode="decimal"
              value={maxPrice}
              onChange={(e) => { setMaxPrice(e.target.value); setPage('0'); }}
              placeholder="Max $"
              aria-label="Max price"
              className="w-full border border-slate-200 bg-white px-2.5 py-2 font-mono text-sm text-slate-900 placeholder:text-slate-400 focus:border-teal-700 focus:outline-none tabular-nums"
            />
          </div>

          <div className="lg:col-span-2">
            <select
              aria-label="Sort"
              value={sort}
              onChange={(e) => { setSort(e.target.value); setPage('0'); }}
              className="w-full border border-slate-200 bg-white px-3 py-2 text-sm text-slate-900 focus:border-teal-700 focus:outline-none"
            >
              <option value="id,asc">ID ascending</option>
              <option value="price,asc">Price: low to high</option>
              <option value="price,desc">Price: high to low</option>
              <option value="rating,desc;price,asc">Rating desc, price asc</option>
              <option value="stock,desc">Stock: high to low</option>
              <option value="name,asc">Name: A to Z</option>
              {!['id,asc', 'price,asc', 'price,desc', 'rating,desc;price,asc', 'stock,desc', 'name,asc'].includes(sort) && (
                <option value={sort}>{sort}</option>
              )}
            </select>
          </div>

          <div className="flex items-center gap-2 lg:col-span-3 lg:justify-end">
            <label className="flex items-center gap-1.5 text-xs text-slate-700 cursor-pointer whitespace-nowrap shrink-0">
              <input
                type="checkbox"
                checked={inStock}
                onChange={(e) => { setInStock(e.target.checked); setPage('0'); }}
                className="accent-teal-700"
              />
              In stock
            </label>
            <input
              type="text"
              value={minRating}
              onChange={(e) => { setMinRating(e.target.value); setPage('0'); }}
              placeholder="Min ★"
              aria-label="Minimum rating"
              className="w-16 border border-slate-200 bg-white px-2 py-2 font-mono text-xs text-slate-900 focus:border-teal-700 focus:outline-none tabular-nums"
            />
            <button
              type="button"
              onClick={resetFilters}
              className="flex items-center gap-1 border border-slate-200 bg-white px-3 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50 whitespace-nowrap shrink-0 cursor-pointer"
            >
              <RotateCcw className="h-3.5 w-3.5" />
              Reset
            </button>
          </div>
        </div>

        {/* Edge Case & Admin Action Bar */}
        <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-3">
          <div className="flex flex-wrap items-center gap-1.5">
            <span className="mr-1 text-xs text-slate-500">Test validation:</span>
            {EDGE_PRESETS.map((p) => (
              <button
                key={p.label}
                type="button"
                onClick={() => applyPreset(p.apply())}
                className="border border-slate-200 bg-slate-50 px-2 py-1 font-mono text-xs text-slate-700 hover:border-slate-300 hover:bg-slate-100 whitespace-nowrap shrink-0 cursor-pointer"
              >
                {p.label}
              </button>
            ))}
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={() => handleAdminDatasetAction(onEmpty, '/api/v1/admin/products', '200 OK — Catalogue emptied (0 records).')}
              className="border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 whitespace-nowrap shrink-0 cursor-pointer"
            >
              Empty (0)
            </button>
            <button
              type="button"
              onClick={() => handleAdminDatasetAction(() => onReseed(20000), '/api/v1/admin/reseed', '200 OK — Reseeded 20,000 deterministic records.')}
              className="border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 whitespace-nowrap shrink-0 cursor-pointer"
            >
              Reseed 20,000
            </button>
            <button
              type="button"
              onClick={handleOpenCreate}
              className="flex items-center gap-1.5 bg-teal-700 px-3 py-1.5 text-xs font-medium text-white hover:bg-teal-800 whitespace-nowrap shrink-0 cursor-pointer"
            >
              <Plus className="h-3.5 w-3.5" />
              Add product
            </button>
          </div>
        </div>
      </div>

      {/* Action Feedback */}
      {actionNotice && (
        <div className="border border-teal-200 bg-teal-50 px-4 py-2.5 text-sm text-teal-900">
          {actionNotice}
        </div>
      )}

      {actionError && (
        <div className="border border-red-200 bg-red-50 p-4">
          <div className="flex items-center gap-2 text-sm font-semibold text-red-900">
            <ShieldAlert className="h-4 w-4 shrink-0" />
            <span>HTTP {actionError.status} {actionError.error} — {actionError.code}</span>
          </div>
          <pre className="mt-2 overflow-x-auto bg-white p-3 font-mono text-xs text-slate-800 border border-red-200">
            {JSON.stringify(actionError, null, 2)}
          </pre>
        </div>
      )}

      {/* Admin Create Product Form */}
      {showCreateForm && (
        <form onSubmit={handleCreateSubmit} className="border border-slate-200 bg-white p-5 space-y-4">
          <div className="flex items-center justify-between">
            <h2 className="text-sm font-semibold text-slate-900">POST /api/v1/products (ROLE_ADMIN)</h2>
            <button type="button" onClick={() => setShowCreateForm(false)} className="text-xs text-slate-500 hover:text-slate-900 cursor-pointer">
              Cancel
            </button>
          </div>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <input value={newSku} onChange={(e) => setNewSku(e.target.value)} placeholder="SKU (e.g. AUD-900001)" className="border border-slate-200 px-3 py-2 font-mono text-xs" required />
            <input value={newName} onChange={(e) => setNewName(e.target.value)} placeholder="Product name" className="border border-slate-200 px-3 py-2 text-sm" required />
            <select value={newCategory} onChange={(e) => setNewCategory(e.target.value as ProductCategory)} className="border border-slate-200 px-3 py-2 text-sm">
              {PRODUCT_CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
            </select>
            <input value={newBrand} onChange={(e) => setNewBrand(e.target.value)} placeholder="Brand" className="border border-slate-200 px-3 py-2 text-sm" required />
            <input value={newPrice} onChange={(e) => setNewPrice(e.target.value)} placeholder="Price" className="border border-slate-200 px-3 py-2 font-mono text-sm tabular-nums" required />
            <input value={newStock} onChange={(e) => setNewStock(e.target.value)} placeholder="Stock" className="border border-slate-200 px-3 py-2 font-mono text-sm tabular-nums" required />
            <input value={newRating} onChange={(e) => setNewRating(e.target.value)} placeholder="Rating (0-5)" className="border border-slate-200 px-3 py-2 font-mono text-sm tabular-nums" required />
            <button type="submit" className="bg-slate-900 px-4 py-2 text-sm font-medium text-white hover:bg-slate-800 cursor-pointer">
              Create record
            </button>
          </div>
        </form>
      )}

      {/* Main Content: Error Response OR Empty State OR High-Density Data Grid */}
      {!queryResult.ok ? (
        <div className="border border-slate-200 bg-white p-6">
          <div className="flex items-start gap-3">
            {queryResult.error.status === 401 || queryResult.error.status === 403 ? (
              <Lock className="mt-0.5 h-5 w-5 shrink-0 text-red-700" />
            ) : (
              <ShieldAlert className="mt-0.5 h-5 w-5 shrink-0 text-amber-700" />
            )}
            <div className="min-w-0 flex-1 space-y-2">
              <div className="text-base font-semibold text-slate-900">
                HTTP {queryResult.error.status} {queryResult.error.error} · {queryResult.error.code}
              </div>
              <p className="text-sm text-slate-600">{queryResult.error.message}</p>
              <pre className="overflow-x-auto border border-slate-200 bg-slate-50 p-4 font-mono text-xs text-slate-800">
                {JSON.stringify(queryResult.error, null, 2)}
              </pre>
              <div className="flex flex-wrap gap-2 pt-1">
                {queryResult.error.status === 401 && (
                  <button
                    type="button"
                    onClick={() => onChangeRole('ROLE_USER')}
                    className="bg-teal-700 px-4 py-2 text-xs font-medium text-white hover:bg-teal-800 cursor-pointer"
                  >
                    Sign in as ROLE_USER
                  </button>
                )}
                {queryResult.error.status === 400 && (
                  <button
                    type="button"
                    onClick={resetFilters}
                    className="border border-slate-200 bg-white px-4 py-2 text-xs font-medium text-slate-800 hover:bg-slate-50 cursor-pointer"
                  >
                    Reset query parameters
                  </button>
                )}
              </div>
            </div>
          </div>
        </div>
      ) : activeData && activeData.items.length === 0 ? (
        <div className="border border-slate-200 bg-white px-6 py-14 text-center">
          <h3 className="text-base font-semibold text-slate-900">
            {products.length === 0 ? 'Catalogue dataset is empty (0 records)' : 'No products match your filters'}
          </h3>
          <p className="mx-auto mt-1 max-w-md text-sm text-slate-500">
            {products.length === 0
              ? 'Zero-record pagination verified cleanly: totalItems=0, totalPages=0, hasNext=false, no exceptions.'
              : 'Adjust search keywords, price range, or category filters to inspect matching records.'}
          </p>
          <div className="mt-4 flex justify-center gap-2">
            {products.length === 0 ? (
              <button
                type="button"
                onClick={() => handleAdminDatasetAction(() => onReseed(20000), '/api/v1/admin/reseed', '200 OK — Reseeded 20,000 deterministic records.')}
                className="bg-teal-700 px-4 py-2 text-sm font-medium text-white hover:bg-teal-800 cursor-pointer"
              >
                Reseed 20,000 records
              </button>
            ) : (
              <button
                type="button"
                onClick={resetFilters}
                className="border border-slate-200 bg-white px-4 py-2 text-sm font-medium text-slate-800 hover:bg-slate-50 cursor-pointer"
              >
                Clear filters
              </button>
            )}
          </div>
        </div>
      ) : (
        <div className="border border-slate-200 bg-white">
          <div className="overflow-x-auto">
            <table className="w-full min-w-[780px] border-collapse text-left text-sm">
              <thead>
                <tr className="border-b border-slate-200 bg-slate-50 text-xs font-medium text-slate-500">
                  <th className="px-4 py-2.5">ID</th>
                  <th className="px-4 py-2.5">SKU</th>
                  <th className="px-4 py-2.5">Product</th>
                  <th className="px-4 py-2.5">Category</th>
                  <th className="px-4 py-2.5 text-right">Price</th>
                  <th className="px-4 py-2.5 text-right">Stock</th>
                  <th className="px-4 py-2.5 text-right">Rating</th>
                  <th className="px-4 py-2.5 text-right">Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {activeData?.items.map((item) => (
                  <tr key={item.id} className="hover:bg-slate-50">
                    <td className="px-4 py-2.5 font-mono text-xs text-slate-500 tabular-nums">
                      {item.id}
                    </td>
                    <td className="px-4 py-2.5 font-mono text-xs text-slate-700">
                      {item.sku}
                    </td>
                    <td className="px-4 py-2.5">
                      <span className="font-medium text-slate-900">{item.name}</span>
                      <span className="ml-2 text-xs text-slate-400">· {item.brand}</span>
                    </td>
                    <td className="px-4 py-2.5 text-xs text-slate-600">
                      {item.category}
                    </td>
                    <td className="px-4 py-2.5 text-right font-mono text-xs font-medium text-slate-900 tabular-nums">
                      ${item.price.toFixed(2)}
                    </td>
                    <td className={`px-4 py-2.5 text-right font-mono text-xs tabular-nums ${item.stock === 0 ? 'text-red-700' : 'text-slate-700'}`}>
                      {item.stock}
                    </td>
                    <td className="px-4 py-2.5 text-right font-mono text-xs text-slate-700 tabular-nums">
                      {item.rating.toFixed(1)}
                    </td>
                    <td className="px-4 py-2.5 text-right">
                      <button
                        type="button"
                        onClick={() => handleDelete(item.id)}
                        title="Delete product (ROLE_ADMIN only)"
                        aria-label={`Delete product ${item.sku}`}
                        className="inline-flex items-center gap-1 px-2 py-1 text-xs text-slate-500 hover:bg-red-50 hover:text-red-700 cursor-pointer"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {/* Pagination Footer */}
          {activeData && (
            <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 px-4 py-3 text-xs text-slate-600">
              <div className="tabular-nums">
                Page <span className="font-mono font-semibold text-slate-900">{activeData.page}</span> of{' '}
                <span className="font-mono font-semibold text-slate-900">{Math.max(0, activeData.totalPages - 1)}</span>
                <span className="mx-2 text-slate-300">·</span>
                {activeData.totalItems.toLocaleString()} total matches
              </div>

              <div className="flex items-center gap-2">
                <label className="flex items-center gap-1.5">
                  <span>Size</span>
                  <select
                    value={size}
                    onChange={(e) => { setSize(e.target.value); setPage('0'); }}
                    className="border border-slate-200 bg-white px-2 py-1 font-mono text-xs text-slate-900"
                  >
                    <option value="10">10</option>
                    <option value="25">25</option>
                    <option value="50">50</option>
                    <option value="100">100</option>
                  </select>
                </label>
                <button
                  type="button"
                  disabled={!activeData.hasPrevious}
                  onClick={() => setPage(String(Math.max(0, activeData.page - 1)))}
                  className="inline-flex items-center gap-1 border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40 cursor-pointer"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  Prev
                </button>
                <button
                  type="button"
                  disabled={!activeData.hasNext}
                  onClick={() => setPage(String(activeData.page + 1))}
                  className="inline-flex items-center gap-1 border border-slate-200 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-40 cursor-pointer"
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          )}
        </div>
      )}
    </div>
  );
}
