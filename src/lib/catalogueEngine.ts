export type ProductCategory =
  | 'ELECTRONICS'
  | 'HOME'
  | 'APPAREL'
  | 'BOOKS'
  | 'SPORTS'
  | 'AUDIO'
  | 'OFFICE'
  | 'OUTDOOR';

export const PRODUCT_CATEGORIES: ProductCategory[] = [
  'ELECTRONICS',
  'HOME',
  'APPAREL',
  'BOOKS',
  'SPORTS',
  'AUDIO',
  'OFFICE',
  'OUTDOOR',
];

export const BUDGETS = {
  seedMs: 2500,
  queryMs: 50,
  filterAndSortMs: 75,
  lookupMs: 5,
  authMs: 300,
  jwtVerifyMs: 5,
} as const;

export const QUERY_LIMITS = {
  defaultPage: 0,
  defaultSize: 25,
  maxSize: 100,
  maxPage: 10000,
  maxSearchLength: 80,
  maxCategoryLength: 40,
  maxSortFields: 2,
  maxPrice: 1_000_000,
} as const;

export interface Product {
  id: number;
  sku: string;
  name: string;
  category: ProductCategory;
  brand: string;
  description: string;
  price: number;
  stock: number;
  rating: number;
  active: boolean;
  createdAt: string;
}

export type RoleMode = 'anonymous' | 'ROLE_USER' | 'ROLE_ADMIN';

export interface SimSession {
  mode: RoleMode;
  username: string | null;
  roles: string[];
  issuer: string;
  tampered: boolean;
  tokenPreview: string | null;
  decodedHeader: string | null;
  decodedPayload: string | null;
}

export interface ApiErrorResponse {
  timestamp: string;
  status: number;
  error: string;
  code: string;
  message: string;
  path: string;
  correlationId: string;
  fieldErrors?: Record<string, string>;
}

export interface TimingMetrics {
  operationMs: number;
  operationNanos: number;
  budgetMs: number;
  withinBudget: boolean;
}

