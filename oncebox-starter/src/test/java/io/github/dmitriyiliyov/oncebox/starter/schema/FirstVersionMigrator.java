package io.github.dmitriyiliyov.oncebox.starter.schema;

import liquibase.exception.LiquibaseException;
import liquibase.integration.spring.SpringLiquibase;
import org.flywaydb.core.Flyway;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.datasource.init.DatabasePopulatorUtils;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

// The schema a 2.0.x release left behind: only V1 of a feature, applied and recorded the way each schema mode of that
// release did it - the same locations and history tables as the migrators of today, stopped after V1
enum FirstVersionMigrator {

    FLYWAY {
        @Override
        void migrate(DataSource dataSource, SchemaDialect dialect, String feature) {
            Flyway.configure()
                    .dataSource(dataSource)
                    .locations("classpath:" + location(dialect, feature))
                    .table("oncebox_" + feature + "_schema_history")
                    .baselineOnMigrate(true)
                    .baselineVersion("0")
                    .target("1")
                    .load()
                    .migrate();
        }
    },
    LIQUIBASE {
        @Override
        void migrate(DataSource dataSource, SchemaDialect dialect, String feature) {
            SpringLiquibase liquibase = new SpringLiquibase();
            liquibase.setDataSource(dataSource);
            liquibase.setResourceLoader(new DefaultResourceLoader());
            liquibase.setChangeLog("classpath:" + location(dialect, feature) + "/" + firstScript(dialect, feature)
                    .getFilename());
            liquibase.setDatabaseChangeLogTable("oncebox_" + feature + "_changelog");
            liquibase.setDatabaseChangeLogLockTable("oncebox_" + feature + "_changelog_lock");
            try {
                liquibase.afterPropertiesSet();
            } catch (LiquibaseException e) {
                throw new IllegalStateException(e);
            }
        }
    },
    DEV {
        @Override
        void migrate(DataSource dataSource, SchemaDialect dialect, String feature) {
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator(firstScript(dialect, feature));
            populator.setSqlScriptEncoding(StandardCharsets.UTF_8.name());
            populator.setSeparator(dialect.scriptSeparator());
            DatabasePopulatorUtils.execute(populator, dataSource);
        }
    };

    abstract void migrate(DataSource dataSource, SchemaDialect dialect, String feature);

    private static String location(SchemaDialect dialect, String feature) {
        return "db/oncebox/" + dialect.vendor() + "/" + feature;
    }

    private static Resource firstScript(SchemaDialect dialect, String feature) {
        String pattern = "classpath*:" + location(dialect, feature) + "/V1__*.sql";
        try {
            Resource[] scripts = new PathMatchingResourcePatternResolver().getResources(pattern);
            if (scripts.length != 1) {
                throw new IllegalStateException("expected one script at %s, found %d".formatted(pattern, scripts.length));
            }
            return scripts[0];
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
