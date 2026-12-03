package de.ct.manager.schedule.security;

import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Date;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.cfg.EnumFeature;
import tools.jackson.databind.deser.jdk.JavaUtilDateDeserializer;
import tools.jackson.databind.ext.javatime.deser.LocalDateTimeDeserializer;
import tools.jackson.databind.ext.javatime.deser.LocalTimeDeserializer;
import tools.jackson.databind.ext.javatime.ser.LocalDateTimeSerializer;
import tools.jackson.databind.ext.javatime.ser.LocalTimeSerializer;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.jdk.JavaUtilDateSerializer;

/**
 * JSON settings of the API (Jackson 3, applied to Spring Boot's {@code JsonMapper}).
 */
@Configuration
public class JacksonConfig {

    @Bean
    public JsonMapperBuilderCustomizer scheduleJsonMapperCustomizer() {
        DateTimeFormatter isoFormatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
        DateTimeFormatter timeFormatter = DateTimeFormatter.ISO_LOCAL_TIME;

        SimpleModule dateTimeModule = new SimpleModule("schedule-date-time");
        dateTimeModule.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(isoFormatter));
        dateTimeModule.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(isoFormatter));
        dateTimeModule.addSerializer(LocalTime.class, new LocalTimeSerializer(timeFormatter));
        dateTimeModule.addDeserializer(LocalTime.class, new LocalTimeDeserializer(timeFormatter));
        dateTimeModule.addSerializer(Date.class, new JavaUtilDateSerializer(false, new SimpleDateFormat("yyyy-MM-dd")));
        dateTimeModule.addDeserializer(Date.class, new JavaUtilDateDeserializer());

        return builder -> builder
            .addModule(dateTimeModule)
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            // Jackson 3 rejects null for primitives by default, Jackson 2 (used before) did not.
            .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
            .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS)
            // Jackson 3 reads constructor parameter names and would then pick a convenience constructor of an
            // entity (e.g. ParticipantServiceEntity) over its no-arg one. Records keep working without it.
            .disable(MapperFeature.DETECT_PARAMETER_NAMES)
            .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
            .enable(EnumFeature.READ_ENUMS_USING_TO_STRING)
            .enable(EnumFeature.WRITE_ENUMS_USING_TO_STRING);
    }
}
