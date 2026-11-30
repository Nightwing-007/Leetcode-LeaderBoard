/**
 * Utility functions for aggregating leaderboard category metrics across departments.
 */

/**
 * Returns the standardized category tier, or 'Unscored' when no score exists.
 * for a student based on their explicit category string or score calculation.
 */
export function getCategoryFromScoreOrTier(student) {
  if (!student) return 'Unscored';

  if (student.category) {
    const norm = String(student.category).trim().toLowerCase();
    if (norm.includes('elite')) return 'Elite';
    if (norm.includes('specialist')) return 'Specialist';
    if (norm.includes('challenger')) return 'Challenger';
    if (norm.includes('solver')) return 'Solver';
    if (norm.includes('starter')) return 'Starter';
    if (norm.includes('unscored')) return 'Unscored';
  }

  const rawScore = student.overallScore !== undefined
    ? student.overallScore
    : student.compositeScore;
  if (rawScore === null || rawScore === undefined || !Number.isFinite(Number(rawScore))) {
    return 'Unscored';
  }
  const score = Number(rawScore);

  // If score is on 0-5000 scale vs 0-100 scale:
  if (score >= 500) {
    if (score >= 3500) return 'Elite';
    if (score >= 2500) return 'Specialist';
    if (score >= 1500) return 'Challenger';
    if (score >= 800) return 'Solver';
    return 'Starter';
  } else {
    if (score >= 80) return 'Elite';
    if (score >= 60) return 'Specialist';
    if (score >= 40) return 'Challenger';
    if (score >= 20) return 'Solver';
    return 'Starter';
  }
}

/**
 * Aggregates student category distribution grouped by department.
 * Output format: [
 *   { department: 'CSE', Elite: 10, Specialist: 24, Challenger: 30, Solver: 15, Starter: 8, total: 87 },
 *   ...
 * ]
 */
export function aggregateDepartmentCategories(students = []) {
  if (!Array.isArray(students) || students.length === 0) return [];

  const deptsMap = {};

  for (let i = 0; i < students.length; i++) {
    const student = students[i];
    if (!student) continue;

    const rawDept = student.department || student.dept || 'OTHER';
    const dept = String(rawDept).trim().toUpperCase();
    if (!dept) continue;

    if (!deptsMap[dept]) {
      deptsMap[dept] = {
        department: dept,
        Elite: 0,
        Specialist: 0,
        Challenger: 0,
        Solver: 0,
        Starter: 0,
        Unscored: 0,
        total: 0
      };
    }

    const tier = getCategoryFromScoreOrTier(student);
    if (deptsMap[dept][tier] !== undefined) {
      deptsMap[dept][tier] += 1;
    }
    deptsMap[dept].total += 1;
  }

  return Object.values(deptsMap).sort((a, b) => b.total - a.total);
}

export function aggregateDepartmentStrength(students = []) {
  if (!Array.isArray(students) || students.length === 0) return [];

  const departments = new Map();
  for (const student of students) {
    if (!student) continue;

    const department = String(student.department || student.dept || 'OTHER').trim().toUpperCase();
    if (!department) continue;

    if (!departments.has(department)) {
      departments.set(department, {
        department,
        totalStudents: 0,
        Elite: 0,
        Specialist: 0,
        totalSolved: 0
      });
    }

    const aggregate = departments.get(department);
    aggregate.totalStudents += 1;
    const category = getCategoryFromScoreOrTier(student);
    if (category === 'Elite' || category === 'Specialist') aggregate[category] += 1;
    aggregate.totalSolved += getStudentSolvedProblems(student);
  }

  return [...departments.values()].map((department) => {
    const eliteSpecialistCount = department.Elite + department.Specialist;
    return {
      ...department,
      eliteSpecialistCount,
      eliteSpecialistPercentage: department.totalStudents > 0
        ? Math.round((eliteSpecialistCount / department.totalStudents) * 1000) / 10
        : 0,
      averageSolved: department.totalStudents > 0
        ? Math.round((department.totalSolved / department.totalStudents) * 10) / 10
        : 0
    };
  });
}

function getStudentSolvedProblems(student) {
  if (Array.isArray(student.platformPerformance)) {
    const codingPlatforms = student.platformPerformance.filter((performance) => {
      const name = String(performance?.platformName || '').toLowerCase();
      return name.includes('leet') || name.includes('skill') || name.includes('pgp')
        || name.includes('codeforces') || name.includes('atcoder');
    });
    if (codingPlatforms.length > 0) {
      return codingPlatforms.reduce((sum, performance) => {
        const solved = Number(performance?.problemsSolved);
        return sum + (Number.isFinite(solved) && solved > 0 ? solved : 0);
      }, 0);
    }
  }

  const solvedValues = [
    student.leetcode?.solvedTotal ?? student.lcSolvedTotal,
    student.pgp?.programsSolved ?? student.pgpProgramsSolved,
    student.codeforcesSolvedTotal ?? student.cfSolvedTotal,
    student.atcoderSolvedTotal ?? student.acSolvedTotal
  ];
  return solvedValues.reduce((sum, value) => {
    const solved = Number(value);
    return sum + (Number.isFinite(solved) && solved > 0 ? solved : 0);
  }, 0);
}

export const CATEGORY_COLORS = {
  Elite: '#F59E0B',      // Gold / Amber
  Specialist: '#8B5CF6', // Purple
  Challenger: '#10B981', // Green
  Solver: '#3B82F6',     // Blue
  Starter: '#94A3B8',    // Slate Gray
  Unscored: '#64748B'
};
