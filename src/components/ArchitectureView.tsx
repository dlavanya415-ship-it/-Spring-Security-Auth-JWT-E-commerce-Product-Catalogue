export function ArchitectureView() {
  const rbacRows = [
    { route: 'GET /api/v1/health', access: 'Public', behavior: 'Minimal readiness payload; no stack or config exposure.' },
    { route: 'POST /api/v1/auth/login', access: 'Public', behavior: 'BCrypt verify against externalized hash; returns HS256 JWT + expiry.' },
    { route: 'GET /api/v1/auth/me', access: 'ROLE_USER, ROLE_ADMIN', behavior: 'Returns authenticated principal, roles, issuer, and jwtVerifyNanos.' },
    { route: 'GET /api/v1/products', access: 'ROLE_USER, ROLE_ADMIN', behavior: 'Validated filter, sort allowlist, safe offset pagination, nanoTime headers.' },
    { route: 'GET /api/v1/products/{id}', access: 'ROLE_USER, ROLE_ADMIN', behavior: 'O(1) map lookup with positive ID check and 404 ErrorResponse.' },
    { route: 'POST / PUT / DELETE /api/v1/products/**', access: 'ROLE_ADMIN', behavior: 'Write mutations restricted by HTTP rule and @PreAuthorize.' },
    { route: 'GET / POST / DELETE /api/v1/admin/**', access: 'ROLE_ADMIN', behavior: 'Stats, deterministic reseed (0..250k), and empty-store reset.' },
  ];

  const securityChecks = [
    { area: 'JWT Secret Hygiene', detail: 'Read from JWT_SECRET env var; startup fails fast if blank or under 32 bytes (256 bits). No hardcoded prod secret.' },
    { area: 'Algorithm & Issuer Pinning', detail: 'Signs strictly with HS256; verification enforces SecretKey, requireIssuer(), clock skew cap, and rejects alg:none.' },
    { area: 'DoS Header Limit', detail: 'Authorization headers over 4096 bytes are rejected before base64 or JWT parsing begins.' },
    { area: 'Credential Protection', detail: 'Only BCrypt hashes accepted; unknown usernames trigger a dummy BCrypt check to narrow timing differences.' },
    { area: 'Stateless & Default-Deny', detail: 'SessionCreationPolicy.STATELESS, anyRequest().denyAll(), explicit CORS allowlist, no wildcard with credentials.' },
    { area: 'Upfront Input Validation', detail: 'Length caps, control-char ban, finite numeric checks, minPrice <= maxPrice, strict sort & category allowlists.' },
    { area: 'Non-Leaking Errors', detail: 'Filter 401/403 and controller 4xx/5xx share one JSON ErrorResponse with correlationId; stack traces suppressed.' },
  ];

  const tradeoffs = [
    {
      decision: 'In-memory indexed store',
      alternative: 'PostgreSQL / JPA',
      note: 'Zero external infra for reproducible 20,000-record tests. Trade-off: non-durable single node; swap behind a repository port for production.',
    },
    {
      decision: 'Symmetric HS256 JWT',
      alternative: 'Asymmetric RS256 / JWKS',
      note: 'Simple key rotation and fast verification for one service. Switch to RS256 + JWKS when multiple microservices validate tokens.',
    },
    {
      decision: 'Short-TTL stateless tokens (15m)',
      alternative: 'Redis revocation list',
      note: 'Zero per-request lookup overhead. Trade-off: instant logout before expiry requires a jti denylist or refresh-token rotation.',
    },
    {
      decision: 'ReentrantReadWriteLock',
      alternative: 'Immutable snapshot swap',
      note: 'Low memory footprint during CRUD writes. Trade-off: O(n) list removal on 20k items; use ConcurrentSkipListMap or DB for write-heavy loads.',
    },
    {
      decision: 'Offset pagination',
      alternative: 'Keyset / cursor pagination',
      note: 'Supports random page jumps (e.g. page=799). Move to cursor pagination beyond ~100k rows to avoid sorting full filtered slices.',
    },
  ];

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight text-slate-900 sm:text-3xl">
          Architecture, Security & Trade-offs
        </h1>
        <p className="mt-1 max-w-2xl text-sm text-slate-600">
          Summary of the engineering controls documented in <span className="font-mono text-xs">spring-boot-catalogue/README.md</span> and enforced across Spring Security, validation, CI, and tests.
        </p>
      </div>

      {/* RBAC Matrix */}
      <section className="border border-slate-200 bg-white">
        <div className="border-b border-slate-200 px-5 py-3.5">
          <h2 className="text-base font-semibold text-slate-900">01. Endpoint RBAC Matrix</h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[680px] border-collapse text-left text-sm">
            <thead>
              <tr className="border-b border-slate-200 bg-slate-50 text-xs font-medium text-slate-500">
                <th className="px-5 py-2.5">Route Pattern</th>
                <th className="px-5 py-2.5">Required Role</th>
                <th className="px-5 py-2.5">Contract</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {rbacRows.map((row) => (
                <tr key={row.route}>
                  <td className="px-5 py-2.5 font-mono text-xs font-medium text-slate-900">{row.route}</td>
                  <td className="px-5 py-2.5 font-mono text-xs text-teal-800">{row.access}</td>
                  <td className="px-5 py-2.5 text-sm text-slate-600">{row.behavior}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      {/* Security Check List */}
      <section className="border border-slate-200 bg-white">
        <div className="border-b border-slate-200 px-5 py-3.5">
          <h2 className="text-base font-semibold text-slate-900">02. Security Controls Verified in Source</h2>
        </div>
        <div className="divide-y divide-slate-100">
          {securityChecks.map((item) => (
            <div key={item.area} className="grid gap-1 px-5 py-3.5 sm:grid-cols-[240px_minmax(0,1fr)] sm:gap-6">
              <div className="text-sm font-medium text-slate-900">{item.area}</div>
              <div className="text-sm text-slate-600">{item.detail}</div>
            </div>
          ))}
        </div>
      </section>

      {/* Trade-offs */}
      <section className="border border-slate-200 bg-white">
        <div className="border-b border-slate-200 px-5 py-3.5">
          <h2 className="text-base font-semibold text-slate-900">03. Engineering Trade-offs</h2>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full min-w-[680px] border-collapse text-left text-sm">
            <thead>
              <tr className="border-b border-slate-200 bg-slate-50 text-xs font-medium text-slate-500">
                <th className="px-5 py-2.5">Chosen Approach</th>
                <th className="px-5 py-2.5">Alternative</th>
                <th className="px-5 py-2.5">Rationale & Migration Path</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {tradeoffs.map((t) => (
                <tr key={t.decision}>
                  <td className="px-5 py-3 font-medium text-slate-900 align-top">{t.decision}</td>
                  <td className="px-5 py-3 text-slate-600 align-top">{t.alternative}</td>
                  <td className="px-5 py-3 text-slate-600 align-top">{t.note}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}
