let xlsxModule = null;
async function getXLSX() {
  if (!xlsxModule) {
    xlsxModule = await import('xlsx');
  }
  return xlsxModule;
}

function detectPlatformFromName(fileName) {
  const name = String(fileName || '').toLowerCase();
  if (name.includes('codeforces') || /\bcf\b/.test(name)) return 'Codeforces';
  if (name.includes('atcoder') || /\bac\b/.test(name)) return 'AtCoder';
  if (name.includes('leetcode')) return 'LeetCode';
  if (name.includes('skillrack') || name.includes('pgp')) return 'SkillRack';
  if (name.includes('digri') || name.includes('degre') || name.includes('degree')
      || name.includes('ranking') || name.includes('candidate') || name.includes('assessment')) return 'Digri';
  return null;
}

export async function detectPlatformFromExcelFile(file) {
  const fromName = detectPlatformFromName(file?.name);
  if (fromName || !file) return fromName;

  const XLSX = await getXLSX();
  const workbook = XLSX.read(await file.arrayBuffer(), { type: 'array' });
  const detectedPlatforms = new Set();
  workbook.SheetNames.forEach((sheetName) => {
    const rows = XLSX.utils.sheet_to_json(workbook.Sheets[sheetName], { header: 1, defval: '' });
    const headerRow = rows.slice(0, 10).find((row) => {
      const text = row.map((cell) => String(cell || '').toUpperCase()).join(' ');
      return text.includes('ROLL NO') || text.includes('REGISTER NO') || text.includes('REGN NUMBER')
        || text.includes('REG NO') || (text.includes('NAME')
          && (text.includes('DEPARTMENT') || text.includes('BRANCH') || text.includes('SCORE') || text.includes('DEPT')));
    });
    if (!headerRow) return;

    const sheet = String(sheetName).toLowerCase();
    const headers = headerRow.map((cell) => String(cell || '').trim().toUpperCase().replace(/[_-]+/g, ' ').replace(/\s+/g, ' '));
    const has = (pattern) => headers.some((header) => pattern.test(header));
    if (sheet.includes('atcoder') || has(/AT\s*CODER.*(RANK|RATING|ID|USERNAME|HANDLE|SOLVED)|\bAC\s*(GLOBAL\s*|WORLD\s*)?(RANK|RATING|ID|USERNAME|HANDLE|SOLVED)/)) {
      detectedPlatforms.add('AtCoder');
    } else if (sheet.includes('codeforces') || has(/CODE\s*FORCES.*(RANK|RATING|ID|USERNAME|HANDLE|SOLVED)|\bCF\s*(GLOBAL\s*|WORLD\s*)?(RANK|RATING|ID|USERNAME|HANDLE|SOLVED)/)) {
      detectedPlatforms.add('Codeforces');
    } else if (sheet.includes('digri') || sheet.includes('degre') || sheet.includes('degree')
        || has(/DIGRI.*(SCORE|AVG|AVERAGE)|DEGRE.*(SCORE|AVG|AVERAGE)|DIGRI ID|DEGRE.*ID|ASSESSMENT\s*(SCORE|NAME)|WEEK\s*ID/)) {
      detectedPlatforms.add('Digri');
    } else if (has(/\(CODE\)|\(MCQ\)|DAILY ASSESSMENT|TEST SCORE|TOTAL SCORE/)
        || sheet.includes('ranking') || sheet.includes('candidate') || sheet.includes('assessment')) {
      detectedPlatforms.add('Digri');
    } else if (sheet.includes('pgp') || sheet.includes('skillrack')
        || has(/PROGRAMS SOLVED|TOTAL POINTS|PGP POINTS|SKILLRACK RANK|DAILY CHALLENGE|DAILY TEST/)) {
      detectedPlatforms.add('SkillRack');
    } else if (sheet.includes('leetcode') || has(/LEETCODE\s*ID|CONTEST RATING|GLOBAL RANK|WORLD RANK/)) {
      detectedPlatforms.add('LeetCode');
    }
  });

  return detectedPlatforms.size === 1 ? [...detectedPlatforms][0] : null;
}

export function normalizeDept(deptStr) {
  const d = String(deptStr || '').toUpperCase().trim();
  if (d === 'AI' || d.startsWith('AI ') || d.includes('AIDS') || d.includes('ARTIFICIAL INT') || d.includes('DATA SCIENCE')) return 'AIDS';
  if (d.includes('AIML') || d.includes('MACHINE LEARNING')) return 'AIML';
  if (d.includes('CCE') || d.includes('COMMUNICATION')) return 'CCE';
  if (d.includes('CSBS') || d.includes('BUSINESS')) return 'CSBS';
  if (d.includes('CYS') || d.includes('CYBER')) return 'CYS';
  if (d.includes('CSE') || d.includes('CSC') || d.includes('COMPUTER SCIENCE')) return 'CSE';
  if (d.includes('ECE') || d.includes('ELECTRONICS')) return 'ECE';
  if (d.includes('EEE') || d.includes('ELECTRICAL')) return 'EEE';
  if (d.includes('IT') || d.includes('INFORMATION')) return 'IT';
  if (d.includes('MECH') || d.includes('MECHANICAL')) return 'MECH';
  return d || 'CSE';
}

export async function generateLeetcodeTemplate() {
  const XLSX = await getXLSX();
  const wb = XLSX.utils.book_new();
  const sampleData = [
    {
      "S.NO": 1,
      "ROLL NO": "24AD001",
      "NAME": "Aadhithya Balu S",
      "DEPARTMENT": "AIDS A",
      "Batch": "Batch - 2",
      "Programs Solved": 829,
      "Code Tests": 27,
      "Code Tracks": 469,
      "Code Tutor": 333,
      "DC": 0,
      "DT": 0,
      "Aptitude Score": 724,
      "Points": 1784,
      "SkillRack Rank": 37621
    }
  ];

  const ws = XLSX.utils.json_to_sheet(sampleData);
  XLSX.utils.book_append_sheet(wb, ws, "PGP Report");
  XLSX.writeFile(wb, "Batch_2024-2028_PGP_Template.xlsx");
}
