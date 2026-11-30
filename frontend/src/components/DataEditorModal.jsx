import React, { useState, useEffect } from 'react';
import { X, Save, Plus, Edit3, Award, Code, Zap, Globe, Cpu } from 'lucide-react';
import { COLLEGE_DEPARTMENTS, COLLEGE_BATCHES, ACADEMIC_YEARS, COLLEGE_SECTIONS } from '../data/sampleData';
import { fetchStudentDetail } from '../api/leaderboardApi';

const EMPTY_FORM = {
  rollNo: '',
  name: '',
  department: 'CSE',
  gender: 'Male',
  batch: '2024-2028',
  academicYear: 3,
  section: 'A',
  leetcodeId: '',
  contestRating: '',
  globalRank: '',
  solvedTotal: '',
  points: '',
  programsSolved: '',
  aptitudeScore: '',
  skillrackRank: '',
  atcoderId: '',
  atcoderRating: '',
  atcoderSolved: '',
  atcoderRank: '',
  codeforcesId: '',
  codeforcesRating: '',
  codeforcesSolved: '',
  codeforcesRank: '',
  digriId: '',
  digriScore: '',
  digriSolved: ''
};

function findPlatformMetric(student, platformName) {
  if (!student) return null;
  const key = platformName.toLowerCase();
  if (student.platformMetrics && student.platformMetrics[key]) {
    return student.platformMetrics[key];
  }
  if (Array.isArray(student.platformPerformance)) {
    return student.platformPerformance.find(
      (item) => String(item?.platformName || '').trim().toLowerCase() === key
    ) || null;
  }
  return null;
}

function toInputValue(value) {
  return value != null && value !== '' ? String(value) : '';
}

function toOptionalNumber(value) {
  if (value === '' || value === null || value === undefined) return null;
  const num = Number(value);
  return Number.isFinite(num) ? num : null;
}

function mapStudentToForm(student) {
  const lc = findPlatformMetric(student, 'leetcode');
  const sr = findPlatformMetric(student, 'skillrack');
  const ac = findPlatformMetric(student, 'atcoder');
  const cf = findPlatformMetric(student, 'codeforces');
  const dg = findPlatformMetric(student, 'digri');

  return {
    rollNo: student.rollNo || student.registerNumber || '',
    name: student.name || '',
    department: student.department || 'CSE',
    gender: student.gender || 'Male',
    batch: student.batch || '2024-2028',
    academicYear: Number(student.academicYear || 3),
    section: student.section || 'A',
    leetcodeId: lc?.platformUsername || student.leetcode?.leetcodeId || student.leetcodeId || '',
    contestRating: toInputValue(lc?.contestRating ?? lc?.rating ?? student.leetcode?.contestRating ?? student.lcContestRating),
    globalRank: toInputValue(lc?.globalRank ?? student.leetcode?.globalRank ?? student.lcGlobalRank),
    solvedTotal: toInputValue(lc?.problemsSolved ?? student.leetcode?.solvedTotal ?? student.lcSolvedTotal),
    points: toInputValue(sr?.rating ?? student.pgp?.points ?? student.pgpPoints),
    programsSolved: toInputValue(sr?.problemsSolved ?? student.pgp?.programsSolved ?? student.pgpProgramsSolved),
    aptitudeScore: toInputValue(sr?.assessmentScore ?? student.pgp?.aptitudeScore ?? student.pgpAptitudeScore),
    skillrackRank: toInputValue(sr?.globalRank ?? student.srGlobalRank ?? student.pgp?.skillrackRank ?? student.pgpSkillrackRank),
    atcoderId: ac?.platformUsername || student.atcoderId || student.atcoderUsername || '',
    atcoderRating: toInputValue(ac?.contestRating ?? ac?.rating ?? student.atcoderRating),
    atcoderSolved: toInputValue(ac?.problemsSolved ?? student.atcoderSolved),
    atcoderRank: toInputValue(ac?.globalRank ?? student.atcoderRank),
    codeforcesId: cf?.platformUsername || student.codeforcesId || student.codeforcesUsername || '',
    codeforcesRating: toInputValue(cf?.contestRating ?? cf?.rating ?? student.codeforcesRating),
    codeforcesSolved: toInputValue(cf?.problemsSolved ?? student.codeforcesSolved),
    codeforcesRank: toInputValue(cf?.globalRank ?? student.codeforcesRank),
    digriId: dg?.platformUsername || student.digriId || student.degreId || student.digriUsername || '',
    digriScore: toInputValue(dg?.assessmentScore ?? student.digriScore ?? student.degreScore ?? student.degreAiAssessmentScore),
    digriSolved: toInputValue(dg?.problemsSolved ?? student.digriSolved ?? student.degreSolved)
  };
}

