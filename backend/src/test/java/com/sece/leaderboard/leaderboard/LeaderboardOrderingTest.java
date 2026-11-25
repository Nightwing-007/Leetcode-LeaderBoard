package com.sece.leaderboard.leaderboard;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class LeaderboardOrderingTest {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @BeforeEach
    void insertTiedRanksInUnsortedOrder() {
        jdbcTemplate.update("DELETE FROM v_rank_college_toppers");
        insert(501L, "24CS005", 20L, 500);
        insert(504L, "24CS004", 10L, 80);
        insert(503L, "24CS003", 20L, 500);
        insert(502L, "24CS002", 10L, 90);
        insert(505L, "24CS001", 10L, 90);
    }

    @Test
    void repeatedPaginatedRequestsKeepTiedRowsInTheSameOrder() throws Exception {
        List<Long> firstRequest = readTwoPages();
        List<Long> secondRequest = readTwoPages();

        assertEquals(List.of(505L, 502L, 504L, 503L, 501L), firstRequest);
        assertEquals(firstRequest, secondRequest);
    }

    private List<Long> readTwoPages() throws Exception {
        List<Long> ids = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            String json = mockMvc.perform(get("/api/v1/leaderboard/college-toppers")
                            .param("page", Integer.toString(page))
                            .param("size", "2"))
                    .andExpect(status().isOk())
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            JsonNode content = objectMapper.readTree(json).path("content");
            content.forEach(row -> ids.add(row.path("id").asLong()));
        }
        return ids;
    }

    private void insert(long id, String registerNumber, Long lcGlobalRank, int skillRackPoints) {
        jdbcTemplate.update("""
                INSERT INTO v_rank_college_toppers
                    (student_id, rank, register_number, name, department, academic_year, section, gender,
                     overall_score, category, lc_global_rank, sr_points)
                VALUES (?, 1, ?, ?, 'CSE', 2, 'A', 'Male', ?, 'Elite', ?, ?)
                """,
                id,
                registerNumber,
                "Test Student " + id,
                new BigDecimal("90.00"),
                lcGlobalRank,
                BigDecimal.valueOf(skillRackPoints)
        );
    }
}
