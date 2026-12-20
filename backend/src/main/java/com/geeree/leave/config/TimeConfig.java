package com.geeree.leave.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * One clock for the whole app, set to the business time zone (README 1.3), so "today"
 * doesn't depend on the server's or the browser's time zone. Tests can replace it.
 */
@Configuration
public class TimeConfig {

    @Bean
    Clock clock(@Value("${app.business-zone}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }
}
