import JSZip from 'jszip';

export interface ProjectFile {
  path: string;
  content: string;
  group: 'build' | 'config' | 'main' | 'test' | 'docs';
  language: string;
}

// Glob all non-dotfile sources directly from /spring-boot-catalogue/ as the single source of truth.
const globbedFiles = import.meta.glob<string>('/spring-boot-catalogue/**/*', {
  query: '?raw',
  import: 'default',
  eager: true,
});

// Explicitly import dotfiles that glob patterns skip by default.
import envExampleRaw from '/spring-boot-catalogue/.env.example?raw';
import ciWorkflowRaw from '/spring-boot-catalogue/.github/workflows/ci.yml?raw';

function detectGroup(relPath: string): ProjectFile['group'] {
  if (relPath === 'README.md') return 'docs';
  if (relPath.startsWith('src/test/')) return 'test';
  if (relPath.startsWith('src/main/resources/') || relPath === '.env.example') return 'config';
  if (relPath.startsWith('src/main/java/')) return 'main';
  return 'build';
}

function detectLanguage(relPath: string): string {
  if (relPath.endsWith('.java')) return 'java';
  if (relPath.endsWith('.yml') || relPath.endsWith('.yaml')) return 'yaml';
  if (relPath.endsWith('.xml')) return 'xml';
  if (relPath.endsWith('.sh')) return 'bash';
  if (relPath.endsWith('.md')) return 'markdown';
  return 'text';
}

let cachedFiles: ProjectFile[] | null = null;

export function getProjectFiles(): ProjectFile[] {
  if (cachedFiles) return cachedFiles;

  const entries = new Map<string, string>();
  for (const [fullPath, content] of Object.entries(globbedFiles)) {
    const rel = fullPath.replace(/^\/?spring-boot-catalogue\//, '');
    entries.set(rel, content);
  }
  entries.set('.env.example', envExampleRaw);
  entries.set('.github/workflows/ci.yml', ciWorkflowRaw);

  const list: ProjectFile[] = Array.from(entries.entries()).map(([path, content]) => ({
    path,
    content,
    group: detectGroup(path),
    language: detectLanguage(path),
  }));

  const groupOrder: Record<ProjectFile['group'], number> = {
    docs: 0,
    build: 1,
    config: 2,
    main: 3,
    test: 4,
  };

  list.sort((a, b) => {
    const g = groupOrder[a.group] - groupOrder[b.group];
    return g !== 0 ? g : a.path.localeCompare(b.path);
  });

  cachedFiles = list;
  return list;
}

export async function downloadProjectZip(): Promise<void> {
  const files = getProjectFiles();
  const zip = new JSZip();
  const root = zip.folder('spring-boot-catalogue');
  if (!root) return;

  for (const file of files) {
    root.file(file.path, file.content, {
      unixPermissions: file.path === 'run.sh' ? '755' : '644',
    });
  }

  const blob = await zip.generateAsync({ type: 'blob', platform: 'UNIX' });
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = 'spring-boot-catalogue.zip';
  document.body.appendChild(a);
  a.click();
  document.body.removeChild(a);
  URL.revokeObjectURL(url);
}
