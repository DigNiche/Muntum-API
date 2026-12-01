package com.digniche.muntum.program.service.mostselectedtaste;

import com.digniche.muntum.program.service.mostselectedtaste.MostSelectedTasteSnapshot.RankedKeyword;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;

/**
 * 스냅샷을 Redis에 JSON으로 읽고 쓴다.
 * 읽기 결과를 어떻게 처리할지(다시 계산할지, 옛 값을 쓸지)는 호출하는 쪽이 정한다.
 */
@Component
@RequiredArgsConstructor
public class MostSelectedTasteSnapshotStore {

    // JSON 형식이 바뀌면 버전을 올린다
    private static final String KEY = "program:taste-cards:v1";
    private static final Duration SNAPSHOT_TTL = Duration.ofHours(9);
    private static final Duration EMPTY_SNAPSHOT_TTL = Duration.ofMinutes(10);

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public sealed interface ReadResult {
        /** 정상 값 */
        record Hit(MostSelectedTasteSnapshot snapshot) implements ReadResult { }

        /** 키 없음 */
        record Miss() implements ReadResult { }

        /** Redis에 접근하지 못함 */
        record Failure(RuntimeException cause) implements ReadResult { }

        /** 값은 있지만 해석할 수 없음 */
        record Corrupt(Exception cause) implements ReadResult { }
    }

    /** 예외를 던지지 않는다 */
    public ReadResult read() {
        String json;
        try {
            json = redisTemplate.opsForValue().get(KEY);
        } catch (RuntimeException e) {
            return new ReadResult.Failure(e);
        }
        if (json == null) {
            return new ReadResult.Miss();
        }

        try {
            MostSelectedTasteSnapshot snapshot = objectMapper.readValue(json, MostSelectedTasteSnapshot.class);
            if (!isComplete(snapshot)) {
                return new ReadResult.Corrupt(new IllegalStateException("snapshot has null fields"));
            }
            return new ReadResult.Hit(snapshot);
        } catch (JsonProcessingException | RuntimeException e) {
            return new ReadResult.Corrupt(e);
        }
    }

    /** @return 저장한 JSON의 바이트 수. 저장하지 못하면 예외 */
    public int save(MostSelectedTasteSnapshot snapshot) {
        String json = serialize(snapshot);
        Duration ttl = snapshot.isEmpty() ? EMPTY_SNAPSHOT_TTL : SNAPSHOT_TTL;
        redisTemplate.opsForValue().set(KEY, json, ttl);
        return json.getBytes(StandardCharsets.UTF_8).length;
    }

    private String serialize(MostSelectedTasteSnapshot snapshot) {
        try {
            return objectMapper.writeValueAsString(snapshot);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize taste snapshot", e);
        }
    }

    // 값이 빠진 JSON도 예외 없이 해석되므로 직접 확인한다. 빈 programIds는 선택기가 건너뛰므로 허용한다
    private static boolean isComplete(MostSelectedTasteSnapshot snapshot) {
        return snapshot != null
                && snapshot.createdAt() != null
                && snapshot.keywords() != null
                && snapshot.keywords().stream().allMatch(MostSelectedTasteSnapshotStore::isComplete);
    }

    private static boolean isComplete(RankedKeyword keyword) {
        return keyword != null
                && keyword.id() != null
                && keyword.name() != null
                && keyword.programIds() != null
                && keyword.programIds().stream().allMatch(Objects::nonNull);
    }
}
