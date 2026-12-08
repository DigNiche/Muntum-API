package com.digniche.muntum.program.service.mostselectedtaste;

import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshot.RankedKeyword;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshotStore.ReadResult;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** 실제 Redis에서 저장·읽기·TTL 확인. Docker가 없으면 건너뛴다. */
@Testcontainers(disabledWithoutDocker = true)
class MostSelectedTasteSnapshotStoreRedisTest {

    private static final String KEY = "program:taste-cards:v1";

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("redis:7").withExposedPorts(6379);

    private LettuceConnectionFactory connectionFactory;
    private StringRedisTemplate redisTemplate;
    private MostSelectedTasteSnapshotStore store;

    @BeforeEach
    void setUp() {
        connectionFactory = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379)));
        connectionFactory.afterPropertiesSet();
        redisTemplate = new StringRedisTemplate(connectionFactory);
        redisTemplate.delete(KEY);
        store = new MostSelectedTasteSnapshotStore(redisTemplate, Jackson2ObjectMapperBuilder.json()
                .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build());
    }

    @AfterEach
    void tearDown() {
        connectionFactory.destroy();
    }

    @Test
    void 저장한_스냅샷을_그대로_읽고_TTL은_약_9시간이다() {
        MostSelectedTasteSnapshot snapshot = new MostSelectedTasteSnapshot(
                Instant.parse("2026-12-01T00:00:00.123Z"),
                List.of(new RankedKeyword(UUID.randomUUID(), "조용한", 42,
                        List.of(UUID.randomUUID(), UUID.randomUUID()))));

        store.save(snapshot);

        assertThat(store.read()).isEqualTo(new ReadResult.Hit(snapshot));
        assertThat(redisTemplate.getExpire(KEY)).isBetween(32_300L, 32_400L);
    }

    @Test
    void 깨진_값은_CORRUPT이고_지우면_MISS다() {
        redisTemplate.opsForValue().set(KEY, "{broken");
        assertThat(store.read()).isInstanceOf(ReadResult.Corrupt.class);

        redisTemplate.delete(KEY);
        assertThat(store.read()).isEqualTo(new ReadResult.Miss());
    }
}
