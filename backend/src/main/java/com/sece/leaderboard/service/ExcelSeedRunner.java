package com.sece.leaderboard.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!prod")
@ConditionalOnProperty(prefix = "app.seed", name = "enabled", havingValue = "true")
public class ExcelSeedRunner implements ApplicationRunner {

    private final ExcelDatabaseSeeder seeder;
    private final boolean backfillExistingData;
    private final boolean clearBeforeSeed;

    public ExcelSeedRunner(ExcelDatabaseSeeder seeder, boolean backfillExistingData) {
        this(seeder, backfillExistingData, false);
    }

    @Autowired
    public ExcelSeedRunner(
            ExcelDatabaseSeeder seeder,
            @Value("${app.seed.backfill-existing-data:false}") boolean backfillExistingData,
            @Value("${app.seed.clear-before-seed:false}") boolean clearBeforeSeed
    ) {
        this.seeder = seeder;
        this.backfillExistingData = backfillExistingData;
        this.clearBeforeSeed = clearBeforeSeed;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (backfillExistingData) {
            seeder.backfillExistingData();
        } else if (clearBeforeSeed) {
            seeder.clearAndSeed();
        } else {
            seeder.seed();
        }
    }
}
