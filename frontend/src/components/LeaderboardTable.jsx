import React, { useState, useMemo, useEffect } from 'react';
import {
  Search,
  ArrowUpDown,
  Edit2,
  Trash2,
  Award,
  Trophy,
  Zap,
  Sparkles,
  Target,
  ChevronLeft,
  ChevronRight,
  ChevronsLeft,
  ChevronsRight,
  SearchX,
  GraduationCap,
  Building,
  Layers,
  ChevronDown,
  ChevronUp
} from 'lucide-react';
import {
  COLLEGE_DEPARTMENTS,
  COLLEGE_BATCHES,
  ACADEMIC_YEARS,
  COLLEGE_SECTIONS,
  GENDER_FILTERS,
  calculateCompositeScore
} from '../data/sampleData';
import { CustomSelect } from './CustomSelect';
import { CategoryBadge } from './CategoryBadge';
import { StudentDetailCard } from './StudentDetailCard';

const isSpecialtyTab = (tab) => ['leetcode', 'pgp', 'weekly'].includes(tab);

function comparePositiveMetrics(left, right, direction = 'desc') {
  const leftValue = Number(left);
  const rightValue = Number(right);
  const hasLeft = Number.isFinite(leftValue) && leftValue > 0;
  const hasRight = Number.isFinite(rightValue) && rightValue > 0;

  if (!hasLeft && !hasRight) return 0;
  if (!hasLeft) return 1;
  if (!hasRight) return -1;
  return direction === 'asc' ? leftValue - rightValue : rightValue - leftValue;
}

