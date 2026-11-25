package com.sece.leaderboard.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
public class ExcelSeedRunner implements ApplicationRunner {

    private final ExcelDatabaseSeeder seeder;
    private final boolean backfillExistingData;

    public ExcelSeedRunner(
            ExcelDatabaseSeeder seeder,
            @Value("${app.seed.backfill-existing-data:false}") boolean backfillExistingData
    ) {
        this.seeder = seeder;
        this.backfillExistingData = backfillExistingData;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (backfillExistingData) {
            seeder.backfillExistingData();
        } else {
            seeder.seed();
        }
    }
}
