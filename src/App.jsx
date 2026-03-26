
import React, { useEffect, useMemo, useState } from 'react';
import './styles.css';
import SmartsheetLoginButton from './components/SmartsheetLoginButton';
import useAuth from './hooks/useAuth';

const API_BASE = import.meta.env.VITE_API_BASE || 'http://localhost:8080';
const SHEET_ID = import.meta.env.VITE_SHEET_ID;
const APPROVAL_VALUES = ['Submitted', 'Approved', 'Declined'];

export default function App() {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(false);
  const [err, setErr] = useState('');
  const [filterOwner, setFilterOwner] = useState('');
  const [theme, setTheme] = useState('light');
  const authed = useAuth();

  useEffect(() => {
    const stored = localStorage.getItem('theme');
    if (stored === 'light' || stored === 'dark') setTheme(stored);
    else if (window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches) setTheme('dark');
  }, []);
  useEffect(() => {
    document.documentElement.classList.toggle('theme-light', theme === 'light');
    localStorage.setItem('theme', theme);
  }, [theme]);

  async function fetchSheet(ownerValue = filterOwner) {
    if (!SHEET_ID) { setErr('Missing VITE_SHEET_ID. Add it to client/.env'); return; }
    setLoading(true); setErr('');
    try {
      const qs = new URLSearchParams();
      if (ownerValue) qs.set('changeITOwner', ownerValue);
      // default approval filter enforced by backend; can override by adding qs.set('approval', '...')
      const resp = await fetch(`${API_BASE}/api/sheet/${SHEET_ID}?${qs.toString()}`);
      if (!resp.ok) { const detail = await resp.json().catch(() => ({})); throw new Error(detail?.detail || `HTTP ${resp.status}`); }
      const json = await resp.json();
      setData(json);
    } catch (e) { console.error(e); setErr(e.message || 'Failed to load'); }
    finally { setLoading(false); }
  }

  useEffect(() => { if (authed) fetchSheet(); }, [authed]);
  useEffect(() => { if (authed) fetchSheet(filterOwner); }, [filterOwner]);

 // Only show columns 8 → 18 (index 7 → 17)
 const allColumns = data?.columns || [];
 const columns = allColumns.slice(7, 19);

 const allRows = data?.rows || [];
 // Also trim each row's cellsByTitle to only the selected columns
 const rows = allRows.map(r => ({
   ...r,
   cellsByTitle: Object.fromEntries(
     Object.entries(r.cellsByTitle || {}).filter(([key]) =>
       columns.some(col => col.title === key)
     )
   )
 }));

  const approvalColName = useMemo(() => {
    const titles = columns.map(c => c.title);
    const norm = s => (s||'').toLowerCase().replace(/[^a-z0-9]/g,'');
    const idx = new Map(titles.map(t => [norm(t), t]));
    const cand = ['ChangeITOwner approval','Change IT Owner Approval','Approval'].map(norm);
    for (const c of cand) if (idx.has(c)) return idx.get(c);
    const kw = ['change','owner','approval'];
    for (const t of titles) { const nt = norm(t); if (kw.every(k=>nt.includes(k))) return t; }
    const approvals = titles.filter(t => { const nt = norm(t); return nt==='approval'||nt.includes('approval'); });
    return approvals.length===1 ? approvals[0] : null;
  }, [columns]);

  const ownerColName = useMemo(() => {
    const titles = columns.map(c=>c.title);
    const norm = s => (s||'').toLowerCase().replace(/[^a-z0-9]/g,'');
    const idx = new Map(titles.map(t => [norm(t), t]));
    for (const n of ['ChangeITOwner','Change IT Owner','Change Owner','Owner'].map(norm)) { if (idx.has(n)) return idx.get(n); }
    for (const t of titles) { const nt = norm(t); if (nt.includes('change') && nt.includes('owner')) return t; }
    return null;
  }, [columns]);

  const ownerOptions = useMemo(() => {
    if (!ownerColName) return [];
    const set = new Set(rows.map(r => String(r?.cellsByTitle?.[ownerColName] ?? '').trim()).filter(Boolean));
    return Array.from(set).sort((a,b)=>a.localeCompare(b));
  }, [rows, ownerColName]);

  async function updateApproval(rowId, newValue) {
    try {
      const resp = await fetch(`${API_BASE}/api/sheet/${SHEET_ID}/row/${rowId}/approval`, {
        method: 'PATCH', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ value: newValue })
      });
      if (!resp.ok) { const detail = await resp.json().catch(()=>({})); throw new Error(detail?.detail || `HTTP ${resp.status}`); }
      setData(prev => {
        if (!prev) return prev;
        const rows = prev.rows.map(r => {
          if (r.rowId !== rowId) return r;
          const copy = { ...r, cellsByTitle: { ...r.cellsByTitle } };
          if (approvalColName) copy.cellsByTitle[approvalColName] = newValue;
          return copy;
        });
        return { ...prev, rows };
      });
    } catch (e) { console.error(e); alert(`Update failed: ${e.message}`); }
  }

  const renderBadge = (value) => {
    const v = (value||'').toLowerCase();
    const cls = v.includes('approved') ? 'approved' : v.includes('declined') ? 'declined' : 'submitted';
    const text = value || 'Submitted';
    return <span className={`badge ${cls}`}>{text}</span>;
  };

  return (
    <>
      <div className="navbar">
        <div className="nav-inner container">
          <div className="brand"><div className="logo"/> <div className="brand-title">Smartsheet Viewer</div></div>
          <div className="theme-toggle" style={{ marginLeft: 'auto', display: 'flex', gap: 12 }}>
            {!authed && <SmartsheetLoginButton />}

          </div>
        </div>
      </div>

      <div className="container">
        <div className="panel">
          {!authed ? (
            <div style={{ padding: 24 }}>
              <h2 style={{ marginTop: 0 }}>Welcome</h2>
              <p>Please sign in with Smartsheet to load your sheet.</p>
            </div>
          ) : (
            <>
              <div className="toolbar">
                <label>
                  <span style={{marginRight:8, opacity:.9}}>ChangeITOwner</span>
                  <select className="select" value={filterOwner} onChange={e=>setFilterOwner(e.target.value)}>
                    <option value="">(All)</option>
                    {ownerOptions.map(o => <option key={o} value={o}>{o}</option>)}
                  </select>
                </label>

                <button className="button secondary" onClick={()=>fetchSheet()}>Refresh</button>
                {loading && <span className="meta">Loading…</span>}
                {err && <span className="meta" style={{color:'#fca5a5'}}>Error: {err}</span>}
                <span className="meta" style={{marginLeft:'auto'}}>
                  {data?.name ? <>Sheet: <strong>{data.name}</strong> · {data?.totalRowCount ?? rows.length} rows</> : null}
                </span>
              </div>

              <div className="table-wrap">
                <table className="table">
                  <thead className="thead">
                    <tr>
                      {columns.map(c => <th key={c.title}>{c.title}</th>)}
                    </tr>
                  </thead>
                  <tbody className="tbody">
                    {rows.map(r => (
                      <tr key={r.rowId}>
                        {columns.map(c => {
                          const title = c.title; const cellVal = String(r?.cellsByTitle?.[title] ?? '');
                          if (approvalColName && title === approvalColName) {
                            return (
                              <td key={title}>

<div style={{
  display: 'flex',
  gap: 8,
  alignItems: 'center',
  flexWrap: 'wrap'   // <-- critical
}}>
                                  {renderBadge(cellVal)}
                                  <select className="cell-select" value={APPROVAL_VALUES.includes(cellVal)?cellVal:'Submitted'} onChange={e=>updateApproval(r.rowId, e.target.value)}>
                                    {APPROVAL_VALUES.map(v => <option key={v} value={v}>{v}</option>)}
                                  </select>
                                </div>
                              </td>
                            );
                          }
                          return <td key={title}>{cellVal}</td>;
                        })}
                      </tr>
                    ))}
                    {!loading && rows.length===0 && (
                      <tr>
                        <td colSpan={columns.length}>
                          <div className="empty">
                            <h3>No rows found</h3>
                            <p>Try clearing filters or refresh the sheet.</p>
                          </div>
                        </td>
                      </tr>
                    )}
                  </tbody>
                </table>
              </div>

              <div className="footer">
                <span>© {new Date().getFullYear()} Smartsheet Viewer</span>
              </div>
            </>
          )}
        </div>
      </div>
    </>
  );
}
