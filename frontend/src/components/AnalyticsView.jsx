import React, { useState, useMemo } from 'react';
import {
  Users,
  Code,
  Award,
  Trophy,
  Zap,
  Target,
  Globe,
  Cpu,
  Flame,
  BarChart2,
  Layers,
  LayoutGrid
} from 'lucide-react';
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Legend,
  Rectangle
} from 'recharts';
import { useCountUp } from '../utils/useCountUp';
import {
  aggregateDepartmentCategories,
  CATEGORY_COLORS
} from '../utils/analyticsAggregator';

const STACKED_CATEGORY_ORDER = ['Elite', 'Specialist', 'Challenger', 'Solver', 'Starter', 'Unscored'];

function categoryBarShape(category, chartMode) {
  return (props) => {
    const topCategory = [...STACKED_CATEGORY_ORDER].reverse().find(
      (name) => Number(props.payload?.[name]) > 0
    );
    const radius = chartMode === 'stacked'
      ? (topCategory === category ? [6, 6, 0, 0] : [0, 0, 0, 0])
      : [6, 6, 0, 0];
    return <Rectangle {...props} radius={radius} />;
  };
}

function AnimatedValue({ value, prefix = '', suffix = '', decimals = 1 }) {
  const isFloat = typeof value === 'number' && !Number.isInteger(value);
  const animated = useCountUp(value, 900, isFloat ? decimals : 0);

  if (value === null || value === undefined || !Number.isFinite(Number(value))) {
    return <>—</>;
  }

  return (
    <>
      {prefix}
      {isFloat
        ? Number(animated).toFixed(decimals)
        : Math.round(Number(animated)).toLocaleString()}
      {suffix}
    </>
  );
}

// Custom Tooltip for Department Category Bar Chart
function CategoryTooltip({ active, payload, label }) {
  if (!active || !payload || !payload.length) return null;

  const total = payload.reduce((sum, item) => sum + (Number(item.value) || 0), 0);

  return (
    <div
      style={{
        background: 'var(--bg-card, #FFFFFF)',
        border: '1px solid var(--border-color, #E2E8F0)',
        borderRadius: '10px',
        padding: '0.85rem 1rem',
        boxShadow: '0 8px 24px rgba(0, 0, 0, 0.15)',
        minWidth: '200px',
        color: 'var(--text-main, #0F172A)'
      }}
    >
      <div
        style={{
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          gap: '16px',
          borderBottom: '1px solid var(--border-color, #E2E8F0)',
          paddingBottom: '0.4rem',
          marginBottom: '0.5rem'
        }}
      >
        <span style={{ fontWeight: 800, fontSize: '0.95rem', color: 'var(--text-brand-strong, #002855)' }}>
          {label} Department
        </span>
        <span style={{ fontSize: '0.75rem', fontWeight: 700, color: 'var(--text-muted, #64748B)' }}>
          Total: {total}
        </span>
      </div>

      <div style={{ display: 'flex', flexDirection: 'column', gap: '0.35rem' }}>
        {payload.map((entry, index) => {
          const count = Number(entry.value) || 0;
          const pct = count > 0 && total > 0
            ? ((count / total) * 100).toFixed(1)
            : '0';
          return (
            <div
              key={`tooltip-item-${index}`}
              style={{
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'space-between',
                fontSize: '0.8rem'
              }}
            >
              <div style={{ display: 'flex', alignItems: 'center', gap: '0.45rem' }}>
                <span
                  style={{
                    width: '10px',
                    height: '10px',
                    borderRadius: '50%',
                    backgroundColor: entry.color,
                    display: 'inline-block'
                  }}
                />
                <span style={{ fontWeight: 600 }}>{entry.name}</span>
              </div>
              <span style={{ fontFamily: 'var(--font-mono)', fontWeight: 700 }}>
                {count} ({pct}%)
              </span>
            </div>
          );
        })}
      </div>
    </div>
  );
}