export interface PageResponse {
  items: Product[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
  hasNext: boolean;
  hasPrevious: boolean;
  timings: TimingMetrics;
}

export interface RawQueryParams {
  q?: string;
  category?: string;
  minPrice?: string;
  maxPrice?: string;
  minRating?: string;
  inStock?: boolean;
  activeOnly?: boolean;
  sort?: string;
  page?: string;
  size?: string;
}

const BRANDS = [
  'NordicCraft', 'Kestrel', 'Bramwell', 'Alderwood', 'VeronaLabs',
  'CobaltWorks', 'Halcyon', 'Solstice', 'Mariner', 'Quarry',
];

const NOUNS: Record<ProductCategory, string[]> = {
  ELECTRONICS: ['USB-C Dock', 'Mechanical Keyboard', '4K Monitor', 'NVMe Enclosure', 'Power Bank', 'Smart Hub'],
  HOME: ['Desk Lamp', 'Ceramic Kettle', 'Wool Throw', 'Air Purifier', 'Espresso Scale', 'Storage Tray'],
  APPAREL: ['Merino Crew', 'Canvas Jacket', 'Linen Shirt', 'Trail Fleece', 'Tech Chino', 'Rain Shell'],
  BOOKS: ['Systems Design', 'Distributed SQL', 'Security Patterns', 'Concurrency Guide', 'API Architecture', 'Field Manual'],
  SPORTS: ['Carbon Racket', 'Grip Tape', 'Balance Board', 'Resistance Set', 'Training Mat', 'Hydration Vest'],
  AUDIO: ['Studio Monitors', 'DAC Amplifier', 'Open-Back Cans', 'USB Microphone', 'Acoustic Panel', 'Field Recorder'],
  OFFICE: ['Task Chair', 'Monitor Arm', 'Drafting Pad', 'Cable Spine', 'Standing Desk', 'Footrest'],
  OUTDOOR: ['Camp Stove', 'Ti Mug', 'Insulated Flask', 'Headlamp', 'Dry Bag', 'Packing Cube'],
};

const ADJECTIVES = [
  'Compact', 'Studio', 'Modular', 'Precision', 'Everyday',
  'Pro', 'Lightweight', 'Insulated', 'Essential', 'Aero',
];

const ALLOWED_SORT_FIELDS = new Set(['id', 'name', 'price', 'rating', 'stock', 'createdAt']);

function mulberry32(seed: number): () => number {
  let a = seed >>> 0;
  return () => {
    a |= 0;
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function b64Url(input: string): string {
  return btoa(input).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

export function buildSimulatedSession(mode: RoleMode, tampered: boolean): SimSession {
  if (mode === 'anonymous') {
    return {
      mode,
      username: null,
      roles: [],
      issuer: 'ecommerce-catalogue-api',
      tampered: false,
      tokenPreview: null,
      decodedHeader: null,
      decodedPayload: null,
    };
  }
  const nowSec = Math.floor(Date.now() / 1000);
  const username = mode === 'ROLE_ADMIN' ? 'admin' : 'user';
  const roles = mode === 'ROLE_ADMIN' ? ['ROLE_ADMIN', 'ROLE_USER'] : ['ROLE_USER'];
  const headerObj = { alg: 'HS256', typ: 'JWT' };
  const payloadObj = {
    jti: 'sim-' + (mode === 'ROLE_ADMIN' ? 'adm-9f1a' : 'usr-4c2b'),
    iss: 'ecommerce-catalogue-api',
    sub: username,
    roles,
    iat: nowSec,
    exp: nowSec + 900,
  };
  const headerStr = JSON.stringify(headerObj, null, 2);
  const payloadStr = JSON.stringify(payloadObj, null, 2);
  const sig = tampered
    ? 'TAMPERED_SIGNATURE_INVALID_BYTE_SEQ'
    : 'sim-hmac-sha256-signature-generated-on-jvm';
  const token = `${b64Url(JSON.stringify(headerObj))}.${b64Url(JSON.stringify(payloadObj))}.${sig}`;
  return {
    mode,
    username,
    roles,
    issuer: 'ecommerce-catalogue-api',
    tampered,
    tokenPreview: token,
    decodedHeader: headerStr,
    decodedPayload: payloadStr,
  };
}

export function seedCatalogue(count: number, seed = 42): { products: Product[]; byCategory: Map<ProductCategory, Product[]>; timings: TimingMetrics } {
  const t0 = performance.now();
  const rng = mulberry32(seed);
  const baseMs = Date.parse('2025-01-01T00:00:00Z');
  const products: Product[] = new Array(count);
  const byCategory = new Map<ProductCategory, Product[]>();
  for (const c of PRODUCT_CATEGORIES) byCategory.set(c, []);

  for (let i = 1; i <= count; i++) {
    const cat = PRODUCT_CATEGORIES[Math.floor(rng() * PRODUCT_CATEGORIES.length)];
    const nouns = NOUNS[cat];
    const noun = nouns[Math.floor(rng() * nouns.length)];
    const adj = ADJECTIVES[Math.floor(rng() * ADJECTIVES.length)];
    const brand = BRANDS[Math.floor(rng() * BRANDS.length)];
    const price = Math.round((9 + rng() * 1190) * 100) / 100;
    const stock = rng() < 0.1 ? 0 : 1 + Math.floor(rng() * 320);
    const rating = Math.round((2.6 + rng() * 2.4) * 10) / 10;
    const active = rng() >= 0.05;
    const sku = `${cat.slice(0, 3)}-${String(i).padStart(6, '0')}`;
    const createdAt = new Date(baseMs + Math.floor(rng() * 60 * 60 * 24 * 500) * 1000).toISOString();

    const p: Product = {
      id: i,
      sku,
      name: `${brand} ${adj} ${noun}`,
      category: cat,
      brand,
      description: `${adj} ${noun.toLowerCase()} built for dependable daily performance.`,
      price,
      stock,
      rating,
      active,
      createdAt,
    };
    products[i - 1] = p;
    byCategory.get(cat)!.push(p);
  }

  const ms = roundMs(performance.now() - t0);
  return {
    products,
    byCategory,
    timings: {
      operationMs: ms,
      operationNanos: Math.round(ms * 1_000_000),
      budgetMs: BUDGETS.seedMs,
      withinBudget: ms <= BUDGETS.seedMs,
    },
  };
}

function makeError(
  status: number,
  error: string,
  code: string,
  message: string,
  path: string,
  fieldErrors?: Record<string, string>
): ApiErrorResponse {
  return {
    timestamp: new Date().toISOString(),
    status,
    error,
    code,
    message,
    path,
    correlationId: crypto.randomUUID ? crypto.randomUUID() : `cid-${Date.now()}`,
    ...(fieldErrors ? { fieldErrors } : {}),
  };
}

function checkAuth(session: SimSession, requiredRoles: string[], path: string): ApiErrorResponse | null {
  if (session.mode === 'anonymous') {
    return makeError(401, 'Unauthorized', 'UNAUTHORIZED', 'Valid Bearer JWT token is required to access this resource', path);
  }
  if (session.tampered) {
    return makeError(401, 'Unauthorized', 'UNAUTHORIZED', 'Invalid or expired authentication token', path);
  }
  const hasRole = requiredRoles.some((r) => session.roles.includes(r));
  if (!hasRole) {
    return makeError(403, 'Forbidden', 'ACCESS_DENIED', 'Your role does not grant permission to perform this action', path);
  }
  return null;
}

function roundMs(ms: number): number {
  return Math.round(ms * 1000) / 1000;
}

export function executeSimulatedQuery(
  products: Product[],
  byCategory: Map<ProductCategory, Product[]>,
  session: SimSession,
  raw: RawQueryParams
): { ok: true; data: PageResponse } | { ok: false; error: ApiErrorResponse } {
  const path = '/api/v1/products';
  const authErr = checkAuth(session, ['ROLE_USER', 'ROLE_ADMIN'], path);
  if (authErr) return { ok: false, error: authErr };

  const t0 = performance.now();
  const fieldErrors: Record<string, string> = {};

  let search: string | null = null;
  if (raw.q !== undefined && raw.q !== '') {
    const trimmed = raw.q.trim();
    if (trimmed.length > QUERY_LIMITS.maxSearchLength) {
      fieldErrors.q = `Search query must be at most ${QUERY_LIMITS.maxSearchLength} characters`;
    } else if (/[\x00-\x1F\x7F]/.test(trimmed)) {
      fieldErrors.q = 'Search query must not contain control characters';
    } else if (trimmed.length > 0) {
      search = trimmed.toLowerCase();
    }
  }

  let category: ProductCategory | null = null;
  if (raw.category && raw.category.trim() !== '' && raw.category !== 'ALL') {
    const norm = raw.category.trim().toUpperCase();
    if (norm.length > QUERY_LIMITS.maxCategoryLength) {
      fieldErrors.category = `Category exceeds maximum length of ${QUERY_LIMITS.maxCategoryLength}`;
    } else if (!PRODUCT_CATEGORIES.includes(norm as ProductCategory)) {
      fieldErrors.category = `Unsupported category. Allowed: ${PRODUCT_CATEGORIES.join(', ')}`;
    } else {
      category = norm as ProductCategory;
    }
  }

  let minPrice: number | null = null;
  if (raw.minPrice !== undefined && raw.minPrice.trim() !== '') {
    const v = Number(raw.minPrice);
    if (!Number.isFinite(v)) fieldErrors.minPrice = 'Expected type BigDecimal';
    else if (v < 0) fieldErrors.minPrice = 'minPrice cannot be negative';
    else if (v > QUERY_LIMITS.maxPrice) fieldErrors.minPrice = `minPrice exceeds ceiling of ${QUERY_LIMITS.maxPrice}`;
    else minPrice = v;
  }

  let maxPrice: number | null = null;
  if (raw.maxPrice !== undefined && raw.maxPrice.trim() !== '') {
    const v = Number(raw.maxPrice);
    if (!Number.isFinite(v)) fieldErrors.maxPrice = 'Expected type BigDecimal';
    else if (v < 0) fieldErrors.maxPrice = 'maxPrice cannot be negative';
    else if (v > QUERY_LIMITS.maxPrice) fieldErrors.maxPrice = `maxPrice exceeds ceiling of ${QUERY_LIMITS.maxPrice}`;
    else maxPrice = v;
  }

  if (minPrice !== null && maxPrice !== null && minPrice > maxPrice) {
    fieldErrors.priceRange = 'minPrice cannot be greater than maxPrice';
  }

  let minRating: number | null = null;
  if (raw.minRating !== undefined && raw.minRating.trim() !== '') {
    const v = Number(raw.minRating);
    if (!Number.isFinite(v) || v < 0 || v > 5) {
      fieldErrors.minRating = 'minRating must be a finite number between 0.0 and 5.0';
    } else {
      minRating = v;
    }
  }

  let page: number = QUERY_LIMITS.defaultPage;
  if (raw.page !== undefined && raw.page.trim() !== '') {
    if (!/^-?\d+$/.test(raw.page.trim())) fieldErrors.page = 'Expected type Integer';
    else {
      const p = Number(raw.page);
      if (p < 0) fieldErrors.page = 'page must be >= 0';
      else if (p > QUERY_LIMITS.maxPage) fieldErrors.page = `page must be <= ${QUERY_LIMITS.maxPage}`;
      else page = p;
    }
  }

  let size: number = QUERY_LIMITS.defaultSize;
  if (raw.size !== undefined && raw.size.trim() !== '') {
    if (!/^-?\d+$/.test(raw.size.trim())) fieldErrors.size = 'Expected type Integer';
    else {
      const s = Number(raw.size);
      if (s < 1) fieldErrors.size = 'size must be >= 1';
      else if (s > QUERY_LIMITS.maxSize) fieldErrors.size = `size must be <= ${QUERY_LIMITS.maxSize}`;
      else size = s;
    }
  }

  const sortSpecs: Array<{ field: string; asc: boolean }> = [];
  if (raw.sort && raw.sort.trim() !== '') {
    if (raw.sort.length > 64) {
      fieldErrors.sort = 'Sort expression exceeds maximum length';
    } else {
      const clauses = raw.sort.split(';');
      if (clauses.length > QUERY_LIMITS.maxSortFields) {
        fieldErrors.sort = `At most ${QUERY_LIMITS.maxSortFields} sort fields are permitted`;
      } else {
        for (const clause of clauses) {
          const parts = clause.trim().split(',');
          const field = parts[0].trim();
          if (!ALLOWED_SORT_FIELDS.has(field)) {
            fieldErrors.sort = `Unsupported sort field '${field}'. Allowed: id, name, price, rating, stock, createdAt`;
            break;
          }
          if (parts.length > 2) {
            fieldErrors.sort = "Sort clause must use format 'field,asc' or 'field,desc'";
            break;
          }
          let asc = true;
          if (parts.length === 2) {
            const dir = parts[1].trim().toLowerCase();
            if (dir === 'desc') asc = false;
            else if (dir !== 'asc') {
              fieldErrors.sort = "Sort direction must be 'asc' or 'desc'";
              break;
            }
          }
          sortSpecs.push({ field, asc });
        }
      }
    }
  } else {
    sortSpecs.push({ field: 'id', asc: true });
  }

  if (Object.keys(fieldErrors).length > 0) {
    return {
      ok: false,
      error: makeError(400, 'Bad Request', 'VALIDATION_FAILED', 'Query parameters failed upfront validation', path, fieldErrors),
    };
  }

  const source = category ? byCategory.get(category) ?? [] : products;
  const activeOnly = raw.activeOnly !== false;
  const inStockOnly = Boolean(raw.inStock);

  let filtered: Product[];
  if (source.length === 0) {
    filtered = [];
  } else {
    filtered = [];
    for (let i = 0; i < source.length; i++) {
      const p = source[i];
      if (activeOnly && !p.active) continue;
      if (inStockOnly && p.stock <= 0) continue;
      if (minPrice !== null && p.price < minPrice) continue;
      if (maxPrice !== null && p.price > maxPrice) continue;
      if (minRating !== null && p.rating < minRating) continue;
      if (search !== null) {
        if (
          !p.name.toLowerCase().includes(search) &&
          !p.brand.toLowerCase().includes(search) &&
          !p.sku.toLowerCase().includes(search)
        ) {
          continue;
        }
      }
      filtered.push(p);
    }
  }

  const totalItems = filtered.length;
  const totalPages = totalItems === 0 ? 0 : Math.ceil(totalItems / size);
  const offset = page * size;
  let items: Product[] = [];

  if (totalItems > 0 && offset < totalItems) {
    if (sortSpecs.length > 0 && !(sortSpecs.length === 1 && sortSpecs[0].field === 'id' && sortSpecs[0].asc)) {
      filtered.sort((a, b) => {
        for (const s of sortSpecs) {
          let cmp = 0;
          switch (s.field) {
            case 'price': cmp = a.price - b.price; break;
            case 'rating': cmp = a.rating - b.rating; break;
            case 'stock': cmp = a.stock - b.stock; break;
            case 'name': cmp = a.name.localeCompare(b.name); break;
            case 'createdAt': cmp = a.createdAt.localeCompare(b.createdAt); break;
            default: cmp = a.id - b.id; break;
          }
          if (cmp !== 0) return s.asc ? cmp : -cmp;
        }
        return 0;
      });
    }
    items = filtered.slice(offset, offset + size);
  }

  const complex = Boolean(search || minPrice !== null || maxPrice !== null || minRating !== null || inStockOnly);
  const budgetMs = complex ? BUDGETS.filterAndSortMs : BUDGETS.queryMs;
  const elapsedMs = roundMs(performance.now() - t0);

  return {
    ok: true,
    data: {
      items,
      page,
      size,
      totalItems,
      totalPages,
      hasNext: totalPages > 0 && page + 1 < totalPages,
      hasPrevious: totalPages > 0 && page > 0,
      timings: {
        operationMs: elapsedMs,
        operationNanos: Math.round(elapsedMs * 1_000_000),
        budgetMs,
        withinBudget: elapsedMs <= budgetMs,
      },
    },
  };
}

export function authorizeAdminAction(session: SimSession, path: string): ApiErrorResponse | null {
  return checkAuth(session, ['ROLE_ADMIN'], path);
}
