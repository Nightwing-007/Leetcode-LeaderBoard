CREATE TABLE IF NOT EXISTS coding_platforms (
    id SERIAL PRIMARY KEY,
    platform_name VARCHAR(50) UNIQUE NOT NULL,
    weight_percentage NUMERIC(5,2) DEFAULT 20.00,
    is_active BOOLEAN DEFAULT TRUE
);

INSERT INTO coding_platforms (platform_name, weight_percentage) VALUES
    ('LeetCode', 30.00), ('SkillRack', 10.00), ('AtCoder', 20.00), ('Codeforces', 20.00)
ON CONFLICT (platform_name) DO UPDATE SET weight_percentage = EXCLUDED.weight_percentage;

CREATE TABLE IF NOT EXISTS students (
    id BIGSERIAL PRIMARY KEY,
    register_number VARCHAR(50) UNIQUE NOT NULL,
    name VARCHAR(150) NOT NULL,
    academic_year INT NOT NULL CHECK (academic_year IN (1, 2, 3, 4)),
    department VARCHAR(50) NOT NULL,
    section VARCHAR(10),
    batch VARCHAR(20) NOT NULL,
    gender VARCHAR(20) DEFAULT 'Male',
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE students ADD COLUMN IF NOT EXISTS gender VARCHAR(20) DEFAULT 'Male';

CREATE TABLE IF NOT EXISTS tracking_weeks (
    week_id VARCHAR(10) PRIMARY KEY,
    week_date DATE NOT NULL UNIQUE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    archived_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT ck_tracking_week_id_date CHECK (week_id = TO_CHAR(week_date, 'YYYY-MM-DD'))
);

CREATE TABLE IF NOT EXISTS platform_accounts (
    id BIGSERIAL PRIMARY KEY,
    student_id BIGINT REFERENCES students(id) ON DELETE CASCADE,
    platform_id INT REFERENCES coding_platforms(id) ON DELETE CASCADE,
    platform_username VARCHAR(150) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (student_id, platform_id)
);

CREATE TABLE IF NOT EXISTS platform_performance (
    id BIGSERIAL PRIMARY KEY,
    student_id BIGINT REFERENCES students(id) ON DELETE CASCADE,
    platform_id INT REFERENCES coding_platforms(id) ON DELETE CASCADE,
    problems_solved INT DEFAULT 0,
    rating NUMERIC(10,2) DEFAULT 0,
    assessment_score NUMERIC(10,2) DEFAULT 0,
    global_rank BIGINT,
    assessment_rank BIGINT,
    contest_rating NUMERIC(10,2) DEFAULT 0,
    updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (student_id, platform_id)
);

CREATE TABLE IF NOT EXISTS assessments (
    id BIGSERIAL PRIMARY KEY,
    student_id BIGINT REFERENCES students(id) ON DELETE CASCADE,
    platform_id INT REFERENCES coding_platforms(id) ON DELETE CASCADE,
    assessment_name VARCHAR(150) NOT NULL,
    assessment_date DATE NOT NULL,
    score NUMERIC(10,2),
    rating NUMERIC(10,2),
    mcq_score NUMERIC(10,2),
    rank BIGINT,
    week_id VARCHAR(10) REFERENCES tracking_weeks(week_id),
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE assessments ADD COLUMN IF NOT EXISTS mcq_score NUMERIC(10,2);
ALTER TABLE assessments ADD COLUMN IF NOT EXISTS week_id VARCHAR(10) REFERENCES tracking_weeks(week_id);

CREATE TABLE IF NOT EXISTS weekly_platform_performance (
    id BIGSERIAL PRIMARY KEY,
    student_id BIGINT NOT NULL REFERENCES students(id) ON DELETE CASCADE,
    platform_id INT NOT NULL REFERENCES coding_platforms(id) ON DELETE CASCADE,
    week_id VARCHAR(10) NOT NULL REFERENCES tracking_weeks(week_id),
    problems_solved INT,
    rating NUMERIC(10,2),
    assessment_score NUMERIC(10,2),
    global_rank BIGINT,
    assessment_rank BIGINT,
    contest_rating NUMERIC(10,2),
    normalized_score NUMERIC(5,2) CHECK (normalized_score BETWEEN 0 AND 100),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_weekly_student_platform UNIQUE (student_id, platform_id, week_id)
);

CREATE INDEX IF NOT EXISTS idx_weekly_performance_week
    ON weekly_platform_performance(week_id, platform_id);

CREATE TABLE IF NOT EXISTS archived_platform_performance (
    id BIGSERIAL PRIMARY KEY,
    source_performance_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    platform_id INT NOT NULL,
    week_id VARCHAR(10) NOT NULL,
    problems_solved INT,
    rating NUMERIC(10,2),
    assessment_score NUMERIC(10,2),
    global_rank BIGINT,
    assessment_rank BIGINT,
    contest_rating NUMERIC(10,2),
    normalized_score NUMERIC(5,2),
    updated_at TIMESTAMP WITH TIME ZONE,
    archived_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_archived_weekly_performance UNIQUE (source_performance_id)
);

CREATE TABLE IF NOT EXISTS archived_assessments (
    id BIGSERIAL PRIMARY KEY,
    source_assessment_id BIGINT NOT NULL,
    student_id BIGINT NOT NULL,
    platform_id INT NOT NULL,
    week_id VARCHAR(10) NOT NULL,
    assessment_name VARCHAR(150) NOT NULL,
    assessment_date DATE NOT NULL,
    score NUMERIC(10,2),
    rating NUMERIC(10,2),
    mcq_score NUMERIC(10,2),
    rank BIGINT,
    created_at TIMESTAMP WITH TIME ZONE,
    archived_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_archived_assessment UNIQUE (source_assessment_id)
);

CREATE TABLE IF NOT EXISTS platform_score_bands (
    id BIGSERIAL PRIMARY KEY,
    platform_id INT NOT NULL REFERENCES coding_platforms(id) ON DELETE CASCADE,
    metric_key VARCHAR(40) NOT NULL,
    comparison_operator VARCHAR(3) NOT NULL CHECK (comparison_operator IN ('LTE', 'GTE', 'GT')),
    threshold_value NUMERIC(14,2) NOT NULL,
    normalized_score NUMERIC(5,2) NOT NULL CHECK (normalized_score BETWEEN 0 AND 100),
    CONSTRAINT uq_platform_score_band
        UNIQUE (platform_id, metric_key, comparison_operator, threshold_value)
);

UPDATE coding_platforms legacy
SET platform_name = 'Digri'
WHERE legacy.id = (
    SELECT id
    FROM coding_platforms
    WHERE UPPER(platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
    ORDER BY id
    LIMIT 1
)
AND NOT EXISTS (
    SELECT 1 FROM coding_platforms WHERE UPPER(platform_name) = 'DIGRI'
);

DELETE FROM platform_performance legacy
USING platform_performance digri,
      coding_platforms legacy_platform,
      coding_platforms digri_platform
WHERE legacy.platform_id = legacy_platform.id
  AND UPPER(legacy_platform.platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
  AND digri.platform_id = digri_platform.id
  AND UPPER(digri_platform.platform_name) = 'DIGRI'
  AND legacy.student_id = digri.student_id;
UPDATE platform_performance performance
SET platform_id = digri_platform.id
FROM coding_platforms legacy_platform, coding_platforms digri_platform
WHERE performance.platform_id = legacy_platform.id
  AND UPPER(legacy_platform.platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
  AND UPPER(digri_platform.platform_name) = 'DIGRI';

DELETE FROM weekly_platform_performance legacy
USING weekly_platform_performance digri,
      coding_platforms legacy_platform,
      coding_platforms digri_platform
WHERE legacy.platform_id = legacy_platform.id
  AND UPPER(legacy_platform.platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
  AND digri.platform_id = digri_platform.id
  AND UPPER(digri_platform.platform_name) = 'DIGRI'
  AND legacy.student_id = digri.student_id
  AND legacy.week_id = digri.week_id;
UPDATE weekly_platform_performance performance
SET platform_id = digri_platform.id
FROM coding_platforms legacy_platform, coding_platforms digri_platform
WHERE performance.platform_id = legacy_platform.id
  AND UPPER(legacy_platform.platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
  AND UPPER(digri_platform.platform_name) = 'DIGRI';

DELETE FROM platform_accounts legacy
USING platform_accounts digri,
      coding_platforms legacy_platform,
      coding_platforms digri_platform
WHERE legacy.platform_id = legacy_platform.id
  AND UPPER(legacy_platform.platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
  AND digri.platform_id = digri_platform.id
  AND UPPER(digri_platform.platform_name) = 'DIGRI'
  AND legacy.student_id = digri.student_id;
UPDATE platform_accounts account
SET platform_id = digri_platform.id
FROM coding_platforms legacy_platform, coding_platforms digri_platform
WHERE account.platform_id = legacy_platform.id
  AND UPPER(legacy_platform.platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
  AND UPPER(digri_platform.platform_name) = 'DIGRI';

UPDATE assessments assessment
SET platform_id = digri_platform.id
FROM coding_platforms legacy_platform, coding_platforms digri_platform
WHERE assessment.platform_id = legacy_platform.id
  AND UPPER(legacy_platform.platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
  AND UPPER(digri_platform.platform_name) = 'DIGRI';
UPDATE archived_platform_performance performance
SET platform_id = digri_platform.id
FROM coding_platforms legacy_platform, coding_platforms digri_platform
WHERE performance.platform_id = legacy_platform.id
  AND UPPER(legacy_platform.platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
  AND UPPER(digri_platform.platform_name) = 'DIGRI';
UPDATE archived_assessments assessment
SET platform_id = digri_platform.id
FROM coding_platforms legacy_platform, coding_platforms digri_platform
WHERE assessment.platform_id = legacy_platform.id
  AND UPPER(legacy_platform.platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
  AND UPPER(digri_platform.platform_name) = 'DIGRI';

DELETE FROM platform_score_bands legacy
USING platform_score_bands digri,
      coding_platforms legacy_platform,
      coding_platforms digri_platform
WHERE legacy.platform_id = legacy_platform.id
  AND UPPER(legacy_platform.platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
  AND digri.platform_id = digri_platform.id
  AND UPPER(digri_platform.platform_name) = 'DIGRI'
  AND legacy.metric_key = digri.metric_key
  AND legacy.comparison_operator = digri.comparison_operator
  AND legacy.threshold_value = digri.threshold_value;
UPDATE platform_score_bands band
SET platform_id = digri_platform.id
FROM coding_platforms legacy_platform, coding_platforms digri_platform
WHERE band.platform_id = legacy_platform.id
  AND UPPER(legacy_platform.platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
  AND UPPER(digri_platform.platform_name) = 'DIGRI';

DELETE FROM coding_platforms legacy
WHERE UPPER(legacy.platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
  AND EXISTS (SELECT 1 FROM coding_platforms WHERE UPPER(platform_name) = 'DIGRI');

INSERT INTO coding_platforms (platform_name, weight_percentage)
VALUES ('Digri', 20.00)
ON CONFLICT (platform_name) DO UPDATE SET weight_percentage = EXCLUDED.weight_percentage;

CREATE INDEX IF NOT EXISTS idx_students_reg_no ON students(register_number);
CREATE INDEX IF NOT EXISTS idx_students_dept ON students(department);
CREATE INDEX IF NOT EXISTS idx_students_year ON students(academic_year);
CREATE INDEX IF NOT EXISTS idx_students_section ON students(section);
CREATE INDEX IF NOT EXISTS idx_students_composite ON students(department, academic_year, section);
CREATE INDEX IF NOT EXISTS idx_perf_student_platform ON platform_performance(student_id, platform_id);
CREATE INDEX IF NOT EXISTS idx_assessments_week_platform ON assessments(week_id, platform_id);

DELETE FROM platform_score_bands
WHERE platform_id IN (SELECT id FROM coding_platforms WHERE UPPER(platform_name) IN ('LEETCODE', 'SKILLRACK'));

INSERT INTO platform_score_bands (platform_id, metric_key, comparison_operator, threshold_value, normalized_score)
SELECT cp.id, band.metric_key, band.comparison_operator, band.threshold_value, band.normalized_score
FROM coding_platforms cp
CROSS JOIN (VALUES
    ('global_rank', 'GTE', 1, 100),
    ('global_rank', 'GTE', 125000, 80),
    ('global_rank', 'GTE', 235000, 60),
    ('global_rank', 'GTE', 440000, 40),
    ('global_rank', 'GTE', 730000, 20),
    ('global_rank', 'GTE', 2000000, 5),
    ('problems_solved', 'GTE', 0, 0),
    ('problems_solved', 'GTE', 60, 20),
    ('problems_solved', 'GTE', 125, 40),
    ('problems_solved', 'GTE', 235, 60),
    ('problems_solved', 'GTE', 400, 80),
    ('problems_solved', 'GTE', 800, 100)
) AS band(metric_key, comparison_operator, threshold_value, normalized_score)
WHERE cp.platform_name = 'LeetCode'
ON CONFLICT (platform_id, metric_key, comparison_operator, threshold_value)
DO UPDATE SET normalized_score = EXCLUDED.normalized_score;

INSERT INTO platform_score_bands (platform_id, metric_key, comparison_operator, threshold_value, normalized_score)
SELECT cp.id, band.metric_key, band.comparison_operator, band.threshold_value, band.normalized_score
FROM coding_platforms cp
CROSS JOIN (VALUES
    ('global_rank', 'GTE', 1, 100),
    ('global_rank', 'GTE', 20000, 80),
    ('global_rank', 'GTE', 50000, 60),
    ('global_rank', 'GTE', 100000, 40),
    ('global_rank', 'GTE', 160000, 20),
    ('global_rank', 'GTE', 400000, 5),
    ('points', 'GTE', 0, 0),
    ('points', 'GTE', 950, 20),
    ('points', 'GTE', 1900, 40),
    ('points', 'GTE', 2700, 60),
    ('points', 'GTE', 3500, 80),
    ('points', 'GTE', 7500, 100)
) AS band(metric_key, comparison_operator, threshold_value, normalized_score)
WHERE cp.platform_name = 'SkillRack'
ON CONFLICT (platform_id, metric_key, comparison_operator, threshold_value)
DO UPDATE SET normalized_score = EXCLUDED.normalized_score;

DROP VIEW IF EXISTS v_rank_class_toppers CASCADE;
DROP VIEW IF EXISTS v_rank_department_year_toppers CASCADE;
DROP VIEW IF EXISTS v_rank_department_toppers CASCADE;
DROP VIEW IF EXISTS v_rank_dept_year_toppers CASCADE;
DROP VIEW IF EXISTS v_rank_dept_toppers CASCADE;
DROP VIEW IF EXISTS v_rank_year_toppers CASCADE;
DROP VIEW IF EXISTS v_rank_college_toppers CASCADE;
DROP VIEW IF EXISTS v_student_overall_scores CASCADE;

CREATE VIEW v_student_overall_scores AS
WITH latest_active_week AS (
    SELECT week_id
    FROM tracking_weeks
    WHERE is_active
    ORDER BY week_date DESC
    LIMIT 1
),
weekly_scores AS (
    SELECT
        s.id AS student_id,
        MAX(wpp.normalized_score) FILTER (WHERE UPPER(cp.platform_name) = 'LEETCODE') AS score_lc,
        MAX(wpp.normalized_score) FILTER (WHERE UPPER(cp.platform_name) = 'CODEFORCES') AS score_cf,
        MAX(wpp.normalized_score) FILTER (WHERE UPPER(cp.platform_name) = 'SKILLRACK') AS score_sr,
        MAX(wpp.normalized_score) FILTER (WHERE UPPER(cp.platform_name) = 'ATCODER') AS score_ac,
        MAX(wpp.global_rank) FILTER (WHERE UPPER(cp.platform_name) = 'LEETCODE') AS lc_global_rank,
        MAX(wpp.rating) FILTER (WHERE UPPER(cp.platform_name) = 'SKILLRACK') AS sr_points,
        MAX(wpp.global_rank) FILTER (WHERE UPPER(cp.platform_name) = 'SKILLRACK') AS sr_global_rank
    FROM students s
    LEFT JOIN latest_active_week lw ON TRUE
    LEFT JOIN weekly_platform_performance wpp
        ON wpp.student_id = s.id AND wpp.week_id = lw.week_id
    LEFT JOIN coding_platforms cp ON cp.id = wpp.platform_id
    GROUP BY s.id
),
digri_scores AS (
    SELECT a.student_id, AVG(a.score) AS score_dg
    FROM assessments a
    JOIN coding_platforms cp ON cp.id = a.platform_id
    JOIN tracking_weeks tw ON tw.week_id = a.week_id AND tw.is_active
    WHERE UPPER(cp.platform_name) = 'DIGRI'
      AND a.score BETWEEN 0 AND 100
    GROUP BY a.student_id
),
platform_weights AS (
    SELECT
        COALESCE(MAX(weight_percentage) FILTER (WHERE UPPER(platform_name) = 'LEETCODE'), 30.00) AS w_lc,
        COALESCE(MAX(weight_percentage) FILTER (WHERE UPPER(platform_name) = 'CODEFORCES'), 20.00) AS w_cf,
        COALESCE(MAX(weight_percentage) FILTER (WHERE UPPER(platform_name) = 'SKILLRACK'), 10.00) AS w_sr,
        COALESCE(MAX(weight_percentage) FILTER (WHERE UPPER(platform_name) = 'ATCODER'), 20.00) AS w_ac,
        COALESCE(MAX(weight_percentage) FILTER (WHERE UPPER(platform_name) = 'DIGRI'), 20.00) AS w_dg
    FROM coding_platforms
),
active_uploaded_platforms AS (
    SELECT
        COALESCE(BOOL_OR(score_lc IS NOT NULL), FALSE) AS has_lc,
        COALESCE(BOOL_OR(score_cf IS NOT NULL), FALSE) AS has_cf,
        COALESCE(BOOL_OR(score_sr IS NOT NULL), FALSE) AS has_sr,
        COALESCE(BOOL_OR(score_ac IS NOT NULL), FALSE) AS has_ac,
        EXISTS (SELECT 1 FROM digri_scores) AS has_dg
    FROM weekly_scores
),
active_weights AS (
    SELECT
        ap.has_lc,
        ap.has_cf,
        ap.has_sr,
        ap.has_ac,
        ap.has_dg,
        (CASE WHEN ap.has_lc THEN pw.w_lc ELSE 0 END) +
        (CASE WHEN ap.has_cf THEN pw.w_cf ELSE 0 END) +
        (CASE WHEN ap.has_sr THEN pw.w_sr ELSE 0 END) +
        (CASE WHEN ap.has_ac THEN pw.w_ac ELSE 0 END) +
        (CASE WHEN ap.has_dg THEN pw.w_dg ELSE 0 END) AS active_weight_total
    FROM active_uploaded_platforms ap
    CROSS JOIN platform_weights pw
),
scored AS (
    SELECT
        s.id AS student_id,
        s.register_number,
        s.name,
        s.academic_year,
        s.department,
        s.section,
        COALESCE(s.gender, 'Male') AS gender,
        ws.lc_global_rank,
        ws.sr_points,
        ws.sr_global_rank,
        CASE
            WHEN ws.score_lc IS NULL
                AND ws.score_cf IS NULL
                AND ws.score_sr IS NULL
                AND ws.score_ac IS NULL
                AND ds.score_dg IS NULL
            THEN NULL
            ELSE (
                COALESCE(ws.score_lc, 0) * (CASE WHEN ap.has_lc THEN pw.w_lc ELSE 0 END) +
                COALESCE(ws.score_cf, 0) * (CASE WHEN ap.has_cf THEN pw.w_cf ELSE 0 END) +
                COALESCE(ws.score_sr, 0) * (CASE WHEN ap.has_sr THEN pw.w_sr ELSE 0 END) +
                COALESCE(ws.score_ac, 0) * (CASE WHEN ap.has_ac THEN pw.w_ac ELSE 0 END) +
                COALESCE(ds.score_dg, 0) * (CASE WHEN ap.has_dg THEN pw.w_dg ELSE 0 END)
            ) / NULLIF(ap.active_weight_total, 0)
        END AS overall_score
    FROM students s
    JOIN weekly_scores ws ON ws.student_id = s.id
    LEFT JOIN digri_scores ds ON ds.student_id = s.id
    CROSS JOIN platform_weights pw
    CROSS JOIN active_weights ap
),
final_scores AS (
    SELECT
        student_id,
        register_number,
        name,
        academic_year,
        department,
        section,
        gender,
        lc_global_rank,
        sr_points,
        sr_global_rank,
        ROUND(overall_score::numeric, 2) AS overall_score
    FROM scored
)
SELECT
    student_id,
    register_number,
    name,
    academic_year,
    department,
    section,
    gender,
    overall_score,
    CASE
        WHEN overall_score IS NULL THEN NULL
        WHEN overall_score >= 80.00 THEN 'Elite'
        WHEN overall_score >= 60.00 THEN 'Specialist'
        WHEN overall_score >= 40.00 THEN 'Challenger'
        WHEN overall_score >= 20.00 THEN 'Solver'
        ELSE 'Starter'
    END AS category,
    lc_global_rank,
    sr_points,
    sr_global_rank
FROM final_scores;

CREATE VIEW v_rank_college_toppers AS
SELECT
    RANK() OVER (ORDER BY overall_score DESC NULLS LAST) AS rank,
    student_id, register_number, name, department, academic_year, section, gender,
    overall_score, category, lc_global_rank, sr_points, sr_global_rank
FROM v_student_overall_scores
ORDER BY rank ASC, overall_score DESC NULLS LAST, lc_global_rank ASC NULLS LAST,
         sr_points DESC NULLS LAST, register_number ASC;

CREATE VIEW v_rank_year_toppers AS
SELECT
    RANK() OVER (PARTITION BY academic_year ORDER BY overall_score DESC NULLS LAST) AS rank,
    student_id, register_number, name, department, academic_year, section, gender,
    overall_score, category, lc_global_rank, sr_points, sr_global_rank
FROM v_student_overall_scores
ORDER BY rank ASC, overall_score DESC NULLS LAST, lc_global_rank ASC NULLS LAST,
         sr_points DESC NULLS LAST, register_number ASC;

CREATE VIEW v_rank_department_toppers AS
SELECT
    RANK() OVER (PARTITION BY department ORDER BY overall_score DESC NULLS LAST) AS rank,
    student_id, register_number, name, department, academic_year, section, gender,
    overall_score, category, lc_global_rank, sr_points, sr_global_rank
FROM v_student_overall_scores
ORDER BY rank ASC, overall_score DESC NULLS LAST, lc_global_rank ASC NULLS LAST,
         sr_points DESC NULLS LAST, register_number ASC;

CREATE VIEW v_rank_department_year_toppers AS
SELECT
    RANK() OVER (PARTITION BY department, academic_year ORDER BY overall_score DESC NULLS LAST) AS rank,
    student_id, register_number, name, department, academic_year, section, gender,
    overall_score, category, lc_global_rank, sr_points, sr_global_rank
FROM v_student_overall_scores
ORDER BY rank ASC, overall_score DESC NULLS LAST, lc_global_rank ASC NULLS LAST,
         sr_points DESC NULLS LAST, register_number ASC;

CREATE VIEW v_rank_class_toppers AS
WITH ranked_classes AS (
    SELECT
        RANK() OVER (PARTITION BY department, academic_year, section ORDER BY overall_score DESC NULLS LAST) AS class_rank,
        COUNT(*) OVER (PARTITION BY department, academic_year, section) AS class_size,
        student_id, register_number, name, department, academic_year, section, gender,
        overall_score, category, lc_global_rank, sr_points, sr_global_rank
    FROM v_student_overall_scores
)
SELECT
    class_rank, student_id, register_number, name, department, academic_year, section, gender,
    overall_score, category, class_size,
    ROUND(((class_size - class_rank) / NULLIF(class_size::numeric, 0)) * 100, 2) AS percentile,
    lc_global_rank, sr_points, sr_global_rank
FROM ranked_classes
ORDER BY class_rank ASC, overall_score DESC NULLS LAST, lc_global_rank ASC NULLS LAST,
         sr_points DESC NULLS LAST, register_number ASC;

CREATE VIEW v_rank_dept_toppers AS
SELECT rank, student_id, register_number, name, department, academic_year, section, gender,
       overall_score, category, lc_global_rank, sr_points, sr_global_rank
FROM v_rank_department_toppers
ORDER BY rank ASC, overall_score DESC NULLS LAST, lc_global_rank ASC NULLS LAST,
         sr_points DESC NULLS LAST, register_number ASC;

CREATE VIEW v_rank_dept_year_toppers AS
SELECT rank, student_id, register_number, name, department, academic_year, section, gender,
       overall_score, category, lc_global_rank, sr_points, sr_global_rank
FROM v_rank_department_year_toppers
ORDER BY rank ASC, academic_year ASC, overall_score DESC NULLS LAST, lc_global_rank ASC NULLS LAST,
         sr_points DESC NULLS LAST, register_number ASC;
