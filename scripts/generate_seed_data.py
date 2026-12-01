"""Generate multi-week Platform scores snapshots and upload-ready sample-data Excel workbooks."""

from __future__ import annotations

import random
from dataclasses import dataclass
from datetime import date
from pathlib import Path
import shutil

import openpyxl
from openpyxl.styles import Font, PatternFill

ROOT = Path(__file__).resolve().parent.parent
PLATFORM_SCORES_DIR = ROOT / "Platform scores"
SAMPLE_DATA_DIR = ROOT / "sample-data"

DEPARTMENTS = [
    ("AIDS", "AD"),
    ("AIML", "AM"),
    ("CCE", "CC"),
    ("CSBS", "CB"),
    ("CSE", "CS"),
    ("CYS", "CY"),
    ("ECE", "EC"),
    ("EEE", "EE"),
    ("IT", "IT"),
    ("MECH", "ME"),
]

COHORTS = [
    (4, "2023-2027", "23", "23-27 leetcode"),
    (3, "2024-2028", "24", "24-28 leetcode"),
    (2, "2025-2029", "25", "25-29 leetcode"),
    (1, "2026-2030", "26", "26-30 leetcode"),
]

SNAPSHOT_WEEKS = [
    ("09.10.2026", date(2026, 10, 9), "Weekly Assessment 1"),
    ("16.10.2026", date(2026, 10, 16), "Weekly Assessment 2"),
    ("23.10.2026", date(2026, 10, 23), "Weekly Assessment 3"),
    ("30.10.2026", date(2026, 10, 30), "Weekly Assessment 4"),
]

MALE_FIRST = [
    "Aadhithya", "Abhinav", "Adhiseshan", "Aravindhan", "Bharath", "Charan",
    "Deepak", "Dhanush", "Gokul", "Harish", "Jeevan", "Karthik",
    "Kishore", "Madhan", "Manoj", "Naveen", "Nithin", "Pranav",
    "Pravin", "Ragul", "Rithvik", "Rohith", "Sanjay", "Saravanan",
    "Surya", "Tarun", "Vignesh", "Vikram", "Vishal", "Yuvaraj",
]

FEMALE_FIRST = [
    "Abhirami", "Abhinaya", "Aishwarya", "Ananya", "Aparna", "Atchaya",
    "Bhavani", "Deepika", "Dharshini", "Divya", "Gayathri", "Harini",
    "Janani", "Kaviya", "Keerthana", "Kungumapriyaa", "Lavanya", "Meenakshi",
    "Nandhini", "Nivedha", "Pavithra", "Priya", "Roshini", "Sabithra",
    "Sandhya", "Shruti", "Sneha", "Subashini", "Swathi", "Varshini",
]

INITIALS = ["S", "K", "M", "R", "T", "P", "V", "B", "A", "N"]


@dataclass
class StudentSeed:
    roll_no: str
    name: str
    department: str
    section: str
    academic_year: int
    batch: str
    sheet_name: str
    gender: str
    tier: float  # 0.05 (Starter) .. 0.98 (Elite)
    lc_rank_missing: bool
    sr_rank_missing: bool


def build_students() -> list[StudentSeed]:
    rng = random.Random(20261030)
    students: list[StudentSeed] = []
    tier_cycle = [0.95, 0.82, 0.68, 0.52, 0.35, 0.16]

    male_idx = 0
    female_idx = 0
    seq = 0
    for year, batch, prefix, sheet_name in COHORTS:
        for dept, dept_code in DEPARTMENTS:
            for slot in range(1, 4):
                seq += 1
                is_female = (seq % 2 == 0)
                if is_female:
                    first = FEMALE_FIRST[female_idx % len(FEMALE_FIRST)]
                    female_idx += 1
                    gender = "Female"
                else:
                    first = MALE_FIRST[male_idx % len(MALE_FIRST)]
                    male_idx += 1
                    gender = "Male"

                initial = INITIALS[(seq + slot) % len(INITIALS)]
                roll_no = f"{prefix}{dept_code}{slot:03d}"
                section = "A" if slot <= 2 else "B"
                base_tier = tier_cycle[(seq + year) % len(tier_cycle)]
                tier = max(0.08, min(0.98, base_tier + rng.uniform(-0.04, 0.04)))

                students.append(
                    StudentSeed(
                        roll_no=roll_no,
                        name=f"{first} {initial}",
                        department=dept,
                        section=section,
                        academic_year=year,
                        batch=batch,
                        sheet_name=sheet_name,
                        gender=gender,
                        tier=tier,
                        lc_rank_missing=(seq % 17 == 0),
                        sr_rank_missing=(seq % 19 == 0),
                    )
                )
    return students