export function DataEditorModal({ isOpen, onClose, onSave, studentToEdit }) {
  const [activePlatformTab, setActivePlatformTab] = useState('leetcode');
  const [formData, setFormData] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState('');

  useEffect(() => {
    setSaveError('');
    if (!isOpen) return;

    if (!studentToEdit) {
      setFormData(EMPTY_FORM);
      return;
    }

    setFormData(mapStudentToForm(studentToEdit));

    const hasPlatformPayload = Boolean(
      (studentToEdit.platformMetrics && Object.keys(studentToEdit.platformMetrics).length > 0)
      || (Array.isArray(studentToEdit.platformPerformance) && studentToEdit.platformPerformance.length > 0)
    );
    const rollNo = studentToEdit.rollNo || studentToEdit.registerNumber;
    if (!hasPlatformPayload && rollNo) {
      let active = true;
      fetchStudentDetail(rollNo)
        .then((detail) => {
          if (active && detail) {
            setFormData(mapStudentToForm({ ...studentToEdit, ...detail }));
          }
        })
        .catch(() => {});
      return () => {
        active = false;
      };
    }
  }, [studentToEdit, isOpen]);

  if (!isOpen) return null;

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!formData.name.trim() || !formData.rollNo.trim() || saving) return;

    setSaveError('');
    setSaving(true);

    const contestRating = toOptionalNumber(formData.contestRating);
    const globalRank = toOptionalNumber(formData.globalRank);
    const solvedTotal = toOptionalNumber(formData.solvedTotal);
    const points = toOptionalNumber(formData.points);
    const programsSolved = toOptionalNumber(formData.programsSolved);
    const aptitudeScore = toOptionalNumber(formData.aptitudeScore);
    const skillrackRank = toOptionalNumber(formData.skillrackRank);
    const atcoderRating = toOptionalNumber(formData.atcoderRating);
    const atcoderSolved = toOptionalNumber(formData.atcoderSolved);
    const atcoderRank = toOptionalNumber(formData.atcoderRank);
    const codeforcesRating = toOptionalNumber(formData.codeforcesRating);
    const codeforcesSolved = toOptionalNumber(formData.codeforcesSolved);
    const codeforcesRank = toOptionalNumber(formData.codeforcesRank);
    const digriScore = toOptionalNumber(formData.digriScore);
    const digriSolved = toOptionalNumber(formData.digriSolved);

    const studentRecord = {
      id: formData.rollNo.toUpperCase().trim(),
      rollNo: formData.rollNo.toUpperCase().trim(),
      name: formData.name.trim(),
      department: formData.department,
      gender: formData.gender,
      batch: formData.batch,
      academicYear: Number(formData.academicYear),
      section: formData.section.toUpperCase().trim(),
      leetcodeId: formData.leetcodeId.trim() || null,
      contestRating,
      globalRank,
      solvedTotal,
      points,
      programsSolved,
      aptitudeScore,
      skillrackRank,
      atcoderId: formData.atcoderId.trim() || null,
      atcoderRating,
      atcoderSolved,
      atcoderRank,
      codeforcesId: formData.codeforcesId.trim() || null,
      codeforcesRating,
      codeforcesSolved,
      codeforcesRank,
      digriId: formData.digriId.trim() || null,
      digriScore,
      digriSolved,
      leetcode: {
        leetcodeId: formData.leetcodeId.trim(),
        contestRating,
        globalRank,
        solvedTotal
      },
      pgp: {
        points,
        programsSolved,
        aptitudeScore,
        skillrackRank
      }
    };

    try {
      await onSave(studentRecord);
      onClose();
    } catch (err) {
      setSaveError(err?.message || 'Unable to save student record. Please check your input and admin session.');
    } finally {
      setSaving(false);
    }
  };

  const inputStyle = {
    width: '100%',
    padding: '0.45rem 0.55rem',
    borderRadius: '6px',
    border: '1px solid var(--border-color)',
    background: 'var(--bg-card)',
    color: 'var(--text-main)'
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="modal-content" onClick={(e) => e.stopPropagation()} style={{ maxWidth: '680px', maxHeight: '92vh', overflowY: 'auto' }}>
        <div className="modal-header premium-header" style={{ color: '#FFF' }}>
          <h3 style={{ fontSize: '1.2rem', fontWeight: 800, display: 'flex', alignItems: 'center', gap: '0.5rem', color: '#FFF', margin: 0 }}>
            {studentToEdit ? <Edit3 size={20} /> : <Plus size={20} />}
            <span>{studentToEdit ? 'Edit Coder Profile' : 'Add New Student Coder'}</span>
          </h3>
          <button type="button" className="btn btn-navy" style={{ padding: '0.35rem' }} onClick={onClose}>
            <X size={18} />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="modal-body" style={{ padding: '1.25rem' }}>
          {saveError && (
            <div
              role="alert"
              style={{
                background: 'rgba(239, 68, 68, 0.12)',
                border: '1px solid rgba(239, 68, 68, 0.35)',
                color: '#EF4444',
                padding: '0.65rem 0.85rem',
                borderRadius: '8px',
                marginBottom: '1rem',
                fontSize: '0.8rem',
                fontWeight: 700
              }}
            >
              {saveError}
            </div>
          )}

          {/* Base Demographics Section */}
          <div style={{ marginBottom: '1.25rem' }}>
            <div style={{ fontSize: '0.8rem', fontWeight: 800, color: 'var(--text-muted)', textTransform: 'uppercase', marginBottom: '0.5rem' }}>
              Base Student Demographics
            </div>

            <div className="editor-identity-grid" style={{ marginBottom: '0.75rem' }}>
              <div>
                <label style={{ fontSize: '0.75rem', fontWeight: 700, display: 'block', marginBottom: '0.2rem' }}>ROLL / REG NO *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g. 721421104042"
                  style={inputStyle}
                  value={formData.rollNo}
                  onChange={(e) => setFormData({ ...formData, rollNo: e.target.value })}
                />
              </div>
              <div>
                <label style={{ fontSize: '0.75rem', fontWeight: 700, display: 'block', marginBottom: '0.2rem' }}>FULL NAME *</label>
                <input
                  type="text"
                  required
                  placeholder="e.g. Karthik Raja S"
                  style={inputStyle}
                  value={formData.name}
                  onChange={(e) => setFormData({ ...formData, name: e.target.value })}
                />
              </div>
            </div>

            <div className="editor-demographics-grid">
              <div>
                <label style={{ fontSize: '0.75rem', fontWeight: 700, display: 'block', marginBottom: '0.2rem' }}>DEPT</label>
                <select
                  className="select-dropdown"
                  style={{ width: '100%', padding: '0.45rem' }}
                  value={formData.department}
                  onChange={(e) => setFormData({ ...formData, department: e.target.value })}
                >
                  {COLLEGE_DEPARTMENTS.filter(d => d !== 'All').map(d => (
                    <option key={d} value={d}>{d}</option>
                  ))}
                </select>
              </div>

              <div>
                <label style={{ fontSize: '0.75rem', fontWeight: 700, display: 'block', marginBottom: '0.2rem' }}>YEAR</label>
                <select
                  className="select-dropdown"
                  style={{ width: '100%', padding: '0.45rem' }}
                  value={formData.academicYear}
                  onChange={(e) => setFormData({ ...formData, academicYear: Number(e.target.value) })}
                >
                  {ACADEMIC_YEARS.filter(y => y !== 'All').map(y => (
                    <option key={y} value={y}>Year {y}</option>
                  ))}
                </select>
              </div>

              <div>
                <label style={{ fontSize: '0.75rem', fontWeight: 700, display: 'block', marginBottom: '0.2rem' }}>SEC</label>
                <select
                  className="select-dropdown"
                  style={{ width: '100%', padding: '0.45rem' }}
                  value={formData.section}
                  onChange={(e) => setFormData({ ...formData, section: e.target.value })}
                >
                  {COLLEGE_SECTIONS.filter(s => s !== 'All').map(s => (
                    <option key={s} value={s}>Sec {s}</option>
                  ))}
                </select>
              </div>

              <div>
                <label style={{ fontSize: '0.75rem', fontWeight: 700, display: 'block', marginBottom: '0.2rem' }}>BATCH</label>
                <select
                  className="select-dropdown"
                  style={{ width: '100%', padding: '0.45rem' }}
                  value={formData.batch}
                  onChange={(e) => setFormData({ ...formData, batch: e.target.value })}
                >
                  {COLLEGE_BATCHES.filter(b => b !== 'All').map(b => (
                    <option key={b} value={b}>{b}</option>
                  ))}
                </select>
              </div>

              <div>
                <label style={{ fontSize: '0.75rem', fontWeight: 700, display: 'block', marginBottom: '0.2rem' }}>GENDER</label>
                <select
                  className="select-dropdown"
                  style={{ width: '100%', padding: '0.45rem' }}
                  value={formData.gender}
                  onChange={(e) => setFormData({ ...formData, gender: e.target.value })}
                >
                  <option value="Male">Male</option>
                  <option value="Female">Female</option>
                </select>
              </div>
            </div>
          </div>

          {/* Platform Performance Tab Switcher */}
          <div style={{ marginBottom: '1rem' }}>
            <div style={{ fontSize: '0.8rem', fontWeight: 800, color: 'var(--text-muted)', textTransform: 'uppercase', marginBottom: '0.5rem' }}>
              Coding Platform Metrics (Multi-Platform Isolation)
            </div>

            <div style={{ display: 'flex', gap: '0.35rem', background: 'var(--bg-primary)', padding: '4px', borderRadius: '8px', border: '1px solid var(--border-color)', flexWrap: 'wrap' }}>
              {[
                { id: 'leetcode', label: 'LeetCode', icon: <Code size={14} /> },
                { id: 'skillrack', label: 'SkillRack / PGP', icon: <Zap size={14} /> },
                { id: 'atcoder', label: 'AtCoder', icon: <Globe size={14} /> },
                { id: 'codeforces', label: 'Codeforces', icon: <Award size={14} /> },
                { id: 'digri', label: 'Digri', icon: <Cpu size={14} /> },
              ].map(tab => (
                <button
                  type="button"
                  key={tab.id}
                  onClick={() => setActivePlatformTab(tab.id)}
                  style={{
                    flex: '1 1 auto',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                    gap: '0.35rem',
                    padding: '0.45rem 0.6rem',
                    fontSize: '0.8rem',
                    fontWeight: activePlatformTab === tab.id ? 800 : 600,
                    borderRadius: '6px',
                    border: 'none',
                    background: activePlatformTab === tab.id ? 'var(--sece-navy-800)' : 'transparent',
                    color: activePlatformTab === tab.id ? '#FFC72C' : 'var(--text-main)',
                    cursor: 'pointer'
                  }}
                >
                  {tab.icon}
                  <span>{tab.label}</span>
                </button>
              ))}
            </div>
          </div>

          {/* Tab 1: LeetCode */}
          {activePlatformTab === 'leetcode' && (
            <div style={{ background: 'var(--bg-primary)', padding: '1rem', borderRadius: '8px', border: '1px solid var(--border-color)', marginBottom: '1rem' }}>
              <div className="editor-metrics-grid-4">
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Username</span>
                  <input type="text" style={inputStyle} value={formData.leetcodeId} onChange={(e) => setFormData({ ...formData, leetcodeId: e.target.value })} placeholder="username" />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Contest Rating</span>
                  <input type="number" style={inputStyle} value={formData.contestRating} onChange={(e) => setFormData({ ...formData, contestRating: e.target.value })} placeholder="e.g. 1650" />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Global Rank</span>
                  <input type="number" style={inputStyle} value={formData.globalRank} onChange={(e) => setFormData({ ...formData, globalRank: e.target.value })} placeholder="e.g. 125000" />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Problems Solved</span>
                  <input type="number" style={inputStyle} value={formData.solvedTotal} onChange={(e) => setFormData({ ...formData, solvedTotal: e.target.value })} placeholder="e.g. 250" />
                </div>
              </div>
            </div>
          )}

          {/* Tab 2: SkillRack / PGP */}
          {activePlatformTab === 'skillrack' && (
            <div style={{ background: 'var(--bg-primary)', padding: '1rem', borderRadius: '8px', border: '1px solid var(--border-color)', marginBottom: '1rem' }}>
              <div className="editor-metrics-grid-4">
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>SkillRack Points</span>
                  <input type="number" style={inputStyle} value={formData.points} onChange={(e) => setFormData({ ...formData, points: e.target.value })} placeholder="e.g. 3000" />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Programs Solved</span>
                  <input type="number" style={inputStyle} value={formData.programsSolved} onChange={(e) => setFormData({ ...formData, programsSolved: e.target.value })} placeholder="e.g. 420" />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>SkillRack Rank</span>
                  <input type="number" style={inputStyle} value={formData.skillrackRank} onChange={(e) => setFormData({ ...formData, skillrackRank: e.target.value })} placeholder="e.g. 25000" />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Aptitude Score</span>
                  <input type="number" style={inputStyle} value={formData.aptitudeScore} onChange={(e) => setFormData({ ...formData, aptitudeScore: e.target.value })} placeholder="e.g. 85" />
                </div>
              </div>
            </div>
          )}

          {/* Tab 3: AtCoder */}
          {activePlatformTab === 'atcoder' && (
            <div style={{ background: 'var(--bg-primary)', padding: '1rem', borderRadius: '8px', border: '1px solid var(--border-color)', marginBottom: '1rem' }}>
              <div className="editor-metrics-grid-4">
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>AtCoder Handle</span>
                  <input type="text" placeholder="atcoder_username" style={inputStyle} value={formData.atcoderId} onChange={(e) => setFormData({ ...formData, atcoderId: e.target.value })} />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Contest Rating</span>
                  <input type="number" style={inputStyle} value={formData.atcoderRating} onChange={(e) => setFormData({ ...formData, atcoderRating: e.target.value })} placeholder="e.g. 1200" />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Problems Solved</span>
                  <input type="number" style={inputStyle} value={formData.atcoderSolved} onChange={(e) => setFormData({ ...formData, atcoderSolved: e.target.value })} placeholder="e.g. 140" />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Global Rank</span>
                  <input type="number" style={inputStyle} value={formData.atcoderRank} onChange={(e) => setFormData({ ...formData, atcoderRank: e.target.value })} placeholder="e.g. 15000" />
                </div>
              </div>
            </div>
          )}

          {/* Tab 4: Codeforces */}
          {activePlatformTab === 'codeforces' && (
            <div style={{ background: 'var(--bg-primary)', padding: '1rem', borderRadius: '8px', border: '1px solid var(--border-color)', marginBottom: '1rem' }}>
              <div className="editor-metrics-grid-4">
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Codeforces Handle</span>
                  <input type="text" placeholder="cf_handle" style={inputStyle} value={formData.codeforcesId} onChange={(e) => setFormData({ ...formData, codeforcesId: e.target.value })} />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Contest Rating</span>
                  <input type="number" style={inputStyle} value={formData.codeforcesRating} onChange={(e) => setFormData({ ...formData, codeforcesRating: e.target.value })} placeholder="e.g. 1350" />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Problems Solved</span>
                  <input type="number" style={inputStyle} value={formData.codeforcesSolved} onChange={(e) => setFormData({ ...formData, codeforcesSolved: e.target.value })} placeholder="e.g. 190" />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Global Rank</span>
                  <input type="number" style={inputStyle} value={formData.codeforcesRank} onChange={(e) => setFormData({ ...formData, codeforcesRank: e.target.value })} placeholder="e.g. 12450" />
                </div>
              </div>
            </div>
          )}

          {/* Tab 5: Digri */}
          {activePlatformTab === 'digri' && (
            <div style={{ background: 'var(--bg-primary)', padding: '1rem', borderRadius: '8px', border: '1px solid var(--border-color)', marginBottom: '1rem' }}>
              <div className="editor-metrics-grid-3">
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Digri ID / Email</span>
                  <input type="text" placeholder="digri_id" style={inputStyle} value={formData.digriId} onChange={(e) => setFormData({ ...formData, digriId: e.target.value })} />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Assessment Score (0–100)</span>
                  <input type="number" min="0" max="100" step="0.1" style={inputStyle} value={formData.digriScore} onChange={(e) => setFormData({ ...formData, digriScore: e.target.value })} placeholder="e.g. 88.5" />
                </div>
                <div>
                  <span style={{ fontSize: '0.7rem', fontWeight: 700, color: 'var(--text-muted)' }}>Problems Solved</span>
                  <input type="number" style={inputStyle} value={formData.digriSolved} onChange={(e) => setFormData({ ...formData, digriSolved: e.target.value })} placeholder="e.g. 120" />
                </div>
              </div>
            </div>
          )}

          {/* Actions */}
          <div style={{ display: 'flex', justifyContent: 'flex-end', gap: '0.75rem', marginTop: '1.25rem' }}>
            <button type="button" className="btn btn-outline" onClick={onClose} disabled={saving}>
              Cancel
            </button>
            <button type="submit" className="btn btn-gold" disabled={saving}>
              <Save size={16} />
              <span>{saving ? 'Saving...' : (studentToEdit ? 'Update Profile' : 'Save Coder')}</span>
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
