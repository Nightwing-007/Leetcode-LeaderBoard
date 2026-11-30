BEGIN;

CREATE OR REPLACE VIEW v_rank_dept_year_toppers AS
SELECT rank, student_id, register_number, name, department, academic_year, section, gender,
       overall_score, category, lc_global_rank, sr_points, sr_global_rank
FROM v_rank_department_year_toppers
ORDER BY rank ASC, academic_year ASC, overall_score DESC NULLS LAST,
         lc_global_rank ASC NULLS LAST, sr_points DESC NULLS LAST, register_number ASC;

COMMIT;