def style_header(ws, row_idx: int, col_count: int) -> None:
    fill = PatternFill(start_color="003366", end_color="003366", fill_type="solid")
    font = Font(color="FFFFFF", bold=True)
    for col in range(1, col_count + 1):
        cell = ws.cell(row=row_idx, column=col)
        cell.fill = fill
        cell.font = font


def auto_fit(ws) -> None:
    for column_cells in ws.columns:
        max_len = 0
        col_letter = column_cells[0].column_letter
        for cell in column_cells:
            val = "" if cell.value is None else str(cell.value)
            if len(val) > max_len:
                max_len = len(val)
        ws.column_dimensions[col_letter].width = min(max(max_len + 3, 10), 34)


def write_leetcode_workbook(path: Path, students: list[StudentSeed], week_idx: int, rng: random.Random) -> None:
    wb = openpyxl.Workbook()
    wb.remove(wb.active)

    headers = [
        "S.No", "Roll No", "Name", "Department", "Section", "Batch", "Gender",
        "LeetcodeId", "Contest Rating", "Contest Attended", "Global Rank",
        "Top Percentage", "ALL", "Easy", "Medium", "Hard",
    ]

    for _, _, _, sheet_name in COHORTS:
        ws = wb.create_sheet(sheet_name)
        ws.append(headers)
        style_header(ws, 1, len(headers))

        cohort_students = [s for s in students if s.sheet_name == sheet_name]
        for idx, st in enumerate(cohort_students, start=1):
            progress = week_idx * rng.randint(4, 14)
            solved = max(12, int(st.tier * 760) + progress)
            easy = int(solved * 0.48)
            medium = int(solved * 0.39)
            hard = max(0, solved - easy - medium)

            handle = f"{st.name.split()[0].lower()}_{st.roll_no.lower()}"
            if st.lc_rank_missing:
                rating = "NA"
                contests = 0
                global_rank = "NA"
                top_pct = "NA"
            else:
                rating = int(1250 + st.tier * 920 + week_idx * 8)
                contests = int(2 + st.tier * 34 + week_idx)
                base_rank = int((1.0 - st.tier) * 1_150_000 + 4_500)
                global_rank = max(1200, base_rank - week_idx * rng.randint(1500, 6000))
                top_pct = round(min(99.5, max(0.3, (global_rank / 900_000) * 100)), 2)

            ws.append([
                idx, st.roll_no, st.name, st.department, st.section, st.batch, st.gender,
                handle, rating, contests, global_rank, top_pct, solved, easy, medium, hard,
            ])
        auto_fit(ws)

    wb.save(path)


def write_pgp_workbook(path: Path, students: list[StudentSeed], week_idx: int, week_label: str, rng: random.Random) -> None:
    wb = openpyxl.Workbook()
    dash = wb.active
    dash.title = "Dashboard"
    dash.append(["SECE - Placement Grade Point (SkillRack) Summary", week_label])
    dash.append(["Department", "Students"])
    for dept, _ in DEPARTMENTS:
        dash.append([dept, sum(1 for s in students if s.department == dept)])

    ws = wb.create_sheet("PGP Report")
    ws.append([f"SECE Batch (2023-2030) - Placement Grade Point Report - {week_label}"])
    headers = [
        "S.NO", "ROLL NO", "NAME", "DEPARTMENT", "SECTION", "Batch", "Year", "Gender",
        "Programs Solved", "Code Tests", "Code Tracks", "Code Tutor", "DC", "DT",
        "Aptitude Score", "Points", "SkillRack Rank",
    ]
    ws.append(headers)
    style_header(ws, 2, len(headers))

    for idx, st in enumerate(students, start=1):
        programs = max(40, int(st.tier * 1350) + week_idx * rng.randint(12, 30))
        code_tests = int(programs * 0.06)
        code_tracks = int(programs * 0.56)
        code_tutor = max(0, programs - code_tests - code_tracks)
        dc = int(st.tier * 45) + week_idx * 2
        dt = int(st.tier * 35) + week_idx
        aptitude = int(200 + st.tier * 820 + week_idx * 10)
        points = max(180, int(450 + st.tier * 6400 + week_idx * rng.randint(45, 110)))
        sr_rank = 0 if st.sr_rank_missing else max(650, int((1.0 - st.tier) * 210_000 + 1200) - week_idx * 1400)

        ws.append([
            idx, st.roll_no, st.name, st.department, st.section, st.batch, st.academic_year, st.gender,
            programs, code_tests, code_tracks, code_tutor, dc, dt, aptitude, points, sr_rank,
        ])
    auto_fit(ws)
    wb.save(path)


