import { useMemo, useState } from 'react';
import { Copy, Check, Search, FileCode2, FolderGit2 } from 'lucide-react';
import { getProjectFiles, ProjectFile } from '../lib/projectFiles';

const GROUP_LABELS: Record<ProjectFile['group'], string> = {
  docs: 'Documentation',
  build: 'Build & CI',
  config: 'Configuration',
  main: 'Java Main Sources',
  test: 'JUnit 5 / MockMvc Tests',
};

export function ProjectFilesView({ onDownloadZip }: { onDownloadZip: () => void }) {
  const allFiles = useMemo(() => getProjectFiles(), []);
  const [filter, setFilter] = useState('');
  const [selectedPath, setSelectedPath] = useState<string>('src/main/resources/application.yml');
  const [copied, setCopied] = useState(false);

  const filtered = useMemo(() => {
    const q = filter.trim().toLowerCase();
    if (!q) return allFiles;
    return allFiles.filter(
      (f) => f.path.toLowerCase().includes(q) || f.content.toLowerCase().includes(q)
    );
  }, [allFiles, filter]);

  const activeFile = useMemo(() => {
    return allFiles.find((f) => f.path === selectedPath) ?? allFiles[0];
  }, [allFiles, selectedPath]);

  const grouped = useMemo(() => {
    const map = new Map<ProjectFile['group'], ProjectFile[]>();
    for (const f of filtered) {
      const list = map.get(f.group) ?? [];
      list.push(f);
      map.set(f.group, list);
    }
    return map;
  }, [filtered]);

  async function handleCopy() {
    if (!activeFile) return;
    try {
      await navigator.clipboard.writeText(activeFile.content);
      setCopied(true);
      setTimeout(() => setCopied(false), 1600);
    } catch {
      setCopied(false);
    }
  }

  const lines = activeFile ? activeFile.content.split('\n') : [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900 sm:text-3xl">
            Spring Boot Project Files
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            {allFiles.length} production files from <span className="font-mono text-xs">spring-boot-catalogue/</span> · Java 21 · Spring Boot 3.4.2 · Maven · GitHub Actions CI.
          </p>
        </div>
        <button
          type="button"
          onClick={onDownloadZip}
          className="inline-flex items-center gap-2 self-start bg-teal-700 px-4 py-2 text-sm font-medium text-white hover:bg-teal-800 whitespace-nowrap shrink-0 cursor-pointer"
        >
          <FolderGit2 className="h-4 w-4" />
          Download Maven ZIP
        </button>
      </div>

      <div className="grid border border-slate-200 bg-white lg:grid-cols-[310px_minmax(0,1fr)]">
        {/* File Tree Sidebar */}
        <div className="border-b border-slate-200 lg:border-b-0 lg:border-r">
          <div className="border-b border-slate-200 p-3">
            <div className="relative">
              <Search className="pointer-events-none absolute left-2.5 top-2.5 h-3.5 w-3.5 text-slate-400" />
              <input
                type="text"
                value={filter}
                onChange={(e) => setFilter(e.target.value)}
                placeholder="Filter files or symbols..."
                className="w-full border border-slate-200 bg-slate-50 py-1.5 pl-8 pr-2.5 text-xs text-slate-900 placeholder:text-slate-400 focus:border-teal-700 focus:bg-white focus:outline-none"
              />
            </div>
          </div>

          <div className="max-h-[620px] overflow-y-auto py-2">
            {(['docs', 'build', 'config', 'main', 'test'] as ProjectFile['group'][]).map((group) => {
              const items = grouped.get(group);
              if (!items || items.length === 0) return null;
              return (
                <div key={group} className="mb-3">
                  <div className="px-3 py-1 text-xs font-semibold text-slate-500">
                    {GROUP_LABELS[group]} · {items.length}
                  </div>
                  <ul>
                    {items.map((f) => {
                      const shortName = f.path.split('/').pop() ?? f.path;
                      const isActive = activeFile?.path === f.path;
                      return (
                        <li key={f.path}>
                          <button
                            type="button"
                            onClick={() => {
                              setSelectedPath(f.path);
                              setCopied(false);
                            }}
                            title={f.path}
                            className={`flex w-full items-center gap-2 px-3 py-1.5 text-left text-xs transition-colors cursor-pointer ${
                              isActive
                                ? 'bg-teal-50 font-medium text-teal-900'
                                : 'text-slate-700 hover:bg-slate-50'
                            }`}
                          >
                            <FileCode2 className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                            <span className="truncate font-mono">{shortName}</span>
                          </button>
                        </li>
                      );
                    })}
                  </ul>
                </div>
              );
            })}
            {filtered.length === 0 && (
              <div className="px-3 py-6 text-center text-xs text-slate-500">
                No files match "{filter}".
              </div>
            )}
          </div>
        </div>

        {/* Code Viewer */}
        <div className="flex min-w-0 flex-col">
          <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 bg-slate-50 px-4 py-2.5">
            <div className="min-w-0">
              <div className="truncate font-mono text-xs font-medium text-slate-900">
                spring-boot-catalogue/{activeFile?.path}
              </div>
              <div className="text-xs text-slate-500">
                {lines.length} lines · {activeFile?.language}
              </div>
            </div>
            <button
              type="button"
              onClick={handleCopy}
              className="inline-flex items-center gap-1.5 border border-slate-200 bg-white px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-100 whitespace-nowrap shrink-0 cursor-pointer"
            >
              {copied ? <Check className="h-3.5 w-3.5 text-teal-700" /> : <Copy className="h-3.5 w-3.5" />}
              {copied ? 'Copied' : 'Copy'}
            </button>
          </div>

          <div className="max-h-[620px] overflow-auto bg-white">
            <table className="w-full border-collapse font-mono text-xs leading-5">
              <tbody>
                {lines.map((line, i) => (
                  <tr key={i} className="hover:bg-slate-50">
                    <td className="select-none border-r border-slate-100 bg-slate-50/70 px-3 py-0 text-right text-slate-400 tabular-nums align-top w-12">
                      {i + 1}
                    </td>
                    <td className="whitespace-pre px-4 py-0 text-slate-800">{line || ' '}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>
  );
}
