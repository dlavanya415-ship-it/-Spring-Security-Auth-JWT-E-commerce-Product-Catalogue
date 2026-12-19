import { useCallback, useMemo, useState } from 'react';
import { Download } from 'lucide-react';
import {
  buildSimulatedSession,
  Product,
  ProductCategory,
  RoleMode,
  seedCatalogue,
} from './lib/catalogueEngine';
import { downloadProjectZip } from './lib/projectFiles';
import { CatalogueView } from './components/CatalogueView';
import { ProjectFilesView } from './components/ProjectFilesView';
import { BenchmarkView } from './components/BenchmarkView';
import { ArchitectureView } from './components/ArchitectureView';

type Tab = 'catalogue' | 'files' | 'benchmark' | 'architecture';

export default function App() {
  const [activeTab, setActiveTab] = useState<Tab>('catalogue');
  const [roleMode, setRoleMode] = useState<RoleMode>('ROLE_ADMIN');
  const [tampered, setTampered] = useState(false);
  const [zipBusy, setZipBusy] = useState(false);

  const [store, setStore] = useState(() => seedCatalogue(20000, 42));

  const session = useMemo(
    () => buildSimulatedSession(roleMode, tampered),
    [roleMode, tampered]
  );

  const handleReseed = useCallback((count: number) => {
    setStore(seedCatalogue(count, 42));
  }, []);

  const handleEmpty = useCallback(() => {
    setStore(seedCatalogue(0, 42));
  }, []);

  const handleCreateProduct = useCallback((input: Omit<Product, 'id' | 'createdAt'>) => {
    setStore((prev) => {
      const nextId = prev.products.reduce((max, p) => (p.id > max ? p.id : max), 0) + 1;
      const created: Product = {
        ...input,
        id: nextId,
        createdAt: new Date().toISOString(),
      };
      const products = [created, ...prev.products];
      const byCategory = new Map<ProductCategory, Product[]>(prev.byCategory);
      const bucket = byCategory.get(created.category) ?? [];
      byCategory.set(created.category, [created, ...bucket]);
      return { ...prev, products, byCategory };
    });
  }, []);

  const handleDeleteProduct = useCallback((id: number) => {
    setStore((prev) => {
      const target = prev.products.find((p) => p.id === id);
      if (!target) return prev;
      const products = prev.products.filter((p) => p.id !== id);
      const byCategory = new Map<ProductCategory, Product[]>(prev.byCategory);
      const bucket = byCategory.get(target.category);
      if (bucket) {
        byCategory.set(
          target.category,
          bucket.filter((p) => p.id !== id)
        );
      }
      return { ...prev, products, byCategory };
    });
  }, []);

  const handleDownloadZip = useCallback(async () => {
    setZipBusy(true);
    try {
      await downloadProjectZip();
    } finally {
      setZipBusy(false);
    }
  }, []);

  const navItems: Array<{ id: Tab; label: string }> = [
    { id: 'catalogue', label: 'Catalogue' },
    { id: 'files', label: 'Project Files' },
    { id: 'benchmark', label: 'Benchmark' },
    { id: 'architecture', label: 'Security Notes' },
  ];

  return (
    <div className="min-h-screen bg-slate-50 text-slate-900">
      {/* Three-zone Top Bar Contract */}
      <header className="sticky top-0 z-20 border-b border-slate-200 bg-white">
        <div className="mx-auto flex h-16 max-w-[1360px] items-center justify-between gap-8 px-4 sm:px-6">
          <button
            type="button"
            onClick={() => setActiveTab('catalogue')}
            className="whitespace-nowrap shrink-0 font-display text-base font-bold tracking-tight text-slate-900 cursor-pointer"
          >
            Catalogue Security
          </button>

          <nav className="hidden items-center gap-6 md:flex" aria-label="Primary">
            {navItems.map((item) => (
              <button
                key={item.id}
                type="button"
                onClick={() => setActiveTab(item.id)}
                className={`whitespace-nowrap shrink-0 py-1 text-sm font-medium transition-colors cursor-pointer ${
                  activeTab === item.id
                    ? 'border-b-2 border-teal-700 text-slate-900'
                    : 'text-slate-600 hover:text-slate-900'
                }`}
              >
                {item.label}
              </button>
            ))}
          </nav>

          <button
            type="button"
            onClick={handleDownloadZip}
            disabled={zipBusy}
            className="inline-flex whitespace-nowrap shrink-0 items-center gap-2 bg-slate-900 px-4 py-2 text-xs font-medium text-white hover:bg-slate-800 disabled:opacity-60 cursor-pointer"
          >
            <Download className="h-3.5 w-3.5" />
            <span>{zipBusy ? 'Preparing...' : 'Download ZIP'}</span>
          </button>
        </div>

        {/* Mobile navigation row */}
        <div className="flex items-center gap-4 overflow-x-auto border-t border-slate-100 px-4 py-2 md:hidden">
          {navItems.map((item) => (
            <button
              key={item.id}
              type="button"
              onClick={() => setActiveTab(item.id)}
              className={`whitespace-nowrap shrink-0 text-xs font-medium ${
                activeTab === item.id ? 'text-teal-800 underline underline-offset-4' : 'text-slate-600'
              }`}
            >
              {item.label}
            </button>
          ))}
        </div>
      </header>

      <main className="mx-auto max-w-[1360px] px-4 py-8 sm:px-6">
        {activeTab === 'catalogue' && (
          <CatalogueView
            products={store.products}
            byCategory={store.byCategory}
            seedTimings={store.timings}
            session={session}
            onChangeRole={(r) => {
              setRoleMode(r);
              if (r === 'anonymous') setTampered(false);
            }}
            onToggleTamper={() => setTampered((v) => !v)}
            onReseed={handleReseed}
            onEmpty={handleEmpty}
            onCreateProduct={handleCreateProduct}
            onDeleteProduct={handleDeleteProduct}
          />
        )}

        {activeTab === 'files' && <ProjectFilesView onDownloadZip={handleDownloadZip} />}

        {activeTab === 'benchmark' && <BenchmarkView />}

        {activeTab === 'architecture' && <ArchitectureView />}
      </main>

      <footer className="mt-8 border-t border-slate-200 bg-white">
        <div className="mx-auto flex max-w-[1360px] flex-wrap items-center justify-between gap-2 px-4 py-5 text-xs text-slate-500 sm:px-6">
          <span>Spring Boot 3.4.2 · Java 21 · Maven · Stateless HS256 JWT</span>
          <span className="font-mono">spring-boot-catalogue/</span>
        </div>
      </footer>
    </div>
  );
}