export function LeaderboardTable({
  students = [],
  activeTab = 'college',
  setActiveTab,
  selectedDept = 'All',
  setSelectedDept,
  selectedBatch = 'All',
  setSelectedBatch,
  selectedAcademicYear = 'All',
  setSelectedAcademicYear,
  selectedSection = 'All',
  setSelectedSection,
  selectedGender = 'All',
  setSelectedGender,
  searchQuery = '',
  setSearchQuery,
  selectedStudent = null,
  onSelectStudent,
  onEditStudent,
  onDeleteStudent,
  isAdmin = false,
  serverPage,
  serverTotalPages,
  serverTotalElements,
  onPageChange,
  serverPageSize,
  onPageSizeChange,
  sortBy = 'rank',
  onSortByChange
}) {
  const [currentPage, setCurrentPage] = useState(1);
  const [pageSize, setPageSize] = useState(50); // 25 | 50 | 100 | 250 | 'All'
  const [expandedStudentRoll, setExpandedStudentRoll] = useState(null);

  useEffect(() => {
    if (serverPageSize !== undefined) setPageSize(serverPageSize);
  }, [serverPageSize]);

  const handleToggleExpand = (st) => {
    const roll = st.rollNo || st.registerNumber || st.id;
    const isCurrentlyExpanded = expandedStudentRoll === roll;
    setExpandedStudentRoll(isCurrentlyExpanded ? null : roll);
    if (onSelectStudent) {
      onSelectStudent(isCurrentlyExpanded ? null : st);
    }
  };

  // Reset pagination when tab or filters change
  useEffect(() => {
    setCurrentPage(1);
  }, [activeTab, selectedDept, selectedBatch, selectedAcademicYear, selectedSection, selectedGender, searchQuery, sortBy]);

  const isServerPaged = serverPage !== undefined && serverTotalPages !== undefined;

  // 1. Cohort-level filtering (only in offline/client-paged mode; server-paged tabs filter on the backend)
  const cohortStudents = useMemo(() => {
    if (isServerPaged) return students;
    return students.filter(st => {
      const matchesDept = selectedDept === 'All' || st.department === selectedDept;
      const matchesBatch = selectedBatch === 'All' || st.batch === selectedBatch;
      const matchesYear = selectedAcademicYear === 'All' || String(st.academicYear) === String(selectedAcademicYear);
      const matchesSection = selectedSection === 'All' || (st.section && st.section.toUpperCase() === selectedSection.toUpperCase());
      const matchesGender = selectedGender === 'All' || (st.gender && st.gender.toLowerCase() === selectedGender.toLowerCase());
      return matchesDept && matchesBatch && matchesYear && matchesSection && matchesGender;
    });
  }, [students, isServerPaged, selectedDept, selectedBatch, selectedAcademicYear, selectedSection, selectedGender]);

  // 2. Sort the cohort (only in offline/client-paged mode; server-paged tabs preserve server order & ranks)
  const rankedCohortStudents = useMemo(() => {
    if (isServerPaged) {
      return cohortStudents.map((student) => ({
        ...student,
        _tabRank: student.rank,
        _cohortRank: student.rank
      }));
    }

    const sorted = [...cohortStudents].sort((a, b) => {
      if (activeTab === 'weekly') {
        const scoreA = a.weeklyAssessment?.score ?? a.weeklyScore;
        const scoreB = b.weeklyAssessment?.score ?? b.weeklyScore;
        const rankA = a.weeklyAssessment?.rank ?? a.weeklyRank;
        const rankB = b.weeklyAssessment?.rank ?? b.weeklyRank;
        if (sortBy === 'weekly_code') {
          return comparePositiveMetrics(
            a.weeklyAssessment?.codeScore ?? a.weeklyCodeScore,
            b.weeklyAssessment?.codeScore ?? b.weeklyCodeScore
          ) || comparePositiveMetrics(scoreA, scoreB);
        }
        if (sortBy === 'weekly_mcq') {
          return comparePositiveMetrics(
            a.weeklyAssessment?.mcqScore ?? a.weeklyMcqScore,
            b.weeklyAssessment?.mcqScore ?? b.weeklyMcqScore
          ) || comparePositiveMetrics(scoreA, scoreB);
        }
        if (sortBy === 'weekly_rank') {
          return comparePositiveMetrics(rankA, rankB, 'asc')
            || comparePositiveMetrics(scoreA, scoreB);
        }
        return comparePositiveMetrics(scoreA, scoreB)
          || comparePositiveMetrics(rankA, rankB, 'asc');
      } else if (activeTab === 'leetcode') {
        if (sortBy === 'lc_solved') {
          return comparePositiveMetrics(
            a.leetcode?.solvedTotal ?? a.lcSolvedTotal,
            b.leetcode?.solvedTotal ?? b.lcSolvedTotal
          );
        }
        if (sortBy === 'lc_rating') {
          return comparePositiveMetrics(
            a.leetcode?.contestRating ?? a.lcContestRating,
            b.leetcode?.contestRating ?? b.lcContestRating
          );
        }
        return comparePositiveMetrics(
          a.leetcode?.globalRank ?? a.lcGlobalRank,
          b.leetcode?.globalRank ?? b.lcGlobalRank,
          'asc'
        ) || comparePositiveMetrics(
          a.leetcode?.contestRating ?? a.lcContestRating,
          b.leetcode?.contestRating ?? b.lcContestRating
        ) || comparePositiveMetrics(
          a.leetcode?.solvedTotal ?? a.lcSolvedTotal,
          b.leetcode?.solvedTotal ?? b.lcSolvedTotal
        );
      } else if (activeTab === 'pgp') {
        if (sortBy === 'pgp_solved') {
          return comparePositiveMetrics(
            a.pgp?.programsSolved ?? a.pgpProgramsSolved,
            b.pgp?.programsSolved ?? b.pgpProgramsSolved
          );
        }
        if (sortBy === 'pgp_points') {
          return comparePositiveMetrics(
            a.pgp?.points ?? a.pgpPoints,
            b.pgp?.points ?? b.pgpPoints
          );
        }
        return comparePositiveMetrics(
          a.srGlobalRank ?? a.pgp?.skillrackRank ?? a.pgpSkillrackRank,
          b.srGlobalRank ?? b.pgp?.skillrackRank ?? b.pgpSkillrackRank,
          'asc'
        ) || comparePositiveMetrics(
          a.pgp?.points ?? a.pgpPoints,
          b.pgp?.points ?? b.pgpPoints
        );
      }

      // Topper Views and Composite Rank
      const getScore = (st) => {
        if (st.overallScore !== undefined) return st.overallScore != null ? Number(st.overallScore) : null;
        if (st.compositeScore !== undefined) return st.compositeScore != null ? Number(st.compositeScore) : null;
        return calculateCompositeScore(st);
      };
      const ca = getScore(a);
      const cb = getScore(b);
      if (sortBy === 'score') {
        if (ca == null && cb == null) return 0;
        if (ca == null) return 1;
        if (cb == null) return -1;
        return cb - ca;
      }
      if (a.rank !== undefined && b.rank !== undefined && a.rank !== null && b.rank !== null) {
        return a.rank - b.rank;
      }
      return (cb ?? -1) - (ca ?? -1);
    });

    // Keep platform ranks tied to the selected sort across search and pagination.
    return sorted.map((st, idx) => ({
      ...st,
      _tabRank: idx + 1,
      _cohortRank: st.rank != null ? Number(st.rank) : (idx + 1)
    }));
  }, [cohortStudents, activeTab, sortBy, isServerPaged]);

  // 3. Search query filters from the ranked cohort (offline mode only; server-paged tabs filter on backend)
  const sortedStudents = useMemo(() => {
    if (isServerPaged) return rankedCohortStudents;
    const q = (searchQuery || '').toLowerCase().trim();
    if (!q) return rankedCohortStudents;
    return rankedCohortStudents.filter(st => {
      return (
        st.name?.toLowerCase().includes(q) ||
        st.rollNo?.toLowerCase().includes(q) ||
        st.registerNumber?.toLowerCase().includes(q) ||
        (st.leetcode?.leetcodeId && st.leetcode.leetcodeId.toLowerCase().includes(q)) ||
        (st.leetcodeId && st.leetcodeId.toLowerCase().includes(q))
      );
    });
  }, [rankedCohortStudents, searchQuery, isServerPaged]);

  // Paginated window
  const paginatedStudents = useMemo(() => {
    if (isServerPaged) return sortedStudents;
    if (pageSize === 'All') return sortedStudents;
    const start = (currentPage - 1) * Number(pageSize);
    return sortedStudents.slice(start, start + Number(pageSize));
  }, [sortedStudents, currentPage, pageSize, isServerPaged]);

  const activePage = isServerPaged ? (serverPage + 1) : currentPage;
  const totalPages = isServerPaged
    ? Math.max(1, serverTotalPages)
    : (pageSize === 'All' ? 1 : Math.max(1, Math.ceil(sortedStudents.length / Number(pageSize))));
  const totalCount = isServerPaged ? (serverTotalElements ?? sortedStudents.length) : sortedStudents.length;

  const startIndex = totalCount === 0 ? 0 : (pageSize === 'All' ? 1 : (activePage - 1) * Number(pageSize) + 1);
  const endIndex = pageSize === 'All' ? totalCount : Math.min(activePage * Number(pageSize), totalCount);

  // When selectedStudent changes from outside (e.g. Podium or DepartmentView), auto-expand and scroll to them
  useEffect(() => {
    if (selectedStudent) {
      const roll = selectedStudent.rollNo || selectedStudent.registerNumber || selectedStudent.id;
      if (roll) {
        // If student is in filtered/sorted list and on another page, navigate to that page
        const studentIndex = sortedStudents.findIndex(
          s => (s.rollNo || s.registerNumber || s.id) === roll
        );
        if (studentIndex !== -1 && pageSize !== 'All') {
          const targetPage = Math.floor(studentIndex / Number(pageSize)) + 1;
          if (currentPage !== targetPage) {
            setCurrentPage(targetPage);
          }
        }

        setExpandedStudentRoll(roll);
        setTimeout(() => {
          const el = document.getElementById(`student-row-${roll}`);
          if (el) {
            el.scrollIntoView({ behavior: 'smooth', block: 'center' });
          }
        }, 150);
      }
    }
  }, [selectedStudent, sortedStudents, pageSize, currentPage]);

  const handlePageNavigation = (newPage) => {
    if (newPage < 1 || newPage > totalPages) return;
    if (isServerPaged && onPageChange) {
      onPageChange(newPage - 1);
    } else {
      setCurrentPage(newPage);
    }
  };

  return (
    <section>
      {/* Header & Tabs */}
      <div className="section-header" style={{ marginBottom: '1.25rem', display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: '1rem' }}>
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.75rem' }}>
          <Trophy size={28} color="var(--sece-gold-500)" />
          <div>
            <h2 className="section-title" style={{ margin: 0 }}>
              <span>SECE Institutional Performance Leaderboards</span>
            </h2>
          </div>
        </div>

        {/* 5 Major Ranking Tabs & Platform Tabs */}
        <div
          className="leaderboard-tabs-bar"
          style={{
            display: 'flex',
            background: 'var(--bg-card)',
            border: '1px solid var(--border-color)',
            borderRadius: '14px',
            padding: '5px',
            gap: '4px',
            boxShadow: '0 2px 8px rgba(0,0,0,0.05)',
            flexWrap: 'nowrap',
            overflowX: 'auto',
            maxWidth: '100%',
            whiteSpace: 'nowrap'
          }}
        >
          {/* Tab 1: College Toppers */}
          <button
            className={`btn tab-pill ${activeTab === 'college' ? 'active' : ''}`}
            style={{
              fontSize: '0.825rem',
              padding: '0.45rem 0.8rem',
              borderRadius: '10px',
              border: 'none',
              background: activeTab === 'college' ? 'linear-gradient(135deg, #FFB800, #FFC72C)' : 'transparent',
              color: activeTab === 'college' ? '#002855' : 'var(--text-main)',
              fontWeight: activeTab === 'college' ? 800 : 600,
              boxShadow: activeTab === 'college' ? '0 2px 8px rgba(255, 184, 0, 0.4)' : 'none',
              whiteSpace: 'nowrap'
            }}
            onClick={() => setActiveTab && setActiveTab('college')}
          >
            <Award size={15} />
            <span>College Toppers</span>
          </button>

          {/* Tab 2: Year-Wise Toppers */}
          <button
            className={`btn tab-pill ${activeTab === 'year' ? 'active' : ''}`}
            style={{
              fontSize: '0.825rem',
              padding: '0.45rem 0.8rem',
              borderRadius: '10px',
              border: 'none',
              background: activeTab === 'year' ? 'var(--sece-navy-900)' : 'transparent',
              color: activeTab === 'year' ? '#FFC72C' : 'var(--text-main)',
              fontWeight: activeTab === 'year' ? 800 : 600,
              boxShadow: activeTab === 'year' ? '0 2px 8px rgba(0, 40, 85, 0.35)' : 'none',
              whiteSpace: 'nowrap'
            }}
            onClick={() => setActiveTab && setActiveTab('year')}
          >
            <GraduationCap size={15} />
            <span>Year Toppers</span>
          </button>

          {/* Tab 3: Department-Wise */}
          <button
            className={`btn tab-pill ${activeTab === 'department' ? 'active' : ''}`}
            style={{
              fontSize: '0.825rem',
              padding: '0.45rem 0.8rem',
              borderRadius: '10px',
              border: 'none',
              background: activeTab === 'department' ? 'var(--sece-navy-800)' : 'transparent',
              color: activeTab === 'department' ? '#FFF' : 'var(--text-main)',
              fontWeight: activeTab === 'department' ? 800 : 600,
              boxShadow: activeTab === 'department' ? '0 2px 8px rgba(0, 40, 85, 0.35)' : 'none',
              whiteSpace: 'nowrap'
            }}
            onClick={() => setActiveTab && setActiveTab('department')}
          >
            <Building size={15} />
            <span>Dept Toppers</span>
          </button>

          {/* Tab 4: Dept + Year-Wise */}
          <button
            className={`btn tab-pill ${activeTab === 'dept_year' ? 'active' : ''}`}
            style={{
              fontSize: '0.825rem',
              padding: '0.45rem 0.8rem',
              borderRadius: '10px',
              border: 'none',
              background: activeTab === 'dept_year' ? 'var(--sece-navy-700)' : 'transparent',
              color: activeTab === 'dept_year' ? '#FFF' : 'var(--text-main)',
              fontWeight: activeTab === 'dept_year' ? 800 : 600,
              boxShadow: activeTab === 'dept_year' ? '0 2px 8px rgba(0, 51, 102, 0.35)' : 'none',
              whiteSpace: 'nowrap'
            }}
            onClick={() => setActiveTab && setActiveTab('dept_year')}
          >
            <Layers size={15} />
            <span>Dept + Year</span>
          </button>

          {/* Platform Tab: SkillRack / PGP */}
          <button
            className={`btn tab-pill ${activeTab === 'pgp' ? 'active' : ''}`}
            style={{
              fontSize: '0.825rem', 
              padding: '0.45rem 0.8rem',
              borderRadius: '10px',
              border: 'none',
              background: activeTab === 'pgp' ? 'var(--sece-gold-500)' : 'transparent',
              color: activeTab === 'pgp' ? '#002855' : 'var(--text-muted)',
              fontWeight: activeTab === 'pgp' ? 800 : 600,
              whiteSpace: 'nowrap'
            }}
            onClick={() => setActiveTab && setActiveTab('pgp')}
          >
            <Zap size={14} />
            <span>SkillRack</span>
          </button>

          {/* Platform Tab: LeetCode Global */}
          <button
            className={`btn tab-pill ${activeTab === 'leetcode' ? 'active' : ''}`}
            style={{
              fontSize: '0.825rem',
              padding: '0.45rem 0.8rem',
              borderRadius: '10px',
              border: 'none',
              background: activeTab === 'leetcode' ? 'var(--sece-navy-900)' : 'transparent',
              color: activeTab === 'leetcode' ? '#FFF' : 'var(--text-muted)',
              fontWeight: activeTab === 'leetcode' ? 800 : 600,
              whiteSpace: 'nowrap'
            }}
            onClick={() => setActiveTab && setActiveTab('leetcode')}
          >
            <Trophy size={14} />
            <span>LeetCode</span>
          </button>

          {/* Platform Tab: Weekly Assessment */}
          <button
            className={`btn tab-pill ${activeTab === 'weekly' ? 'active' : ''}`}
            style={{
              fontSize: '0.825rem',
              padding: '0.45rem 0.8rem',
              borderRadius: '10px',
              border: 'none',
              background: activeTab === 'weekly' ? 'var(--sece-navy-900)' : 'transparent',
              color: activeTab === 'weekly' ? '#FFC72C' : 'var(--text-muted)',
              fontWeight: activeTab === 'weekly' ? 800 : 600,
              whiteSpace: 'nowrap'
            }}
            onClick={() => setActiveTab && setActiveTab('weekly')}
          >
            <Target size={14} />
            <span>Weekly</span>
          </button>
        </div>
      </div>

      {/* Filters Bar: Multi-Cohort Selection */}
      <div className="filters-bar" style={{ display: 'flex', flexWrap: 'wrap', gap: '0.65rem', alignItems: 'center', marginBottom: '1.25rem' }}>
        <div className="filter-group" style={{ display: 'flex', flexWrap: 'wrap', gap: '0.5rem', flex: 1 }}>
          {/* Search Box */}
          <div className="search-box" style={{ minWidth: '220px' }}>
            <Search size={16} />
            <input
              type="text"
              placeholder="Search Name, Roll No, Handle..."
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
            />
          </div>

          {/* Department Filter */}
          <CustomSelect
            value={selectedDept}
            onChange={(e) => setSelectedDept(e.target.value)}
            options={COLLEGE_DEPARTMENTS.map(d => ({ value: d, label: d === 'All' ? 'Dept: All' : `Dept: ${d}` }))}
          />

          {/* Academic Year Filter (1, 2, 3, 4) */}
          {setSelectedAcademicYear && (
            <CustomSelect
              value={selectedAcademicYear}
              onChange={(e) => setSelectedAcademicYear(e.target.value)}
              options={ACADEMIC_YEARS.map(y => ({ value: y, label: y === 'All' ? 'Year: All' : `Year ${y}` }))}
            />
          )}

          {/* Section Filter (A, B, C, D) */}
          {setSelectedSection && (
            <CustomSelect
              value={selectedSection}
              onChange={(e) => setSelectedSection(e.target.value)}
              options={COLLEGE_SECTIONS.map(s => ({ value: s, label: s === 'All' ? 'Sec: All' : `Sec ${s}` }))}
            />
          )}

          {/* Batch Filter */}
          <CustomSelect
            value={selectedBatch}
            onChange={(e) => setSelectedBatch(e.target.value)}
            options={COLLEGE_BATCHES.map(b => ({ value: b, label: b === 'All' ? 'Batch: All' : b }))}
          />

          {/* Gender Filter */}
          <CustomSelect
            value={selectedGender}
            onChange={(e) => setSelectedGender(e.target.value)}
            options={GENDER_FILTERS.map(g => ({ value: g, label: g === 'All' ? 'Gender: All' : g }))}
          />
        </div>

        {/* Sort By Dropdown */}
        <div style={{ display: 'flex', alignItems: 'center', gap: '0.5rem' }}>
          <ArrowUpDown size={16} color="var(--text-light)" />
          <CustomSelect
            value={sortBy}
            onChange={(e) => onSortByChange?.(e.target.value)}
            options={
              activeTab === 'weekly' ? [
                { value: 'weekly_rank', label: 'Sort by: Assessment Rank' },
                { value: 'weekly_score', label: 'Sort by: Test Score (highest first)' },
                { value: 'weekly_code', label: 'Sort by: Coding Score' },
                { value: 'weekly_mcq', label: 'Sort by: MCQ Score' }
              ] :
              activeTab === 'leetcode' ? [
                { value: 'global_rank', label: 'Sort by: Global Rank' },
                { value: 'lc_rating', label: 'Sort by: Contest Rating' },
                { value: 'lc_solved', label: 'Sort by: Solved Problems' }
              ] :
              activeTab === 'pgp' ? [
                { value: 'pgp_rank', label: 'Sort by: SkillRack Rank' },
                { value: 'pgp_points', label: 'Sort by: SkillRack Points' },
                { value: 'pgp_solved', label: 'Sort by: Programs Solved' },
              ] : [
                { value: 'rank', label: 'Sort by: Institutional Rank' },
                { value: 'score', label: 'Sort by: Overall Composite Score' }
              ]
            }
          />
        </div>
      </div>

      {/* Table Display */}
      <div className="table-responsive">
        <table className="leaderboard-table">
          <thead>
            <tr>
              <th style={{ width: '80px', minWidth: '80px', textAlign: 'center' }}>
                {activeTab === 'department' ? 'Dept Rank' : activeTab === 'year' ? 'Year Rank' : 'Rank'}
              </th>
              <th style={{ minWidth: '240px' }}>Student Details</th>
              <th style={{ minWidth: '130px' }}>Dept / Cohort</th>

              {/* Other Topper Views (College, Year, Dept, Dept+Year) */}
              {['college', 'year', 'department', 'dept_year'].includes(activeTab) && (
                <>
                  <th style={{ minWidth: '140px' }}>Composite Score</th>
                  <th style={{ minWidth: '130px' }}>LeetCode Rank</th>
                  <th style={{ minWidth: '130px' }}>SkillRack Rank</th>
                </>
              )}

              {/* Weekly Assessment Columns */}
              {activeTab === 'weekly' && (
                <>
                  <th style={{ minWidth: '120px' }}>Test Score</th>
                  <th style={{ minWidth: '160px' }}>Coding (4 Programs)</th>
                  <th style={{ minWidth: '150px' }}>Aptitude MCQ (100)</th>
                  <th style={{ minWidth: '110px' }}>Test Rank</th>
                  <th style={{ minWidth: '120px' }}>Overall PGP</th>
                </>
              )}

              {/* LeetCode Columns */}
              {activeTab === 'leetcode' && (
                <>
                  <th style={{ minWidth: '120px' }}>Global Rank</th>
                  <th style={{ minWidth: '100px' }}>Rating</th>
                  <th style={{ minWidth: '150px' }}>Problems Solved</th>
                </>
              )}

              {/* SkillRack / PGP Columns */}
              {activeTab === 'pgp' && (
                <>
                  <th style={{ minWidth: '130px' }}>SkillRack Rank</th>
                  <th style={{ minWidth: '140px' }}>SkillRack Points</th>
                  <th style={{ minWidth: '140px' }}>Programs Solved</th>
                </>
              )}
            </tr>
          </thead>
          <tbody key={activeTab} className="tab-content-fade">
            {paginatedStudents.length === 0 ? (
              <tr>
                <td colSpan={10} className="empty-state">
                  <div className="empty-state-icon">
                    <SearchX size={32} color="var(--text-light)" />
                  </div>
                  <div style={{ fontSize: '1.15rem', fontWeight: 800, color: 'var(--text-main)', marginBottom: '0.35rem' }}>No student records found</div>
                  <div style={{ fontSize: '0.85rem', color: 'var(--text-muted)', maxWidth: '420px', margin: '0 auto' }}>
                    Adjust your department, academic year, section, or batch filters, or try modifying your search query.
                  </div>
                </td>
              </tr>
            ) : (
              paginatedStudents.map((st, index) => {
                const computedRank = isSpecialtyTab(activeTab)
                  ? (st._tabRank ?? (activePage - 1) * Number(pageSize) + index + 1)
                  : (st._cohortRank ?? st.rank ?? (pageSize === 'All' ? index + 1 : (activePage - 1) * Number(pageSize) + index + 1));
                const rankNum = Number(computedRank);

                const compScore = st.overallScore !== undefined
                  ? st.overallScore
                  : (st.compositeScore ?? calculateCompositeScore(st));
                const isUnscoredStudent = compScore == null && st.category == null;
                const displayMetric = (value) => (
                  value != null && !(isUnscoredStudent && Number(value) === 0) ? value : null
                );
                const lcId = st.leetcode?.leetcodeId || st.leetcodeId || '';
                const lcGlobalRank = displayMetric(st.leetcode?.globalRank ?? st.lcGlobalRank ?? null);
                const lcRating = displayMetric(st.leetcode?.contestRating ?? st.lcContestRating ?? null);
                const lcSolved = displayMetric(st.leetcode?.solvedTotal ?? st.lcSolvedTotal ?? null);

                const pgpPoints = displayMetric(st.pgp?.points ?? st.pgpPoints ?? null);
                const pgpSolved = displayMetric(st.pgp?.programsSolved ?? st.pgpProgramsSolved ?? null);
                const pgpRank = st.srGlobalRank ?? st.pgp?.skillrackRank ?? st.pgpSkillrackRank ?? null;

                const weeklyScore = displayMetric(st.weeklyAssessment?.score ?? st.weeklyScore ?? null);
                const weeklyRank = displayMetric(st.weeklyAssessment?.rank ?? st.weeklyRank ?? null);
                const weeklyCode = displayMetric(st.weeklyAssessment?.codeScore ?? st.weeklyCodeScore ?? null);
                const weeklyMcq = displayMetric(st.weeklyAssessment?.mcqScore ?? st.weeklyMcqScore ?? null);

                const rollId = st.rollNo || st.registerNumber || st.id;
                const isExpanded = expandedStudentRoll === rollId;

                return (
                  <React.Fragment key={rollId || index}>
                    <tr
                      id={`student-row-${rollId}`}
                      className={`student-table-row ${isExpanded ? 'row-expanded' : ''}`}
                      onClick={() => handleToggleExpand(st)}
                      style={{
                        cursor: 'pointer',
                        background: isExpanded ? 'rgba(255, 184, 0, 0.08)' : undefined,
                        borderLeft: isExpanded ? '4px solid var(--sece-gold-500)' : '4px solid transparent',
                        transition: 'all 0.2s ease'
                      }}
                    >
                      {/* Rank */}
                      <td style={{ textAlign: 'center' }}>
                        <span className={`rank-pill rank-${rankNum <= 3 ? rankNum : 'other'}`}>
                          {rankNum === 1 ? '🥇 #1' : rankNum === 2 ? '🥈 #2' : rankNum === 3 ? '🥉 #3' : `#${rankNum}`}
                        </span>
                      </td>

                      {/* Student Info */}
                      <td>
                        <div style={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: '0.5rem' }}>
                          <div className="coder-info">
                            <div className="avatar-circle">
                              {st.name ? st.name.charAt(0).toUpperCase() : 'S'}
                            </div>
                            <div>
                              <div className="coder-name">{st.name}</div>
                              <div className="coder-meta">
                                <span>{st.rollNo || st.registerNumber}</span>
                              </div>
                            </div>
                          </div>
                          <span
                            className="row-expand-arrow"
                            title={isExpanded ? 'Collapse profile' : 'Expand full 360° profile right here'}
                            style={{
                              color: isExpanded ? 'var(--sece-gold-600)' : 'var(--text-light)',
                              fontSize: '0.75rem',
                              fontWeight: 700,
                              display: 'inline-flex',
                              alignItems: 'center',
                              gap: '3px',
                              padding: '2px 8px',
                              borderRadius: '6px',
                              background: isExpanded ? 'rgba(255, 184, 0, 0.15)' : 'transparent',
                              flexShrink: 0
                            }}
                          >
                            {isExpanded ? (
                              <>
                                <span>Close</span>
                                <ChevronUp size={14} />
                              </>
                            ) : (
                              <>
                                <span>View</span>
                                <ChevronDown size={14} />
                              </>
                            )}
                          </span>
                        </div>
                      </td>

                      {/* Dept / Cohort */}
                      <td>
                        <span className="badge-dept">{st.department}</span>
                        <div style={{ fontSize: '0.75rem', color: 'var(--text-light)', marginTop: '2px' }}>
                          {st.academicYear ? `Yr ${st.academicYear}` : ''} {st.section ? `• Sec ${st.section}` : ''} ({st.batch || '2024-2028'})
                        </div>
                      </td>

                      {/* Tab Specific: Other Topper Views (College, Year, Dept, Dept+Year) */}
                      {['college', 'year', 'department', 'dept_year'].includes(activeTab) && (
                        <>
                          <td>
                            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
                              <span className="stat-highlight" style={{ color: '#D99B00', fontSize: '1.05rem', fontWeight: 900 }}>
                                {compScore != null ? `⭐ ${Math.round(Number(compScore)).toLocaleString()}` : '—'}
                              </span>
                              <CategoryBadge category={st.category} score={compScore} />
                            </div>
                          </td>
                          <td>
                            {lcGlobalRank > 0
                              ? `#${Number(lcGlobalRank).toLocaleString()}`
                              : (lcRating != null ? `Rating ${Math.round(Number(lcRating))}` : '—')}
                          </td>
                          <td>
                            <span className="skillrack-score" style={{ fontWeight: 700, color: 'var(--sece-navy-700)' }}>
                              {pgpRank != null && Number(pgpRank) > 0 ? `#${Number(pgpRank).toLocaleString()}` : '—'}
                            </span>
                          </td>
                        </>
                      )}

                      {/* Tab Specific: Weekly */}
                      {activeTab === 'weekly' && (
                        <>
                          <td>
                            <span className="stat-highlight" style={{ color: weeklyScore >= 100 ? '#D99B00' : 'var(--sece-navy-700)', fontSize: '1rem', fontWeight: 900 }}>
                              {weeklyScore != null ? `${weeklyScore} pts` : 'N/A'}
                            </span>
                          </td>
                          <td>
                            <span style={{ fontWeight: 800, color: '#10B981', background: 'rgba(16,185,129,0.1)', padding: '0.2rem 0.5rem', borderRadius: '6px', fontSize: '0.85rem' }}>
                              {weeklyCode != null ? `${weeklyCode} / 4 Solved` : 'N/A'}
                            </span>
                          </td>
                          <td>
                            <span style={{ fontWeight: 700, color: '#2563EB', fontSize: '0.85rem' }}>
                              {weeklyMcq != null ? `${weeklyMcq} / 100` : 'N/A'}
                            </span>
                          </td>
                          <td>
                            <span style={{ fontWeight: 700, color: 'var(--text-muted)', fontSize: '0.85rem' }}>
                              {weeklyRank > 0 ? `#${weeklyRank}` : 'N/A'}
                            </span>
                          </td>
                          <td>
                            <span className="skillrack-score" style={{ fontSize: '0.85rem', fontWeight: 700 }}>
                              {pgpPoints != null ? `${Number(pgpPoints).toLocaleString()} pts` : '—'}
                            </span>
                          </td>
                        </>
                      )}

                      {/* Tab Specific: LeetCode */}
                      {activeTab === 'leetcode' && (
                        <>
                          <td>
                            <span className="stat-highlight">
                              {Number(lcGlobalRank) > 0 ? `#${Number(lcGlobalRank).toLocaleString()}` : '—'}
                            </span>
                          </td>
                          <td>
                            <span style={{ fontWeight: 800, color: 'var(--text-brand)' }}>
                              {lcRating != null ? Math.round(Number(lcRating)) : '—'}
                            </span>
                          </td>
                          <td>{lcSolved ?? '—'}</td>
                        </>
                      )}

                      {/* Tab Specific: SkillRack */}
                      {activeTab === 'pgp' && (
                        <>
                          <td>
                            <span className="stat-highlight skillrack-score" style={{ color: 'var(--sece-navy-700)', fontSize: '1rem' }}>
                              {pgpRank != null && Number(pgpRank) > 0 ? `#${Number(pgpRank).toLocaleString()}` : '—'}
                            </span>
                          </td>
                          <td>{pgpPoints != null ? `${Number(pgpPoints).toLocaleString()} pts` : '—'}</td>
                          <td>
                            <span style={{ fontWeight: 700 }}>{pgpSolved ?? 'N/A'}</span>
                          </td>
                        </>
                      )}
                    </tr>

                    {/* Inline Expanded Student Profile Card - Opens right here! */}
                    {isExpanded && (
                      <tr className="expanded-detail-row">
                        <td colSpan={100} style={{ padding: '0.5rem 1rem 1rem 1rem', background: 'var(--bg-primary)' }}>
                          <StudentDetailCard
                            student={st}
                            onClose={() => {
                              setExpandedStudentRoll(null);
                              if (onSelectStudent) onSelectStudent(null);
                            }}
                            isAdmin={isAdmin}
                            onEdit={(student) => onEditStudent && onEditStudent(student)}
                            onDelete={(roll) => onDeleteStudent && onDeleteStudent(roll)}
                          />
                        </td>
                      </tr>
                    )}
                  </React.Fragment>
                );
              })
            )}
          </tbody>
        </table>
      </div>

      {/* Pagination Controls Toolbar */}
      {totalCount > 0 && (
        <div className="table-footer-pagination">
          {/* Info & Page Size */}
          <div className="pagination-info-group">
            <span style={{ whiteSpace: 'nowrap' }}>
              Showing <strong style={{ color: 'var(--text-main)' }}>{startIndex.toLocaleString()}</strong> to <strong style={{ color: 'var(--text-main)' }}>{endIndex.toLocaleString()}</strong> of <strong style={{ color: 'var(--text-main)' }}>{totalCount.toLocaleString()}</strong> students
            </span>

            <div style={{ display: 'flex', alignItems: 'center', gap: '8px', whiteSpace: 'nowrap' }}>
              <span>Per page:</span>
              <select
                value={pageSize}
                onChange={(e) => {
                  const newPageSize = e.target.value === 'All' ? 'All' : Number(e.target.value);
                  setPageSize(newPageSize);
                  setCurrentPage(1);
                  if (isServerPaged) onPageSizeChange?.(newPageSize);
                }}
                className="select-dropdown pagination-select"
              >
                <option value={25}>25</option>
                <option value={50}>50</option>
                <option value={100}>100</option>
                <option value={250}>250</option>
                <option value="All">All</option>
              </select>
            </div>
          </div>

          {/* Navigation Buttons */}
          {(pageSize !== 'All' || isServerPaged) && totalPages > 1 && (
            <div className="pagination-nav-group" style={{ display: 'flex', alignItems: 'center', gap: '6px' }}>
              <button
                className="btn-icon pagination-btn"
                onClick={() => handlePageNavigation(1)}
                disabled={activePage === 1}
                title="First Page"
              >
                <ChevronsLeft size={16} />
              </button>

              <button
                className="btn-icon pagination-btn"
                onClick={() => handlePageNavigation(activePage - 1)}
                disabled={activePage === 1}
                title="Previous Page"
              >
                <ChevronLeft size={16} />
              </button>

              <span className="page-indicator">
                Page {activePage} of {totalPages}
              </span>

              <button
                className="btn-icon pagination-btn"
                onClick={() => handlePageNavigation(activePage + 1)}
                disabled={activePage === totalPages}
                title="Next Page"
              >
                <ChevronRight size={16} />
              </button>

              <button
                className="btn-icon pagination-btn"
                onClick={() => handlePageNavigation(totalPages)}
                disabled={activePage === totalPages}
                title="Last Page"
              >
                <ChevronsRight size={16} />
              </button>
            </div>
          )}
        </div>
      )}
    </section>
  );
}
