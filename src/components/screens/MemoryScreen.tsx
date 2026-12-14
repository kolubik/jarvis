import { useState } from 'react';
import { Lock, Plus, Search, Trash2, EyeOff } from 'lucide-react';
import type { ContentLoadState, MemoryCategory, MemoryEntry } from '../../types/jarvis';

interface MemoryScreenProps {
  entries: MemoryEntry[];
  categoryFilter: MemoryCategory;
  searchQuery: string;
  loadState: ContentLoadState;
  privacyMode: boolean;
  onCategoryChange: (cat: MemoryCategory) => void;
  onSearchChange: (q: string) => void;
  onLoadStateChange: (state: ContentLoadState) => void;
  onAddEntry: (title: string, detail: string, category: Exclude<MemoryCategory, 'ALL'>) => void;
  onDeleteEntry: (id: string) => void;
  onTogglePrivacy: () => void;
}

const CATEGORIES: Array<{ id: MemoryCategory; label: string }> = [
  { id: 'ALL', label: 'All' },
  { id: 'PROFILE', label: 'Profile' },
  { id: 'PREFERENCES', label: 'Preferences' },
  { id: 'PROJECTS', label: 'Projects' },
  { id: 'CONTEXT', label: 'Session Context' },
];

export function MemoryScreen({
  entries,
  categoryFilter,
  searchQuery,
  loadState,
  privacyMode,
  onCategoryChange,
  onSearchChange,
  onLoadStateChange,
  onAddEntry,
  onDeleteEntry,
  onTogglePrivacy,
}: MemoryScreenProps) {
  const [formOpen, setFormOpen] = useState(false);
  const [title, setTitle] = useState('');
  const [detail, setDetail] = useState('');
  const [category, setCategory] = useState<Exclude<MemoryCategory, 'ALL'>>('PROJECTS');
  const [formError, setFormError] = useState<string | null>(null);

  const filtered = entries.filter((entry) => {
    const catOk = categoryFilter === 'ALL' || entry.category === categoryFilter;
    const q = searchQuery.trim().toLowerCase();
    const qOk = !q || entry.title.toLowerCase().includes(q) || entry.detail.toLowerCase().includes(q);
    return catOk && qOk;
  });

  const handleSave = (e: React.FormEvent) => {
    e.preventDefault();
    if (!title.trim() || !detail.trim()) {
      setFormError('Both title and detail are required.');
      return;
    }
    onAddEntry(title.trim(), detail.trim(), category);
    setTitle('');
    setDetail('');
    setFormError(null);
    setFormOpen(false);
  };

  return (
    <div className="h-full overflow-y-auto p-4 md:p-6 space-y-5 max-w-5xl mx-auto">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold text-slate-100">Memory Vault</h1>
          <p className="text-sm text-slate-400 mt-0.5 tabular-nums">
            Simulated local semantic store · {entries.length} items
          </p>
        </div>

        <div className="flex items-center gap-2">
          <button
            type="button"
            onClick={onTogglePrivacy}
            className={`px-3.5 py-2 rounded-lg border text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
              privacyMode
                ? 'bg-amber-500/15 border-amber-500/60 text-amber-300'
                : 'bg-[#101620] border-slate-700 text-slate-200 hover:bg-slate-800'
            }`}
          >
            {privacyMode ? 'Privacy Shield On' : 'Privacy Shield Off'}
          </button>
          <button
            type="button"
            onClick={() => setFormOpen((v) => !v)}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-cyan-500 hover:bg-cyan-400 text-slate-950 text-xs font-semibold whitespace-nowrap shrink-0"
          >
            <Plus className="w-4 h-4" aria-hidden="true" />
            <span>Add Memory</span>
          </button>
        </div>
      </div>

      {formOpen && (
        <form
          onSubmit={handleSave}
          className="rounded-xl bg-[#101620] border border-slate-700 p-4 space-y-3"
        >
          <h2 className="text-sm font-semibold text-slate-100">Add Simulated Memory Anchor</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="mem-title" className="block text-xs text-slate-400 mb-1">
                Title
              </label>
              <input
                id="mem-title"
                type="text"
                value={title}
                onChange={(e) => setTitle(e.target.value)}
                placeholder="e.g. Studio acoustic profile"
                className="w-full bg-[#07090d] border border-slate-700 rounded-lg px-3 py-2 text-sm text-slate-100"
              />
            </div>
            <div>
              <label htmlFor="mem-category" className="block text-xs text-slate-400 mb-1">
                Category
              </label>
              <select
                id="mem-category"
                value={category}
                onChange={(e) => setCategory(e.target.value as Exclude<MemoryCategory, 'ALL'>)}
                className="w-full bg-[#07090d] border border-slate-700 rounded-lg px-3 py-2 text-sm text-slate-100"
              >
                <option value="PROFILE">Profile</option>
                <option value="PREFERENCES">Preferences</option>
                <option value="PROJECTS">Projects</option>
                <option value="CONTEXT">Session Context</option>
              </select>
            </div>
          </div>
          <div>
            <label htmlFor="mem-detail" className="block text-xs text-slate-400 mb-1">
              Detail
            </label>
            <textarea
              id="mem-detail"
              rows={2}
              value={detail}
              onChange={(e) => setDetail(e.target.value)}
              placeholder="Concise memory summary..."
              className="w-full bg-[#07090d] border border-slate-700 rounded-lg px-3 py-2 text-sm text-slate-100"
            />
          </div>
          {formError && <p className="text-xs text-red-400">{formError}</p>}
          <div className="flex justify-end gap-2">
            <button
              type="button"
              onClick={() => {
                setFormOpen(false);
                setFormError(null);
              }}
              className="px-3.5 py-2 rounded-lg border border-slate-700 text-xs font-medium text-slate-300"
            >
              Cancel
            </button>
            <button
              type="submit"
              className="px-4 py-2 rounded-lg bg-cyan-500 hover:bg-cyan-400 text-slate-950 text-xs font-semibold"
            >
              Save Entry
            </button>
          </div>
        </form>
      )}

      {/* Search & Filters */}
      <div className="space-y-3">
        <div className="relative">
          <Search
            className="w-4 h-4 text-slate-500 absolute left-3 top-1/2 -translate-y-1/2"
            aria-hidden="true"
          />
          <label htmlFor="memory-search" className="sr-only">
            Search memory anchors
          </label>
          <input
            id="memory-search"
            type="text"
            value={searchQuery}
            onChange={(e) => onSearchChange(e.target.value)}
            placeholder="Search memory anchors..."
            className="w-full bg-[#101620] border border-slate-800 rounded-lg pl-9 pr-3 py-2 text-sm text-slate-100 placeholder:text-slate-500 focus:outline-none focus:border-cyan-400"
          />
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-1.5 overflow-x-auto">
            {CATEGORIES.map((cat) => {
              const active = cat.id === categoryFilter;
              return (
                <button
                  key={cat.id}
                  type="button"
                  onClick={() => onCategoryChange(cat.id)}
                  className={`px-3 py-1.5 rounded-lg text-xs font-medium transition-colors whitespace-nowrap shrink-0 ${
                    active
                      ? 'bg-cyan-500/20 text-cyan-300 border border-cyan-500/50'
                      : 'bg-[#101620] text-slate-400 border border-slate-800 hover:text-slate-200'
                  }`}
                >
                  {cat.label}
                </button>
              );
            })}
          </div>

          <div className="flex items-center gap-1 bg-[#101620] border border-slate-800 rounded-lg p-1">
            {(['READY', 'LOADING', 'EMPTY', 'ERROR'] as ContentLoadState[]).map((st) => (
              <button
                key={st}
                type="button"
                onClick={() => onLoadStateChange(st)}
                className={`px-2 py-1 rounded text-[11px] font-mono transition-colors ${
                  loadState === st ? 'bg-emerald-500/20 text-emerald-300' : 'text-slate-400 hover:text-slate-200'
                }`}
              >
                {st}
              </button>
            ))}
          </div>
        </div>
      </div>

      {/* State Content */}
      {loadState === 'LOADING' ? (
        <div className="rounded-xl bg-[#101620] border border-slate-800 p-8 text-center">
          <p className="text-sm font-medium text-slate-200">Indexing Encrypted Vault</p>
          <p className="text-xs text-slate-400 mt-1">Simulated local recall warm-up...</p>
        </div>
      ) : loadState === 'EMPTY' ? (
        <div className="rounded-xl bg-[#101620] border border-slate-800 p-8 text-center space-y-3">
          <p className="text-sm font-medium text-slate-200">No Memory Anchors Displayed</p>
          <p className="text-xs text-slate-400">Previewing empty state or clear filters to restore entries.</p>
          <button
            type="button"
            onClick={() => onLoadStateChange('READY')}
            className="px-3.5 py-2 rounded-lg border border-cyan-500/50 text-xs font-medium text-cyan-300"
          >
            Restore Sample Data
          </button>
        </div>
      ) : loadState === 'ERROR' ? (
        <div className="rounded-xl bg-[#101620] border border-red-500/50 p-8 text-center space-y-3">
          <p className="text-sm font-medium text-red-300">Simulated Vault Read Fault</p>
          <p className="text-xs text-slate-400">Simulated keystore unlock timed out in preview mode.</p>
          <button
            type="button"
            onClick={() => onLoadStateChange('READY')}
            className="px-3.5 py-2 rounded-lg border border-red-500/50 text-xs font-medium text-red-300"
          >
            Retry Recall
          </button>
        </div>
      ) : filtered.length === 0 ? (
        <div className="rounded-xl bg-[#101620] border border-slate-800 p-8 text-center space-y-3">
          <p className="text-sm font-medium text-slate-200">No Matching Entries</p>
          <button
            type="button"
            onClick={() => {
              onSearchChange('');
              onCategoryChange('ALL');
            }}
            className="px-3.5 py-2 rounded-lg border border-slate-700 text-xs font-medium text-slate-300"
          >
            Clear Filters
          </button>
        </div>
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-3 pb-6">
          {filtered.map((entry) => (
            <div
              key={entry.id}
              className="rounded-xl bg-[#101620] border border-slate-800 p-4 flex flex-col justify-between gap-3"
            >
              <div>
                <div className="flex items-center justify-between gap-2 text-xs text-slate-400">
                  <div className="flex items-center gap-1.5 text-cyan-300">
                    {privacyMode ? (
                      <EyeOff className="w-3.5 h-3.5 text-amber-300" aria-hidden="true" />
                    ) : (
                      <Lock className="w-3.5 h-3.5 text-emerald-400" aria-hidden="true" />
                    )}
                    <span>{entry.category}</span>
                    <span aria-hidden="true">·</span>
                    <span className="text-slate-400">{entry.updatedAt}</span>
                  </div>
                  <button
                    type="button"
                    onClick={() => onDeleteEntry(entry.id)}
                    aria-label={`Delete ${entry.title}`}
                    className="p-1.5 rounded hover:bg-slate-800 text-slate-500 hover:text-red-300 transition-colors"
                  >
                    <Trash2 className="w-3.5 h-3.5" aria-hidden="true" />
                  </button>
                </div>
                <h3 className="text-sm font-semibold text-slate-100 mt-1.5">{entry.title}</h3>
                <p className="text-xs text-slate-400 mt-1 leading-relaxed">
                  {privacyMode ? 'Masked by Privacy Shield' : entry.detail}
                </p>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
