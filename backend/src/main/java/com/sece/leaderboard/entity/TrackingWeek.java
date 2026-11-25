package com.sece.leaderboard.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.ZonedDateTime;

@Entity
@Table(name = "tracking_weeks")
public class TrackingWeek {

    @Id
    @Column(name = "week_id", length = 10)
    private String weekId;

    @Column(name = "week_date", nullable = false, unique = true)
    private LocalDate weekDate;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "archived_at")
    private ZonedDateTime archivedAt;

    protected TrackingWeek() {}

    public TrackingWeek(LocalDate weekDate) {
        this.weekId = weekDate.toString();
        this.weekDate = weekDate;
    }

    public String getWeekId() {
        return weekId;
    }

    public LocalDate getWeekDate() {
        return weekDate;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public ZonedDateTime getArchivedAt() {
        return archivedAt;
    }

    public void setArchivedAt(ZonedDateTime archivedAt) {
        this.archivedAt = archivedAt;
    }
}
