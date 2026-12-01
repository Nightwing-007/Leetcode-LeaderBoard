import React, { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { X, UploadCloud, FileSpreadsheet, Download, CheckCircle, AlertCircle, AlertTriangle, RefreshCw, Trash2 } from 'lucide-react';
import { detectPlatformFromExcelFile, generateLeetcodeTemplate } from '../utils/excelParser';
import { uploadExcelBatchToBackend, clearAllDataFromBackend } from '../api/leaderboardApi';
import { dbClearAll } from '../db/database';

const PLATFORMS = ['LeetCode', 'SkillRack', 'Codeforces', 'AtCoder', 'Digri'];

function todayAsLocalDate() {
  const today = new Date();
  const month = String(today.getMonth() + 1).padStart(2, '0');
  const day = String(today.getDate()).padStart(2, '0');
  return `${today.getFullYear()}-${month}-${day}`;
}

function formatFileSize(size) {
  if (size < 1024) return `${size} B`;
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`;
  return `${(size / (1024 * 1024)).toFixed(1)} MB`;
}

export function ExcelUploaderModal({ isOpen, onClose, onUploadSuccess }) {
  const [isDragging, setIsDragging] = useState(false);
  const [loading, setLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState('');
  const [successMsg, setSuccessMsg] = useState('');
  const [duplicateNotice, setDuplicateNotice] = useState('');
  const [weekId, setWeekId] = useState(todayAsLocalDate);
  const [selectedFiles, setSelectedFiles] = useState([]);
  const [batchSummary, setBatchSummary] = useState(null);
  const fileSequence = useRef(0);
  const fileInputRef = useRef(null);

  useEffect(() => {
    if (!isOpen) return undefined;
    const previousOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      document.body.style.overflow = previousOverflow;
    };
  }, [isOpen]);

  if (!isOpen) return null;

  const handleAddFiles = async (fileList) => {
    const candidates = Array.from(fileList || []).filter((file) => /\.(xlsx|xls)$/i.test(file.name));
    if (candidates.length !== Array.from(fileList || []).length) {
      setErrorMsg('Only .xlsx and .xls workbooks can be uploaded.');
    } else {
      setErrorMsg('');
    }
    if (!candidates.length) return;

    setSuccessMsg('');
    setDuplicateNotice('');
    setBatchSummary(null);
    const additions = await Promise.all(candidates.map(async (file) => {
      let detectedPlatform = null;
      try {
        detectedPlatform = await detectPlatformFromExcelFile(file);
      } catch {
        setErrorMsg(`Could not inspect "${file.name}". Choose its platform manually or verify the workbook.`);
      }
      return {
        id: `upload-${fileSequence.current++}`,
        file,
        detectedPlatform,
        platformOverride: ''
      };
    }));

    setSelectedFiles((current) => [...current, ...additions]);
  };

  const handleUpload = async () => {
    if (!selectedFiles.length || loading) return;
    setLoading(true);
    setErrorMsg('');
    setSuccessMsg('');
    setDuplicateNotice('');
    setBatchSummary(null);

    try {
      const result = await uploadExcelBatchToBackend(
        selectedFiles.map((item) => item.file),
        weekId,
        selectedFiles.map((item) => item.platformOverride)
      );
      setBatchSummary(result);
      setSelectedFiles([]);
      if (fileInputRef.current) {
        fileInputRef.current.value = '';
      }
      if (result.duplicateWeek || result.replacedExistingWeek) {
        const replacedItems = Array.isArray(result.replacedPlatforms) && result.replacedPlatforms.length > 0
          ? result.replacedPlatforms.join(', ')
          : (Array.isArray(result.replacedFiles) && result.replacedFiles.length > 0
            ? result.replacedFiles.join(', ')
            : 'this platform');
        setDuplicateNotice(
          `Same week/file was already uploaded for week ${result.weekId} — existing data for ${replacedItems} was replaced and updated.`
        );
      } else {
        setSuccessMsg(`Imported ${result.totalFilesProcessed} file(s) for week ${result.weekId}.`);
      }
      await onUploadSuccess([], 'college');
    } catch (error) {
      setErrorMsg(error.message || 'Batch upload failed.');
      if (error.batch) setBatchSummary(error.batch);
    } finally {
      setLoading(false);
    }
  };

  const handleClearDb = async () => {
    if (!window.confirm('Are you sure you want to clear all student records from PostgreSQL and local storage?')) return;
    setLoading(true);
    setErrorMsg('');
    setSuccessMsg('');
    setDuplicateNotice('');
    try {
      await clearAllDataFromBackend();
      await dbClearAll();
      await onUploadSuccess([], 'pgp');
      setSuccessMsg('Database cleared successfully! Ready for fresh report uploads.');
    } catch (error) {
      setErrorMsg(error.message || 'Could not clear the database.');
    } finally {
      setLoading(false);
    }
  };

  const removeFile = (fileId) => {
    setSelectedFiles((current) => current.filter((item) => item.id !== fileId));
    setBatchSummary(null);
    setSuccessMsg('');
    setDuplicateNotice('');
  };

  const setFilePlatform = (fileId, platformOverride) => {
    setSelectedFiles((current) => current.map((item) => (
      item.id === fileId ? { ...item, platformOverride } : item
    )));
  };

  const onDrop = (event) => {
    event.preventDefault();
    setIsDragging(false);
    handleAddFiles(event.dataTransfer.files);
  };

  return createPortal(
    <div className="modal-backdrop" onClick={loading ? undefined : onClose}>
      <div className="modal-content" onClick={(event) => event.stopPropagation()} style={{ maxWidth: '760px' }}>
        <div className="modal-header premium-header" style={{ color: '#FFF' }}>
          <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem' }}>
            <FileSpreadsheet size={24} color="#FFC72C" />
            <h3 style={{ fontSize: '1.2rem', fontWeight: 800, color: '#FFF' }}>Import Platform Workbooks</h3>
          </div>
          <button className="btn btn-navy" style={{ padding: '0.35rem' }} onClick={onClose} disabled={loading} aria-label="Close upload modal">
            <X size={18} />
          </button>
        </div>

        <div className="modal-body">
          <p style={{ fontSize: '0.9rem', color: 'var(--text-muted)', marginBottom: '1rem' }}>
            Select one or more LeetCode, SkillRack/PGP, Codeforces, AtCoder, or Digri workbooks. All files are submitted together and roll back together if any file fails.
          </p>

          <label style={{ display: 'block', fontWeight: 700, marginBottom: '0.4rem' }} htmlFor="uploadWeekId">Week Date</label>
          <input
            id="uploadWeekId"
            type="date"
            value={weekId}
            onChange={(event) => setWeekId(event.target.value)}
            disabled={loading}
            style={{ border: '1px solid var(--border-color)', borderRadius: '12px', padding: '0.65rem 0.8rem', color: 'var(--text-primary)', background: 'var(--bg-primary)', marginBottom: '0.35rem' }}
          />
          <p style={{ fontSize: '0.78rem', color: 'var(--text-muted)', margin: '0 0 1rem' }}>
            Uploading an existing week replaces that week&apos;s data in place.
          </p>

          <div
            onDragOver={(event) => { event.preventDefault(); setIsDragging(true); }}
            onDragLeave={() => setIsDragging(false)}
            onDrop={onDrop}
            onClick={() => document.getElementById('excelFileInput').click()}
            role="button"
            tabIndex={0}
            onKeyDown={(event) => {
              if (event.key === 'Enter' || event.key === ' ') document.getElementById('excelFileInput').click();
            }}
            style={{
              border: `2px dashed ${isDragging ? 'var(--sece-gold-500)' : 'var(--border-color)'}`,
              borderRadius: '16px',
              padding: '1.75rem 1rem',
              textAlign: 'center',
              background: isDragging ? 'var(--sece-gold-100)' : 'var(--bg-primary)',
              cursor: 'pointer',
              transition: 'all 0.2s ease'
            }}
          >
            <UploadCloud size={38} color="var(--sece-navy-600)" style={{ margin: '0 auto 0.65rem' }} />
            <h4 style={{ fontSize: '1rem', fontWeight: 800, marginBottom: '0.3rem' }}>
              Drop workbooks here or click to add files
            </h4>
            <p style={{ fontSize: '0.82rem', color: 'var(--text-muted)', margin: 0 }}>Excel workbooks (.xlsx, .xls)</p>
            <input
              id="excelFileInput"
              ref={fileInputRef}
              type="file"
              multiple
              accept=".xlsx,.xls"
              style={{ display: 'none' }}
              disabled={loading}
              onChange={(event) => {
                handleAddFiles(event.target.files);
                event.target.value = '';
              }}
            />
          </div>

          {selectedFiles.length > 0 && (
            <div style={{ marginTop: '1rem' }}>
              <h4 style={{ fontWeight: 800, margin: '0 0 0.65rem' }}>Selected files ({selectedFiles.length})</h4>
              <div style={{ display: 'grid', gap: '0.55rem' }}>
                {selectedFiles.map((item) => (
                  <div key={item.id} style={{
                    display: 'flex', alignItems: 'center', flexWrap: 'wrap', gap: '0.65rem',
                    padding: '0.7rem 0.8rem', border: '1px solid var(--border-color)',
                    borderRadius: '14px', background: 'var(--bg-primary)'
                  }}>
                    <FileSpreadsheet size={19} color="var(--sece-navy-600)" />
                    <div style={{ flex: '1 1 190px', minWidth: 0 }}>
                      <div title={item.file.name} style={{ fontWeight: 700, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap' }}>
                        {item.file.name}
                      </div>
                      <div style={{ color: 'var(--text-muted)', fontSize: '0.78rem' }}>{formatFileSize(item.file.size)}</div>
                    </div>
                    <span style={{
                      borderRadius: '999px', padding: '0.25rem 0.65rem', fontSize: '0.75rem',
                      fontWeight: 800, background: 'rgba(25, 118, 210, 0.12)', color: 'var(--text-primary)'
                    }}>
                      {item.platformOverride || item.detectedPlatform || 'Platform unknown'}
                    </span>
                    <select
                      aria-label={`Platform for ${item.file.name}`}
                      value={item.platformOverride}
                      disabled={loading}
                      onChange={(event) => setFilePlatform(item.id, event.target.value)}
                      style={{ border: '1px solid var(--border-color)', borderRadius: '10px', padding: '0.4rem', color: 'var(--text-primary)', background: 'var(--bg-primary)' }}
                    >
                      <option value="">Auto-detect</option>
                      {PLATFORMS.map((platform) => <option key={platform} value={platform}>{platform}</option>)}
                    </select>
                    <button
                      type="button"
                      onClick={() => removeFile(item.id)}
                      disabled={loading}
                      aria-label={`Remove ${item.file.name}`}
                      className="btn btn-outline"
                      style={{ padding: '0.35rem', borderRadius: '999px' }}
                    >
                      <Trash2 size={16} />
                    </button>
                  </div>
                ))}
              </div>
              <button
                type="button"
                className="btn btn-gold"
                onClick={handleUpload}
                disabled={loading || !weekId}
                style={{ marginTop: '0.8rem', borderRadius: '999px', padding: '0.65rem 1.1rem' }}
              >
                <UploadCloud size={16} />
                <span>{loading ? 'Uploading batch…' : `Upload ${selectedFiles.length} file(s)`}</span>
              </button>
            </div>
          )}

          {loading && (
            <div className="loading-spinner-wrapper">
              <div className="loading-spinner"></div>
              <span>Uploading and importing the complete batch…</span>
            </div>
          )}

          {duplicateNotice && (
            <div role="status" style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', color: '#B45309', fontWeight: 800, marginTop: '1rem', background: 'rgba(245,158,11,0.14)', border: '1px solid rgba(245,158,11,0.35)', padding: '0.75rem', borderRadius: '12px' }}>
              <AlertTriangle size={20} style={{ flexShrink: 0 }} />
              <span>{duplicateNotice}</span>
            </div>
          )}

          {successMsg && (
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', color: '#10B981', fontWeight: 800, marginTop: '1rem', background: 'rgba(16,185,129,0.1)', padding: '0.75rem', borderRadius: '12px' }}>
              <CheckCircle size={20} />
              <span>{successMsg}</span>
            </div>
          )}

          {errorMsg && (
            <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem', color: '#EF4444', fontWeight: 700, marginTop: '1rem', background: 'rgba(239,68,68,0.1)', padding: '0.75rem', borderRadius: '12px' }}>
              <AlertCircle size={20} />
              <span>{errorMsg}</span>
            </div>
          )}

          {batchSummary?.results?.length > 0 && (
            <div style={{ marginTop: '0.8rem', border: '1px solid var(--border-color)', borderRadius: '14px', overflow: 'hidden' }}>
              <div style={{ padding: '0.65rem 0.8rem', background: 'var(--bg-primary)', fontWeight: 800 }}>
                Import summary · {batchSummary.weekId}
                {batchSummary.archiveRolloverOccurred ? ' · oldest week archived' : ''}
              </div>
              {batchSummary.results.map((result, index) => (
                <div key={`${result.fileName}-${index}`} style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem', justifyContent: 'space-between', padding: '0.55rem 0.8rem', borderTop: '1px solid var(--border-color)' }}>
                  <span>{result.fileName} · {result.detectedPlatform || 'Unknown'} · {result.rowsProcessed} rows</span>
                  <strong>{result.status}</strong>
                </div>
              ))}
            </div>
          )}

          <div style={{ marginTop: '1.5rem', paddingTop: '1rem', borderTop: '1px solid var(--border-color)', display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '1rem', flexWrap: 'wrap' }}>
            <div>
              <div style={{ fontWeight: 800, fontSize: '0.875rem', marginBottom: '0.35rem' }}>Need a sample workbook?</div>
              <button className="btn btn-gold" style={{ fontSize: '0.775rem', padding: '0.4rem 0.75rem' }} onClick={generateLeetcodeTemplate}>
                <Download size={14} /><span>Download SkillRack Template</span>
              </button>
            </div>
            <button
              className="btn btn-outline"
              style={{ fontSize: '0.775rem', color: '#EF4444', padding: '0.4rem 0.75rem' }}
              onClick={handleClearDb}
              disabled={loading}
              title="Clear Database"
            >
              <RefreshCw size={14} /><span>Clear All Data</span>
            </button>
          </div>
        </div>
      </div>
    </div>,
    document.body
  );
}
