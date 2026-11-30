DELETE FROM platform_score_bands
WHERE platform_id IN (
    SELECT id
    FROM coding_platforms
    WHERE UPPER(platform_name) IN ('LEETCODE', 'SKILLRACK')
);

INSERT INTO platform_score_bands (platform_id, metric_key, comparison_operator, threshold_value, normalized_score)
SELECT cp.id, band.metric_key, 'GTE', band.threshold_value, band.normalized_score
FROM coding_platforms cp
CROSS JOIN (VALUES
    ('global_rank', 1, 100),
    ('global_rank', 125000, 80),
    ('global_rank', 235000, 60),
    ('global_rank', 440000, 40),
    ('global_rank', 730000, 20),
    ('global_rank', 2000000, 5),
    ('problems_solved', 0, 0),
    ('problems_solved', 60, 20),
    ('problems_solved', 125, 40),
    ('problems_solved', 235, 60),
    ('problems_solved', 400, 80),
    ('problems_solved', 800, 100)
) AS band(metric_key, threshold_value, normalized_score)
WHERE cp.platform_name = 'LeetCode';

INSERT INTO platform_score_bands (platform_id, metric_key, comparison_operator, threshold_value, normalized_score)
SELECT cp.id, band.metric_key, 'GTE', band.threshold_value, band.normalized_score
FROM coding_platforms cp
CROSS JOIN (VALUES
    ('global_rank', 1, 100),
    ('global_rank', 20000, 80),
    ('global_rank', 50000, 60),
    ('global_rank', 100000, 40),
    ('global_rank', 160000, 20),
    ('global_rank', 400000, 5),
    ('points', 0, 0),
    ('points', 950, 20),
    ('points', 1900, 40),
    ('points', 2700, 60),
    ('points', 3500, 80),
    ('points', 7500, 100)
) AS band(metric_key, threshold_value, normalized_score)
WHERE cp.platform_name = 'SkillRack';

WITH source_rows AS (
    SELECT
        w.id,
        w.platform_id,
        UPPER(cp.platform_name) AS platform_name,
        w.global_rank,
        w.problems_solved,
        w.rating,
        w.normalized_score AS previous_score,
        CASE
            WHEN UPPER(cp.platform_name) = 'LEETCODE' AND w.global_rank > 0
                THEN 'global_rank'
            WHEN UPPER(cp.platform_name) = 'LEETCODE'
                AND w.problems_solved IS NOT NULL
                AND (w.problems_solved <> 0 OR w.normalized_score IS NOT NULL)
                THEN 'problems_solved'
            WHEN UPPER(cp.platform_name) = 'SKILLRACK' AND w.global_rank > 0
                THEN 'global_rank'
            WHEN UPPER(cp.platform_name) = 'SKILLRACK'
                AND w.rating IS NOT NULL
                AND (w.rating <> 0 OR w.normalized_score IS NOT NULL)
                THEN 'points'
        END AS metric_key,
        CASE
            WHEN UPPER(cp.platform_name) = 'LEETCODE' AND w.global_rank > 0
                THEN w.global_rank::numeric
            WHEN UPPER(cp.platform_name) = 'LEETCODE'
                AND w.problems_solved IS NOT NULL
                AND (w.problems_solved <> 0 OR w.normalized_score IS NOT NULL)
                THEN w.problems_solved::numeric
            WHEN UPPER(cp.platform_name) = 'SKILLRACK' AND w.global_rank > 0
                THEN w.global_rank::numeric
            WHEN UPPER(cp.platform_name) = 'SKILLRACK'
                AND w.rating IS NOT NULL
                AND (w.rating <> 0 OR w.normalized_score IS NOT NULL)
                THEN w.rating
        END AS metric_value
    FROM weekly_platform_performance w
    JOIN coding_platforms cp ON cp.id = w.platform_id
    WHERE UPPER(cp.platform_name) IN ('LEETCODE', 'SKILLRACK')
),
anchor_bounds AS (
    SELECT
        platform_id,
        metric_key,
        MIN(threshold_value) AS min_threshold,
        MAX(threshold_value) AS max_threshold,
        (ARRAY_AGG(normalized_score ORDER BY threshold_value ASC))[1] AS min_score,
        (ARRAY_AGG(normalized_score ORDER BY threshold_value DESC))[1] AS max_score
    FROM platform_score_bands
    GROUP BY platform_id, metric_key
),
recalculated AS (
    SELECT
        r.id,
        CASE
            WHEN r.metric_key IS NULL THEN NULL
            WHEN r.metric_value <= b.min_threshold THEN b.min_score
            WHEN r.metric_value >= b.max_threshold THEN b.max_score
            ELSE (
                SELECT ROUND(
                    lower_anchor.normalized_score
                    + (r.metric_value - lower_anchor.threshold_value)
                        * (upper_anchor.normalized_score - lower_anchor.normalized_score)
                        / (upper_anchor.threshold_value - lower_anchor.threshold_value),
                    2
                )
                FROM LATERAL (
                    SELECT threshold_value, normalized_score
                    FROM platform_score_bands
                    WHERE platform_id = r.platform_id
                      AND metric_key = r.metric_key
                      AND threshold_value < r.metric_value
                    ORDER BY threshold_value DESC
                    LIMIT 1
                ) lower_anchor
                CROSS JOIN LATERAL (
                    SELECT threshold_value, normalized_score
                    FROM platform_score_bands
                    WHERE platform_id = r.platform_id
                      AND metric_key = r.metric_key
                      AND threshold_value >= r.metric_value
                    ORDER BY threshold_value ASC
                    LIMIT 1
                ) upper_anchor
            )
        END AS normalized_score
    FROM source_rows r
    LEFT JOIN anchor_bounds b
        ON b.platform_id = r.platform_id AND b.metric_key = r.metric_key
)
UPDATE weekly_platform_performance w
SET normalized_score = recalculated.normalized_score
FROM recalculated
WHERE recalculated.id = w.id;

