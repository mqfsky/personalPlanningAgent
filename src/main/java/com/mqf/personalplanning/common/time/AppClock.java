package com.mqf.personalplanning.common.time;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.OffsetDateTime;

@Configuration
public class AppClock {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    public static OffsetDateTime now(Clock clock) {
        return OffsetDateTime.now(clock);
    }
}
