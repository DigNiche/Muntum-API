package com.digniche.muntum.program.service.mostselectedtaste;

import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshot.RankedKeyword;
import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshotStore.ReadResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MostSelectedTasteSnapshotStoreTest {

    private static final String KEY = "program:taste-cards:v1";

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOperations;

    // 운영에서 주입되는 것과 같은 Spring Boot 자동 설정 매퍼
    private final ObjectMapper objectMapper = bootObjectMapper();

    private static ObjectMapper bootObjectMapper() {
        AtomicReference<ObjectMapper> mapper = new AtomicReference<>();
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(JacksonAutoConfiguration.class))
                .run(context -> mapper.set(context.getBean(ObjectMapper.class)));
        return mapper.get();
    }

    private MostSelectedTasteSnapshotStore store;

    private final MostSelectedTasteSnapshot snapshot = new MostSelectedTasteSnapshot(
            Instant.parse("2026-12-01T00:00:00Z"),
            List.of(new RankedKeyword(UUID.randomUUID(), "조용한", 42, List.of(UUID.randomUUID()))));

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        store = new MostSelectedTasteSnapshotStore(redisTemplate, objectMapper);
    }

    @Test
    void 저장하면_9시간_TTL로_쓰고_바이트_수를_돌려준다() {
        int bytes = store.save(snapshot);

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(eq(KEY), json.capture(), eq(Duration.ofHours(9)));
        assertThat(bytes).isEqualTo(json.getValue().getBytes(StandardCharsets.UTF_8).length);
        assertThat(json.getValue())
                .contains("\"createdAt\":\"2026-12-01T00:00:00Z\"")
                .doesNotContain("\"empty\"");
    }

    @Test
    void 빈_스냅샷은_10분_TTL로_저장한다() {
        store.save(new MostSelectedTasteSnapshot(Instant.now(), List.of()));

        verify(valueOperations).set(eq(KEY), anyString(), eq(Duration.ofMinutes(10)));
    }

    @Test
    void 저장한_JSON을_읽으면_같은_값의_HIT다() throws Exception {
        when(valueOperations.get(KEY)).thenReturn(objectMapper.writeValueAsString(snapshot));

        assertThat(store.read()).isEqualTo(new ReadResult.Hit(snapshot));
    }

    @Test
    void 키가_없으면_MISS다() {
        when(valueOperations.get(KEY)).thenReturn(null);

        assertThat(store.read()).isEqualTo(new ReadResult.Miss());
    }

    @Test
    void Redis_오류는_예외를_던지지_않고_FAILURE다() {
        when(valueOperations.get(KEY)).thenThrow(new RedisConnectionFailureException("down"));

        assertThat(store.read()).isInstanceOf(ReadResult.Failure.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "not json",
            "null",
            "{}",
            "{\"keywords\":[]}",
            "{\"createdAt\":null,\"keywords\":[]}",
            "{\"createdAt\":\"2026-12-01T00:00:00Z\",\"keywords\":null}",
            "{\"createdAt\":\"2026-12-01T00:00:00Z\",\"keywords\":[null]}",
            "{\"createdAt\":\"2026-12-01T00:00:00Z\",\"keywords\":[{\"name\":\"a\",\"programIds\":[]}]}",
            "{\"createdAt\":\"2026-12-01T00:00:00Z\",\"keywords\":[{\"id\":\"0b6f1c1e-3f7a-4a59-9d55-2a8e1c0f6a11\",\"programIds\":[]}]}",
            "{\"createdAt\":\"2026-12-01T00:00:00Z\",\"keywords\":[{\"id\":\"0b6f1c1e-3f7a-4a59-9d55-2a8e1c0f6a11\",\"name\":\"a\"}]}",
            "{\"createdAt\":\"2026-12-01T00:00:00Z\",\"keywords\":[{\"id\":\"0b6f1c1e-3f7a-4a59-9d55-2a8e1c0f6a11\",\"name\":\"a\",\"programIds\":[null]}]}",
            "{\"createdAt\":\"2026-12-01T00:00:00Z\",\"keywords\":[{\"id\":\"uuid-아님\",\"name\":\"a\",\"programIds\":[]}]}"
    })
    void 해석할_수_없거나_필수_값이_없으면_CORRUPT다(String json) {
        when(valueOperations.get(KEY)).thenReturn(json);

        assertThat(store.read()).isInstanceOf(ReadResult.Corrupt.class);
    }

    @Test
    void 저장에_실패하면_예외를_던진다() {
        doThrow(new RedisConnectionFailureException("down"))
                .when(valueOperations).set(anyString(), anyString(), any(Duration.class));

        assertThatThrownBy(() -> store.save(snapshot)).isInstanceOf(RedisConnectionFailureException.class);
    }
}