def write_codeforces_workbook(path: Path, students: list[StudentSeed], week_idx: int, rng: random.Random) -> None:
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "Codeforces"
    headers = [
        "S.No", "Register No", "Name", "Department", "Section", "Batch", "Year", "Gender",
        "Codeforces Handle", "Codeforces Solved", "Codeforces Rating", "Codeforces Rank",
    ]
    ws.append(headers)
    style_header(ws, 1, len(headers))

    for idx, st in enumerate(students, start=1):
        handle = f"cf_{st.roll_no.lower()}"
        solved = max(10, int(st.tier * 460) + week_idx * rng.randint(3, 10))
        rating = int(800 + st.tier * 1150 + week_idx * 12)
        global_rank = max(1500, int((1.0 - st.tier) * 140_000 + 2500) - week_idx * 900)
        ws.append([
            idx, st.roll_no, st.name, st.department, st.section, st.batch, st.academic_year, st.gender,
            handle, solved, rating, f"#{global_rank:,}",
        ])
    auto_fit(ws)
    wb.save(path)


def write_atcoder_workbook(path: Path, students: list[StudentSeed], week_idx: int, rng: random.Random) -> None:
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "AtCoder"
    headers = [
        "S.No", "Register No", "Name", "Department", "Section", "Batch", "Year", "Gender",
        "AtCoder ID", "AtCoder Solved", "AtCoder Rating", "AtCoder Rank",
    ]
    ws.append(headers)
    style_header(ws, 1, len(headers))

    for idx, st in enumerate(students, start=1):
        handle = f"ac_{st.roll_no.lower()}"
        solved = max(8, int(st.tier * 320) + week_idx * rng.randint(2, 8))
        rating = int(350 + st.tier * 1250 + week_idx * 10)
        global_rank = max(900, int((1.0 - st.tier) * 85_000 + 1800) - week_idx * 700)
        ws.append([
            idx, st.roll_no, st.name, st.department, st.section, st.batch, st.academic_year, st.gender,
            handle, solved, rating, global_rank,
        ])
    auto_fit(ws)
    wb.save(path)


def write_digri_workbook(path: Path, students: list[StudentSeed], week_idx: int, assessment_name: str, rng: random.Random) -> None:
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "Digri"
    headers = [
        "S.No", "Register No", "Name", "Department", "Section", "Batch", "Year", "Gender",
        "Digri ID", "Assessment Name", "Assessment Score", "Digri Solved",
    ]
    ws.append(headers)
    style_header(ws, 1, len(headers))

    for idx, st in enumerate(students, start=1):
        handle = f"dg_{st.roll_no.lower()}"
        score = round(min(100.0, max(15.0, 22.0 + st.tier * 74.0 + rng.uniform(-4.0, 4.0) + week_idx * 0.8)), 2)
        solved = max(2, int(st.tier * 24) + week_idx * 2)
        ws.append([
            idx, st.roll_no, st.name, st.department, st.section, st.batch, st.academic_year, st.gender,
            handle, assessment_name, score, solved,
        ])
    auto_fit(ws)
    wb.save(path)


def main() -> None:
    rng = random.Random(20261030)
    students = build_students()

    PLATFORM_SCORES_DIR.mkdir(parents=True, exist_ok=True)
    SAMPLE_DATA_DIR.mkdir(parents=True, exist_ok=True)

    latest_folder: Path | None = None
    for week_idx, (folder_date, _, assessment_name) in enumerate(SNAPSHOT_WEEKS):
        folder = PLATFORM_SCORES_DIR / f"score - {folder_date}"
        folder.mkdir(parents=True, exist_ok=True)
        latest_folder = folder

        write_leetcode_workbook(folder / "LeetCode Report.xlsx", students, week_idx, rng)
        write_pgp_workbook(folder / "Batch PGP Report.xlsx", students, week_idx, folder_date, rng)
        write_codeforces_workbook(folder / "Codeforces Report.xlsx", students, week_idx, rng)
        write_atcoder_workbook(folder / "AtCoder Report.xlsx", students, week_idx, rng)
        write_digri_workbook(folder / "Digri Assessment Report.xlsx", students, week_idx, assessment_name, rng)

    assert latest_folder is not None
    copies = [
        ("LeetCode Report.xlsx", "LeetCode_Sample.xlsx"),
        ("Batch PGP Report.xlsx", "PGP_SkillRack_Sample.xlsx"),
        ("Codeforces Report.xlsx", "Codeforces_Sample.xlsx"),
        ("AtCoder Report.xlsx", "AtCoder_Sample.xlsx"),
        ("Digri Assessment Report.xlsx", "Digri_Sample.xlsx"),
    ]
    for src_name, dst_name in copies:
        shutil.copy2(latest_folder / src_name, SAMPLE_DATA_DIR / dst_name)

    print(f"Generated {len(SNAPSHOT_WEEKS)} weekly snapshots in {PLATFORM_SCORES_DIR} ({len(students)} students each).")
    print(f"Generated 5 upload-ready Excel files in {SAMPLE_DATA_DIR}.")


if __name__ == "__main__":
    main()
