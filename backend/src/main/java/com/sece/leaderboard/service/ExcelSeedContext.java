package com.sece.leaderboard.service;

import com.sece.leaderboard.entity.PlatformAccount;
import com.sece.leaderboard.entity.CodingPlatform;
import com.sece.leaderboard.entity.Student;
import com.sece.leaderboard.entity.WeeklyPlatformPerformance;

import java.util.HashMap;
import java.util.Map;

public final class ExcelSeedContext {
    final Map<String, Student> students = new HashMap<>();
    final Map<String, CodingPlatform> platforms = new HashMap<>();
    final Map<PlatformAccountKey, PlatformAccount> platformAccounts = new HashMap<>();
    final Map<WeekTrackingService.WeeklyPerformanceKey, WeeklyPlatformPerformance> weeklyPerformance = new HashMap<>();

    public ExcelSeedContext() {}

    record PlatformAccountKey(Long studentId, Integer platformId) {}
}