export function AnalyticsView({ students = [], data, activeTab = 'college' }) {
  const [chartMode, setChartMode] = useState('stacked'); // 'stacked' | 'grouped'

  // Standardize input data (accept either data or students prop, unpaginated)
  const effectiveStudents = useMemo(() => {
    if (Array.isArray(data) && data.length > 0) return data;
    if (Array.isArray(students)) return students;
    return [];
  }, [data, students]);

  const totalStudents = effectiveStudents.length;

  // Aggregate Category breakdown per Department using our hardened utility
  const departmentCategoryData = useMemo(() => {
    return aggregateDepartmentCategories(effectiveStudents);
  }, [effectiveStudents]);

  // 1. LeetCode Active Count (non-null/non-zero score, rating, or rank on LeetCode)
  const leetCodeActiveCount = useMemo(() => {
    return effectiveStudents.filter((s) => {
      if (!s) return false;
      const lcSolved = s.leetcode?.solvedTotal ?? s.lcSolvedTotal ?? 0;
      const lcRank = s.leetcode?.globalRank ?? s.lcGlobalRank ?? 0;
      const lcRating = s.leetcode?.contestRating ?? s.lcContestRating ?? 0;
      const lcUsername = s.leetcode?.leetcodeId || s.leetcodeId;
      if (lcSolved > 0 || (lcRank > 0 && lcRank < 900000) || lcRating > 0 || (lcUsername && lcUsername !== 'N/A')) {
        return true;
      }
      if (Array.isArray(s.platformPerformance)) {
        return s.platformPerformance.some(
          (p) =>
            p?.platformName?.toLowerCase().includes('leet') &&
            (Number(p.problemsSolved) > 0 || Number(p.globalRank) > 0 || Number(p.contestRating) > 0)
        );
      }
      return false;
    }).length;
  }, [effectiveStudents]);

  // 2. SkillRack Active Count (non-null/non-zero score or rank on SkillRack / PGP)
  const skillRackActiveCount = useMemo(() => {
    return effectiveStudents.filter((s) => {
      if (!s) return false;
      const srPoints = s.pgp?.points ?? s.pgpPoints ?? 0;
      const srSolved = s.pgp?.programsSolved ?? s.pgpProgramsSolved ?? 0;
      const srRank = s.pgp?.skillrackRank ?? s.pgpSkillrackRank ?? 0;
      const srUsername = s.pgp?.skillrackUsername || s.skillrackUsername;
      if (srPoints > 0 || srSolved > 0 || (srRank > 0 && srRank < 900000) || (srUsername && srUsername !== 'N/A')) {
        return true;
      }
      if (Array.isArray(s.platformPerformance)) {
        return s.platformPerformance.some(
          (p) =>
            (p?.platformName?.toLowerCase().includes('skill') || p?.platformName?.toLowerCase().includes('pgp')) &&
            (Number(p.problemsSolved) > 0 || Number(p.assessmentScore) > 0 || Number(p.globalRank) > 0)
        );
      }
      return false;
    }).length;
  }, [effectiveStudents]);

  // 3. Multi-platform rankings and weekly assessment stats fully memoized
  const {
    bestCodeforcesRank,
    bestAtcoderRank,
    avgDigriScore,
    weeklyCount,
    maxWeeklyScore,
    centumScorers,
    avgWeeklyScore,
    deptsCount
  } = useMemo(() => {
    // 1. Codeforces Ranking (Best Rank across students)
    const cfRanks = effectiveStudents
      .map((s) => {
        if (!s) return null;
        const directRank = s.codeforcesRank ?? s.codeforces?.globalRank;
        if (directRank != null && Number(directRank) > 0) return Number(directRank);
        if (Array.isArray(s.platformPerformance)) {
          const p = s.platformPerformance.find((item) =>
            item?.platformName?.toLowerCase().includes('codeforces')
          );
          if (p?.globalRank && Number(p.globalRank) > 0) return Number(p.globalRank);
        }
        return null;
      })
      .filter((rank) => rank != null);
    const bestCodeforcesRankVal = cfRanks.length > 0 ? Math.min(...cfRanks) : null;

    // 2. AtCoder Ranking (Best Rank across students)
    const atcoderRanks = effectiveStudents
      .map((s) => {
        if (!s) return null;
        const directRank = s.atcoderRank ?? s.atcoder?.globalRank;
        if (directRank != null && Number(directRank) > 0) return Number(directRank);
        if (Array.isArray(s.platformPerformance)) {
          const p = s.platformPerformance.find((item) =>
            item?.platformName?.toLowerCase().includes('atcoder')
          );
          if (p?.globalRank && Number(p.globalRank) > 0) return Number(p.globalRank);
        }
        return null;
      })
      .filter((rank) => rank != null);
    const bestAtcoderRankVal = atcoderRanks.length > 0 ? Math.min(...atcoderRanks) : null;

    // 3. Digri Average Score
    const digriScores = effectiveStudents
      .map((s) => {
        if (!s) return null;
        const isUnscoredStudent = s.overallScore === null && s.category == null;
        const scoreMetric = (value) => (
          value != null && value !== '' && Number.isFinite(Number(value)) &&
          !(isUnscoredStudent && Number(value) === 0)
            ? Number(value)
            : null
        );
        const digriScore = scoreMetric(s.digriScore ?? s.digri?.score);
        if (digriScore != null) return digriScore;
        const degreScore = scoreMetric(s.degreScore);
        if (degreScore != null) return degreScore;
        const legacyDigriScore = scoreMetric(s.degreAiAssessmentScore);
        if (legacyDigriScore != null) return legacyDigriScore;
        if (Array.isArray(s.platformPerformance)) {
          const p = s.platformPerformance.find((item) =>
            item?.platformName?.toLowerCase().includes('digri')
          );
          const platformScore = scoreMetric(p?.assessmentScore ?? p?.normalizedScore);
          if (platformScore != null) return platformScore;
        }
        return null;
      })
      .filter((score) => score != null);
    const avgDigriScoreVal = digriScores.length > 0
      ? Math.round((digriScores.reduce((a, b) => a + b, 0) / digriScores.length) * 100) / 100
      : null;

    // Weekly Assessment Stats
    const weeklyStudents = effectiveStudents.filter(
      (s) => s && (s.weeklyAssessment?.score ?? s.weeklyScore ?? 0) > 0
    );
    const weeklyCountVal = weeklyStudents.length;
    const maxWeeklyScoreVal =
      weeklyCountVal > 0
        ? Math.max(...weeklyStudents.map((s) => s.weeklyAssessment?.score ?? s.weeklyScore ?? 0))
        : 0;
    const centumScorersVal = weeklyStudents.filter(
      (s) => (s.weeklyAssessment?.score ?? s.weeklyScore ?? 0) >= 100
    ).length;
    const avgWeeklyScoreVal =
      weeklyCountVal > 0
        ? Math.round(
            weeklyStudents.reduce(
              (sum, s) => sum + (s.weeklyAssessment?.score ?? s.weeklyScore ?? 0),
              0
            ) / weeklyCountVal
          )
        : 0;

    const deptsCountVal = new Set(effectiveStudents.map((s) => s?.department || s?.dept).filter(Boolean)).size;

    return {
      bestCodeforcesRank: bestCodeforcesRankVal,
      bestAtcoderRank: bestAtcoderRankVal,
      avgDigriScore: avgDigriScoreVal,
      weeklyCount: weeklyCountVal,
      maxWeeklyScore: maxWeeklyScoreVal,
      centumScorers: centumScorersVal,
      avgWeeklyScore: avgWeeklyScoreVal,
      deptsCount: deptsCountVal
    };
  }, [effectiveStudents]);

  return (
    <div className="analytics-section-wrapper" style={{ marginBottom: '1.75rem' }}>
      {/* KPI Cards Grid */}
      {activeTab === 'weekly' ? (
        <div className="stats-grid">
          <div className="stat-card gold-accent">
            <div className="stat-icon-wrapper">
              <Users size={24} />
            </div>
            <div className="stat-info">
              <div className="stat-value">
                <AnimatedValue value={weeklyCount} />
              </div>
              <div className="stat-label">Assessment Candidates</div>
            </div>
          </div>

          <div className="stat-card">
            <div className="stat-icon-wrapper">
              <Flame size={24} />
            </div>
            <div className="stat-info">
              <div className="stat-value" style={{ color: '#D99B00' }}>
                <AnimatedValue value={maxWeeklyScore} suffix=" pts" />
              </div>
              <div className="stat-label">Top Test Score</div>
            </div>
          </div>

          <div className="stat-card gold-accent">
            <div className="stat-icon-wrapper">
              <Target size={24} />
            </div>
            <div className="stat-info">
              <div className="stat-value">
                <AnimatedValue value={centumScorers} />
              </div>
              <div className="stat-label">Centum Achievers (100+)</div>
            </div>
          </div>

          <div className="stat-card">
            <div className="stat-icon-wrapper">
              <Zap size={24} />
            </div>
            <div className="stat-info">
              <div className="stat-value">
                <AnimatedValue value={avgWeeklyScore} suffix=" pts" />
              </div>
              <div className="stat-label">Avg Assessment Score</div>
            </div>
          </div>

          <div className="stat-card">
            <div className="stat-icon-wrapper">
              <Award size={24} />
            </div>
            <div className="stat-info">
              <div className="stat-value">
                <AnimatedValue value={deptsCount} />
              </div>
              <div className="stat-label">Active Departments</div>
            </div>
          </div>
        </div>
      ) : (
        <div className="stats-grid cohort-stats-grid">
          <div className="stat-card">
            <div className="stat-icon-wrapper">
              <Users size={24} />
            </div>
            <div className="stat-info">
              <div className="stat-value">
                <AnimatedValue value={totalStudents} />
              </div>
              <div className="stat-label">Students in Cohort</div>
            </div>
          </div>

          {/* 1. LeetCode Active */}
          <div className="stat-card">
            <div
              className="stat-icon-wrapper"
              style={{ background: 'rgba(255, 161, 22, 0.12)', color: '#FFA116' }}
            >
              <Code size={24} />
            </div>
            <div className="stat-info">
              <div className="stat-value" style={{ color: '#D97706' }}>
                <AnimatedValue value={leetCodeActiveCount} />
              </div>
              <div className="stat-label">LeetCode Active</div>
            </div>
          </div>

          {/* 2. SkillRack Active */}
          <div className="stat-card gold-accent">
            <div
              className="stat-icon-wrapper"
              style={{ background: 'rgba(255, 184, 0, 0.12)', color: '#FFB800' }}
            >
              <Zap size={24} />
            </div>
            <div className="stat-info">
              <div className="stat-value" style={{ color: '#B45309' }}>
                <AnimatedValue value={skillRackActiveCount} />
              </div>
              <div className="stat-label">SkillRack Active</div>
            </div>
          </div>

          {/* 2. Codeforces Ranking */}
          <div className="stat-card">
            <div
              className="stat-icon-wrapper"
              style={{ background: 'rgba(239, 68, 68, 0.12)', color: '#EF4444' }}
            >
              <Award size={24} />
            </div>
            <div className="stat-info">
              <div className="stat-value" style={{ color: '#EF4444' }}>
                <AnimatedValue value={bestCodeforcesRank} prefix="#" />
              </div>
              <div className="stat-label">Codeforces Ranking</div>
            </div>
          </div>

          {/* 3. AtCoder Ranking */}
          <div className="stat-card">
            <div
              className="stat-icon-wrapper"
              style={{ background: 'rgba(59, 130, 246, 0.12)', color: '#3B82F6' }}
            >
              <Globe size={24} />
            </div>
            <div className="stat-info">
              <div className="stat-value" style={{ color: '#3B82F6' }}>
                <AnimatedValue value={bestAtcoderRank} prefix="#" />
              </div>
              <div className="stat-label">AtCoder Ranking</div>
            </div>
          </div>

          {/* 4. Digri Average Score */}
          <div className="stat-card gold-accent">
            <div
              className="stat-icon-wrapper"
              style={{ background: 'rgba(16, 185, 129, 0.12)', color: '#10B981' }}
            >
              <Cpu size={24} />
            </div>
            <div className="stat-info">
              <div className="stat-value" style={{ color: '#059669' }}>
                <AnimatedValue value={avgDigriScore} suffix="%" decimals={2} />
              </div>
              <div className="stat-label">Digri Average Score</div>
            </div>
          </div>

          {/* 5. Active Departments */}
          <div className="stat-card">
            <div className="stat-icon-wrapper">
              <Trophy size={24} />
            </div>
            <div className="stat-info">
              <div className="stat-value">
                <AnimatedValue value={deptsCount} />
              </div>
              <div className="stat-label">Active Departments</div>
            </div>
          </div>
        </div>
      )}

      {/* Prominent Department-Wise Category Breakdown Chart */}
      {departmentCategoryData.length > 0 && (
        <div
          className="department-category-analytics-card"
          style={{
            marginTop: '1.25rem',
            background: 'var(--bg-card, #FFFFFF)',
            border: '1px solid var(--border-color, #E2E8F0)',
            borderRadius: '24px',
            padding: '1.5rem',
            boxShadow: '0 4px 24px rgba(0, 0, 0, 0.04)',
            transition: 'box-shadow var(--transition-med) ease'
          }}
        >
          {/* Header & Controls */}
          <div
            style={{
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              flexWrap: 'wrap',
              gap: '1rem',
              marginBottom: '1rem',
              borderBottom: '1px solid var(--border-color, #E2E8F0)',
              paddingBottom: '0.85rem'
            }}
          >
            <div>
              <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
                <BarChart2 size={20} color="var(--sece-gold-500, #FFB800)" />
                <h3
                  style={{
                    margin: 0,
                    fontSize: '1.05rem',
                    fontWeight: 800,
                    color: 'var(--text-brand-strong, #002855)'
                  }}
                >
                  Department-Wise Category Analytics
                </h3>
              </div>
            </div>

            <div className="department-category-controls">
              <div
                style={{
                  display: 'flex',
                  background: 'var(--bg-primary, #F1F5F9)',
                  padding: '3px',
                  borderRadius: '8px',
                  border: '1px solid var(--border-color, #E2E8F0)'
                }}
              >
                <button
                  type="button"
                  onClick={() => setChartMode('stacked')}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '4px',
                    padding: '4px 10px',
                    fontSize: '0.75rem',
                    fontWeight: 700,
                    border: 'none',
                    borderRadius: '6px',
                    cursor: 'pointer',
                    background: chartMode === 'stacked' ? 'var(--sece-navy-900, #002855)' : 'transparent',
                    color: chartMode === 'stacked' ? '#FFFFFF' : 'var(--text-muted, #64748B)',
                    transition: 'all 0.2s'
                  }}
                >
                  <Layers size={13} />
                  <span>Stacked</span>
                </button>
                <button
                  type="button"
                  onClick={() => setChartMode('grouped')}
                  style={{
                    display: 'flex',
                    alignItems: 'center',
                    gap: '4px',
                    padding: '4px 10px',
                    fontSize: '0.75rem',
                    fontWeight: 700,
                    border: 'none',
                    borderRadius: '6px',
                    cursor: 'pointer',
                    background: chartMode === 'grouped' ? 'var(--sece-navy-900, #002855)' : 'transparent',
                    color: chartMode === 'grouped' ? '#FFFFFF' : 'var(--text-muted, #64748B)',
                    transition: 'all 0.2s'
                  }}
                >
                  <LayoutGrid size={13} />
                  <span>Grouped</span>
                </button>
              </div>
            </div>
          </div>

          {/* Recharts Bar Chart */}
          <div style={{ width: '100%', height: 320 }}>
            <ResponsiveContainer width="100%" height="100%">
              <BarChart
                data={departmentCategoryData}
                margin={{ top: 10, right: 15, left: -10, bottom: 10 }}
              >
                <CartesianGrid strokeDasharray="3 3" opacity={0.15} vertical={false} />
                <XAxis
                  dataKey="department"
                  tick={{ fill: 'var(--text-muted, #64748B)', fontSize: 11, fontWeight: 700 }}
                  stroke="var(--border-color, #E2E8F0)"
                />
                <YAxis
                  allowDecimals={false}
                  tick={{ fill: 'var(--text-muted, #64748B)', fontSize: 11 }}
                  stroke="var(--border-color, #E2E8F0)"
                />
                <Tooltip content={<CategoryTooltip />} />
                <Legend
                  wrapperStyle={{ paddingTop: '10px', fontSize: '0.8rem' }}
                  iconType="circle"
                  iconSize={9}
                />
                <Bar
                  dataKey="Elite"
                  stackId={chartMode === 'stacked' ? 'dept' : undefined}
                  fill={CATEGORY_COLORS.Elite}
                  name="Elite"
                  shape={categoryBarShape('Elite', chartMode)}
                />
                <Bar
                  dataKey="Specialist"
                  stackId={chartMode === 'stacked' ? 'dept' : undefined}
                  fill={CATEGORY_COLORS.Specialist}
                  name="Specialist"
                  shape={categoryBarShape('Specialist', chartMode)}
                />
                <Bar
                  dataKey="Challenger"
                  stackId={chartMode === 'stacked' ? 'dept' : undefined}
                  fill={CATEGORY_COLORS.Challenger}
                  name="Challenger"
                  shape={categoryBarShape('Challenger', chartMode)}
                />
                <Bar
                  dataKey="Solver"
                  stackId={chartMode === 'stacked' ? 'dept' : undefined}
                  fill={CATEGORY_COLORS.Solver}
                  name="Solver"
                  shape={categoryBarShape('Solver', chartMode)}
                />
                <Bar
                  dataKey="Starter"
                  stackId={chartMode === 'stacked' ? 'dept' : undefined}
                  fill={CATEGORY_COLORS.Starter}
                  name="Starter"
                  shape={categoryBarShape('Starter', chartMode)}
                />
                <Bar
                  dataKey="Unscored"
                  stackId={chartMode === 'stacked' ? 'dept' : undefined}
                  fill={CATEGORY_COLORS.Unscored}
                  name="Unscored"
                  shape={categoryBarShape('Unscored', chartMode)}
                />
              </BarChart>
            </ResponsiveContainer>
          </div>

        </div>
      )}
    </div>
  );
}

export default AnalyticsView;
