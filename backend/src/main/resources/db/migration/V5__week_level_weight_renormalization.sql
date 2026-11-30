CREATE OR REPLACE VIEW v_student_overall_scores AS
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
        MAX(wpp.rating) FILTER (WHERE UPPER(cp.platform_name) = 'SKILLRACK') AS sr_points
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
    sr_points
FROM final_scores;
