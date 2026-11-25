CREATE TABLE IF NOT EXISTS tracking_weeks (
    week_id VARCHAR(10) PRIMARY KEY,
    week_date DATE NOT NULL UNIQUE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    archived_at TIMESTAMP WITH TIME ZONE,
    CONSTRAINT ck_tracking_week_id_date CHECK (week_id = TO_CHAR(week_date, 'YYYY-MM-DD'))
);

ALTER TABLE students ADD COLUMN IF NOT EXISTS gender VARCHAR(20) DEFAULT 'Male';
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
    source_performance_id BIGINT NOT NULL UNIQUE,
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
    archived_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS archived_assessments (
    id BIGSERIAL PRIMARY KEY,
    source_assessment_id BIGINT NOT NULL UNIQUE,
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
    archived_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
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

DO $$
DECLARE
    old_platform_id INT;
    digri_platform_id INT;
BEGIN
    SELECT id INTO old_platform_id
    FROM coding_platforms
    WHERE UPPER(platform_name) IN ('DEGRE.AI', 'DEGREE_AI', 'DEGREE.AI')
    ORDER BY id
    LIMIT 1;
    SELECT id INTO digri_platform_id
    FROM coding_platforms
    WHERE UPPER(platform_name) = 'DIGRI'
    ORDER BY id
    LIMIT 1;

    IF old_platform_id IS NOT NULL AND digri_platform_id IS NULL THEN
        UPDATE coding_platforms SET platform_name = 'Digri' WHERE id = old_platform_id;
    ELSIF old_platform_id IS NOT NULL THEN
        DELETE FROM platform_performance old
        USING platform_performance current
        WHERE old.platform_id = old_platform_id
          AND current.platform_id = digri_platform_id
          AND old.student_id = current.student_id;
        UPDATE platform_performance SET platform_id = digri_platform_id WHERE platform_id = old_platform_id;
        DELETE FROM weekly_platform_performance old
        USING weekly_platform_performance current
        WHERE old.platform_id = old_platform_id
          AND current.platform_id = digri_platform_id
          AND old.student_id = current.student_id
          AND old.week_id = current.week_id;
        UPDATE weekly_platform_performance SET platform_id = digri_platform_id WHERE platform_id = old_platform_id;
        DELETE FROM platform_accounts old
        USING platform_accounts current
        WHERE old.platform_id = old_platform_id
          AND current.platform_id = digri_platform_id
          AND old.student_id = current.student_id;
        UPDATE platform_accounts SET platform_id = digri_platform_id WHERE platform_id = old_platform_id;
        UPDATE assessments SET platform_id = digri_platform_id WHERE platform_id = old_platform_id;
        UPDATE archived_platform_performance SET platform_id = digri_platform_id WHERE platform_id = old_platform_id;
        UPDATE archived_assessments SET platform_id = digri_platform_id WHERE platform_id = old_platform_id;
        DELETE FROM platform_score_bands old
        USING platform_score_bands current
        WHERE old.platform_id = old_platform_id
          AND current.platform_id = digri_platform_id
          AND old.metric_key = current.metric_key
          AND old.comparison_operator = current.comparison_operator
          AND old.threshold_value = current.threshold_value;
        UPDATE platform_score_bands SET platform_id = digri_platform_id WHERE platform_id = old_platform_id;
        DELETE FROM coding_platforms WHERE id = old_platform_id;
    END IF;
END $$;

INSERT INTO coding_platforms (platform_name, weight_percentage)
VALUES ('Digri', 20.00)
ON CONFLICT (platform_name) DO UPDATE SET weight_percentage = EXCLUDED.weight_percentage;

UPDATE coding_platforms
SET weight_percentage = CASE UPPER(platform_name)
    WHEN 'LEETCODE' THEN 30.00
    WHEN 'CODEFORCES' THEN 20.00
    WHEN 'SKILLRACK' THEN 10.00
    WHEN 'ATCODER' THEN 20.00
    WHEN 'DIGRI' THEN 20.00
    ELSE weight_percentage
END
WHERE UPPER(platform_name) IN ('LEETCODE', 'CODEFORCES', 'SKILLRACK', 'ATCODER', 'DIGRI');

INSERT INTO platform_score_bands (platform_id, metric_key, comparison_operator, threshold_value, normalized_score)
SELECT cp.id, band.metric_key, band.comparison_operator, band.threshold_value, band.normalized_score
FROM coding_platforms cp
CROSS JOIN (VALUES
    ('global_rank', 'LTE', 125000, 100), ('global_rank', 'LTE', 235000, 75),
    ('global_rank', 'LTE', 440000, 55), ('global_rank', 'LTE', 730000, 35),
    ('global_rank', 'GT', 730000, 15), ('problems_solved', 'GTE', 400, 100),
    ('problems_solved', 'GTE', 235, 75), ('problems_solved', 'GTE', 125, 55),
    ('problems_solved', 'GTE', 60, 35), ('problems_solved', 'GTE', 0, 15)
) AS band(metric_key, comparison_operator, threshold_value, normalized_score)
WHERE cp.platform_name = 'LeetCode'
ON CONFLICT (platform_id, metric_key, comparison_operator, threshold_value)
DO UPDATE SET normalized_score = EXCLUDED.normalized_score;

INSERT INTO platform_score_bands (platform_id, metric_key, comparison_operator, threshold_value, normalized_score)
SELECT cp.id, band.metric_key, band.comparison_operator, band.threshold_value, band.normalized_score
FROM coding_platforms cp
CROSS JOIN (VALUES
    ('global_rank', 'LTE', 20000, 100), ('global_rank', 'LTE', 50000, 75),
    ('global_rank', 'LTE', 100000, 55), ('global_rank', 'LTE', 160000, 35),
    ('global_rank', 'GT', 160000, 15), ('points', 'GTE', 3500, 100),
    ('points', 'GTE', 2700, 75), ('points', 'GTE', 1900, 55),
    ('points', 'GTE', 950, 35), ('points', 'GTE', 0, 15)
) AS band(metric_key, comparison_operator, threshold_value, normalized_score)
WHERE cp.platform_name = 'SkillRack'
ON CONFLICT (platform_id, metric_key, comparison_operator, threshold_value)
DO UPDATE SET normalized_score = EXCLUDED.normalized_score;

CREATE INDEX IF NOT EXISTS idx_assessments_week_platform ON assessments(week_id, platform_id);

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
    SELECT week_id FROM tracking_weeks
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
        MAX(wpp.normalized_score) FILTER (WHERE UPPER(cp.platform_name) = 'ATCODER') AS score_ac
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
    WHERE UPPER(cp.platform_name) = 'DIGRI' AND a.score BETWEEN 0 AND 100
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
scored AS (
    SELECT
        s.id AS student_id, s.register_number, s.name, s.academic_year, s.department, s.section,
        COALESCE(s.gender, 'Male') AS gender,
        (
            COALESCE(ws.score_lc * pw.w_lc, 0) +
            COALESCE(ws.score_cf * pw.w_cf, 0) +
            COALESCE(ws.score_sr * pw.w_sr, 0) +
            COALESCE(ws.score_ac * pw.w_ac, 0) +
            COALESCE(ds.score_dg * pw.w_dg, 0)
        ) / NULLIF(
            (CASE WHEN ws.score_lc IS NOT NULL THEN pw.w_lc ELSE 0 END) +
            (CASE WHEN ws.score_cf IS NOT NULL THEN pw.w_cf ELSE 0 END) +
            (CASE WHEN ws.score_sr IS NOT NULL THEN pw.w_sr ELSE 0 END) +
            (CASE WHEN ws.score_ac IS NOT NULL THEN pw.w_ac ELSE 0 END) +
            (CASE WHEN ds.score_dg IS NOT NULL THEN pw.w_dg ELSE 0 END),
            0
        ) AS overall_score
    FROM students s
    JOIN weekly_scores ws ON ws.student_id = s.id
    LEFT JOIN digri_scores ds ON ds.student_id = s.id
    CROSS JOIN platform_weights pw
),
final_scores AS (
    SELECT student_id, register_number, name, academic_year, department, section, gender,
           ROUND(overall_score::numeric, 2) AS overall_score
    FROM scored
)
SELECT
    student_id, register_number, name, academic_year, department, section, gender, overall_score,
    CASE
        WHEN overall_score IS NULL THEN NULL
        WHEN overall_score >= 80.00 THEN 'Elite'
        WHEN overall_score >= 60.00 THEN 'Specialist'
        WHEN overall_score >= 40.00 THEN 'Challenger'
        WHEN overall_score >= 20.00 THEN 'Solver'
        ELSE 'Starter'
    END AS category
FROM final_scores;

CREATE VIEW v_rank_college_toppers AS
SELECT RANK() OVER (ORDER BY overall_score DESC NULLS LAST) AS rank, student_id, register_number, name,
       department, academic_year, section, gender, overall_score, category
FROM v_student_overall_scores;

CREATE VIEW v_rank_year_toppers AS
SELECT RANK() OVER (PARTITION BY academic_year ORDER BY overall_score DESC NULLS LAST) AS rank, student_id,
       register_number, name, department, academic_year, section, gender, overall_score, category
FROM v_student_overall_scores;

CREATE VIEW v_rank_department_toppers AS
SELECT RANK() OVER (PARTITION BY department ORDER BY overall_score DESC NULLS LAST) AS rank, student_id,
       register_number, name, department, academic_year, section, gender, overall_score, category
FROM v_student_overall_scores;

CREATE VIEW v_rank_department_year_toppers AS
SELECT RANK() OVER (PARTITION BY department, academic_year ORDER BY overall_score DESC NULLS LAST) AS rank,
       student_id, register_number, name, department, academic_year, section, gender, overall_score, category
FROM v_student_overall_scores;

CREATE VIEW v_rank_class_toppers AS
WITH ranked_classes AS (
    SELECT
        RANK() OVER (PARTITION BY department, academic_year, section ORDER BY overall_score DESC NULLS LAST) AS class_rank,
        COUNT(*) OVER (PARTITION BY department, academic_year, section) AS class_size,
        student_id, register_number, name, department, academic_year, section, gender,
        overall_score, category
    FROM v_student_overall_scores
)
SELECT class_rank, student_id, register_number, name, department, academic_year, section, gender,
       overall_score, category, class_size,
       ROUND(((class_size - class_rank) / NULLIF(class_size::numeric, 0)) * 100, 2) AS percentile
FROM ranked_classes;

CREATE VIEW v_rank_dept_toppers AS
SELECT rank, student_id, register_number, name, department, academic_year, section, gender,
       overall_score, category
FROM v_rank_department_toppers;

CREATE VIEW v_rank_dept_year_toppers AS
SELECT rank, student_id, register_number, name, department, academic_year, section, gender,
       overall_score, category
FROM v_rank_department_year_toppers;