WITH source_rows AS (
    SELECT
        w.id,
        w.platform_id,
        UPPER(cp.platform_name) AS platform_name,
        w.global_rank,
        w.problems_solved,
        w.rating,
        w.normalized_score AS previous_score,
        CASE
            WHEN UPPER(cp.platform_name) = 'LEETCODE' AND w.global_rank > 0
                THEN 'global_rank'
            WHEN UPPER(cp.platform_name) = 'LEETCODE'
                AND w.problems_solved IS NOT NULL
                AND (w.problems_solved <> 0 OR w.normalized_score IS NOT NULL)
                THEN 'problems_solved'
            WHEN UPPER(cp.platform_name) = 'SKILLRACK' AND w.global_rank > 0
                THEN 'global_rank'
            WHEN UPPER(cp.platform_name) = 'SKILLRACK'
                AND w.rating IS NOT NULL
                AND (w.rating <> 0 OR w.normalized_score IS NOT NULL)
                THEN 'points'
        END AS metric_key,
        CASE
            WHEN UPPER(cp.platform_name) = 'LEETCODE' AND w.global_rank > 0
                THEN w.global_rank::numeric
            WHEN UPPER(cp.platform_name) = 'LEETCODE'
                AND w.problems_solved IS NOT NULL
                AND (w.problems_solved <> 0 OR w.normalized_score IS NOT NULL)
                THEN w.problems_solved::numeric
            WHEN UPPER(cp.platform_name) = 'SKILLRACK' AND w.global_rank > 0
                THEN w.global_rank::numeric
            WHEN UPPER(cp.platform_name) = 'SKILLRACK'
                AND w.rating IS NOT NULL
                AND (w.rating <> 0 OR w.normalized_score IS NOT NULL)
                THEN w.rating
        END AS metric_value
    FROM archived_platform_performance w
    JOIN coding_platforms cp ON cp.id = w.platform_id
    WHERE UPPER(cp.platform_name) IN ('LEETCODE', 'SKILLRACK')
),
anchor_bounds AS (
    SELECT
        platform_id,
        metric_key,
        MIN(threshold_value) AS min_threshold,
        MAX(threshold_value) AS max_threshold,
        (ARRAY_AGG(normalized_score ORDER BY threshold_value ASC))[1] AS min_score,
        (ARRAY_AGG(normalized_score ORDER BY threshold_value DESC))[1] AS max_score
    FROM platform_score_bands
    GROUP BY platform_id, metric_key
),
recalculated AS (
    SELECT
        r.id,
        CASE
            WHEN r.metric_key IS NULL THEN NULL
            WHEN r.metric_value <= b.min_threshold THEN b.min_score
            WHEN r.metric_value >= b.max_threshold THEN b.max_score
            ELSE (
                SELECT ROUND(
                    lower_anchor.normalized_score
                    + (r.metric_value - lower_anchor.threshold_value)
                        * (upper_anchor.normalized_score - lower_anchor.normalized_score)
                        / (upper_anchor.threshold_value - lower_anchor.threshold_value),
                    2
                )
                FROM LATERAL (
                    SELECT threshold_value, normalized_score
                    FROM platform_score_bands
                    WHERE platform_id = r.platform_id
                      AND metric_key = r.metric_key
                      AND threshold_value < r.metric_value
                    ORDER BY threshold_value DESC
                    LIMIT 1
                ) lower_anchor
                CROSS JOIN LATERAL (
                    SELECT threshold_value, normalized_score
                    FROM platform_score_bands
                    WHERE platform_id = r.platform_id
                      AND metric_key = r.metric_key
                      AND threshold_value >= r.metric_value
                    ORDER BY threshold_value ASC
                    LIMIT 1
                ) upper_anchor
            )
        END AS normalized_score
    FROM source_rows r
    LEFT JOIN anchor_bounds b
        ON b.platform_id = r.platform_id AND b.metric_key = r.metric_key
)
UPDATE archived_platform_performance w
SET normalized_score = recalculated.normalized_score
FROM recalculated
WHERE recalculated.id = w.id;
